package io.nexora.sync;

import java.io.*;
import java.nio.file.*;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;

final class PairStore {
    static void save(Path target,TeamClient client,char[] pass)throws Exception{
        Files.createDirectories(target.getParent());
        Path temp=Files.createTempFile(target.getParent(),"joining-",".tmp");
        try{
            try(OutputStream out=Files.newOutputStream(temp)){
                var w=new Vault.Writer(out,pass);
                byte[] link=client.withToken(client.token).getBytes(StandardCharsets.UTF_8);
                w.add("device",new ByteArrayInputStream(link));
                w.finish();
                Arrays.fill(link,(byte)0);
            }
            if(!read(temp,pass).token.equals(client.token))throw new IOException("Pairing verification failed");
            Files.move(temp,target);
        }finally{Files.deleteIfExists(temp);}
    }
    static TeamClient read(Path path,char[] pass)throws Exception{
        if(Files.size(path)>4096)throw new IOException("Invalid pairing file");
        ByteArrayOutputStream bytes=new ByteArrayOutputStream();
        try(InputStream in=Files.newInputStream(path)){
            int n=Vault.read(in,pass,new Vault.Target(){
                public void directory(String path)throws IOException{throw new IOException("Invalid device file");}
                public OutputStream create(String path)throws IOException{
                    if(!path.equals("device"))throw new IOException("Invalid pairing file");
                    return bytes;
                }
                public void verify(String path,byte[] sha){}
            });
            if(n!=1)throw new IOException("Invalid pairing count");
        }
        return new TeamClient(bytes.toString(StandardCharsets.UTF_8));
    }
}
