package io.nexora.sync;
import java.net.*;
import java.nio.file.*;
import java.util.*;
import java.io.*;
import java.util.concurrent.atomic.AtomicLong;

public final class LiveCheck {
    static void test(boolean ok)throws Exception{if(!ok)throw new AssertionError();}
    public static void main(String[] args)throws Exception{
        Path temp=Files.createTempDirectory(Path.of("build"),"live");
        Path left=Files.createDirectory(temp.resolve("left")),right=Files.createDirectory(temp.resolve("right"));
        InetAddress ip=InetAddress.getByName("127.0.0.1");
        TeamClient c;int port;File state=temp.resolve("state").toFile();
        byte[] bytes=new byte[1500000];new Random(42).nextBytes(bytes);
        File src=Files.write(temp.resolve("payload"),bytes).toFile();
        String sha=TeamClient.hashFile(src);
        try(TeamHost h=new TeamHost(temp,ip,0)){
            h.addStore(Files.createDirectory(temp.resolve("store")));
            String link=h.issue(true);port=Integer.parseInt(link.split("[|]")[2]);
            c=new TeamClient(new TeamClient(link).pair("Mobile"));
            try{
                c.send(src,"payload","",null,sha,(n,total)->{if(n>=524288)throw new InterruptedIOException();});
                throw new AssertionError();
            }catch(InterruptedIOException expected){}
            Thread.sleep(250);
        }
        try(TeamHost h=new TeamHost(temp,ip,port)){
            AtomicLong start=new AtomicLong(-1);
            c.send(src,"payload","",null,sha,(n,total)->start.compareAndSet(-1,n));
            test(start.get()>0&&start.get()<bytes.length);
            var item=c.list().files.get(0);
            File part=temp.resolve("download.part").toFile();
            try{c.receive(item,part,(n,total)->{if(n>320000)throw new InterruptedIOException();});throw new AssertionError();}
            catch(InterruptedIOException expected){}
            long offset=part.length();AtomicLong received=new AtomicLong(-1);
            c.receive(item,part,(n,total)->received.compareAndSet(-1,n));
            test(offset>0&&offset==received.get()&&TeamClient.hashFile(part).equals(sha));
            System.out.println("PASS upload resumed after restart at "+start.get()+" and download at "+offset);
            Journal journal=new Journal(temp.toFile());
            DesktopLive disk=new DesktopLive(left);
            disk.log=journal;
            Path demo=left.resolve("undo.txt");
            Files.writeString(demo,"original");
            String original=TeamClient.hashFile(demo.toFile());
            disk.install("undo.txt",src,original,sha);
            Journal.Row change=journal.recent().get(0);
            DesktopLive.restore(journal,change);
            test(Files.readString(demo).equals("original"));
            try{DesktopLive.restore(journal,change);throw new AssertionError();}catch(IOException expected){}
            DesktopLive.restore(journal,journal.recent().get(0));
            test(TeamClient.hashFile(demo.toFile()).equals(sha));
            Files.delete(demo);
            journal.begin("bulk");
            for(int i=0;i<205;i++)journal.add("Received","test","item"+i,null,sha,null);
            test(journal.recent().size()==200&&journal.changes("bulk").size()==205);
            Files.writeString(demo,"original");
            journal.begin("cycle");
            disk.install("undo.txt",src,original,sha);
            disk.install("new.txt",src,null,sha);
            Files.writeString(demo,"external edit");
            try{DesktopLive.rollback(journal,"cycle");throw new AssertionError();}catch(IOException expected){}
            test(Files.exists(left.resolve("new.txt")));
            Files.copy(src.toPath(),demo,StandardCopyOption.REPLACE_EXISTING);
            test(DesktopLive.rollback(journal,"cycle")==2);
            test(!Files.exists(left.resolve("new.txt"))&&Files.readString(demo).equals("original"));
            Files.delete(demo);
            System.out.println("PASS job preflight, create and update rollback, 205-row lookup");
            try(RandomAccessFile log=new RandomAccessFile(temp.resolve("transfer-journal/history").toFile(),"rw")){
                log.seek(6);int value=log.read();log.seek(6);log.write(value^1);
            }
            try{journal.recent();throw new AssertionError();}catch(IOException expected){}
            System.out.println("PASS journal tamper detection, rollback, stale refusal and redo");
            LiveSync a=new LiveSync(c,new DesktopLive(left),state,"left");
            LiveSync b=new LiveSync(h.owner(),new DesktopLive(right),state,"right");
            Files.createDirectories(left.resolve("docs"));
            Path x=left.resolve("docs/example.txt"),y=right.resolve("docs/example.txt");
            byte[] payload=new byte[TeamClient.BLOCK*18+9];
            new Random(7).nextBytes(payload);
            Path block=left.resolve("block.bin");
            Files.write(block,payload);a.cycle();b.cycle();
            payload[500000]^=1;Files.write(block,payload);
            a.cycle();b.cycle();
            test(c.deltaSent==TeamClient.BLOCK&&Arrays.equals(payload,Files.readAllBytes(right.resolve("block.bin"))));
            payload[5]^=1;Files.write(right.resolve("block.bin"),payload);b.cycle();a.cycle();
            test(c.deltaReceived==TeamClient.BLOCK&&Arrays.equals(payload,Files.readAllBytes(block)));
            System.out.println("PASS delta upload and download, one 256 KiB block each");
            Files.writeString(x,"first");
            a.cycle();b.cycle();test(Files.readString(y).equals("first"));
            Files.writeString(y,"second");b.cycle();a.cycle();test(Files.readString(x).equals("second"));
            a=new LiveSync(c,new DesktopLive(left),state,"left");
            Files.writeString(x,"third");a.cycle();b.cycle();test(Files.readString(y).equals("third"));
            Files.writeString(x,"left");Files.writeString(y,"right");
            a.cycle();test(b.cycle().contains("1 conflicts"));test(Files.readString(y).equals("right"));
            try{c.send(src,"docs/example.txt","","",sha,(n,total)->{});throw new AssertionError();}catch(IOException expected){}
            test(!LiveSync.valid("../secret")&&!LiveSync.valid("/abs")&&!LiveSync.valid("nul.txt"));
            System.out.println("PASS nested live edits both ways, saved baseline, simultaneous conflict, stale write and invalid paths");
        }
    }
}
