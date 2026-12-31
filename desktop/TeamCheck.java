package io.nexora.sync;
import java.net.*;
import java.nio.file.*;
import java.io.*;
import java.util.*;
public class TeamCheck {
    interface Attempt {void run()throws Exception;}
    static void denied(Attempt action)throws Exception{
        try{action.run();throw new AssertionError("Unexpected access");}catch(IOException expected){}
    }
    public static void main(String[] args)throws Exception{
        Path temp=Files.createTempDirectory(Paths.get("build"),"team");
        InetAddress ip=InetAddress.getByName("127.0.0.1");
        TeamClient a,b;int port;
        byte[] bytes=new byte[300000];new Random(23).nextBytes(bytes);
        Path src=Files.write(temp.resolve("abc.txt"),bytes);
        try(TeamHost h=new TeamHost(temp,ip,0)){
            h.addStore(Files.createDirectory(temp.resolve("A")));
            h.addStore(Files.createDirectory(temp.resolve("B")));
            String invite=h.issue(true);port=Integer.parseInt(invite.split("[|]")[2]);
            TeamClient setup=new TeamClient(invite);
            denied(()->new TeamClient(invite.replace(setup.pin,"0".repeat(64))).pair("invalid pin"));
            a=new TeamClient(setup.pair("Editor"));
            denied(()->setup.pair("reuse"));
            Path pair=temp.resolve("client.pair");
            PairStore.save(pair,a,"client passphrase".toCharArray());
            denied(()->PairStore.read(pair,"wrong password".toCharArray()));
            if(!PairStore.read(pair,"client passphrase".toCharArray()).token.equals(a.token))throw new AssertionError("pair save");
            b=new TeamClient(new TeamClient(h.issue(false)).pair("Reader"));
            denied(()->b.upload(src.toFile(),"readonly",""));
            String id=a.upload(src.toFile(),"photo.jpg","dog park");
            a.upload(src.toFile(),"photo.jpg","car");
            if(h.catalog.values().stream().map(p->p.getProperty("store")).distinct().count()!=2)throw new AssertionError("storage placement");
            denied(()->b.comment(id,"not allowed"));
            a.comment(id,"approved");
            if(TeamClient.rank("puppy approved","photo.jpg","dog park","approved")==0)throw new AssertionError();
        }
        try(TeamHost h=new TeamHost(temp,ip,port)){
            var listing=b.list();
            if(listing.files.size()!=2||a.list().files.size()!=2||listing.files.stream().noneMatch(i->i.notes.contains("approved")))throw new AssertionError();
            var output=new ByteArrayOutputStream();b.download(listing.files.get(0),output);
            if(!Arrays.equals(bytes,output.toByteArray()))throw new AssertionError();
            h.revoke(TeamHost.hash(b.token));denied(b::list);
        }
        System.out.println("PASS TLS pin rejection, one-time invitation, role checks, two-store placement, comment, search, restart, download, revocation");
    }
}

