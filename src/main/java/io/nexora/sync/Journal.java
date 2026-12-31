package io.nexora.sync;

import java.io.*;
import java.security.*;
import java.util.*;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

/** App-private append log. A MAC links each length-prefixed record to its predecessor. */
public final class Journal {
    public static final class Row {
        public final String action,root,path,before,after,backup,job;
        final long when;
        public String intent="";
        String identity(){return job+"\0"+key()+"\0"+when;}
        Row(DataInputStream d)throws IOException{
            when=d.readLong();action=d.readUTF();root=d.readUTF();path=d.readUTF();
            before=d.readUTF();after=d.readUTF();backup=d.readUTF();job=d.available()>0?d.readUTF():"";
        }
        private String key(){return root+"\0"+path+"\0"+after;}
        public boolean created(){return action.equals("Copied")||action.equals("Received");}
        public boolean change(){return created()||reversible()||action.equals("Snapshot");}
        public boolean reversible(){return !backup.isEmpty()&&(action.equals("Updated")||action.equals("Restored"));}
        public String toString(){return new Date(when)+" · "+action+" · "+path+(job.isEmpty()?"":" · "+job.substring(0,Math.min(8,job.length())));}
    }
    private final File dir;
    private String job="";
    public void intent(Row row,String keep)throws IOException{
        String previous=job;
        try{
            job=row.job;add("Undo pending",row.root,row.path,Long.toString(row.when),row.after,keep);
            row.intent=keep;
        }finally{job=previous;}
    }
    public void batch(String id,boolean start)throws IOException{
        String last=job;
        try{job=id;add(start?"Resume job":"Job undone","","",null,null,null);}
        finally{job=last;}
    }
    public List<Row> resume(Row event)throws IOException{
        List<Row> result=changes(event.job);
        if(event.action.equals("Undo pending"))
            result.removeIf(row->!row.key().equals(event.key())||!Long.toString(row.when).equals(event.before));
        if(result.isEmpty()&&event.action.equals("Resume job"))batch(event.job,false);
        return result;
    }
    public void completed(Row row)throws IOException{
        String previous=job;
        try{
            job=row.job;add("Undo applied",row.root,row.path,Long.toString(row.when),row.after,null);
        }finally{job=previous;}
    }
    public void begin(String id){job=id;}
    public Journal(File home){dir=new File(home,"transfer-journal");}
    public void add(String action,String root,String path,String before,String after,String backup)throws IOException{
        ByteArrayOutputStream bytes=new ByteArrayOutputStream();
        DataOutputStream d=new DataOutputStream(bytes);
        d.writeLong(System.currentTimeMillis());
        for(String s:new String[]{action,root,path,before,after,backup,job})d.writeUTF(s==null?"":s);
        access(bytes.toByteArray(),null);
    }
    public List<Row> bin()throws IOException{return access(null,"#bin");}
    public List<Row> recent()throws IOException{return access(null,null);}
    public List<Row> changes(String id)throws IOException{
        if(id==null||id.isEmpty())throw new IOException("No job ID");
        return access(null,id);
    }
    private List<Row> access(byte[] record,String filter)throws IOException{
        synchronized(Journal.class){
            dir.mkdirs();
            File key=new File(dir,"local.key");
            try(RandomAccessFile file=new RandomAccessFile(new File(dir,"history"),"rw");
                java.nio.channels.FileLock lock=file.getChannel().lock()){
                byte[] secret=new byte[32],previous=new byte[32];
                if(!key.exists()&&file.length()==0){
                    new SecureRandom().nextBytes(secret);
                    try(FileOutputStream out=new FileOutputStream(key)){out.write(secret);out.getFD().sync();}
                }
                try(DataInputStream in=new DataInputStream(new FileInputStream(key))){in.readFully(secret);}
                Mac mac=Mac.getInstance("HmacSHA256");
                mac.init(new SecretKeySpec(secret,"HmacSHA256"));
                LinkedList<Row> rows=new LinkedList<>();
                Set<String> completed=new HashSet<>();
                // Replay a durable append if the process died while writing the tail.
                File pending=new File(dir,"append.pending");
                if(pending.exists()){
                    try(DataInputStream data=new DataInputStream(new FileInputStream(pending))){
                        long pos=data.readLong();
                        int n=data.readInt();
                        if(pos<0||pos>file.length()||n<0||n>400000||file.length()>pos+36+n)
                            throw new IOException("Invalid journal recovery position");
                        byte[] bytes=new byte[n],tag=new byte[32];
                        data.readFully(bytes);data.readFully(tag);
                        if(pos>0){file.seek(pos-32);file.readFully(previous);}
                        mac.update(previous);
                        if(!MessageDigest.isEqual(mac.doFinal(bytes),tag))throw new IOException("Invalid recovery record");
                        file.seek(pos);file.writeInt(n);file.write(bytes);file.write(tag);file.getFD().sync();
                    }
                    if(!pending.delete())throw new IOException("Cannot finish journal recovery");
                    file.seek(0);Arrays.fill(previous,(byte)0);
                }
                Map<String,String> intents=new HashMap<>();
                Map<String,Row> unfinished=new LinkedHashMap<>(),batches=new LinkedHashMap<>();
                if(record!=null){
                    if(file.length()!=0){
                        file.seek(file.length()-32);file.readFully(previous);
                    }
                    mac.update(previous);
                    byte[] tag=mac.doFinal(record);
                    File temp=new File(dir,"append.new");
                    try(FileOutputStream raw=new FileOutputStream(temp);DataOutputStream data=new DataOutputStream(raw)){
                        data.writeLong(file.length());data.writeInt(record.length);data.write(record);data.write(tag);raw.getFD().sync();
                    }
                    if(!temp.renameTo(pending))throw new IOException("Cannot stage journal entry");
                    file.writeInt(record.length);file.write(record);file.write(tag);file.getFD().sync();
                    if(!pending.delete())throw new IOException("Cannot close journal entry");
                }else{
                    while(file.getFilePointer()<file.length()){
                        int n=file.readInt();
                        if(n<0||n>400000)throw new IOException("Invalid journal length");
                        byte[] bytes=new byte[n];file.readFully(bytes);
                        mac.update(previous);file.readFully(previous);
                        if(!MessageDigest.isEqual(previous,mac.doFinal(bytes)))throw new IOException("Journal integrity check failed");
                        Row row=new Row(new DataInputStream(new ByteArrayInputStream(bytes)));
                        if(row.action.equals("Undo pending")||row.action.equals("Undo applied")){
                            String k=row.job+"\0"+row.key()+"\0"+row.before;
                            if(row.action.equals("Undo pending")){
                                intents.put(k,row.backup);
                                unfinished.put(k,row);
                            }else{
                                intents.remove(k);unfinished.remove(k);
                                if(filter!=null&&filter.equals(row.job))completed.add(row.before.isEmpty()?row.key():k);
                            }
                            continue;
                        }
                        if(row.action.equals("Resume job")){batches.put(row.job,row);continue;}
                        if(row.action.equals("Job undone")){batches.remove(row.job);continue;}
                        if("#bin".equals(filter)){
                            if(row.action.equals("Set aside"))rows.addFirst(row);
                            if(row.action.equals("Recovered copy"))completed.add(row.backup);
                            continue;
                        }
                        if(filter==null){
                            rows.addFirst(row);
                            if(rows.size()>200)rows.removeLast();
                        }else if(filter.equals(row.job)){
                            if(row.change())rows.addFirst(row);

                        }
                    }
                }
                if("#bin".equals(filter)){rows.removeIf(row->completed.contains(row.backup));return rows;}
                if(!completed.isEmpty())rows.removeIf(row->completed.contains(row.key())||completed.contains(row.identity()));
                if(filter==null){
                    for(Row row:unfinished.values())if(!row.job.isEmpty()&&!batches.containsKey(row.job))rows.addFirst(row);
                    for(Row row:batches.values())rows.addFirst(row);
                }
                for(Row row:rows)row.intent=intents.getOrDefault(row.identity(),"");
                return rows;
            }catch(GeneralSecurityException e){throw new IOException(e);}
        }
    }
}
