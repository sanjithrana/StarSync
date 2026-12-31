package io.nexora.sync;
import java.awt.*;
import java.awt.event.*;
import java.awt.image.BufferedImage;
import java.net.*;
import java.io.*;
import java.nio.file.*;
import java.util.*;
import java.util.List;
import javax.swing.*;
import javax.swing.border.EmptyBorder;
import com.google.zxing.*;
import com.google.zxing.qrcode.QRCodeWriter;

public class TeamWindow {
    static TeamWindow instance;
    static void open(){
        try{
            if(instance==null)instance=new TeamWindow();
            instance.frame.setVisible(true);instance.frame.toFront();
        } catch(Exception e){JOptionPane.showMessageDialog(null,e.getMessage());}
    }
    final JFrame frame=new JFrame("StarSync   /   Private cloud");
    final JComboBox<String> network=new JComboBox<>();
    final JLabel status=new JLabel("Offline. Start hosting on a trusted private network.");
    final JTextArea details=new JTextArea();
    final JTextField query=new JTextField(26);
    final DefaultListModel<String> model=new DefaultListModel<>();
    final JList<String> files=new JList<>(model);
    final List<TeamClient.Item> rows=new ArrayList<>();
    final Path home=Paths.get(System.getenv().getOrDefault("LOCALAPPDATA",System.getProperty("user.home")),"StarSync","PrivateCloud");
    TeamHost host;
    TeamClient client;
    boolean busy;
    boolean hosting;
    interface Action{void run()throws Exception;}
    JButton button(String name,Action action){
        JButton b=new JButton(name);
        b.addActionListener(e->{if(busy)return;try{action.run();}catch(Exception ex){error(ex);}});
        return b;
    }
    void error(Throwable e){JOptionPane.showMessageDialog(frame,Objects.toString(e.getMessage(),"Operation failed"),"StarSync",JOptionPane.WARNING_MESSAGE);}
    void async(Action work,Action done){
        busy=true;status.setText("Working…");
        new SwingWorker<Void,Void>(){
            protected Void doInBackground()throws Exception{work.run();return null;}
            protected void done(){
                busy=false;
                try{get();done.run();}catch(Exception e){error(e.getCause()==null?e:e.getCause());}
                update();
            }
        }.execute();
    }
    void update(){
        status.setText(client==null?"Offline · choose a network and start hosting":hosting?"Hosting on "+client.ip+" · "+host.stores().size()+" storage folders · "+host.members().size()+" paired devices":"Connected to "+client.ip);
    }
    void requireHost()throws IOException{if(host==null)throw new IOException("Start hosting first.");}
    void requireClient()throws IOException{if(client==null)throw new IOException("Start hosting or join a team first.");}
    java.util.concurrent.ScheduledExecutorService live;
    final JLabel liveStatus=new JLabel("For internet access choose the private VPN address on both devices.");
    void journal(){
        Journal log=new Journal(home.toFile());
        DefaultListModel<Journal.Row> data=new DefaultListModel<>();
        async(()->data.addAll(log.recent()),()->{
            if(data.isEmpty()){JOptionPane.showMessageDialog(frame,"No live transfers recorded.");return;}
            JList<Journal.Row> list=new JList<>(data);
            list.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
            JScrollPane pane=new JScrollPane(list);
            pane.setPreferredSize(new java.awt.Dimension(680,320));
            int action=JOptionPane.showOptionDialog(frame,pane,"Live transfers · Select an update to roll back",0,1,null,
                    new String[]{"Restore previous version","Undo received job","Close"},"Close");
            if(action<0||action>1)return;
            Journal.Row row=list.getSelectedValue();
            if(action==1&&row!=null&&!row.job.isEmpty()){
                if(live!=null){error(new IOException("Stop live sync before restoring."));return;}
                if(JOptionPane.showConfirmDialog(frame,"Apply the selected rollback? A pending entry resumes that operation. A regular entry undoes the incoming cycle. New files move to hidden storage. Sent files remain on the host. Stop background sync first.","Undo received job",JOptionPane.YES_NO_OPTION)!=0)return;
                int[] count={0};
                async(()->count[0]=CloudStation.undo(log,log.resume(row)),()->JOptionPane.showMessageDialog(frame,"Rolled back "+count[0]+" local files."));
                return;
            }
            if(row==null||!row.reversible()){error(new IOException("Choose an Updated or Restored row."));return;}
            if(live!=null){error(new IOException("Stop live sync before restoring."));return;}
            if(JOptionPane.showConfirmDialog(frame,"Restore "+row.path+" in "+row.root+"?\nThe next sync may share the restored file.","Restore file",JOptionPane.YES_NO_OPTION)!=0)return;
            async(()->DesktopLive.restore(log,row),()->JOptionPane.showMessageDialog(frame,"Restored. Current version retained."));
        });
    }
    void stopLive(){
        if(live!=null)live.shutdownNow();
        live=null;liveStatus.setText("Live folder stopped");
    }
    void startLive()throws Exception{
        requireClient();
        if(live!=null)throw new IOException("Stop live sync before selecting another folder.");
        JFileChooser pick=new JFileChooser();pick.setFileSelectionMode(JFileChooser.DIRECTORIES_ONLY);
        if(pick.showOpenDialog(frame)!=JFileChooser.APPROVE_OPTION)return;
        if(JOptionPane.showConfirmDialog(frame,"Share this folder and its subfolders with all team members?\nUse a dedicated folder. Other contributors can update files.\nLocal deletions can return. Conflicting edits stay separate.","Start live sync",JOptionPane.YES_NO_OPTION)!=0)return;
        live=DesktopLive.start(client,pick.getSelectedFile().toPath(),home,msg->SwingUtilities.invokeLater(()->{
            if(live!=null)liveStatus.setText("Live · "+java.time.LocalTime.now().withNano(0)+" · "+msg);
        }));
        liveStatus.setText("Scanning live folder…");
    }
    void prepare()throws Exception{
        requireHost();
        if(host.stores().isEmpty())throw new IOException("Add storage first.");
        int choice=JOptionPane.showConfirmDialog(frame,"Also sync a dedicated folder while hosting in the background?\nAll team members can read it. Contributors can update files.\nNo means host only and clears any previous background folder.","Background live folder",JOptionPane.YES_NO_CANCEL_OPTION);
        if(choice<0||choice==JOptionPane.CANCEL_OPTION)return;
        String folder="";
        if(choice==JOptionPane.YES_OPTION){
            JFileChooser picker=new JFileChooser();
            picker.setFileSelectionMode(JFileChooser.DIRECTORIES_ONLY);
            if(picker.showOpenDialog(frame)!=JFileChooser.APPROVE_OPTION)return;
            Path selected=picker.getSelectedFile().toPath().toRealPath();
            DesktopLive.validateRoot(selected,home);
            folder=selected.toString();
        }
        Files.writeString(home.resolve("background-folder.txt"),folder);
        Files.writeString(home.resolve("background-ip.txt"),client.ip);
        JOptionPane.showMessageDialog(frame,"Saved "+client.ip+" for background hosting.\nStop hosting here, then use the packaged Hosting.ps1 -Action Install\nfrom elevated PowerShell under this same Windows account.\nUse -Action Pause before returning here for administration.");
    }
    void disconnect()throws Exception{
        stopLive();
        if(host!=null)host.close();
        hosting=false;host=null;client=null;model.clear();rows.clear();details.setText("");update();
    }
    void start()throws Exception{
        if(client!=null)throw new IOException("Disconnect first.");
        String ip=(String)network.getSelectedItem();
        if(ip==null)throw new IOException("Connect to a private IPv4 network first.");
        async(()->{
            host=TeamHost.exclusive(home,InetAddress.getByName(ip));
            client=host.owner();hosting=true;
        },this::refresh);
    }
    void storage()throws Exception{
        requireHost();
        JFileChooser picker=new JFileChooser();
        picker.setDialogTitle("Add storage for future uploads");
        picker.setFileSelectionMode(JFileChooser.DIRECTORIES_ONLY);
        if(picker.showOpenDialog(frame)==JFileChooser.APPROVE_OPTION){
            host.addStore(picker.getSelectedFile().toPath());update();
            details.setText("Storage for new uploads\n"+String.join("\n",host.stores()));
        }
    }
    void invite()throws Exception{
        requireHost();
        Object role=JOptionPane.showInputDialog(frame,"All members can download all shared files. Contributors can upload and comment.","Issue one invitation",JOptionPane.QUESTION_MESSAGE,null,new String[]{"Viewer","Contributor"},"Viewer");
        if(role==null)return;
        String message=host.issue(role.equals("Contributor"));
        try{
            var matrix=new QRCodeWriter().encode(message,BarcodeFormat.QR_CODE,340,340);
            var image=new BufferedImage(340,340,BufferedImage.TYPE_INT_RGB);
            for(int y=0;y<340;y++)for(int x=0;x<340;x++)image.setRGB(x,y,matrix.get(x,y)?0:0xffffff);
            JTextArea text=new JTextArea(message,4,45);text.setEditable(false);text.setLineWrap(true);
            JOptionPane.showMessageDialog(frame,new Object[]{"Scan on Android or copy this code privately. Expires in five minutes.",new JLabel(new ImageIcon(image)),text,"Closing this window cancels any unused invitation."},"Invite · "+role,JOptionPane.PLAIN_MESSAGE);
        }finally{host.cancelInvite();update();}
    }
    void members()throws Exception{
        requireHost();
        Map<String,String> members=host.members();
        Map<String,String> options=new LinkedHashMap<>();
        members.forEach((k,v)->options.put(v+"  ["+k.substring(0,8)+"]",k));
        if(options.isEmpty()){JOptionPane.showMessageDialog(frame,"No paired devices.");return;}
        Object selected=JOptionPane.showInputDialog(frame,"Choose a device to revoke its future access.","Paired devices",JOptionPane.QUESTION_MESSAGE,null,options.keySet().toArray(),null);
        if(selected!=null&&JOptionPane.showConfirmDialog(frame,"Revoke "+selected+"?","Confirm",JOptionPane.YES_NO_OPTION)==0){
            host.revoke(options.get(selected));update();
        }
    }
    void join()throws Exception{
        if(client!=null)throw new IOException("Disconnect first.");
        String code=JOptionPane.showInputDialog(frame,"Paste an invitation from the Windows host. Keep its invite window open.");
        if(code==null)return;
        String name=JOptionPane.showInputDialog(frame,"Device name shown to your team");
        if(name==null||name.isBlank())return;
        char[] password=pairPassword("Choose a local pairing passphrase to reconnect later.");
        if(password==null)return;
        async(()->{
            try{
                var peer=new TeamClient(new TeamClient(code).pair(name));
                PairStore.save(home.resolve("peers").resolve(peer.ip+"-"+UUID.randomUUID().toString().substring(0,8)+".pair"),peer,password);
                client=peer;
            }finally{Arrays.fill(password,' ');}
        },this::refresh);
    }
    char[] pairPassword(String text)throws IOException{
        var field=new JPasswordField();
        if(JOptionPane.showConfirmDialog(frame,new Object[]{text,"At least 12 characters. No reset is available.",field},"Private pairing",JOptionPane.OK_CANCEL_OPTION)!=0)return null;
        char[] pw=field.getPassword();
        if(pw.length<12){Arrays.fill(pw,' ');throw new IOException("Use at least 12 characters.");}
        return pw;
    }
    void reconnect()throws Exception{
        if(client!=null)throw new IOException("Disconnect first.");
        File[] peers=home.resolve("peers").toFile().listFiles((d,n)->n.endsWith(".pair"));
        if(peers==null||peers.length==0)throw new IOException("Join a team first.");
        String[] list=Arrays.stream(peers).map(File::getName).toArray(String[]::new);
        String file=(String)JOptionPane.showInputDialog(frame,"Choose a paired host","Reconnect",JOptionPane.QUESTION_MESSAGE,null,list,list[0]);
        if(file==null)return;
        char[] password=pairPassword("Unlock your saved pairing.");
        if(password==null)return;
        async(()->{
            try{client=PairStore.read(home.resolve("peers").resolve(file),password);}
            finally{Arrays.fill(password,' ');}
        },this::refresh);
    }
    void refresh()throws Exception{
        requireClient();
        String search=query.getText();
        List<TeamClient.Item> matches=new ArrayList<>();
        async(()->{
            for(var f:client.list().files)if(TeamClient.rank(search,f.name,f.keywords,f.notes)>0)matches.add(f);
            matches.sort(Comparator.<TeamClient.Item>comparingInt(f->TeamClient.rank(search,f.name,f.keywords,f.notes)).thenComparingLong(f->f.time).reversed());
        },()->{
            model.clear();rows.clear();rows.addAll(matches);
            for(var f:rows)model.addElement("  "+f.name+"    ·    "+f.owner);
            if(!rows.isEmpty())files.setSelectedIndex(0);
            else details.setText("No files found. Add storage and upload a file to get started.");
        });
    }
    TeamClient.Item selected()throws IOException{
        int i=files.getSelectedIndex();
        if(i<0)throw new IOException("Choose a shared file.");
        return rows.get(i);
    }
    void upload()throws Exception{
        requireClient();
        JFileChooser picker=new JFileChooser();
        if(picker.showOpenDialog(frame)!=JFileChooser.APPROVE_OPTION)return;
        File source=picker.getSelectedFile();
        String tags=JOptionPane.showInputDialog(frame,"Optional search tags. This file will be visible to all paired devices.","");
        if(tags!=null)async(()->client.upload(source,source.getName(),tags),this::refresh);
    }
    void comment()throws Exception{
        var item=selected();
        String note=JOptionPane.showInputDialog(frame,"Add a shared comment (500 characters)");
        if(note!=null&&!note.isBlank())async(()->client.comment(item.id,note),this::refresh);
    }
    void download()throws Exception{
        var item=selected();
        JFileChooser picker=new JFileChooser();
        picker.setSelectedFile(new File("StarSync-"+item.name.replaceAll("[^a-zA-Z0-9_. -]","_")));
        if(picker.showSaveDialog(frame)!=JFileChooser.APPROVE_OPTION)return;
        Path path=picker.getSelectedFile().toPath();
        async(()->{
            Path cache=Files.createDirectories(home.resolve("downloads"));
            Path tmp=cache.resolve(LiveSync.key(client.pin+"|"+item.id)+".part");
            client.receive(item,tmp.toFile(),(n,t)->{});
            Files.copy(tmp,path);
            if(!item.sha.equals(TeamClient.hashFile(path.toFile())))throw new IOException("Saved copy failed verification");
            Files.deleteIfExists(tmp);
        },()->JOptionPane.showMessageDialog(frame,"Verified download saved."));
    }
    TeamWindow()throws Exception{
        for(NetworkInterface ni:Collections.list(NetworkInterface.getNetworkInterfaces()))if(ni.isUp())
            for(InetAddress a:Collections.list(ni.getInetAddresses()))if(TeamClient.eligible(a)&&!a.isLoopbackAddress())network.addItem(a.getHostAddress());
        frame.setDefaultCloseOperation(JFrame.DO_NOTHING_ON_CLOSE);
        frame.addWindowListener(new WindowAdapter(){public void windowClosing(WindowEvent event){
            if(!busy)try{disconnect();frame.dispose();instance=null;}catch(Exception e){error(e);}
        }});
        JPanel body=new JPanel(new BorderLayout(10,10));
        body.setBorder(new EmptyBorder(18,18,18,18));
        JPanel header=new JPanel(new GridLayout(0,1,4,4));
        JLabel title=new JLabel("Private cloud   /   Team files");title.setForeground(new Color(0x154adf));title.setFont(new Font("Segoe UI",Font.BOLD,22));
        header.add(title);
        JPanel links=new JPanel(new FlowLayout(FlowLayout.LEFT));
        links.add(network);links.add(button("Start host",this::start));links.add(button("Join team",this::join));links.add(button("Reconnect",this::reconnect));links.add(button("Stop / disconnect",this::disconnect));header.add(links);
        JPanel admin=new JPanel(new FlowLayout(FlowLayout.LEFT));
        admin.add(button("Add storage",this::storage));admin.add(button("Invite device",this::invite));admin.add(button("Devices / revoke",this::members));admin.add(button("Prepare always-on",this::prepare));header.add(admin);
        JPanel networkTools=new JPanel();
        networkTools.add(button("Recycle bin",()->{
            Journal log=new Journal(home.toFile());
            Object[] rows=log.bin().toArray();
            if(rows.length==0){JOptionPane.showMessageDialog(frame,"No set-aside files.");return;}
            Journal.Row row=(Journal.Row)JOptionPane.showInputDialog(frame,"Restore a set-aside copy to its original path","Recycle bin",3,null,rows,rows[0]);
            if(row!=null)async(()->CloudStation.undo(log,List.of(row)),()->JOptionPane.showMessageDialog(frame,"Copy recovered."));
        }));
        networkTools.add(button("Discover LAN",()->{
            String[] found={""};async(()->found[0]=Lan.discover(),()->JOptionPane.showMessageDialog(frame,found[0]));
        }));
        networkTools.add(button("Wake PC",()->{
            String mac=JOptionPane.showInputDialog(frame,"Host MAC address");
            if(mac!=null)JOptionPane.showMessageDialog(frame,Lan.wake(mac));
        }));
        header.add(networkTools);
        JPanel syncBar=new JPanel(new FlowLayout(FlowLayout.LEFT));
        syncBar.add(button("Live folder",this::startLive));syncBar.add(button("Stop sync",this::stopLive));
        syncBar.add(button("Journal",this::journal));syncBar.add(liveStatus);header.add(syncBar);
        JPanel bar=new JPanel(new FlowLayout(FlowLayout.LEFT));
        bar.add(query);bar.add(button("Search / refresh",this::refresh));bar.add(button("Upload",this::upload));bar.add(button("Save copy",this::download));bar.add(button("Comment",this::comment));header.add(bar);
        body.add(header,BorderLayout.NORTH);
        details.setEditable(false);details.setLineWrap(true);details.setWrapStyleWord(true);
        files.setFixedCellHeight(32);files.addListSelectionListener(e->{
            int i=files.getSelectedIndex();
            if(i>=0&&i<rows.size()){
                var f=rows.get(i);
                details.setText(f.name+"\n"+f.owner+"   ·   "+new Date(f.time)+"\n"+f.size+" bytes\n\nSearch text\n"+f.keywords+"\n\nDiscussion\n"+f.notes);
            }
        });
        JSplitPane split=new JSplitPane(JSplitPane.HORIZONTAL_SPLIT,new JScrollPane(files),new JScrollPane(details));
        split.setDividerLocation(355);body.add(split,BorderLayout.CENTER);body.add(status,BorderLayout.SOUTH);
        frame.setContentPane(body);frame.setSize(930,690);frame.setLocationRelativeTo(null);
    }
}


