package io.nexora.sync;

import com.sun.net.httpserver.HttpServer;
import java.awt.*;
import java.awt.datatransfer.StringSelection;
import java.io.*;
import java.net.*;
import java.nio.file.*;
import java.nio.file.attribute.BasicFileAttributes;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.*;
import java.util.zip.*;
import java.util.concurrent.atomic.AtomicBoolean;
import javax.swing.*;
import javax.swing.filechooser.FileNameExtensionFilter;

public class Desktop {
    static int verify(Path file,char[] pass) throws Exception {
        try(InputStream in=Files.newInputStream(file)){ return Vault.read(in,pass,null); }
    }
    static Path numberedCopies(Path source,Path dest)throws Exception{
        Path root=source.toRealPath(),out=dest.toRealPath();
        if(out.startsWith(root))throw new IOException("Save outside source.");
        java.util.List<Path> files;
        try(var entries=Files.list(root)){
            files=entries.filter(p->Files.isRegularFile(p,LinkOption.NOFOLLOW_LINKS)).sorted().toList();
        }
        if(files.isEmpty())throw new IOException("No top-level regular files");
        Path dir=Files.createTempDirectory(out,"StarSync-numbered-");
        int n=0;
        for(Path file:files){
            String name=file.getFileName().toString();
            int dot=name.lastIndexOf('.');
            String extension=dot>0?name.substring(dot):"";
            Path next=dir.resolve(String.format(Locale.ROOT,"File-%06d",++n)+extension);
            var sha=java.security.MessageDigest.getInstance("SHA-256");
            try(InputStream in=new java.security.DigestInputStream(Files.newInputStream(file,LinkOption.NOFOLLOW_LINKS),sha)){
                Files.copy(in,next);
            }
            Vault.check(Files.newInputStream(next,LinkOption.NOFOLLOW_LINKS),sha.digest());
        }
        return dir;
    }
    static Path report(Path source,Path dest)throws Exception{
        Path root=source.toRealPath(),output=dest.toRealPath();
        if(output.startsWith(root))throw new IOException("Choose a report location outside the source.");
        Path stage=Files.createTempFile(output,"StarSync-", ".part");
        try{
            Map<String,String> first=new HashMap<>();
            try(BufferedWriter out=Files.newBufferedWriter(stage)){
                out.write("SHA-256\tBytes\tPath\tMatches earlier path\n");
                Files.walkFileTree(root,new SimpleFileVisitor<Path>(){
                    public FileVisitResult visitFile(Path file,BasicFileAttributes a)throws IOException{
                        if(!a.isRegularFile())throw new IOException("Unsupported link or device");
                        String hash;
                        try(InputStream in=Files.newInputStream(file,LinkOption.NOFOLLOW_LINKS)){hash=TeamClient.hashStream(in);}
                        BasicFileAttributes b=Files.readAttributes(file,BasicFileAttributes.class,LinkOption.NOFOLLOW_LINKS);
                        if(!b.isRegularFile()||a.size()!=b.size()||!a.lastModifiedTime().equals(b.lastModifiedTime()))throw new IOException("File changed during scan");
                        String path="./"+root.relativize(file).toString().replace(File.separatorChar,'/');
                        if(path.chars().anyMatch(c->c<32))throw new IOException("Invalid character in path");
                        String prior=first.putIfAbsent(hash,path);
                        out.write(hash+"\t"+a.size()+"\t"+path+"\t"+(prior==null?"":prior)+"\n");
                        return FileVisitResult.CONTINUE;
                    }
                });
            }
            return Files.move(stage,output.resolve("StarSync-hashes-"+UUID.randomUUID()+".tsv"));
        }finally{Files.deleteIfExists(stage);}
    }
    static Path snapshot(Path source,Path dest,char[] pass) throws Exception {
        return snapshot(source,dest,pass,false);
    }
    static Path snapshot(Path source,Path dest,char[] pass,boolean compress) throws Exception {
        Path root=source.toRealPath();
        Path output=dest.toRealPath();
        if(output.startsWith(root)) throw new IOException("Save outside the source folder.");
        String stamp=LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss"));
        Path result=output.resolve("StarSync-"+stamp+".star");
        Path stage=Files.createTempFile(output,"StarSync-", ".part");
        try {
            try(OutputStream out=Files.newOutputStream(stage)){
                Vault.Writer writer=new Vault.Writer(out,pass,compress);
                Files.walkFileTree(root,new SimpleFileVisitor<Path>(){
                    String name(Path p){return root.relativize(p).toString().replace(File.separatorChar,'/');}
                    public FileVisitResult preVisitDirectory(Path p,BasicFileAttributes a)throws IOException{
                        if(!p.equals(root))writer.add(name(p),null);
                        return FileVisitResult.CONTINUE;
                    }
                    public FileVisitResult visitFile(Path p,BasicFileAttributes a)throws IOException{
                        if(!a.isRegularFile()||a.isSymbolicLink())throw new IOException("Only regular files are supported.");
                        try(InputStream in=Files.newInputStream(p,LinkOption.NOFOLLOW_LINKS)){writer.add(name(p),in);}
                        return FileVisitResult.CONTINUE;
                    }
                });
                writer.finish();
            }
            verify(stage,pass);
            return Files.move(stage,result);
        }finally{Files.deleteIfExists(stage);}
    }
    static Path restore(Path file,Path dest,char[] pass)throws Exception{
        return restore(file,dest,pass,"");
    }
    static Path restore(Path file,Path dest,char[] pass,String selection)throws Exception{
        if(selection.isEmpty())verify(file,pass);
        else try(InputStream in=Files.newInputStream(file)){
            if(!Vault.index(in,pass).contains(selection))throw new IOException("Unknown archive path");
        }
        Path target=Files.createTempDirectory(dest.toRealPath(),"StarSync-Recovery-");
        try(InputStream in=Files.newInputStream(file)){
            Vault.extract(in,pass,new Vault.Target(){
                Path path(String name)throws IOException{
                    Path p=target.resolve(name).normalize();
                    if(!p.startsWith(target)||!p.getParent().toRealPath().startsWith(target))throw new IOException("Unsafe destination");
                    return p;
                }
                public void directory(String name)throws IOException{Files.createDirectory(path(name));}
                public OutputStream create(String name)throws IOException{return Files.newOutputStream(path(name),StandardOpenOption.CREATE_NEW);}
                public void verify(String name,byte[] sha)throws IOException{Vault.check(Files.newInputStream(path(name)),sha);}
            },selection);
        }
        return target;
    }

    // Start only after an explicit click. Serve one authenticated archive,
    // never a directory, and expire the random link in five minutes.
    static HttpServer serve(InetAddress address,Path file,String token,Runnable done)throws Exception{
        HttpServer server=HttpServer.create(new InetSocketAddress(address,0),2);
        AtomicBoolean claimed=new AtomicBoolean();
        server.createContext("/",ex->{
            try(ex){
                if(!ex.getRequestMethod().equals("GET")||!ex.getRequestURI().getPath().equals("/"+token)||!claimed.compareAndSet(false,true)){
                    ex.sendResponseHeaders(404,-1);return;
                }
                try {
                    ex.getResponseHeaders().set("Content-Type","application/octet-stream");
                    ex.getResponseHeaders().set("Content-Disposition","attachment; filename=\"StarSync.star\"");
                    ex.getResponseHeaders().set("Cache-Control","no-store");
                    ex.sendResponseHeaders(200,Files.size(file));
                    try(OutputStream out=ex.getResponseBody()){Files.copy(file,out);}
                }finally{done.run();}
            }
        });
        server.start();
        return server;
    }
    final JFrame frame=new JFrame("StarSync   /   Desktop");
    final JPasswordField pass=new JPasswordField();
    final JTextArea status=new JTextArea("Choose a folder to protect, or open a .star file from your phone.",5,44);
    final JPanel actions=new JPanel(new GridLayout(0,3,10,10));
    HttpServer server;
    javax.swing.Timer timer;
    final JButton scheduleButton=new JButton("Schedule encrypted archives");
    final JLabel scheduleStatus=new JLabel("No local archive schedule");
    javax.swing.Timer archiveTimer;
    final JCheckBox compression=new JCheckBox("Compress new archives (requires StarSync 0.16+)");
    char[] scheduleKey;
    boolean running;
    void schedule(){
        if(archiveTimer!=null){
            archiveTimer.stop();
            archiveTimer=null;
            Arrays.fill(scheduleKey,' ');
            scheduleKey=null;
            scheduleButton.setText("Schedule encrypted archives");
            scheduleButton.setEnabled(!running);
            scheduleStatus.setText(running?"Stopped after current archive":"Schedule stopped");
            return;
        }
        Path source=select(true,"Schedule source folder");
        if(source==null)return;
        Path dest=select(true,"Save outside source");
        if(dest==null)return;
        Object interval=JOptionPane.showInputDialog(frame,"Runs now and repeats while StarSync stays open. The key stays in memory. Archives accumulate until removed. Hours between runs","Archive schedule",JOptionPane.QUESTION_MESSAGE,null,new Integer[]{1,6,12,24,168},24);
        if(interval==null)return;
        char[] key=pass.getPassword();
        pass.setText("");
        if(key.length<12){
            Arrays.fill(key,' ');
            scheduleStatus.setText("Enter a passphrase with at least 12 characters first.");
            return;
        }
        scheduleKey=key;
        boolean packed=compression.isSelected();
        scheduleButton.setText("Stop archive schedule");
        archiveTimer=new javax.swing.Timer((Integer)interval*3600000,event->{
            if(archiveTimer==null||running)return;
            running=true;
            char[] copy=scheduleKey.clone();
            scheduleStatus.setText("Creating encrypted archive...");
            new SwingWorker<Path,Void>(){
                protected Path doInBackground()throws Exception{
                    try{return snapshot(source,dest,copy,packed);}
                    finally{Arrays.fill(copy,' ');}
                }
                protected void done(){
                    running=false;
                    try{
                        Path output=get();
                        scheduleStatus.setText("Verified "+output.getFileName()+" / "+interval+" h");
                        scheduleStatus.setToolTipText(output.toString());
                    }catch(Exception ex){
                        scheduleStatus.setText("Archive failed. Check folder access and space.");
                        scheduleStatus.setToolTipText(String.valueOf(ex.getCause()));
                    }
                    if(archiveTimer==null){
                        scheduleButton.setEnabled(true);
                        scheduleStatus.setText(scheduleStatus.getText()+" (stopped)");
                    }
                }
            }.execute();
        });
        archiveTimer.setInitialDelay(0);
        archiveTimer.start();
    }
    void stop(){
        if(timer!=null)timer.stop();
        if(server!=null){server.stop(0);server=null;status.setText("Sharing stopped.");}
    }
    Path select(boolean folder,String action){
        JFileChooser fc=new JFileChooser();
        fc.setDialogTitle(action);
        if(folder)fc.setFileSelectionMode(JFileChooser.DIRECTORIES_ONLY);
        else if(action.equals("Open ZIP"))fc.setFileFilter(new FileNameExtensionFilter("ZIP archive","zip"));
        else fc.setFileFilter(new FileNameExtensionFilter("StarSync snapshot","star"));
        return fc.showDialog(frame,action)==JFileChooser.APPROVE_OPTION ? fc.getSelectedFile().toPath():null;
    }
    void share(Path archive)throws Exception{
        java.util.List<String> addresses=new ArrayList<>();
        for(NetworkInterface ni:Collections.list(NetworkInterface.getNetworkInterfaces()))
            if(ni.isUp())for(InetAddress a:Collections.list(ni.getInetAddresses()))
                if(a instanceof Inet4Address && a.isSiteLocalAddress())addresses.add(a.getHostAddress());
        if(addresses.isEmpty())throw new IOException("Connect to a private local network first.");
        String ip=(String)JOptionPane.showInputDialog(frame,"Share the encrypted snapshot once on a trusted LAN.\nAnyone with the link can download it. Send the passphrase separately.\nChoose the local address:","One-time link",JOptionPane.QUESTION_MESSAGE,null,addresses.toArray(),addresses.get(0));
        if(ip==null){status.setText("Sharing cancelled.");return;}
        String token=UUID.randomUUID().toString().replace("-","");
        server=serve(InetAddress.getByName(ip),archive,token,()->SwingUtilities.invokeLater(()->{stop();status.setText("One-time link used. Verify the downloaded file.");}));
        String link="http://"+ip+":"+server.getAddress().getPort()+"/"+token;
        timer=new javax.swing.Timer(300000,e->stop());timer.setRepeats(false);timer.start();
        status.setText("Open this link on the same LAN within 5 minutes.\n"+link+"\nThe snapshot is encrypted. The link uses HTTP.");
    }
    static Path zip(Path source,Path dest)throws Exception{
        Path root=source.toRealPath(),output=dest.toRealPath();
        if(output.startsWith(root))throw new IOException("Save outside the source folder.");
        Path stage=Files.createTempFile(output,"StarSync-",".part");
        Map<String,byte[]> hashes=new HashMap<>();
        try{
            try(ZipOutputStream out=new ZipOutputStream(new BufferedOutputStream(Files.newOutputStream(stage)))){
                Files.walkFileTree(root,new SimpleFileVisitor<Path>(){
                    String name(Path path){return root.relativize(path).toString().replace(File.separatorChar,'/');}
                    public FileVisitResult preVisitDirectory(Path path,BasicFileAttributes a)throws IOException{
                        if(!path.equals(root)){out.putNextEntry(new ZipEntry(name(path)+"/"));out.closeEntry();}
                        return FileVisitResult.CONTINUE;
                    }
                    public FileVisitResult visitFile(Path path,BasicFileAttributes a)throws IOException{
                        if(!a.isRegularFile()||a.isSymbolicLink())throw new IOException("Only regular files are supported.");
                        String key=name(path);
                        out.putNextEntry(new ZipEntry(key));
                        var digest=TeamClient.digest();
                        try(InputStream in=new java.security.DigestInputStream(Files.newInputStream(path,LinkOption.NOFOLLOW_LINKS),digest)){
                            in.transferTo(out);
                        }
                        out.closeEntry();
                        hashes.put(key,digest.digest());
                        return FileVisitResult.CONTINUE;
                    }
                });
            }
            try(ZipFile file=new ZipFile(stage.toFile())){
                for(var entry:hashes.entrySet())Vault.check(file.getInputStream(file.getEntry(entry.getKey())),entry.getValue());
            }
            return Files.move(stage,output.resolve("StarSync-"+UUID.randomUUID()+".zip"));
        }finally{Files.deleteIfExists(stage);}
    }
    static String replicate(Path source,Path first,Path second,char[] password,boolean compress)throws Exception{
        Path root=source.toRealPath(),a=first.toRealPath(),b=second.toRealPath();
        if(Files.isSameFile(a,b)||a.startsWith(root)||b.startsWith(root))
            throw new IOException("Choose two distinct folders outside the source");
        Path archive=snapshot(root,a,password,compress);
        try{
            Path stage=Files.createTempFile(b,"StarSync-",".part");
            try{
                var digest=java.security.MessageDigest.getInstance("SHA-256");
                try(InputStream in=new java.security.DigestInputStream(Files.newInputStream(archive,LinkOption.NOFOLLOW_LINKS),digest);
                    OutputStream out=Files.newOutputStream(stage,LinkOption.NOFOLLOW_LINKS)){
                    in.transferTo(out);
                }
                Vault.check(Files.newInputStream(stage,LinkOption.NOFOLLOW_LINKS),digest.digest());
                verify(stage,password);
                Path replica=Files.move(stage,b.resolve(archive.getFileName()));
                return "Verified copies in "+archive+" and "+replica;
            }finally{Files.deleteIfExists(stage);}
        }catch(Exception failure){
            throw new IOException("First copy saved in "+archive+". Second copy failed. "+failure.getMessage(),failure);
        }
    }
    static Journal mirrorLog(){
        return new Journal(new File(System.getenv().getOrDefault("LOCALAPPDATA",System.getProperty("user.home")),"StarSync/Mirrors"));
    }
    String recoverMirror()throws Exception{
        Journal journal=mirrorLog();
        java.util.List<Journal.Row> candidates=new ArrayList<>(journal.bin());
        for(Journal.Row row:journal.recent())if(row.reversible())candidates.add(row);
        if(candidates.isEmpty())return "No mirror history.";
        Journal.Row[] chosen={null};
        SwingUtilities.invokeAndWait(()->{
            Journal.Row row=(Journal.Row)JOptionPane.showInputDialog(frame,"Choose a previous file. Stale entries are checked before recovery.","Mirror recovery",JOptionPane.PLAIN_MESSAGE,null,candidates.toArray(),candidates.get(0));
            if(row!=null && JOptionPane.showConfirmDialog(frame,"Restore previous contents of "+row.root+" / "+row.path+"?","Confirm recovery",JOptionPane.YES_NO_OPTION)==0)chosen[0]=row;
        });
        if(chosen[0]==null)return "Cancelled";
        CloudStation.undo(journal,java.util.List.of(chosen[0]));
        return "Recovered "+chosen[0].path;
    }
    String reviewedPair(Path left,Path right)throws Exception{
        File home=new File(System.getenv().getOrDefault("LOCALAPPDATA",System.getProperty("user.home")),"StarSync/Mirrors");
        String[] plan=CloudStation.paired(left.toFile(),right.toFile(),home,"");
        AtomicBoolean apply=new AtomicBoolean();
        SwingUtilities.invokeAndWait(()->{
            JTextArea text=new JTextArea("Left: "+left+"\nRight: "+right+"\nVerify both drives are available. Missing files can indicate lost access. Listed copies move to Mirror recovery. Pause other writers.\n"+plan[1],17,56);
            text.setLineWrap(true);text.setEditable(false);text.setCaretPosition(0);
            apply.set(JOptionPane.showOptionDialog(frame,new JScrollPane(text),"Two-way review",JOptionPane.DEFAULT_OPTION,JOptionPane.WARNING_MESSAGE,null,new String[]{"Cancel","Apply changes"},"Cancel")==1);
        });
        if(!apply.get())return "Cancelled";
        return CloudStation.paired(left.toFile(),right.toFile(),home,plan[0])[1];
    }
    String localMirror(Path source,Path dest)throws Exception{
        Journal journal=mirrorLog();
        String[] preview=CloudStation.mirror(source.toFile(),dest.toFile(),journal,"");
        AtomicBoolean apply=new AtomicBoolean();
        SwingUtilities.invokeAndWait(()->{
            JTextArea text=new JTextArea("Source "+source+"\nDestination "+dest+"\nSource files replace changed copies. Extra files go to mirror recovery. Pause other writers. Examples follow.\n"+preview[1],14,52);
            text.setLineWrap(true);text.setEditable(false);text.setCaretPosition(0);
            apply.set(JOptionPane.showOptionDialog(frame,new JScrollPane(text),"Local mirror",JOptionPane.DEFAULT_OPTION,JOptionPane.WARNING_MESSAGE,null,new String[]{"Cancel","Apply mirror"},"Cancel")==1);
        });
        if(!apply.get())return "Mirror cancelled";
        return CloudStation.mirror(source.toFile(),dest.toFile(),journal,preview[0])[1];
    }
    void run(int mode){
        stop();
        boolean creating=mode==0||mode==4||mode>=6;
        Path source=mode==10?null:select(creating,mode==11?"Left folder":creating?"Choose source":mode==5?"Open ZIP":"Open snapshot");
        if(mode!=10&&source==null)return;
        Path dest=mode==10?null:(creating||mode==2||mode==5)?select(true,mode==11?"Right folder":creating?"Save outside source":"Choose recovery location"):null;
        if(mode!=10&&(creating||mode==2||mode==5)&&dest==null)return;
        Path second=mode==8?select(true,"Second archive folder outside source"):null;
        if(mode==8&&second==null)return;
        boolean packed=compression.isSelected();
        char[] pw=pass.getPassword();pass.setText("");
        if((mode<4||mode==8)&&pw.length<12){Arrays.fill(pw,' ');status.setText("Enter a passphrase of at least 12 characters first.");return;}
        status.setText("Working… Keep this window open.");
        for(Component b:actions.getComponents())b.setEnabled(false);
        new SwingWorker<String,Void>(){
            protected String doInBackground()throws Exception{
                try{
                    if(mode==10)return recoverMirror();
                    if(mode==11)return reviewedPair(source,dest);
                    if(mode==9)return localMirror(source,dest);
                    if(mode==8)return replicate(source,dest,second,pw,packed);
                    if(mode==7)return "Verified numbered copies in "+numberedCopies(source,dest);
                    if(mode==6)return "File hashes and duplicate paths saved to "+report(source,dest);
                    if(mode==5)return CloudStation.unzip(source.toFile(),dest.toFile());
                    if(mode==4)return "Verified unencrypted ZIP\n"+zip(source,dest);
                    if(mode==0)return "Saved and verified\n"+snapshot(source,dest,pw,packed);
                    if(mode==2){
                        java.util.List<String> paths;
                        try(InputStream in=Files.newInputStream(source)){paths=Vault.index(in,pw);}
                        String[] choice={null};
                        SwingUtilities.invokeAndWait(()->{
                            String filter=JOptionPane.showInputDialog(frame,"Filter archive paths or leave blank for all");
                            if(filter==null)return;
                            String[] hits=paths.stream().filter(x->x.toLowerCase(Locale.ROOT).contains(filter.toLowerCase(Locale.ROOT))).toArray(String[]::new);
                            if(hits.length==0&&!filter.isBlank()){JOptionPane.showMessageDialog(frame,"No matches");return;}
                            JComboBox<String> list=new JComboBox<>(hits);
                            int answer=JOptionPane.showOptionDialog(frame,list,"Recovery scope",JOptionPane.DEFAULT_OPTION,JOptionPane.QUESTION_MESSAGE,null,new String[]{"Selected path","Entire archive","Cancel"},"Selected path");
                            if(answer==0)choice[0]=(String)list.getSelectedItem();
                            if(answer==1)choice[0]="";
                        });
                        if(choice[0]==null)return "Recovery cancelled";
                        return "Restored and verified\n"+restore(source,dest,pw,choice[0]);
                    }
                    return "Verified "+verify(source,pw)+" files";
                }finally{Arrays.fill(pw,' ');}
            }
            protected void done(){
                try{status.setText(get());if(mode==3)share(source);}
                catch(Exception e){Throwable cause=e.getCause()==null?e:e.getCause();status.setText("Stopped. "+Objects.toString(cause.getMessage(),"Check the file and passphrase."));}
                finally{for(Component b:actions.getComponents())b.setEnabled(true);}
            }
        }.execute();
    }
    void show(){
        frame.setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);
        if(SystemTray.isSupported())try{
            java.awt.image.BufferedImage icon=new java.awt.image.BufferedImage(32,32,2);
            Graphics2D g=icon.createGraphics();g.setColor(new Color(0x154adf));g.fillRoundRect(0,0,32,32,10,10);
            g.setColor(Color.WHITE);g.setFont(new Font("Dialog",Font.BOLD,23));g.drawString("S",8,24);g.dispose();
            PopupMenu menu=new PopupMenu();
            MenuItem show=new MenuItem("Open StarSync"),cloudMenu=new MenuItem("Cloud backups"),quit=new MenuItem("Exit StarSync");
            menu.add(show);menu.add(cloudMenu);menu.add(quit);
            TrayIcon tray=new TrayIcon(icon,"StarSync",menu);tray.setImageAutoSize(true);
            show.addActionListener(e->{frame.setVisible(true);frame.setState(Frame.NORMAL);frame.toFront();});
            tray.addActionListener(show.getActionListeners()[0]);
            cloudMenu.addActionListener(e->CloudWindow.open());
            quit.addActionListener(e->{if(JOptionPane.showConfirmDialog(frame,"Exit and stop interactive transfers?","StarSync",JOptionPane.YES_NO_OPTION)==0)System.exit(0);});
            SystemTray.getSystemTray().add(tray);frame.setDefaultCloseOperation(JFrame.HIDE_ON_CLOSE);
        }catch(Exception ignored){}
        JPanel body=new JPanel();body.setLayout(new BoxLayout(body,BoxLayout.Y_AXIS));
        body.setBorder(BorderFactory.createEmptyBorder(24,28,24,28));
        JLabel title=new JLabel("StarSync    /    Recovery");title.setFont(new Font("Segoe UI",Font.BOLD,25));title.setForeground(new Color(0x154adf));
        body.add(title);
        JButton team=new JButton("Open private cloud & team workspace");
        team.addActionListener(e->TeamWindow.open());
        body.add(Box.createVerticalStrut(10));body.add(team);
        JButton cloud=new JButton("Encrypted cloud backups");
        cloud.addActionListener(e->CloudWindow.open());
        body.add(Box.createVerticalStrut(8));body.add(cloud);body.add(Box.createVerticalStrut(18));
        body.add(new JLabel("Passphrase   ·   12+ characters   ·   Keep a separate copy. No reset is available."));
        pass.setMaximumSize(new Dimension(Integer.MAX_VALUE,36));body.add(pass);body.add(Box.createVerticalStrut(16));
        String[] names={"New encrypted snapshot","Verify snapshot","Restore to new folder","Share snapshot on LAN","Create unencrypted ZIP","Extract ZIP","Export file hashes","Number file copies","Back up to two folders","Preview local mirror","Mirror recovery","Two-way review"};
        for(int i=0;i<names.length;i++){int n=i;JButton b=new JButton(names[i]);b.addActionListener(e->run(n));actions.add(b);}
        scheduleButton.addActionListener(e->schedule());
        body.add(compression);body.add(scheduleButton);
        body.add(scheduleStatus);
        body.add(actions);body.add(Box.createVerticalStrut(14));status.setEditable(false);status.setLineWrap(true);status.setWrapStyleWord(true);body.add(status);
        JButton stopButton=new JButton("Stop sharing");stopButton.addActionListener(e->stop());body.add(stopButton);
        for(Component c:body.getComponents())if(c instanceof JComponent j)j.setAlignmentX(0);
        frame.setContentPane(body);frame.pack();frame.setMinimumSize(new Dimension(575,420));frame.setLocationRelativeTo(null);frame.setVisible(true);
    }
    public static void main(String[]args){SwingUtilities.invokeLater(()->new Desktop().show());}
}

