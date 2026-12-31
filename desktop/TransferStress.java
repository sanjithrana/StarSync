package io.nexora.sync;
import java.net.*;
import java.nio.file.*;
import java.util.*;
import java.io.*;
import java.util.concurrent.atomic.AtomicLong;

public final class TransferStress {
    static void test(boolean ok)throws Exception{if(!ok)throw new AssertionError();}
    public static void main(String[] args)throws Exception{
        Path temp=Files.createTempDirectory(Path.of("build"),"live");
        Path left=Files.createDirectory(temp.resolve("left")),right=Files.createDirectory(temp.resolve("right"));
        InetAddress ip=InetAddress.getByName("127.0.0.1");
        TeamClient c;int port;File state=temp.resolve("state").toFile();
        long size=(3L<<30)+123;
        File src=temp.resolve("payload").toFile();
        try(RandomAccessFile f=new RandomAccessFile(src,"rw")){
            byte[] block=new byte[1048576];Random rng=new Random(42);
            for(int i=0;i<3072;i++){rng.nextBytes(block);f.write(block);}
            f.write(block,0,123);
        }
        String sha=TeamClient.hashFile(src);
        try(TeamHost h=new TeamHost(temp,ip,0)){
            h.addStore(Files.createDirectory(temp.resolve("store")));
            String link=h.issue(true);port=Integer.parseInt(link.split("[|]")[2]);
            c=new TeamClient(new TeamClient(link).pair("Mobile"));
            try{
                c.send(src,"payload","",null,sha,(n,total)->{if(n>=size-33554432)throw new InterruptedIOException();});
                throw new AssertionError();
            }catch(InterruptedIOException expected){}
            Thread.sleep(250);
        }
        try(TeamHost h=new TeamHost(temp,ip,port)){
            AtomicLong start=new AtomicLong(-1);
            c.send(src,"payload","",null,sha,(n,total)->start.compareAndSet(-1,n));
            test(start.get()>(2L<<30)&&start.get()<size);
            var item=c.list().files.get(0);
            File part=temp.resolve("download.part").toFile();
            try{c.receive(item,part,(n,total)->{if(n>size-67108864)throw new InterruptedIOException();});throw new AssertionError();}
            catch(InterruptedIOException expected){}
            long offset=part.length();AtomicLong received=new AtomicLong(-1);
            c.receive(item,part,(n,total)->received.compareAndSet(-1,n));
            test(offset>0&&offset==received.get()&&TeamClient.hashFile(part).equals(sha));
            System.out.println("PASS upload resumed after restart at "+start.get()+" and download at "+offset);
            test(offset>(2L<<30));
            System.out.println("Verified "+size+" bytes SHA256 "+sha+" maxHeap "+Runtime.getRuntime().maxMemory());
        }
        try(var walk=Files.walk(temp)){for(var file:walk.sorted(Comparator.reverseOrder()).toList())Files.delete(file);}
    }
}
