package io.nexora.sync;

import java.io.*;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.*;
import java.util.*;
import javax.crypto.*;
import javax.crypto.spec.*;

/** Shared portable snapshot reader and writer. Each archive has a fresh salt.
 * Record number and type are authenticated. A final record is mandatory. */
public final class Vault {
    private static final int MAGIC = 0x53535631, BLOCK = 262144;
    private static final int FILE = 1, DATA = 2, END_FILE = 3, END = 4, DIRECTORY = 5, PACKED = 6;
    private final SecretKey key;
    private long sequence;

    private Vault(char[] password, byte[] salt) throws GeneralSecurityException {
        PBEKeySpec spec = new PBEKeySpec(password, salt, 600000, 256);
        try {
            key = new SecretKeySpec(SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
                    .generateSecret(spec).getEncoded(), "AES");
        } finally { spec.clearPassword(); }
    }

    private byte[] crypt(int mode, int type, byte[] data, int n) throws IOException {
        if (sequence >= 0xffff_ffffL) throw new IOException("Snapshot too large");
        try {
            byte[] iv = ByteBuffer.allocate(12).putInt(MAGIC).putLong(sequence++).array();
            Cipher c = Cipher.getInstance("AES/GCM/NoPadding");
            c.init(mode, key, new GCMParameterSpec(128, iv));
            c.updateAAD(new byte[]{(byte)type});
            return c.doFinal(data, 0, n);
        } catch (GeneralSecurityException e) { throw new IOException("Wrong passphrase or damaged snapshot", e); }
    }

    private static void validate(String path) throws IOException {
        if (path.length() > 4096) throw new IOException("Path too long");
        for (String part : path.split("/", -1)) {
            if (part.isEmpty() || part.equals(".") || part.equals("..") || part.endsWith(".") ||
                part.endsWith(" ") || part.indexOf('\\') >= 0 || part.contains(":") || part.indexOf(0) >= 0)
                throw new IOException("Unsupported path in snapshot");
        }
    }

    public static final class Writer {
        private final DataOutputStream out;
        private final Vault vault;
        private final byte[] buffer = new byte[BLOCK];
        private boolean finished;
        private final boolean compress;
        public Writer(OutputStream stream, char[] password) throws Exception { this(stream,password,false); }
        public Writer(OutputStream stream, char[] password, boolean compress) throws Exception {
            this.compress=compress;
            if (password.length < 12) throw new IOException("Use at least 12 characters");
            byte[] salt = new byte[32];
            new SecureRandom().nextBytes(salt);
            vault = new Vault(password, salt);
            out = new DataOutputStream(new BufferedOutputStream(stream));
            out.writeInt(MAGIC);
            out.write(salt);
        }
        private void record(int type, byte[] bytes, int n) throws IOException {
            if (finished) throw new IOException("Snapshot already finalized");
            byte[] encrypted = vault.crypt(Cipher.ENCRYPT_MODE, type, bytes, n);
            out.writeByte(type);
            out.writeInt(encrypted.length);
            out.write(encrypted);
        }
        public void add(String path, InputStream input) throws IOException {
            validate(path);
            byte[] name = path.getBytes(StandardCharsets.UTF_8);
            record(input == null ? DIRECTORY : FILE, name, name.length);
            if (input == null) return;
            int count;
            while ((count = input.read(buffer)) != -1) {
                if(count<=0)continue;
                if(compress && count>=128){
                    java.util.zip.Deflater def=new java.util.zip.Deflater(1);
                    try{
                        byte[] buf=new byte[count];
                        def.setInput(buffer,0,count);
                        def.finish();
                        int size=def.deflate(buf);
                        if(def.finished() && size<count){
                            record(PACKED,buf,size);
                            continue;
                        }
                    }finally{def.end();}
                }
                record(DATA,buffer,count);
            }
            record(END_FILE, buffer, 0);
        }
        public void finish() throws IOException {
            record(END, buffer, 0);
            finished = true;
            out.flush();
            Arrays.fill(buffer, (byte)0);
        }
    }

    public interface Target {
        void directory(String path) throws IOException;
        OutputStream create(String path) throws IOException;
        void verify(String path, byte[] sha256) throws IOException;
    }

    public static List<String> index(InputStream input,char[] key)throws Exception {
        List<String> paths=new ArrayList<>();
        read(input,key,new Target(){
            public void directory(String name){paths.add(name+"/");}
            public OutputStream create(String name){paths.add(name);return null;}
            public void verify(String name,byte[] hash){}
        });
        return paths;
    }

    public static int extract(InputStream input,char[] key,Target out,String choice)throws Exception {
        if(choice.isEmpty())return read(input,key,out);
        class Selection implements Target {
            int count;
            boolean found;
            boolean includes(String name){
                return choice.endsWith("/")?name.startsWith(choice):name.equals(choice);
            }
            public void directory(String name)throws IOException{
                if(choice.equals(name+"/"))found=true;
                if(choice.startsWith(name+"/")||includes(name))out.directory(name);
            }
            public OutputStream create(String name)throws IOException{
                return includes(name)?out.create(name):null;
            }
            public void verify(String name,byte[] hash)throws IOException{
                if(includes(name)){out.verify(name,hash);found=true;count++;}
            }
        }
        Selection selected=new Selection();
        read(input,key,selected);
        if(!selected.found)throw new IOException("Selection missing from archive");
        return selected.count;
    }

    public static int read(InputStream stream, char[] password, Target target) throws Exception {
        DataInputStream in = new DataInputStream(new BufferedInputStream(stream));
        if (in.readInt() != MAGIC) throw new IOException("Select a StarSync .star snapshot");
        byte[] salt = new byte[32];
        in.readFully(salt);
        Vault vault = new Vault(password, salt);
        Set<String> seen = new HashSet<>();
        OutputStream file = null;
        MessageDigest digest = MessageDigest.getInstance("SHA-256");
        String path = null;
        int count = 0;
        try {
            while (true) {
                int type = in.readUnsignedByte();
                int n = in.readInt();
                if (n < 16 || n > BLOCK + 16) throw new IOException("Invalid record length");
                byte[] encrypted = new byte[n];
                in.readFully(encrypted);
                byte[] clear = vault.crypt(Cipher.DECRYPT_MODE, type, encrypted, n);
                if (path == null && type == END && clear.length == 0 && in.read() == -1) return count;
                if (path == null && (type == FILE || type == DIRECTORY)) {
                    String entry = new String(clear, StandardCharsets.UTF_8);
                    validate(entry);
                    if (!seen.add(entry.toLowerCase(Locale.ROOT))) throw new IOException("Duplicate snapshot path");
                    if (type == DIRECTORY) {
                        if (target != null) target.directory(entry);
                    } else {
                        path = entry;
                        if (target != null) file = target.create(path);
                    }
                } else if (path != null && (type == DATA || type == PACKED)) {
                    if(type==PACKED){
                        java.util.zip.Inflater inflater=new java.util.zip.Inflater();
                        try{
                            inflater.setInput(clear);
                            byte[] buf=new byte[BLOCK+1];
                            int size=inflater.inflate(buf);
                            if(size<=0 || size>BLOCK || !inflater.finished() || inflater.getRemaining()!=0)
                                throw new IOException("Invalid compressed record");
                            clear=Arrays.copyOf(buf,size);
                        }catch(java.util.zip.DataFormatException bad){throw new IOException("Invalid compressed record",bad);}
                        finally{inflater.end();}
                    }
                    digest.update(clear);
                    if (file != null) file.write(clear);
                } else if (path != null && type == END_FILE && clear.length == 0) {
                    if (file != null) file.close();
                    file = null;
                    byte[] hash = digest.digest();
                    if (target != null) target.verify(path, hash);
                    count++;
                    path = null;
                } else throw new IOException("Invalid or incomplete snapshot");
            }
        } finally { if (file != null) file.close(); }
    }

    public static void check(InputStream input, byte[] expected) throws IOException {
        try (InputStream stream = input) {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            byte[] buf = new byte[65536];
            int n;
            while ((n = stream.read(buf)) != -1) md.update(buf, 0, n);
            if (!MessageDigest.isEqual(expected, md.digest())) throw new IOException("Restore verification failed");
        } catch (NoSuchAlgorithmException e) { throw new IOException(e); }
    }
}
