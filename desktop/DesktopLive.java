package io.nexora.sync;

import java.io.*;
import java.nio.file.*;
import java.nio.file.attribute.BasicFileAttributes;
import java.util.*;
import java.util.concurrent.*;
import java.util.function.Consumer;
import static java.nio.file.LinkOption.NOFOLLOW_LINKS;

final class DesktopLive implements LiveSync.Folder {
    final Path root;
    Journal log;
    public void beginCycle(){if(log!=null)log.begin(UUID.randomUUID().toString());}
    static int rollback(Journal log,String id)throws Exception{
        var rows=log.changes(id);
        if(rows.isEmpty())throw new IOException("No received files in this cycle");
        try{return CloudStation.undo(log,rows);}
        catch(Exception e){throw new IOException(e.getMessage(),e);}
    }
    public void sent(String name,String sha)throws IOException{
        if(log!=null)log.add("Sent",root.toString(),name,null,sha,null);
    }
    static void restore(Journal log,Journal.Row row)throws Exception{
        if(!row.reversible()||!row.backup.matches("[.]starsync-[0-9a-f-]+[.]previous"))throw new IOException("Select an update");
        DesktopLive local=new DesktopLive(Path.of(row.root));
        Path target=local.file(row.path,false);
        Path prior=target.resolveSibling(row.backup);
        if(!Files.isRegularFile(prior,NOFOLLOW_LINKS)||!row.before.equals(TeamClient.hashFile(prior.toFile())))
            throw new IOException("Previous version missing or changed");
        try{CloudStation.undo(log,List.of(row));}
        catch(Exception e){throw new IOException(e.getMessage(),e);}
    }
    DesktopLive(Path p)throws IOException{
        root=p.toRealPath();
        if(!Files.isDirectory(root)||root.getParent()==null)throw new IOException("Choose a dedicated sync folder");
    }
    private Path file(String name,boolean create)throws IOException{
        if(!LiveSync.valid(name))throw new IOException("Unsafe relative path");
        Path path=root;
        for(String part:name.split("/")){
            path=path.resolve(part);
            if(!Files.exists(path,NOFOLLOW_LINKS)&&create&&!path.equals(root.resolve(name)))Files.createDirectory(path);
            if(Files.exists(path,NOFOLLOW_LINKS)&&(Files.isSymbolicLink(path)||!path.toRealPath().startsWith(root)))
                throw new IOException("Links are not supported");
        }
        return path;
    }
    public Map<String,String> scan()throws IOException{
        Map<String,String> map=new HashMap<>();
        Files.walkFileTree(root,new SimpleFileVisitor<Path>(){
            public FileVisitResult preVisitDirectory(Path p,BasicFileAttributes a)throws IOException{
                if(!p.equals(root)&&(p.getFileName().toString().startsWith(".")||p.getFileName().toString().equalsIgnoreCase("StarSync-Objects")))
                    return FileVisitResult.SKIP_SUBTREE;
                if(a.isOther()||!p.toRealPath().startsWith(root))throw new IOException("Linked folder not supported");
                return FileVisitResult.CONTINUE;
            }
            public FileVisitResult visitFile(Path p,BasicFileAttributes a)throws IOException{
                if(!p.getFileName().toString().startsWith(".")&&a.isRegularFile()&&!a.isSymbolicLink()){
                    String name=root.relativize(p).toString().replace(File.separatorChar,'/');
                    try(InputStream stream=Files.newInputStream(file(name,false),NOFOLLOW_LINKS)){
                        map.put(name,TeamClient.hashStream(stream));
                    }
                }
                return FileVisitResult.CONTINUE;
            }
        });
        return map;
    }
    public InputStream open(String name)throws IOException{return Files.newInputStream(file(name,false),NOFOLLOW_LINKS);}
    public void install(String name,File verified,String expected,String sha)throws Exception{
        installVersion(name,verified,expected,sha,expected==null?"Received":"Updated");
    }
    private void installVersion(String name,File verified,String expected,String sha,String action)throws Exception{
        Path target=file(name,true);
        Path stage=Files.createTempFile(target.getParent(),".starsync-",".part");
        Path old=target.resolveSibling(".starsync-"+UUID.randomUUID()+".previous");
        try{
            Files.copy(verified.toPath(),stage,StandardCopyOption.REPLACE_EXISTING);
            if(!sha.equals(TeamClient.hashFile(stage.toFile())))throw new IOException("Staging failed");
            if(expected!=null){
                try(InputStream input=open(name)){
                    if(!expected.equals(TeamClient.hashStream(input)))throw new IOException("Concurrent edit. Retry.");
                }
                if(log!=null)log.add("Replacing",root.toString(),name,expected,sha,old.getFileName().toString());
                Files.move(target,old);
            }
            try{
                if(expected!=null&&!expected.equals(TeamClient.hashFile(old.toFile())))throw new IOException("Local copy changed");
                Files.move(stage,target);
            }catch(IOException e){
                if(expected!=null&&!Files.exists(target,NOFOLLOW_LINKS))Files.move(old,target);
                throw e;
            }
            if(log!=null)log.add(action,root.toString(),name,expected,sha,expected==null?null:old.getFileName().toString());
        }finally{Files.deleteIfExists(stage);}
    }
    static void validateRoot(Path root,Path home)throws Exception{
        Files.createDirectories(home);
        if(root.getParent()==null||root.startsWith(home.toRealPath())||home.toRealPath().startsWith(root))throw new IOException("Select a dedicated folder outside the profile");
        for(Path p=root;p!=null;p=p.getParent())if(p.getFileName()!=null&&p.getFileName().toString().equalsIgnoreCase("StarSync-Objects"))throw new IOException("Do not sync object storage");
    }
    static ScheduledExecutorService start(TeamClient peer,Path folder,Path home,Consumer<String> report)throws Exception{
        DesktopLive local=new DesktopLive(folder);
        validateRoot(local.root,home);
        local.log=new Journal(home.toFile());
        LiveSync sync=new LiveSync(peer,local,home.resolve("live-state").toFile(),local.root.toString());
        ScheduledExecutorService loop=Executors.newSingleThreadScheduledExecutor(r->{Thread t=new Thread(r,"StarSync live folder");t.setDaemon(true);return t;});
        loop.scheduleWithFixedDelay(()->{
            try{report.accept(sync.cycle());}
            catch(Exception e){report.accept("Retrying · "+Objects.toString(e.getMessage(),"connection interrupted"));}
        },0,3,TimeUnit.SECONDS);
        return loop;
    }
}

