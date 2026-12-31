package io.nexora.sync;
import java.nio.file.*;
import java.util.*;
public class DirectoryStress{
 public static void main(String[] args)throws Exception{
  Path root=Files.createTempDirectory(Path.of("build"),"wide");
  try{
   for(int i=0;i<100000;i++)Files.writeString(root.resolve("item"+i),Integer.toString(i));
   Map<String,String> map=new DesktopLive(root).scan();
   if(map.size()!=100000)throw new AssertionError();
   for(int i=0;i<100000;i++)if(!LiveSync.key(Integer.toString(i)).equals(map.get("item"+i)))throw new AssertionError();
   System.out.println("PASS 100000 real files, all SHA-256 matched, heap cap "+Runtime.getRuntime().maxMemory());
  }finally{
   for(int i=0;i<100000;i++)Files.deleteIfExists(root.resolve("item"+i));
   Files.delete(root);
  }
 }
}
