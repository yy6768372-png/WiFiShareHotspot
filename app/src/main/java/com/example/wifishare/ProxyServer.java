package com.example.wifishare;

import android.content.Context;
import android.net.Network;
import java.io.*;
import java.net.*;
import java.util.concurrent.*;

class ProxyServer {
    static final String HOST = "192.168.49.1";
    static final int PORT = 8282;
    private final Context context;
    private volatile ServerSocket server;
    private final ExecutorService pool = Executors.newCachedThreadPool();

    ProxyServer(Context c) { context = c; }

    boolean start() {
        if (server != null) return true;
        try {
            ServerSocket s = new ServerSocket();
            s.setReuseAddress(true);
            s.bind(new InetSocketAddress(HOST, PORT));
            server = s;
            pool.execute(() -> {
                while (!s.isClosed()) {
                    try {
                        final Socket client = s.accept();
                        pool.execute(() -> handle(client));
                    } catch (IOException e) { break; }
                }
            });
            return true;
        } catch (IOException e) { return false; }
    }

    private void handle(Socket client) {
        Socket remote = null;
        try {
            client.setSoTimeout(15000);
            BufferedReader reader = new BufferedReader(new InputStreamReader(client.getInputStream(), "ISO-8859-1"));
            String first = reader.readLine();
            if (first == null) return;
            String[] parts = first.split(" ");
            if (parts.length != 3) return;
            boolean connect = "CONNECT".equalsIgnoreCase(parts[0]);
            URI uri = new URI(connect ? "https://" + parts[1] : parts[1]);
            if (uri.getHost() == null) return;
            int port = uri.getPort() > 0 ? uri.getPort() : (connect ? 443 : 80);
            StringBuilder headers = new StringBuilder();
            String line;
            while ((line = reader.readLine()) != null && !line.isEmpty()) {
                if (!line.toLowerCase().startsWith("proxy-")) headers.append(line).append("\r\n");
            }
            Network wifi = ShareService.wifiNetwork(context);
            if (wifi == null) return;
            InetAddress address = wifi.getByName(uri.getHost());
            remote = wifi.getSocketFactory().createSocket();
            remote.connect(new InetSocketAddress(address, port), 10000);
            OutputStream out = remote.getOutputStream();
            if (connect) {
                client.getOutputStream().write("HTTP/1.1 200 Connection Established\r\n\r\n".getBytes("ISO-8859-1"));
            } else {
                String path = uri.getRawPath();
                if (path == null || path.isEmpty()) path = "/";
                if (uri.getRawQuery() != null) path += "?" + uri.getRawQuery();
                out.write((parts[0] + " " + path + " " + parts[2] + "\r\n" + headers + "Connection: close\r\n\r\n").getBytes("ISO-8859-1"));
            }
            final Socket target = remote;
            Thread reply = new Thread(() -> copyQuiet(target, client));
            reply.start();
            copy(client, target);
            reply.join(30000);
        } catch (Exception ignored) {
        } finally {
            close(client);
            close(remote);
        }
    }

    private void copy(Socket from, Socket to) throws IOException {
        byte[] buffer = new byte[8192];
        InputStream in = from.getInputStream();
        OutputStream out = to.getOutputStream();
        int n;
        while ((n = in.read(buffer)) != -1) { out.write(buffer, 0, n); out.flush(); }
    }

    private void copyQuiet(Socket from, Socket to) {
        try { copy(from, to); } catch (IOException ignored) { }
    }

    private void close(Socket s) {
        if (s != null) try { s.close(); } catch (IOException ignored) { }
    }

    String recentClients() { return " proxy active"; }

    void stop() {
        try { if (server != null) server.close(); } catch (IOException ignored) { }
        server = null;
        pool.shutdownNow();
    }
}