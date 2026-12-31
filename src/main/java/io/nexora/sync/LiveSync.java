package io.nexora.sync;

import java.io.*;
import java.nio.file.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import static io.nexora.sync.TeamClient.*;

/** A three-way comparison with an append-only remote revision history. */
public final class LiveSync {
    public interface Folder {
        default void beginCycle(){}
        default void sent(String path,String sha)throws IOException{}
        Map<String,String> scan() throws Exception;
        InputStream open(String path)throws Exception;
        void install(String path,File verified,String expectedOld,String newSha)throws Exception;
    }
    public static boolean valid(String path){
        if(path.isEmpty()||path.length()>1000)return false;
        for(String part:path.split("/",-1)){
            if(part.isEmpty()||part.length()>180||part.startsWith(".")||part.endsWith(".")||!part.equals(part.trim())||
                part.matches("(?i)(con|prn|aux|nul|com[0-9]|lpt[0-9])(\\..*)?")||
                part.matches(".*[\\p{Cntrl}<>:\"\\\\|?*].*")||part.indexOf('\n')>=0||part.indexOf('\r')>=0)return false;
        }
        return true;
    }
    public static String key(String text){return hex(digest().digest(text.getBytes(StandardCharsets.UTF_8)));}
    private final Folder local;
    private final TeamClient peer;
    private final File state;
    private final Properties baseline=new Properties();
    public LiveSync(TeamClient peer,Folder local,File cache,String identity)throws IOException{
        this.peer=peer;this.local=local;
        state=new File(cache,key(peer.pin+"|"+identity));
        if(!state.isDirectory()&&!state.mkdirs())throw new IOException("Cannot create sync state");
        File f=new File(state,"baseline.properties");
        if(f.exists())try(InputStream in=new FileInputStream(f)){baseline.load(in);}
    }
    private void remember(String path,String sha)throws IOException{
        baseline.setProperty(path,sha);
        File f=new File(state,"baseline.tmp");
        try(FileOutputStream out=new FileOutputStream(f)){baseline.store(out,null);out.getFD().sync();}
        Files.move(f.toPath(),new File(state,"baseline.properties").toPath(),StandardCopyOption.REPLACE_EXISTING,StandardCopyOption.ATOMIC_MOVE);
    }
    public synchronized String cycle() throws Exception{
        local.beginCycle();
        Listing listing=peer.live();
        if(!listing.role.startsWith("Contributor"))throw new IOException("Live sync requires contributor access.");
        Map<String,Item> remote=new HashMap<>();
        Map<String,String> disk=local.scan();
        Map<String,String> names=new TreeMap<>(String.CASE_INSENSITIVE_ORDER);
        for(Item item:listing.files){
            if(!valid(item.name))throw new IOException("Unsupported remote path");
            remote.put(item.name,item);names.put(item.name,item.name);
        }
        for(String name:disk.keySet()){
            String old=names.put(name,name);
            if(!valid(name)||old!=null&&!name.equals(old))throw new IOException("Ambiguous or unsupported path: "+name);
        }
        int suspicious=0,replaced=0;
        for(String name:names.values()){
            String old=baseline.getProperty(name),localHash=disk.get(name);
            Item item=remote.get(name);
            if(Objects.equals(localHash,item==null?null:item.sha))continue;
            if(name.matches("(?i).*[.](locked|lockbit|crypt|encrypted|enciphered)$"))suspicious++;
            if(old!=null&&((localHash!=null&&!old.equals(localHash))||(item!=null&&!old.equals(item.sha))))replaced++;
        }
        if(suspicious>=3||(replaced>=10 && replaced*4L>=baseline.size()))
            throw new IOException("Live sync paused for suspicious changes. Inspect both folders.");
        int up=0,down=0,conflicts=0;
        String example="";
        for(String name:names.values()){
            if(Thread.currentThread().isInterrupted())throw new InterruptedIOException();
            Item item=remote.get(name);
            String a=disk.get(name),b=item==null?null:item.sha,old=baseline.getProperty(name);
            if(Objects.equals(a,b)){
                if(!Objects.equals(a,old))remember(name,a);
            }else if(item==null||Objects.equals(b,old)&&a!=null){
                File stage=File.createTempFile("send-",".part",state);
                try{
                    try(InputStream src=local.open(name);OutputStream dest=new FileOutputStream(stage)){
                        byte[] buf=new byte[65536];int n;long size=0;
                        while((n=src.read(buf))!=-1){
                            if(Thread.currentThread().isInterrupted())throw new InterruptedIOException();
                            size+=n;if(size>MAX)throw new IOException("File exceeds 16 GiB");
                            dest.write(buf,0,n);
                        }
                    }
                    if(!a.equals(hashFile(stage)))throw new IOException("Source changed during scan");
                    peer.send(stage,name,"",item==null?"":item.id,a,(offset,total)->{});
                    local.sent(name,a);remember(name,a);up++;
                }finally{stage.delete();}
            }else if(a==null||a.equals(old)){
                File part=new File(state,key(item.id)+".part");
                try(InputStream previous=a!=null&&item.size>TeamClient.BLOCK?local.open(name):null){
                    peer.receive(item,part,(offset,total)->{},previous);
                }
                local.install(name,part,a,b);
                remember(name,b);part.delete();down++;
            }else{conflicts++;if(example.isEmpty())example=" · "+name;}
        }
        return up+" sent · "+down+" received · "+conflicts+" conflicts"+example;
    }
}

