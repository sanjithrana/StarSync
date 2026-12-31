package io.nexora.sync;
import java.nio.file.*;
import java.util.*;
import java.io.*;

public final class CloudCheck implements CloudStation.Pipe {
    private final Map<String,byte[]> data=new HashMap<>();
    private final Set<String> dirs=new HashSet<>();
    private static void check(boolean v){if(!v)throw new AssertionError();}
    public String[] list(String path){
        List<String> rows=new ArrayList<>();
        String prefix=path+"/";
        for(String s:dirs)if(s.startsWith(prefix)&&!s.substring(prefix.length()).contains("/"))rows.add("D"+s.substring(prefix.length()));
        for(String s:data.keySet())if(s.startsWith(prefix)&&!s.substring(prefix.length()).contains("/"))rows.add("F"+s.substring(prefix.length()));
        return rows.toArray(String[]::new);
    }
    public long size(String path){return data.get(path).length;}
    public void mkdir(String path){dirs.add(path);}
    public byte[] get(String path){return Objects.requireNonNull(data.get(path));}
    public void put(String path,byte[] bytes){data.put(path,bytes);}
    public void publish(String path,String to){check(!data.containsKey(to));data.put(to,data.remove(path));}
    public void expire(String path,String hash){
        check(hash.equals(TeamClient.hex(TeamClient.digest().digest(get(path)))));
        data.remove(path);
    }
    public static void main(String[] args)throws Exception{
        try(CloudWindow.Bridge bridge=new CloudWindow.Bridge()){
            try{bridge.call("desktopAuth","invalid");throw new AssertionError();}
            catch(UncheckedIOException ex){check(ex.getMessage().contains("Connection failed"));}
        }
        byte[] magic=Lan.magic("01:02:03:04:05:06");
        check(magic.length==102 && magic[0]==-1 && magic[6]==1 && magic[101]==6);
        System.out.println("PASS Wake-on-LAN payload");
        Path home=Files.createTempDirectory("cloud-test");
        try{
            CloudCheck remote=new CloudCheck();
            CloudStation cloud=new CloudStation(remote,home.resolve("journal").toFile());
            char[] pass="windows test passphrase".toCharArray();
            Path source=Files.createDirectory(home.resolve("source")),dest=Files.createDirectory(home.resolve("dest"));
            Path item=source.resolve("notes.txt");
            for(int i=0;i<3;i++){
                Files.writeString(item,"entry-"+i);
                cloud.upload("test",pass,2,source.toFile());
            }
            try{
                cloud.backup("isolated",pass,2,source.toFile(),home.resolve("missing-disk").toFile(),0);
                throw new AssertionError();
            }catch(Exception expected){check(expected instanceof IOException && expected.getMessage().contains("Secondary: failed"));}
            check(cloud.versions("isolated",pass).length==1);
            System.out.println("PASS missing secondary reported with successful cloud copy");
            Path selected=Files.createDirectory(home.resolve("selected"));
            cloud.recoverSelected("test",pass,selected.toFile(),"notes.txt");
            check(Files.readString(selected.resolve("notes.txt")).equals("entry-2"));
            System.out.println("PASS Windows selective restore");
            String[] list=cloud.versions("test",pass);
            check(list.length==2);
            check(cloud.paths("test",pass,list[1]).length==1);
            Path past=Files.createDirectory(home.resolve("past"));
            cloud.recoverVersion("test",pass,past.toFile(),"notes.txt",list[1]);
            check(Files.readString(past.resolve("notes.txt")).equals("entry-1"));
            System.out.println("PASS historical single-file recovery");
            cloud.restore("test",pass,list[0],list[1]);
            cloud.download("test",pass,dest.toFile());
            check(Files.readString(dest.resolve("notes.txt")).equals("entry-1"));
            System.out.println("PASS bundled bridge startup, sealed Windows repository, retention, version restore and download");
            char[] code="independent code".toCharArray();
            check(Kit.open(Kit.create(pass,code,"test"),code)[1].equals(String.valueOf(pass)));
            System.out.println("PASS portable kit round trip");
            Path workspace=Path.of("build").toRealPath();
            if(!Files.getFileStore(workspace).equals(Files.getFileStore(home))){
                Path second=Files.createTempDirectory(workspace,"replica-test");
                try{
                    cloud.backup("test",pass,3,source.toFile(),second.toFile(),1048576L);
                    Path restored=Files.createDirectory(home.resolve("secondary-restore"));
                    CloudStation.Recovery.recoverDisk(second.toFile(),pass,restored.toFile(),home.resolve("journal").toFile());
                    check(Files.mismatch(item,restored.resolve("notes.txt"))==-1);
                    System.out.println("PASS two-volume backup and secondary restore with simulated cloud");
                }finally{
                    try(var walk=Files.walk(second)){for(Path p:walk.sorted(Comparator.reverseOrder()).toList())Files.delete(p);}
                }
            }
            Journal log=new Journal(home.toFile());
            log.add("Received","root","file",null,"hash",null);
            Path dir=home.resolve("transfer-journal"),history=dir.resolve("history");
            byte[] record=Files.readAllBytes(history);
            try(DataOutputStream out=new DataOutputStream(Files.newOutputStream(dir.resolve("append.pending")))){
                out.writeLong(0);out.write(record);
            }
            Files.write(history,Arrays.copyOf(record,7));
            check(new Journal(home.toFile()).recent().size()==1);
            check(Arrays.equals(record,Files.readAllBytes(history)));
            System.out.println("PASS torn journal append replay");
        }finally{
            try(var walk=Files.walk(home)){for(Path p:walk.sorted(Comparator.reverseOrder()).toList())Files.delete(p);}
        }
    }
}
