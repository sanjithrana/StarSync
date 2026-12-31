package io.nexora.sync;
import java.net.*;
import java.util.*;
import java.nio.charset.StandardCharsets;
public final class Lan {
    static final int PORT=43747;
    private static void broadcast(DatagramSocket s,byte[] data,int port)throws Exception{
        s.setBroadcast(true);
        for(NetworkInterface net:Collections.list(NetworkInterface.getNetworkInterfaces()))
            if(net.isUp()&&!net.isLoopback())for(InterfaceAddress addr:net.getInterfaceAddresses())
                if(addr.getBroadcast()!=null && addr.getAddress().isSiteLocalAddress())
                    s.send(new DatagramPacket(data,data.length,addr.getBroadcast(),port));
    }
    static DatagramSocket advertise(InetAddress bind){
        if(!bind.isSiteLocalAddress())return null;
        try{
            DatagramSocket s=new DatagramSocket(PORT);
            Thread t=new Thread(()->{
                try{
                    byte[] answer="StarSync-host".getBytes(StandardCharsets.US_ASCII);
                    while(!s.isClosed()){
                        DatagramPacket p=new DatagramPacket(new byte[48],48);s.receive(p);
                        if(!p.getAddress().isSiteLocalAddress()||!"StarSync-discover".equals(new String(p.getData(),0,p.getLength(),StandardCharsets.US_ASCII)))continue;
                        try(DatagramSocket sender=new DatagramSocket(0,bind)){
                            sender.send(new DatagramPacket(answer,answer.length,p.getAddress(),p.getPort()));
                        }
                    }
                }catch(Exception ignored){}finally{s.close();}
            });t.setDaemon(true);t.start();return s;
        }catch(Exception e){return null;}
    }
    public static String discover()throws Exception{
        Set<String> hosts=new TreeSet<>();
        try(DatagramSocket s=new DatagramSocket()){
            broadcast(s,"StarSync-discover".getBytes(StandardCharsets.US_ASCII),PORT);
            s.setSoTimeout(300);
            long end=System.nanoTime()+1800000000L;
            while(System.nanoTime()<end){
                DatagramPacket p=new DatagramPacket(new byte[48],48);
                try{s.receive(p);}catch(SocketTimeoutException e){continue;}
                if(p.getAddress().isSiteLocalAddress()&&"StarSync-host".equals(new String(p.getData(),0,p.getLength(),StandardCharsets.US_ASCII)))hosts.add(p.getAddress().getHostAddress());
            }
        }
        return hosts.isEmpty()?"No LAN hosts found":"Nearby hosts (verify invitation): "+String.join(", ",hosts);
    }
    public static byte[] magic(String address){
        String mac=address.replace(":","").replace("-","").trim();
        if(!mac.matches("[A-Fa-f0-9]{12}"))throw new IllegalArgumentException("Enter a 6-byte MAC address");
        byte[] b=new byte[102];Arrays.fill(b,0,6,(byte)255);
        for(int i=6;i<b.length;i++){int j=i%6*2;b[i]=(byte)Integer.parseInt(mac.substring(j,j+2),16);}
        return b;
    }
    public static String wake(String mac)throws Exception{
        try(DatagramSocket s=new DatagramSocket()){broadcast(s,magic(mac),9);}
        return "Wake request issued. Check host availability.";
    }
}
