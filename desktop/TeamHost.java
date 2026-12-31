package io.nexora.sync;

import java.io.*;
import java.net.*;
import java.nio.file.*;
import java.security.*;
import java.util.*;
import java.util.concurrent.*;
import javax.net.ssl.*;
import static io.nexora.sync.TeamClient.*;

public final class TeamHost implements AutoCloseable {
    final Path home;
    final Properties config=new Properties();
    final LinkedHashMap<String,Properties> catalog=new LinkedHashMap<>();
    private final SecureRandom random=new SecureRandom();
    private final Map<String,Long> reserved=new HashMap<>();
    private final Set<Socket> clients=ConcurrentHashMap.newKeySet();
    private final ExecutorService workers=Executors.newFixedThreadPool(6);
    private DatagramSocket discovery;
    private final SSLServerSocket socket;
    final String address,pin;
    private final String ownerSecret=secret();
    TeamClient owner()throws IOException{return new TeamClient(address+ownerSecret);}
    private boolean ownerKey(String k){return k.equals(key(hash(ownerSecret)));}
    private String invite="",inviteRole="";
    private long expires;
    static String hash(String value){return hex(digest().digest(value.getBytes(java.nio.charset.StandardCharsets.UTF_8)));}
    String secret(){byte[] data=new byte[32];random.nextBytes(data);return hex(data);}
    static Properties load(Path path)throws IOException{
        Properties p=new Properties();
        if(Files.exists(path))try(InputStream in=Files.newInputStream(path)){p.load(in);}
        return p;
    }
    static void store(Path file,Properties p)throws IOException{
        Path temp=Files.createTempFile(file.getParent(),"write-",".tmp");
        try {
            try(OutputStream out=Files.newOutputStream(temp)){p.store(out,null);}
            Files.move(temp,file,StandardCopyOption.REPLACE_EXISTING,StandardCopyOption.ATOMIC_MOVE);
        }finally{Files.deleteIfExists(temp);}
    }
    private void save()throws IOException{store(home.resolve("settings.properties"),config);}
    static String key(String id){return "member."+id;}
    private java.nio.channels.FileChannel profile;
    static TeamHost exclusive(Path path,InetAddress address)throws Exception{
        Files.createDirectories(path);
        var channel=java.nio.channels.FileChannel.open(path.resolve("hosting.lock"),StandardOpenOption.CREATE,StandardOpenOption.WRITE);
        try{
            if(channel.tryLock()==null)throw new IOException("Host already active. Pause background hosting before administration.");
            TeamHost host=new TeamHost(path,address,TeamClient.PORT);
            host.profile=channel;
            return host;
        }catch(Exception e){channel.close();throw e;}
    }
    TeamHost(Path home,InetAddress bind,int port)throws Exception{
        if(!eligible(bind))
            throw new IOException("Choose a private network address");
        this.home=home;
        Files.createDirectories(home.resolve("catalog"));
        config.putAll(load(home.resolve("settings.properties")));
        try(DirectoryStream<Path> stream=Files.newDirectoryStream(home.resolve("catalog"),"*.properties")){
            for(Path file:stream){Properties item=load(file);catalog.put(item.getProperty("id"),item);}
        }
        Path ks=home.resolve("host.p12");
        if(!Files.exists(ks)){
            String pw=secret();
            config.setProperty("keystore",pw);save();
            ProcessBuilder pb=new ProcessBuilder(Paths.get(System.getProperty("java.home"),"bin","keytool.exe").toString(),
                "-genkeypair","-alias","starsync","-keyalg","EC","-groupname","secp256r1","-validity","3650",
                "-storetype","PKCS12","-keystore",ks.toString(),"-storepass:env","STARSYNC_KEY","-dname","CN=StarSync Private Cloud","-noprompt");
            pb.environment().put("STARSYNC_KEY",pw);
            Process process=pb.redirectErrorStream(true).start();
            if(process.waitFor()!=0)throw new IOException("Cannot create host certificate. Check keytool and directory permissions.");
        }
        char[] pw=config.getProperty("keystore").toCharArray();
        KeyStore keys=KeyStore.getInstance("PKCS12");
        try(InputStream in=Files.newInputStream(ks)){keys.load(in,pw);}
        pin=hex(digest().digest(keys.getCertificate("starsync").getEncoded()));
        KeyManagerFactory km=KeyManagerFactory.getInstance(KeyManagerFactory.getDefaultAlgorithm());
        km.init(keys,pw);
        SSLContext ctx=SSLContext.getInstance("TLS");
        ctx.init(km.getKeyManagers(),null,null);
        socket=(SSLServerSocket)ctx.getServerSocketFactory().createServerSocket(port,12,bind);
        if(port==TeamClient.PORT)discovery=Lan.advertise(bind);
        socket.setEnabledProtocols(new String[]{"TLSv1.3","TLSv1.2"});
        address="SS6|"+bind.getHostAddress()+"|"+socket.getLocalPort()+"|"+pin+"|";
        Thread accept=new Thread(this::loop,"StarSync private cloud");
        accept.setDaemon(true);accept.start();
    }
    synchronized String issue(boolean editor){
        invite=secret();inviteRole=editor?"Contributor":"Viewer";expires=System.currentTimeMillis()+300000;
        return address+invite;
    }
    synchronized void cancelInvite(){invite="";}
    synchronized void revoke(String member)throws IOException{
        config.remove(key(member));save();
    }
    synchronized Map<String,String> members(){
        Map<String,String> entries=new TreeMap<>();
        for(String k:config.stringPropertyNames())if(k.startsWith("member."))entries.put(k.substring(7),config.getProperty(k));
        return entries;
    }
    synchronized void addStore(Path directory)throws IOException{
        Path folder=directory.toRealPath().resolve("StarSync-Objects");
        Files.createDirectories(folder);
        if(Files.isSymbolicLink(folder)||!Files.isWritable(folder))throw new IOException("Select a writable local folder");
        if(!config.containsValue(folder.toString())){
            config.setProperty("store."+UUID.randomUUID(),folder.toString());save();
        }
    }
    synchronized List<String> stores(){
        return config.stringPropertyNames().stream().filter(k->k.startsWith("store.")).sorted().map(config::getProperty).toList();
    }
    // Prefer the highest projected free fraction. Tie-break on hosted bytes
    // so two directories on one volume share uploads evenly.
    synchronized String reserve(long bytes)throws IOException{
        if(bytes<0||bytes>MAX)throw new IOException("Maximum file size is 16 GiB");
        String best=null;double score=-1;long least=Long.MAX_VALUE;
        Map<FileStore,Long> available=new HashMap<>();
        for(String dir:stores()){
            File path=new File(dir);
            if(!path.isDirectory()||!path.canWrite()||Files.isSymbolicLink(path.toPath()))continue;
            long used=reserved.getOrDefault(dir,0L);
            FileStore volume=Files.getFileStore(path.toPath());
            long left=available.computeIfAbsent(volume,k->path.getUsableSpace())-used-bytes;
            if(left<32L*1024*1024)continue;
            double projected=(double)left/Math.max(1,path.getTotalSpace());
            for(Properties item:catalog.values())if(dir.equals(item.getProperty("store")))used+=Long.parseLong(item.getProperty("size"));
            if(projected>score+0.000001 || (Math.abs(projected-score)<=0.000001 && used<least)){
                score=projected;least=used;best=dir;
            }
        }
        if(best==null)throw new IOException("No available storage");
        reserved.merge(best,bytes,Long::sum);return best;
    }
    private void loop(){
        while(!socket.isClosed())try{
            Socket c=socket.accept();
            if(clients.size()>=12){c.close();continue;}
            clients.add(c);
            workers.execute(()->{
                try(c){
                    c.setSoTimeout(180000);
                    DataOutputStream out=new DataOutputStream(new BufferedOutputStream(c.getOutputStream()));
                    serve(new DataInputStream(new BufferedInputStream(c.getInputStream())),out);
                    out.flush();
                }catch(Exception ignored){}finally{clients.remove(c);}
            });
        }catch(IOException|RejectedExecutionException e){break;}
    }
    private static void status(DataOutputStream out,String text)throws IOException{out.writeUTF(text);out.flush();}
    private static String clean(String s,int max){
        String safe=s.replaceAll("[\\p{Cntrl}|]"," ").trim();
        return safe.substring(0,Math.min(max,safe.length()));
    }
    private synchronized void pair(DataInputStream in,DataOutputStream out,String credential)throws Exception{
        if(invite.isEmpty()||!invite.equals(credential)||System.currentTimeMillis()>expires){
            status(out,"Invalid or expired invitation");return;
        }
        String role=inviteRole;
        invite="";
        status(out,"OK");
        String name=clean(in.readUTF(),50);
        if(name.isBlank()){status(out,"Enter a device name");return;}
        String token=secret();
        config.setProperty(key(hash(token)),role+" | "+name);save();
        out.writeUTF("OK");out.writeUTF(token);
    }
    private final Set<String> receiving=ConcurrentHashMap.newKeySet();
    private synchronized Map<String,Properties> heads(){
        Map<String,Properties> result=new HashMap<>();
        for(Properties p:catalog.values()){
            if(!p.containsKey("revision"))continue;
            String path=p.getProperty("name").toLowerCase(Locale.ROOT);
            Properties current=result.get(path);
            if(current==null||Long.parseLong(current.getProperty("revision"))<Long.parseLong(p.getProperty("revision")))result.put(path,p);
        }
        return result;
    }
    private synchronized boolean expected(String path,String base){
        Properties head=heads().get(path.toLowerCase(Locale.ROOT));
        return head==null?base.isEmpty():path.equals(head.getProperty("name"))&&base.equals(head.getProperty("id"));
    }
    private void acceptUpload(DataInputStream in,DataOutputStream out,String member,String author,boolean live,boolean delta)throws Exception{
        String name=in.readUTF(),tags=clean(in.readUTF(),2000);
        long size=in.readLong();
        String sha=in.readUTF(),base=in.readUTF();
        if(size<0||size>MAX||!sha.matches("[0-9a-f]{64}")||
            (live?!LiveSync.valid(name):name.isBlank()||name.length()>180||name.contains("/")||name.contains("\\")||name.equals(".")||name.equals(".."))){
            status(out,"Invalid file name or size");return;
        }
        if(live&&!expected(name,base)){status(out,"Concurrent edit. Refresh before retrying.");return;}
        String owner=ownerKey(member)?"host":member;
        String id=hash(owner+"|"+live+"|"+base+"|"+size+"|"+sha+"|"+name);
        if(!receiving.add(id)){status(out,"Previous transfer is still closing. Retry shortly.");return;}
        String dir=null;
        long reservedBytes=0;
        try{
            String partial="resume-"+id+".part";
            synchronized(this){
                for(String root:stores()){
                    Path candidate=Path.of(root,partial);
                    if(Files.isRegularFile(candidate,LinkOption.NOFOLLOW_LINKS)&&!Files.isSymbolicLink(Path.of(root))){
                        long needed=Math.max(0,size-Files.size(candidate));
                        if(candidate.toFile().getUsableSpace()<needed+33554432){status(out,"Not enough space to resume");return;}
                        dir=root;reservedBytes=needed;
                        reserved.merge(dir,needed,Long::sum);break;
                    }
                }
                if(dir==null){
                    try{dir=reserve(size);reservedBytes=size;}catch(IOException e){status(out,e.getMessage());return;}
                }
            }
            Path temp=Path.of(dir,partial);
            if(!Files.exists(temp,LinkOption.NOFOLLOW_LINKS))Files.createFile(temp);
            if(!Files.isRegularFile(temp,LinkOption.NOFOLLOW_LINKS)){status(out,"Invalid staging file");return;}
            long offset=Files.size(temp);
            if(offset>size){Files.delete(temp);status(out,"Bad partial. Retry.");return;}
            out.writeUTF("OK");out.writeLong(offset);out.flush();
            try(OutputStream file=Files.newOutputStream(temp,StandardOpenOption.APPEND,LinkOption.NOFOLLOW_LINKS)){
                if(delta){
                    Properties prior;
                    synchronized(this){prior=catalog.get(base);}
                    if(prior==null)throw new IOException("Base unavailable");
                    Path old=Path.of(prior.getProperty("store"),base+".blob");
                    try(InputStream previous=Files.newInputStream(old,LinkOption.NOFOLLOW_LINKS)){
                        previous.skipNBytes(Math.min(offset,Files.size(old)));
                        TeamClient.blocks(false,previous,in,out,file,offset,size,(a,b)->{});
                    }
                }else copy(in,file,size-offset);
            }
            if(Files.size(temp)!=size||!sha.equals(hashFile(temp.toFile()))){
                Files.delete(temp);status(out,"Upload verification failed. Retry.");return;
            }
            synchronized(this){
                if((!ownerKey(member)&&!config.containsKey(member))||catalog.size()>=10000){status(out,"Upload no longer allowed");return;}
                if(live&&!expected(name,base)){Files.delete(temp);status(out,"Concurrent edit preserved. Refresh.");return;}
                String object=UUID.randomUUID().toString();
                Properties item=new Properties();
                item.putAll(Map.of("id",object,"name",name,"store",dir,"sha",sha,"size",""+size,"time",""+System.currentTimeMillis(),"keywords",tags,"owner",author));
                if(live)item.setProperty("revision",""+(catalog.size()+1));
                Files.move(temp,Path.of(dir,object+".blob"));
                store(home.resolve("catalog").resolve(object+".properties"),item);
                catalog.put(object,item);
                out.writeUTF("OK");out.writeUTF(object);
            }
        }finally{
            synchronized(this){if(dir!=null)reserved.merge(dir,-reservedBytes,Long::sum);}
            receiving.remove(id);
        }
    }
    private void serve(DataInputStream in,DataOutputStream out)throws Exception{
        String op=in.readUTF(),credential=in.readUTF();
        if(op.equals("pair")){pair(in,out,credential);return;}
        String member=key(hash(credential));
        String user=ownerKey(member)?"Contributor | Host":config.getProperty(member);
        if(user==null){status(out,"Pairing revoked or unknown");return;}
        if(!Set.of("get","list","get7","get8","live7").contains(op)&&!user.startsWith("Contributor | ")){
            status(out,"Viewer access is read-only");return;
        }
        status(out,"OK");
        String author=user.substring(user.indexOf('|')+2);
        if(op.equals("put7")||op.equals("sync7")||op.equals("sync8")){
            acceptUpload(in,out,member,author,!op.equals("put7"),op.equals("sync8"));
        }else if(op.equals("list")||op.equals("live7")){
            List<Properties> rows;
            synchronized(this){rows=new ArrayList<>(op.equals("live7")?heads().values():catalog.values());}
            out.writeUTF(user);out.writeInt(rows.size());
            for(Properties item:rows){
                for(String field:new String[]{"id","name","owner","keywords","notes","sha"})out.writeUTF(item.getProperty(field,""));
                out.writeLong(Long.parseLong(item.getProperty("size")));out.writeLong(Long.parseLong(item.getProperty("time")));
            }
        }else if(op.equals("put")){
            String name=clean(in.readUTF(),180).replace('/','_').replace('\\','_');
            String tags=clean(in.readUTF(),2000);
            long size=in.readLong();
            if(name.isBlank()||name.equals(".")||name.equals("..")){status(out,"Invalid filename");return;}
            String dir;
            try{dir=reserve(size);}catch(IOException e){status(out,e.getMessage());return;}
            Path temp=null;
            try{
                String id=UUID.randomUUID().toString();
                temp=Files.createTempFile(Path.of(dir),"incoming-",".part");
                status(out,"OK");
                String sha;
                try(OutputStream file=Files.newOutputStream(temp)){sha=copy(in,file,size);}
                if(!sha.equals(in.readUTF())){status(out,"Upload checksum mismatch");return;}
                try(InputStream check=Files.newInputStream(temp)){
                    if(!sha.equals(copy(check,OutputStream.nullOutputStream(),size))){status(out,"Storage verification failed");return;}
                }
                Properties item=new Properties();
                item.putAll(Map.of("id",id,"name",name,"store",dir,"sha",sha,"size",""+size,"time",""+System.currentTimeMillis(),"keywords",tags,"owner",author));
                synchronized(this){
                    if((!ownerKey(member) && !config.containsKey(member))||catalog.size()>=10000){status(out,"Upload no longer allowed");return;}
                    Files.move(temp,Path.of(dir,id+".blob"));
                    store(home.resolve("catalog").resolve(id+".properties"),item);
                    catalog.put(id,item);
                }
                out.writeUTF("OK");out.writeUTF(id);
            }finally{
                synchronized(this){reserved.merge(dir,-size,Long::sum);}
                if(temp!=null)Files.deleteIfExists(temp);
            }
        }else{
            String id=in.readUTF();
            Properties item;
            synchronized(this){item=catalog.get(id);}
            if(item==null){status(out,"File unavailable");return;}
            if(op.equals("get")||op.equals("get7")||op.equals("get8")){
                long offset=!op.equals("get")?in.readLong():0;
                if(offset<0||offset>Long.parseLong(item.getProperty("size"))){status(out,"Invalid download offset");return;}
                Path file=Path.of(item.getProperty("store"),id+".blob");
                if(!Files.isRegularFile(file,LinkOption.NOFOLLOW_LINKS)){status(out,"Storage offline");return;}
                try(InputStream data=Files.newInputStream(file,LinkOption.NOFOLLOW_LINKS)){
                    data.skipNBytes(offset);status(out,"OK");
                    if(op.equals("get8"))TeamClient.blocks(true,data,in,out,null,offset,Long.parseLong(item.getProperty("size")),(a,b)->{});
                    else data.transferTo(out);
                }
            }else if(op.equals("comment")){
                String note=clean(in.readUTF(),500);
                synchronized(this){
                    String notes=item.getProperty("notes","");
                    if(note.isBlank()||notes.length()>7500||(!ownerKey(member) && !config.containsKey(member))){status(out,"Comment unavailable or thread full");return;}
                    item.setProperty("notes",notes+author+" · "+note+"\n");
                    store(home.resolve("catalog").resolve(id+".properties"),item);
                }
                status(out,"OK");
            }
        }
    }
    public void close()throws IOException{
        if(discovery!=null)discovery.close();
        socket.close();
        for(Socket c:clients)try{c.close();}catch(IOException ignored){}
        workers.shutdownNow();
        if(profile!=null)profile.close();
    }
}


