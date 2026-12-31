package io.nexora.sync;

import java.net.*;
import java.nio.file.*;
import java.util.*;
import java.time.Instant;

public final class HostDaemon {
    static Path profile(){
        return Paths.get(System.getenv().getOrDefault("LOCALAPPDATA",System.getProperty("user.home")),"StarSync","PrivateCloud");
    }
    static void note(Path home,String state)throws Exception{
        Files.writeString(home.resolve("hosting-status.txt"),Instant.now()+" "+state+System.lineSeparator());
    }
    public static void main(String[] args)throws Exception{
        java.util.concurrent.CountDownLatch stop=new java.util.concurrent.CountDownLatch(1);
        if(args.length==1&&args[0].equals("--service")){
            Thread watcher=new Thread(()->{try{System.in.read();}catch(Exception ignored){}finally{stop.countDown();}});
            watcher.setDaemon(true);watcher.start();
        }
        Path home=profile();
        if(!Files.isRegularFile(home.resolve("host.p12")))throw new IllegalStateException("Set up the host interactively first");
        String address=Files.readString(home.resolve("background-ip.txt")).trim();
        if(!address.matches("[0-9.]{7,15}"))throw new IllegalArgumentException("Invalid address");
        InetAddress bind=InetAddress.getByName(address);
        if(!TeamClient.eligible(bind)||bind.isLoopbackAddress())throw new IllegalArgumentException("Private or VPN address required");
        while(stop.getCount()>0){
            if(NetworkInterface.getByInetAddress(bind)==null){
                note(home,"Waiting for network "+address);
                stop.await(15,java.util.concurrent.TimeUnit.SECONDS);continue;
            }
            try(TeamHost host=TeamHost.exclusive(home,bind)){
                Path config=home.resolve("background-folder.txt");
                String folder=Files.exists(config)?Files.readString(config):"";
                java.util.concurrent.ScheduledExecutorService loop=null;
                try{
                    if(!folder.isEmpty())loop=DesktopLive.start(host.owner(),Path.of(folder),home,msg->{
                        try{Files.writeString(home.resolve("live-status.txt"),Instant.now()+" "+msg);}catch(Exception ignored){}
                    });
                }catch(Exception e){Files.writeString(home.resolve("live-status.txt"),Instant.now()+" Folder unavailable. Check storage and restart hosting.");}
                try{while(stop.getCount()>0 && NetworkInterface.getByInetAddress(bind)!=null){
                    note(home,"Hosting on "+address+" port "+TeamClient.PORT);
                    stop.await(15,java.util.concurrent.TimeUnit.SECONDS);
                }}finally{if(loop!=null)loop.shutdownNow();}
            }catch(Exception e){note(home,"Retrying · "+e.getClass().getSimpleName());stop.await(15,java.util.concurrent.TimeUnit.SECONDS);}
        }
    }
}

