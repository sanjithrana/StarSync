package io.nexora.sync;
import java.nio.file.*;
import java.net.*;
import java.util.*;
import java.io.*;
public class DesktopCheck {
 public static void main(String[] args)throws Exception{
  Path base=Files.createTempDirectory(Paths.get("build"),"roundtrip");
  Path source=Files.createDirectory(base.resolve("source"));
  Path nested=Files.createDirectory(source.resolve("旅行"));
  byte[] data=new byte[700000];new Random(1).nextBytes(data);
  Files.write(nested.resolve("private.txt"),data);Files.createFile(source.resolve("empty"));
  char[] pass="test passphrase 23".toCharArray();
  try(var zipped=new java.util.zip.ZipFile(Desktop.zip(source,base).toFile())){
   if(!Arrays.equals(zipped.getInputStream(zipped.getEntry("旅行/private.txt")).readAllBytes(),data)||zipped.getEntry("empty")==null)throw new AssertionError();
  }
  Path unpacked=Files.createTempDirectory(base,"unpacked");
  CloudStation.unzip(Desktop.zip(source,base).toFile(),unpacked.toFile());
  try(var children=Files.list(unpacked)){
   if(!Arrays.equals(Files.readAllBytes(children.findFirst().orElseThrow().resolve("旅行/private.txt")),data))throw new AssertionError();
  }
  System.out.println("PASS ZIP export and extraction");
  Path packSource=Files.createDirectory(base.resolve("compressible"));
  byte[] plain=new byte[900000]; Arrays.fill(plain,(byte)51);
  Files.write(packSource.resolve("test.bin"),plain);
  Path packed=Desktop.snapshot(packSource,Files.createDirectory(base.resolve("packed")),pass,true);
  if(Files.size(packed)>20000||!Arrays.equals(plain,Files.readAllBytes(Desktop.restore(packed,base,pass).resolve("test.bin"))))throw new AssertionError();
  System.out.println("PASS compressed vault round trip");
  Path a1=Files.createDirectory(base.resolve("copy1")),a2=Files.createDirectory(base.resolve("copy2"));
  Desktop.replicate(packSource,a1,a2,pass,true);
  try(var ls=Files.list(a1)){
    Path p=ls.findFirst().orElseThrow();
    if(Files.mismatch(p,a2.resolve(p.getFileName()))!=-1)throw new AssertionError();
  }
  try{Desktop.replicate(packSource,a1,a1,pass,true);throw new AssertionError();}catch(IOException expected){}
  System.out.println("PASS dual destination snapshot and same-folder refusal");
  Path target=Files.createDirectory(base.resolve("mirror"));
  Path extra=Files.writeString(target.resolve("extra.txt"),"keep");
  Journal journal=new Journal(base.resolve("mirror-log").toFile());
  String token=CloudStation.mirror(packSource.toFile(),target.toFile(),journal,"")[0];
  CloudStation.mirror(packSource.toFile(),target.toFile(),journal,token);
  if(Files.exists(extra)||!Arrays.equals(plain,Files.readAllBytes(target.resolve("test.bin"))))throw new AssertionError();
  CloudStation.undo(journal,journal.bin());
  if(!Files.readString(extra).equals("keep"))throw new AssertionError();
  System.out.println("PASS mirror and recovery");
  File leftDir=Files.createDirectory(base.resolve("left")).toFile();
  File rightDir=Files.createDirectory(base.resolve("right")).toFile();
  File pairState=base.resolve("pair-state").toFile();
  Files.writeString(leftDir.toPath().resolve("anchor"),"keep");
  Path item=Files.writeString(rightDir.toPath().resolve("item"),"test");
  for(int i=0;i<2;i++){
    String approval=CloudStation.paired(leftDir,rightDir,pairState,"")[0];
    CloudStation.paired(leftDir,rightDir,pairState,approval);
    if(i==0)Files.delete(item);
  }
  if(Files.exists(leftDir.toPath().resolve("item")))throw new AssertionError();
  Journal pairJournal=new Journal(pairState);
  CloudStation.undo(pairJournal,pairJournal.bin());
  if(!Files.readString(leftDir.toPath().resolve("item")).equals("test"))throw new AssertionError();
  String stale=CloudStation.paired(leftDir,rightDir,pairState,"")[1];
  if(!stale.contains("Recycle 1"))throw new AssertionError();
  Files.writeString(leftDir.toPath().resolve("item"),"independent left");
  Files.writeString(item,"independent right");
  String[] fork=CloudStation.paired(leftDir,rightDir,pairState,"");
  if(!fork[1].contains("conflict"))throw new AssertionError();
  CloudStation.paired(leftDir,rightDir,pairState,fork[0]);
  for(File root:new File[]{leftDir,rightDir}){
    if(!Files.readString(root.toPath().resolve("item")).equals("independent left"))throw new AssertionError();
    try(var entries=Files.list(root.toPath())){
      Path copy=entries.filter(p->p.getFileName().toString().startsWith("item (conflict ")).findFirst().orElseThrow();
      if(!Files.readString(copy).equals("independent right"))throw new AssertionError();
    }
  }
  System.out.println("PASS persistent deletion recognition and verified conflict siblings");
  System.out.println("PASS persisted pair review and recovery");
  Path archive=Desktop.snapshot(source,base,pass);
  if(Desktop.verify(archive,pass)!=2)throw new AssertionError();
  for(String path:new String[]{"旅行/","旅行/private.txt"}){
   Path partial=Desktop.restore(archive,base,pass,path);
   if(Files.exists(partial.resolve("empty"))||!Arrays.equals(data,Files.readAllBytes(partial.resolve("旅行/private.txt"))))throw new AssertionError();
  }
  System.out.println("PASS selective vault file and folder restore");
  Path dest=Desktop.restore(archive,base,pass);
  Path duplicate=Files.copy(dest.resolve("旅行/private.txt"),dest.resolve("other.txt"));
  Path batch=Desktop.numberedCopies(dest,base);
  if(!Arrays.equals(data,Files.readAllBytes(batch.resolve("File-000002.txt")))||!Files.exists(duplicate))throw new AssertionError();
  System.out.println("PASS numbered copies");
  String report=Files.readString(Desktop.report(dest,base));
  if(!report.contains("旅行/private.txt")||!report.contains("other.txt")||report.lines().filter(line->line.split("\\t").length==4).count()!=2)throw new AssertionError();
  System.out.println("PASS recovery hash report and duplicates");
  if(!Arrays.equals(data,Files.readAllBytes(dest.resolve("旅行/private.txt"))))throw new AssertionError();
  try{Desktop.verify(archive,"incorrect pass".toCharArray());throw new AssertionError();}catch(IOException expected){}
  byte[] blob=Files.readAllBytes(archive);
  var server=Desktop.serve(InetAddress.getByName("127.0.0.1"),archive,"test",()->{});
  try{
   URL url=new URL("http://127.0.0.1:"+server.getAddress().getPort()+"/test");
   try(InputStream in=url.openStream()){if(!Arrays.equals(blob,in.readAllBytes()))throw new AssertionError();}
   if(((HttpURLConnection)url.openConnection()).getResponseCode()!=404)throw new AssertionError();
  }finally{server.stop(0);}
  blob[200]^=1;Files.write(archive,blob);
  try{Desktop.verify(archive,pass);throw new AssertionError();}catch(IOException expected){}
  System.out.println("PASS nested Unicode, empty, multi-block, bad password, tamper, restore, LAN download and one-use limit");
 }
}
