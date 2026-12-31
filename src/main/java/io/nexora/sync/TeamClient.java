package io.nexora.sync;

import java.io.*;
import java.net.*;
import java.util.*;
import java.security.*;
import java.security.cert.CertificateException;
import java.security.cert.X509Certificate;
import javax.net.ssl.*;

/** The QR conveys a temporary invite and the host certificate fingerprint. */
public final class TeamClient {
    public static final int PORT = 43746;
    public static final long MAX = 16L << 30;
    public final String ip, pin, token;
    private final int port;

    public TeamClient(String encoded) throws IOException {
        String[] fields = encoded.trim().split("\\|",-1);
        if(fields.length!=5 || !fields[0].equals("SS6") ||
           !fields[1].matches("[0-9]{1,3}(\\.[0-9]{1,3}){3}") ||
           !fields[2].matches("[0-9]{1,5}") || !fields[3].matches("[0-9a-f]{64}") ||
           !fields[4].matches("[0-9a-f]{64}")) throw new IOException("Invalid StarSync invitation");
        ip=fields[1]; port=Integer.parseInt(fields[2]); pin=fields[3]; token=fields[4];
        InetAddress addr=InetAddress.getByName(ip);
        if(port<1||port>65535||!eligible(addr)) throw new IOException("Private IPv4 required");
    }
    public static boolean eligible(InetAddress a){
        byte[] b=a.getAddress();
        return a instanceof Inet4Address && (a.isSiteLocalAddress() || a.isLoopbackAddress()
            || (b[0]==100 && (b[1]&0xc0)==64));
    }
    public String withToken(String secret){return "SS6|"+ip+"|"+port+"|"+pin+"|"+secret;}
    public static MessageDigest digest(){
        try{return MessageDigest.getInstance("SHA-256");}catch(Exception e){throw new IllegalStateException(e);}
    }
    public static String hex(byte[] bytes){
        StringBuilder s=new StringBuilder();
        for(byte b:bytes)s.append(Integer.toHexString(256+(b&255)).substring(1));
        return s.toString();
    }
    public static String copy(InputStream in,OutputStream out,long bytes)throws IOException{
        if(bytes<0||bytes>MAX)throw new IOException("File exceeds 16 GiB limit");
        MessageDigest d=digest();
        byte[] buf=new byte[65536];
        while(bytes>0){
            int n=in.read(buf,0,(int)Math.min(bytes,buf.length));
            if(n<0)throw new EOFException("Transfer interrupted");
            d.update(buf,0,n);out.write(buf,0,n);bytes-=n;
        }
        return hex(d.digest());
    }
    private SSLSocket open() throws Exception {
        X509TrustManager pinned=new X509TrustManager(){
            public X509Certificate[] getAcceptedIssuers(){return new X509Certificate[0];}
            public void checkClientTrusted(X509Certificate[] chain,String type)throws CertificateException{
                throw new CertificateException("Unexpected client certificate");
            }
            public void checkServerTrusted(X509Certificate[] chain,String type)throws CertificateException{
                if(chain==null||chain.length==0||!pin.equals(hex(digest().digest(chain[0].getEncoded()))))
                    throw new CertificateException("Host identity changed");
                chain[0].checkValidity();
            }
        };
        SSLContext tls=SSLContext.getInstance("TLS");
        tls.init(null,new TrustManager[]{pinned},null);
        SSLSocket socket=(SSLSocket)tls.getSocketFactory().createSocket();
        try{
            socket.connect(new InetSocketAddress(ip,port),6000);
            socket.setSoTimeout(180000);
            socket.startHandshake();
            return socket;
        }catch(Exception e){socket.close();throw e;}
    }
    private interface Call<T>{ T run(DataInputStream in,DataOutputStream out)throws Exception; }
    private <T> T call(String op, Call<T> action)throws Exception{
        try(SSLSocket socket=open()){
            DataOutputStream out=new DataOutputStream(new BufferedOutputStream(socket.getOutputStream()));
            DataInputStream in=new DataInputStream(new BufferedInputStream(socket.getInputStream()));
            out.writeUTF(op);out.writeUTF(token);out.flush();
            ok(in);
            return action.run(in,out);
        }
    }
    static void ok(DataInputStream in)throws IOException{
        String status=in.readUTF();
        if(!"OK".equals(status))throw new IOException(status);
    }
    public String pair(String name)throws Exception{
        return call("pair",(in,out)->{out.writeUTF(name);out.flush();ok(in);return withToken(in.readUTF());});
    }
    public static class Item {
        public final String id,name,owner,keywords,notes,sha;
        public final long size,time;
        public Item(DataInputStream in)throws IOException{
            id=in.readUTF();name=in.readUTF();owner=in.readUTF();keywords=in.readUTF();notes=in.readUTF();
            sha=in.readUTF();size=in.readLong();time=in.readLong();
        }
    }
    public static class Listing {
        public final String role;
        public final List<Item> files=new ArrayList<>();
        Listing(DataInputStream in)throws IOException{
            role=in.readUTF();
            int count=in.readInt();
            if(count<0||count>10000)throw new IOException("Workspace limit exceeded");
            while(count-->0)files.add(new Item(in));
        }
    }
    public Listing list()throws Exception{return call("list",(in,out)->new Listing(in));}
    public Listing live()throws Exception{return call("live7",(in,out)->new Listing(in));}
    public interface Progress { void update(long offset,long total)throws IOException; }
    public static String hashFile(File file)throws IOException{
        try(InputStream src=new FileInputStream(file)){return hashStream(src);}
    }
    public static String hashStream(InputStream src)throws IOException{
        MessageDigest d=digest();
        byte[] buf=new byte[65536];int n;
        while((n=src.read(buf))!=-1){if(Thread.currentThread().isInterrupted())throw new InterruptedIOException();d.update(buf,0,n);}
        return hex(d.digest());
    }
    public String upload(File source,String name,String keywords)throws Exception{
        return send(source,name,keywords,null,hashFile(source),(n,t)->{});
    }
    static final int BLOCK=262144, WINDOW=16;
    volatile long deltaSent,deltaReceived;
    // Receiver advertises hashes for a bounded window of the previous version.
    // Sender returns a flag per block and only the unmatched payloads.
    static long blocks(boolean sending,InputStream source,DataInputStream in,DataOutputStream out,
                       OutputStream dest,long offset,long total,Progress progress)throws IOException{
        DataInputStream data=new DataInputStream(source);
        byte[][] buffers=new byte[WINDOW][BLOCK];
        byte[][] signatures=new byte[WINDOW][32];
        boolean[] available=new boolean[WINDOW];
        MessageDigest hash=digest();
        long wire=0;
        while(offset<total){
            int count=(int)Math.min(WINDOW,(total-offset+BLOCK-1)/BLOCK);
            for(int i=0;i<count;i++){
                if(Thread.currentThread().isInterrupted())throw new InterruptedIOException();
                int n=(int)Math.min(BLOCK,total-offset-i*BLOCK);
                if(sending){
                    available[i]=in.readBoolean();
                    if(available[i])in.readFully(signatures[i]);
                }else{
                    try{data.readFully(buffers[i],0,n);available[i]=true;}
                    catch(EOFException end){available[i]=false;}
                    out.writeBoolean(available[i]);
                    if(available[i]){hash.update(buffers[i],0,n);out.write(hash.digest());}
                }
            }
            out.flush();
            for(int i=0;i<count;i++){
                int n=(int)Math.min(BLOCK,total-offset);
                if(sending){
                    data.readFully(buffers[i],0,n);
                    hash.update(buffers[i],0,n);
                    boolean reuse=Arrays.equals(hash.digest(),signatures[i])&&available[i];
                    out.writeBoolean(reuse);
                    if(!reuse){out.write(buffers[i],0,n);wire+=n;}
                }else{
                    if(!in.readBoolean()){in.readFully(buffers[i],0,n);wire+=n;}
                    else if(!available[i])throw new IOException("Missing base block");
                    dest.write(buffers[i],0,n);
                }
                offset+=n;
                progress.update(offset,total);
            }
            out.flush();
        }
        return wire;
    }
    public String send(File source,String name,String keywords,String base,String sha,Progress observer)throws Exception{
        long size=source.length();
        if(size>MAX)throw new IOException("Maximum file size is 16 GiB");
        boolean delta=base!=null&&!base.isEmpty()&&size>BLOCK;
        return call(delta?"sync8":base==null?"put7":"sync7",(in,out)->{
            out.writeUTF(name);out.writeUTF(keywords);out.writeLong(size);out.writeUTF(sha);
            out.writeUTF(base==null?"":base);out.flush();ok(in);
            long offset=in.readLong();
            if(offset<0||offset>size)throw new IOException("Invalid resume position");
            observer.update(offset,size);
            if(delta){
                try(FileInputStream src=new FileInputStream(source)){
                    src.getChannel().position(offset);
                    deltaSent=blocks(true,src,in,out,null,offset,size,observer);
                }
            }else try(RandomAccessFile src=new RandomAccessFile(source,"r")){
                src.seek(offset);
                byte[] buffer=new byte[65536];
                while(offset<size){
                    if(Thread.currentThread().isInterrupted())throw new InterruptedIOException();
                    int n=(int)Math.min(buffer.length,size-offset);
                    src.readFully(buffer,0,n);
                    out.write(buffer,0,n);offset+=n;
                    observer.update(offset,size);
                }
            }
            out.flush();ok(in);return in.readUTF();
        });
    }
    public void receive(Item item,File part,Progress observer)throws Exception{
        receive(item,part,observer,null);
    }
    void receive(Item item,File part,Progress observer,InputStream previous)throws Exception{
        if(item.size<0||item.size>MAX)throw new IOException("Invalid size");
        long start=part.length()<=item.size?part.length():0;
        call(previous==null?"get7":"get8",(in,out)->{
            out.writeUTF(item.id);out.writeLong(start);out.flush();ok(in);
            observer.update(start,item.size);
            if(previous!=null){
                long left=start;
                while(left>0){
                    long n=previous.skip(left);
                    if(n==0){if(previous.read()<0)break;n=1;}
                    left-=n;
                }
                try(FileOutputStream dst=new FileOutputStream(part,start>0)){
                    deltaReceived=blocks(false,previous,in,out,dst,start,item.size,observer);
                }
            }else try(RandomAccessFile dst=new RandomAccessFile(part,"rw")){
                dst.setLength(start);dst.seek(start);
                byte[] buf=new byte[65536];
                long offset=start;
                while(offset<item.size){
                    if(Thread.currentThread().isInterrupted())throw new InterruptedIOException();
                    int n=in.read(buf,0,(int)Math.min(buf.length,item.size-offset));
                    if(n<0)throw new EOFException("Transfer interrupted. Retry to resume.");
                    dst.write(buf,0,n);offset+=n;
                    observer.update(offset,item.size);
                }
            }
            return null;
        });
        if(!item.sha.equals(hashFile(part))){
            try(RandomAccessFile file=new RandomAccessFile(part,"rw")){file.setLength(0);}
            throw new IOException("Checksum mismatch. Retry from the beginning.");
        }
    }
    public void comment(String id,String note)throws Exception{
        call("comment",(in,out)->{out.writeUTF(id);out.writeUTF(note);out.flush();ok(in);return null;});
    }
    public void download(Item item,OutputStream dest)throws Exception{
        call("get",(in,out)->{
            out.writeUTF(item.id);out.flush();ok(in);
            if(!item.sha.equals(copy(in,dest,item.size)))throw new IOException("Download verification failed");
            return null;
        });
    }
    // Rank exact names, OCR text, image concepts and team notes. All query
    // terms must match. The model-derived tags are generated on Android.
    public static int rank(String query,String name,String keywords,String notes){
        String title=name.toLowerCase(Locale.ROOT);
        String tags=keywords.toLowerCase(Locale.ROOT);
        String comments=notes.toLowerCase(Locale.ROOT);
        String q=query.toLowerCase(Locale.ROOT).trim();
        if(q.isEmpty())return 1;
        int score=title.contains(q)?25:0;
        for(String term:q.split("\\s+")){
            if(title.contains(term))score+=10;
            else if(tags.contains(term))score+=7;
            else if(comments.contains(term))score+=3;
            else {
                boolean found=false;
                for(String group:new String[]{"car automobile vehicle truck","dog puppy canine","cat kitten feline",
                    "receipt invoice bill payment","beach coast seaside ocean","food meal dish cuisine","document paper text form",
                    "bike bicycle cycling","portrait person human face","mountain hill landscape"}){
                    List<String> words=Arrays.asList(group.split(" "));
                    if(words.contains(term))for(String word:words)if(tags.contains(word)||title.contains(word))found=true;
                }
                if(!found)return 0;
                score+=2;
            }
        }
        return score;
    }
}

