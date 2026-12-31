package io.nexora.sync;

import com.google.gson.*;
import java.io.*;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;
import javax.swing.*;
import java.awt.*;
import java.awt.event.AWTEventListener;
import java.util.List;
import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;

final class CloudWindow {
    private static CloudWindow active;
    static void open(){
        if(active==null)active=new CloudWindow();
        active.frame.setVisible(true);active.frame.toFront();
    }
    static class Bridge implements CloudStation.Pipe,AutoCloseable {
        final Process proc;
        final BufferedReader reader;
        final BufferedWriter writer;
        Bridge()throws Exception{
            Path jar=Path.of(CloudWindow.class.getProtectionDomain().getCodeSource().getLocation().toURI());
            Path exe=jar.resolveSibling("starsync-cloud.exe");
            if(!Files.isRegularFile(exe))throw new IOException("Use the full Windows package for cloud access.");
            proc=new ProcessBuilder(exe.toString()).redirectError(ProcessBuilder.Redirect.DISCARD).start();
            reader=proc.inputReader(StandardCharsets.UTF_8);writer=proc.outputWriter(StandardCharsets.UTF_8);
        }
        public void close(){proc.destroyForcibly();}
        JsonObject call(String op,String path,String...extra){
            try{
                JsonObject req=new JsonObject();
                req.addProperty("Op",op);req.addProperty("Path",path);
                if(op.equals("desktopAuth")||op.equals("remember")){
                    JsonObject config=new JsonObject();config.addProperty("type",path.split("-")[0]);req.add("Config",config);
                }
                for(int i=0;i<extra.length;i+=2)req.addProperty(extra[i],extra[i+1]);
                writer.write(req.toString());writer.newLine();writer.flush();
                while(true){
                    String text=reader.readLine();
                    if(text==null)throw new IOException("Cloud bridge stopped. Reconnect.");
                    JsonObject answer=JsonParser.parseString(text).getAsJsonObject();
                    if(answer.has("URL")){
                        URI link=URI.create(answer.get("URL").getAsString());
                        if(!(op.equals("desktopAuth")||op.equals("remember"))||!"https".equals(link.getScheme())||
                            !Set.of("accounts.google.com","www.dropbox.com","login.microsoftonline.com").contains(link.getHost()))
                            throw new IOException("Unexpected provider address");
                        java.awt.Desktop.getDesktop().browse(link);continue;
                    }
                    String error=answer.get("Error").getAsString();
                    if(!error.isEmpty())throw new IOException(error);
                    return answer;
                }
            }catch(IOException ex){throw new UncheckedIOException(ex);}
        }
        final Map<String,Long> sizes=new HashMap<>();
        public long size(String path){return sizes.getOrDefault(path,-1L);}
        public String[] list(String path){
            ArrayList<String> items=new ArrayList<>();
            for(JsonElement el:call("list",path).getAsJsonArray("Items")){
                JsonObject item=el.getAsJsonObject();
                sizes.put((path.isEmpty()?"":path+"/")+item.get("Name").getAsString(),item.get("Size").getAsLong());
                items.add((item.get("Folder").getAsBoolean()?"D":"F")+item.get("Name").getAsString());
            }
            return items.toArray(String[]::new);
        }
        public void mkdir(String path){call("mkdir",path);}
        private byte[] transfer(String path,byte[] upload){
            try{
                Path tmp=Files.createTempFile("starsync-sealed-",".tmp");
                try{
                    if(upload!=null)Files.write(tmp,upload);
                    call(upload==null?"get":"put",path,"File",tmp.toString());
                    if(Files.size(tmp)>33554460)throw new IOException("Oversized encrypted object");
                    return upload==null?Files.readAllBytes(tmp):null;
                }finally{Files.deleteIfExists(tmp);}
            }catch(IOException ex){throw new UncheckedIOException(ex);}
        }
        public byte[] get(String path){return transfer(path,null);}
        public void put(String path,byte[] bytes){transfer(path,bytes);}
        public void publish(String path,String to){call("publish",path,"To",to);}
        public void expire(String path,String hash){call("expire",path,"Expected",hash);}
    }
    final JFrame frame=new JFrame("StarSync  /  Encrypted cloud backups");
    final JComboBox<String> provider=new JComboBox<>(new String[]{"Google Drive","Dropbox","OneDrive"});
    final JButton connect=new JButton("Sign in"),backup=new JButton("Back up folder"),download=new JButton("Recover files"),history=new JButton("Versions");
    final JTextField folder=new JTextField("StarSync",24);
    final JPasswordField secret=new JPasswordField(24);
    final JCheckBox cleanup=new JCheckBox("Prune older snapshots and unused blocks after backup");
    final JTextArea status=new JTextArea(4,55);
    final File home=new File(System.getenv().getOrDefault("LOCALAPPDATA",System.getProperty("user.home")),"StarSync/Cloud");
    volatile Bridge bridge;
    CloudStation store;
    boolean busy,locked;
    final JSpinner retain=new JSpinner(new SpinnerNumberModel(10,2,1000,1)),quota=new JSpinner(new SpinnerNumberModel(0,0,999999999,100)),minutes=new JSpinner(new SpinnerNumberModel(60,5,1440,5));
    final JButton second=new JButton("Add second volume"),schedule=new JButton("Start background backup"),hello=new JButton("Lock with Windows Hello"),export=new JButton("Export kit"),load=new JButton("Import kit"),recover=new JButton("Recover second copy");
    File extra;
    javax.swing.Timer timer;
    void stopSchedule(){if(timer!=null)timer.stop();timer=null;schedule.setText("Start background backup");}
    void hello(){
        if(!locked){locked=true;update();status.setText("Cloud controls locked. Scheduled backups continue. Disconnect to discard the session.");return;}
        task("Approve Windows Hello",()->{
            String command="$ErrorActionPreference='Stop';Add-Type -AssemblyName System.Runtime.WindowsRuntime; $v=[Windows.Security.Credentials.UI.UserConsentVerifier,Windows.Security.Credentials.UI,ContentType=WindowsRuntime]; $t=[Windows.Security.Credentials.UI.UserConsentVerificationResult,Windows.Security.Credentials.UI,ContentType=WindowsRuntime]; $m=[System.WindowsRuntimeSystemExtensions].GetMethods() | Where-Object {$_.Name -eq 'AsTask' -and $_.GetParameters().Count -eq 1 -and $_.GetParameters()[0].ParameterType.Name -eq 'IAsyncOperation"+(char)96+"1'} | Select-Object -First 1; $op=$v::RequestVerificationAsync('Unlock StarSync cloud backups'); $r=$m.MakeGenericMethod($t).Invoke($null,@($op)).Result; if($r.ToString() -eq 'Verified'){exit 0};exit 1";
            Process auth=new ProcessBuilder(System.getenv("SystemRoot")+"/System32/WindowsPowerShell/v1.0/powershell.exe","-NoProfile","-NonInteractive","-WindowStyle","Hidden","-Command",command).redirectError(ProcessBuilder.Redirect.DISCARD).start();
            if(!auth.waitFor(120,java.util.concurrent.TimeUnit.SECONDS)){auth.destroyForcibly();return "Verification timed out.";}
            if(auth.exitValue()!=0)return "Not verified. Retry or disconnect.";
            locked=false;return "Cloud controls unlocked.";
        });
    }
    File directory(String label){
        JFileChooser c=new JFileChooser();c.setDialogTitle(label);c.setFileSelectionMode(JFileChooser.DIRECTORIES_ONLY);
        return c.showOpenDialog(frame)==JFileChooser.APPROVE_OPTION?c.getSelectedFile():null;
    }
    void kit(boolean save){
        JFileChooser c=new JFileChooser();
        if(save)c.setSelectedFile(new File("StarSync-recovery.sskit"));
        if((save?c.showSaveDialog(frame):c.showOpenDialog(frame))!=JFileChooser.APPROVE_OPTION)return;
        JPasswordField field=new JPasswordField(24);
        if(JOptionPane.showConfirmDialog(frame,field,"Separate recovery phrase (12+ characters)",JOptionPane.OK_CANCEL_OPTION)!=0)return;
        char[] code=field.getPassword(),key=secret.getPassword();String path=folder.getText();
        Path file=c.getSelectedFile().toPath();
        task("Processing recovery kit",()->{
            try{
                if(save){Files.write(file,Kit.create(key,code,path),StandardOpenOption.CREATE_NEW);return "Kit created. Store the recovery phrase separately.";}
                if(Files.size(file)>150000)throw new IOException("Invalid kit");
                String[] result=Kit.open(Files.readAllBytes(file),code);
                SwingUtilities.invokeLater(()->{secret.setText(result[1]);folder.setText(result[0]);});
                return "Loaded passphrase and folder hint. Confirm the account and path.";
            }finally{Arrays.fill(code,' ');Arrays.fill(key,' ');}
        });
    }
    CloudWindow(){
        JPanel box=new JPanel();box.setLayout(new BoxLayout(box,BoxLayout.Y_AXIS));
        box.setBorder(BorderFactory.createEmptyBorder(18,18,18,18));
        JPanel top=new JPanel();top.add(provider);top.add(connect);box.add(top);
        box.add(new JLabel("Cloud parent folder  /  Use one writer per repository"));box.add(folder);
        box.add(new JLabel("Repository passphrase  /  12+ characters  /  Keep a separate copy"));box.add(secret);
        JPanel policy=new JPanel();policy.add(cleanup);policy.add(new JLabel("Keep"));policy.add(retain);policy.add(new JLabel("Quota MiB (0 unlimited)"));policy.add(quota);box.add(policy);
        JPanel tools=new JPanel();for(JButton b:new JButton[]{hello,export,load,second,recover})tools.add(b);box.add(tools);
        JPanel auto=new JPanel();auto.add(new JLabel("Every (minutes while signed in)"));auto.add(minutes);auto.add(schedule);box.add(auto);
        hello.addActionListener(e->hello());export.addActionListener(e->kit(true));load.addActionListener(e->kit(false));
        second.addActionListener(e->{extra=extra==null?directory("Select a dedicated folder on another volume"):null;second.setText(extra==null?"Add second volume":"Remove second volume");status.setText(extra==null?"Cloud only":"3-2-1 enabled with "+extra);});
        recover.addActionListener(e->{
            File from=directory("Select secondary repository parent");if(from==null)return;
            File to=directory("Empty recovery destination");if(to==null)return;
            char[] pass=secret.getPassword();
            task("Recovering local copy",()->{try{return CloudStation.Recovery.recoverDisk(from,pass,to,home);}finally{Arrays.fill(pass,' ');}});
        });
        schedule.addActionListener(e->{if(timer!=null){stopSchedule();update();status.setText("Schedule stopped");}else transfer(true,true);});
        JCheckBox minimizeLock=new JCheckBox("Lock connected cloud controls on minimize");
        JComboBox<String> idle=new JComboBox<>(new String[]{"Idle lock off","1 minute","5 minutes","15 minutes"});
        java.util.prefs.Preferences settings=java.util.prefs.Preferences.userNodeForPackage(CloudWindow.class);
        idle.setSelectedIndex(Math.min(3,Math.max(0,settings.getInt("idleIndex",0))));
        minimizeLock.setSelected(settings.getBoolean("minimizeLock",false));
        idle.addActionListener(e->settings.putInt("idleIndex",idle.getSelectedIndex()));
        minimizeLock.addActionListener(e->settings.putBoolean("minimizeLock",minimizeLock.isSelected()));
        JPanel locks=new JPanel();
        locks.add(minimizeLock);locks.add(idle);box.add(locks);
        long[] last={System.nanoTime()};
        AWTEventListener activity=event->{
            if(event.getSource() instanceof Component c && SwingUtilities.getWindowAncestor(c)==frame)
                last[0]=System.nanoTime();
        };
        Toolkit.getDefaultToolkit().addAWTEventListener(activity,AWTEvent.KEY_EVENT_MASK|AWTEvent.MOUSE_EVENT_MASK|AWTEvent.MOUSE_WHEEL_EVENT_MASK);
        javax.swing.Timer idleCheck=new javax.swing.Timer(1000,e->{
            int delay=new int[]{0,1,5,15}[idle.getSelectedIndex()];
            if(locked||store==null||delay==0)last[0]=System.nanoTime();
            else if(!busy && System.nanoTime()-last[0]>=delay*60000000000L)hello();
        });
        idleCheck.start();
        frame.addWindowListener(new WindowAdapter(){
            public void windowIconified(WindowEvent event){
                if(minimizeLock.isSelected() && store!=null && !locked)hello();
            }
        });
        JPanel actions=new JPanel();actions.add(backup);actions.add(download);actions.add(history);box.add(actions);
        status.setLineWrap(true);status.setWrapStyleWord(true);status.setEditable(false);
        status.setText("Sign in through your browser with the shared Rclone client. Choose saved or session-only access. Google Drive access is limited to files available to the app.");
        box.add(status);frame.add(box,BorderLayout.CENTER);frame.pack();frame.setLocationRelativeTo(null);
        frame.setDefaultCloseOperation(JFrame.DISPOSE_ON_CLOSE);
        frame.addWindowListener(new WindowAdapter(){public void windowClosed(WindowEvent event){idleCheck.stop();Toolkit.getDefaultToolkit().removeAWTEventListener(activity);disconnect();active=null;}});
        connect.addActionListener(e->{
            if(store!=null){disconnect();update();status.setText("Signed out locally.");return;}
            String type=new String[]{"drive","dropbox","onedrive"}[provider.getSelectedIndex()];
            int choice=JOptionPane.showOptionDialog(frame,"Saved accounts use named profiles. Saving replaces the selected profile.","Cloud account",0,1,null,new String[]{"Use saved","Sign in and save","Session only","Forget saved","Cancel"},"Session only");
            if(choice<0||choice==4)return;
            String operation=new String[]{"restore","remember","desktopAuth","forget"}[choice];
            String label=choice==2?"":JOptionPane.showInputDialog(frame,"Profile name (letters, digits, underscore). Blank uses the original account.","");
            if(label==null)return;
            if(!label.matches("[A-Za-z0-9_]{0,32}")){status.setText("Invalid profile name");return;}
            String profile=type+(label.isEmpty()?"":"-"+label.toLowerCase(Locale.ROOT));
            task("Connecting to cloud account...",()->{
                Bridge b=new Bridge();bridge=b;
                try{b.call(operation,profile);if(choice==3){b.close();return "Saved credentials removed.";}store=new CloudStation(b,home);}
                catch(Exception ex){b.close();throw ex;}
                return "Connected. Select a dedicated cloud parent folder and enter the repository passphrase.";
            });
        });
        backup.addActionListener(e->transfer(true));download.addActionListener(e->transfer(false));
        history.addActionListener(e->{
            String p=location();if(p==null)return;
            char[] pass=secret.getPassword();
            task("Loading cloud versions…",()->{
                String[] all;
                try{all=store.versions(p,pass);}finally{Arrays.fill(pass,' ');}
                if(all.length==0)return "No earlier revision available.";
                SwingUtilities.invokeLater(()->{
                    JSlider timeline=new JSlider(0,all.length-1,0);
                    JComboBox<String> revisions=new JComboBox<>(all);
                    timeline.addChangeListener(change->revisions.setSelectedIndex(timeline.getValue()));
                    revisions.addActionListener(change->timeline.setValue(revisions.getSelectedIndex()));
                    if(JOptionPane.showConfirmDialog(frame,new Object[]{"Newest to oldest",timeline,revisions},"Select revision",JOptionPane.OK_CANCEL_OPTION)!=JOptionPane.OK_OPTION)return;
                    String prior=(String)revisions.getSelectedItem();
                    if(prior==null)return;
                    int choice=JOptionPane.showOptionDialog(frame,"Recover a file or folder or publish this version as current?","Snapshot",JOptionPane.DEFAULT_OPTION,JOptionPane.QUESTION_MESSAGE,null,prior.equals(all[0])?new String[]{"Browse files"}:new String[]{"Browse files","Publish as current"},"Browse files");
                    if(choice==0)browse(p,prior);
                    if(choice!=1)return;
                    char[] key=secret.getPassword();
                    task("Verifying snapshot…",()->{
                        try{store.restore(p,key,all[0],prior);return "Restored as a new cloud revision.";}
                        finally{Arrays.fill(key,' ');}
                    });
                });
                return "Current revision "+all[0].substring(4,16);
            });
        });
        update();
    }
    void disconnect(){stopSchedule();locked=false;extra=null;second.setText("Add second volume");cleanup.setSelected(false);if(bridge!=null)bridge.close();store=null;secret.setText("");}
    String location(){
        String path=folder.getText().strip();
        for(String part:path.split("/",-1))if(part.isBlank()||part.equals(".")||part.equals("..")||part.contains("\\")||part.startsWith("StarSync-Sealed-")){
            status.setText("Use a cloud path like StarSync or Family/Backups. Choose the parent of the encrypted folder.");return null;
        }
        if(secret.getDocument().getLength()<12){status.setText("Enter a passphrase of at least 12 characters.");return null;}
        return path;
    }
    void transfer(boolean up){transfer(up,false);}
    void transfer(boolean up,boolean repeat){
        String p=location();if(p==null)return;
        JFileChooser picker=new JFileChooser();picker.setFileSelectionMode(JFileChooser.DIRECTORIES_ONLY);
        picker.setDialogTitle(up?"Select a source folder":"Select an empty recovery folder");
        if(picker.showOpenDialog(frame)!=JFileChooser.APPROVE_OPTION)return;
        if(!up){
            String selected=JOptionPane.showInputDialog(frame,"Relative file or folder path using / (blank for all)");
            if(selected==null)return;
            char[] key=secret.getPassword();
            task("Recovering...",()->{try{return store.recoverSelected(p,key,picker.getSelectedFile(),selected);}finally{Arrays.fill(key,' ');}});
            return;
        }
        boolean prune=up&&cleanup.isSelected();
        if(prune&&JOptionPane.showConfirmDialog(frame,"Remove old encrypted revisions and unreferenced blocks under "+p+"? This may be permanent. Stop all other writers first.","Retention",JOptionPane.YES_NO_OPTION)!=0)return;
        File dir=picker.getSelectedFile(),copy=extra;
        int keep=prune?(int)retain.getValue():0;
        long cap=(int)quota.getValue()*1048576L;
        if(repeat){
            timer=new javax.swing.Timer((int)minutes.getValue()*60000,e->{if(!busy&&store!=null)runTransfer(true,p,dir,copy,keep,cap);});
            timer.start();schedule.setText("Stop background backup");
        }
        runTransfer(up,p,dir,copy,keep,cap);
    }
    void runTransfer(boolean up,String p,File dir,File copy,int keep,long cap){
        char[] pass=secret.getPassword();
        task("Working… Keep this window open.",()->{
            try{
                if(up){return store.backup(p,pass,keep,dir,copy,cap);}
                return store.download(p,pass,dir);
            }finally{Arrays.fill(pass,' ');}
        });
    }
    void update(){
        connect.setEnabled(!busy);connect.setText(store==null?"Sign in":"Disconnect");
        provider.setEnabled(!busy&&store==null);
        for(JComponent c:new JComponent[]{backup,download,history,cleanup,folder,secret,second,retain,quota,minutes,export,load,recover})c.setEnabled(!busy&&!locked&&timer==null&&store!=null);
        for(JComponent c:new JComponent[]{secret,recover,export,load,folder})c.setEnabled(!busy&&!locked&&timer==null);
        schedule.setEnabled(!busy&&!locked&&store!=null);
        hello.setEnabled(!busy&&store!=null);hello.setText(locked?"Unlock with Windows Hello":"Lock with Windows Hello");
    }
    void browse(String p,String version){
        char[] key=secret.getPassword();
        task("Reading snapshot...",()->{
            String[] paths;
            try{paths=store.paths(p,key,version);}finally{Arrays.fill(key,' ');}
            SwingUtilities.invokeLater(()->{
                String filter=JOptionPane.showInputDialog(frame,"Filter paths (blank for all)");
                if(filter==null)return;
                String[] hits=Arrays.stream(paths).filter(x->x.toLowerCase(java.util.Locale.ROOT).contains(filter.toLowerCase(java.util.Locale.ROOT))).toArray(String[]::new);
                if(hits.length==0){JOptionPane.showMessageDialog(frame,"No matching files");return;}
                String item=(String)JOptionPane.showInputDialog(frame,"Recover a file or folder","Snapshot",JOptionPane.QUESTION_MESSAGE,null,hits,hits[0]);
                if(item==null)return;
                File dest=directory("Empty recovery folder");
                if(dest==null)return;
                char[] pass=secret.getPassword();
                task("Recovering...",()->{
                    try{return store.recoverVersion(p,pass,dest,item,version);}
                    finally{Arrays.fill(pass,' ');}
                });
            });
            return "Read "+paths.length+" paths";
        });
    }
    void task(String note,java.util.concurrent.Callable<String> action){
        status.setText(note);busy=true;update();
        new SwingWorker<String,Void>(){
            protected String doInBackground()throws Exception{return action.call();}
            protected void done(){
                try{status.setText(get());}
                catch(Exception ex){status.setText(Objects.toString(ex.getCause(),"Operation failed"));}
                busy=false;update();
            }
        }.execute();
    }
}
