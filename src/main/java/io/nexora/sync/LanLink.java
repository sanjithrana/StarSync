package io.nexora.sync;

import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.util.UUID;
import java.util.concurrent.TimeUnit;

/** Short-lived, user-initiated transfer of one encrypted snapshot. */
public final class LanLink implements Closeable {
    private final ServerSocket server;
    private volatile Socket current;
    private final File file;
    private final String path = "/" + UUID.randomUUID().toString().replace("-", "");
    private final long deadline = System.nanoTime() + TimeUnit.MINUTES.toNanos(5);

    public LanLink(InetAddress address, File file) throws IOException {
        if (!(address instanceof Inet4Address) || (!address.isSiteLocalAddress() && !address.isLoopbackAddress()))
            throw new IOException("Join a private Wi-Fi network.");
        try (DataInputStream input = new DataInputStream(new FileInputStream(file))) {
            if (input.readInt() != 0x53535631) throw new IOException("Select an encrypted snapshot.");
        }
        this.file = file;
        server = new ServerSocket(0, 2, address);
        server.setSoTimeout(1000);
    }
    public String url() { return "http://" + server.getInetAddress().getHostAddress() + ":" + server.getLocalPort() + path; }
    private static void send(OutputStream out, String text) throws IOException {
        out.write(text.getBytes(StandardCharsets.US_ASCII));
    }
    public void serve() throws IOException {
        try {
            while (System.nanoTime() < deadline && !server.isClosed()) {
                Socket client;
                try { client = server.accept(); } catch (SocketTimeoutException retry) { continue; }
                current = client;
                try (Socket socket = client) {
                    if (server.isClosed()) return;
                    socket.setSoTimeout(3000);
                    BufferedInputStream in = new BufferedInputStream(socket.getInputStream());
                    ByteArrayOutputStream head = new ByteArrayOutputStream();
                    int last = 0;
                    while (head.size() < 8192 && System.nanoTime() < deadline) {
                        int b = in.read();
                        if (b < 0) break;
                        head.write(b);
                        last = (last << 8) | b;
                        if (last == 0x0d0a0d0a) break;
                    }
                    String line = head.toString("US-ASCII").split("\r\n",2)[0];
                    OutputStream out = socket.getOutputStream();
                    if (last != 0x0d0a0d0a || !(line.equals("GET "+path+" HTTP/1.1") || line.equals("GET "+path+" HTTP/1.0"))) {
                        send(out,"HTTP/1.1 404 Not Found\r\nContent-Length: 0\r\nConnection: close\r\n\r\n");
                        continue;
                    }
                    server.close();
                    send(out,"HTTP/1.1 200 OK\r\nContent-Type: application/octet-stream\r\nContent-Disposition: attachment; filename=StarSync.star\r\nCache-Control: no-store\r\nContent-Length: "+file.length()+"\r\nConnection: close\r\n\r\n");
                    byte[] buffer = new byte[65536];
                    try (InputStream data = new FileInputStream(file)) {
                        int n;
                        while ((n = data.read(buffer)) >= 0) out.write(buffer,0,n);
                    }
                    out.flush();
                    return;
                } catch (SocketTimeoutException ignored) { }
                finally { current = null; }
            }
            throw new IOException("Link expired or closed.");
        } finally { close(); }
    }
    public void close() throws IOException {
        server.close();
        Socket s = current;
        if (s != null) s.close();
    }
}
