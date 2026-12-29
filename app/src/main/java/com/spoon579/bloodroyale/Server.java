package com.spoon579.bloodroyale;

import java.io.BufferedInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.zip.CRC32;

/**
 * The web server on the tablet. Phones load their page from here, then keep
 * /events open to be told about every change. The table page runs the game and
 * talks to /inbox and /publish, which only the tablet itself may use.
 */
public final class Server {

    /** Where the pages come from: the app's assets, or a folder when testing. */
    public interface Files {
        InputStream open(String name) throws IOException;
    }

    private static final int MAX_LINE = 8192, MAX_BODY = 32768, MAX_TABLE_BODY = 16 << 20;

    private final Hub hub;
    private final Files files;
    private final ExecutorService pool = Executors.newCachedThreadPool(r -> {
        Thread t = new Thread(r, "web");
        t.setDaemon(true);
        return t;
    });
    private ServerSocket socket;
    private volatile boolean running;

    public Server(java.io.File save, Files files) {
        this.hub = new Hub(save);
        this.files = files;
    }

    public void start(int port) throws IOException {
        socket = new ServerSocket();
        socket.setReuseAddress(true);
        socket.bind(new InetSocketAddress(port));
        running = true;
        hub.setPages(fingerprint());
        pool.execute(this::accept);
        pool.execute(this::clock);
    }

    public void stop() {
        running = false;
        try {
            if (socket != null) socket.close();
        } catch (IOException ignored) {
        }
        pool.shutdownNow();
        hub.save();
    }

    public void save() {
        hub.save();
    }

    /** The address phones should use, shown as a QR code. */
    public void setUrl(String url) {
        hub.setUrl(url);
    }

    private String fingerprint() {
        CRC32 sum = new CRC32();
        for (String name : new String[]{"phone.html", "ui.js", "common.css"}) {
            try {
                sum.update(read(name));
            } catch (IOException ignored) {
            }
        }
        return Long.toHexString(sum.getValue());
    }

    private void accept() {
        while (running) {
            try {
                Socket s = socket.accept();
                pool.execute(() -> handle(s));
            } catch (IOException | RuntimeException e) {
                if (!running) return;
            }
        }
    }

    private void clock() {
        while (running) {
            try {
                Thread.sleep(1500);
            } catch (InterruptedException e) {
                return;
            }
            hub.save();
        }
    }

    private void handle(Socket s) {
        try (Socket c = s) {
            c.setSoTimeout(10000);
            c.setTcpNoDelay(true);
            InputStream in = new BufferedInputStream(c.getInputStream());
            OutputStream out = c.getOutputStream();
            String request = line(in);
            if (request == null) return;
            String[] parts = request.split(" ");
            if (parts.length < 2) return;
            int length = 0;
            for (String h = line(in); h != null && !h.isEmpty(); h = line(in)) {
                if (h.toLowerCase(java.util.Locale.ROOT).startsWith("content-length:")) {
                    length = Integer.parseInt(h.substring(15).trim());
                }
            }
            int q = parts[1].indexOf('?');
            String path = q < 0 ? parts[1] : parts[1].substring(0, q);
            if (parts[0].equals("GET")) {
                boolean local = c.getInetAddress().isLoopbackAddress();
                if (path.equals("/events")) {
                    events(out, token(form(q < 0 ? "" : parts[1].substring(q + 1))));
                } else if (path.equals("/inbox") && local) {
                    inbox(out);
                } else if (path.equals("/state") && local) {
                    send(out, "200 OK", "application/json", bytes(hub.state()));
                } else if (path.equals("/table") && !local) {
                    send(out, "403 Forbidden", "text/plain", bytes("The table only opens on the device running the game. Use /watch for a second screen."));
                } else {
                    file(out, path);
                }
            } else if (parts[0].equals("POST") && length >= 0 && length <= (c.getInetAddress().isLoopbackAddress() ? MAX_TABLE_BODY : MAX_BODY)) {
                byte[] body = new byte[length];
                int got = 0;
                while (got < length) {
                    int n = in.read(body, got, length - got);
                    if (n < 0) return;
                    got += n;
                }
                post(out, path, form(new String(body, StandardCharsets.UTF_8)), c.getInetAddress().isLoopbackAddress());
            } else {
                send(out, "400 Bad Request", "text/plain", new byte[0]);
            }
        } catch (IOException | RuntimeException e) {
            // The phone went away or sent rubbish. Nothing to do.
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    private static String line(InputStream in) throws IOException {
        StringBuilder sb = new StringBuilder();
        for (int c = in.read(); c != '\n'; c = in.read()) {
            if (c < 0) return sb.length() == 0 ? null : sb.toString();
            if (c != '\r') sb.append((char) c);
            if (sb.length() > MAX_LINE) throw new IOException("line too long");
        }
        return sb.toString();
    }

    private static Map<String, String> form(String body) throws IOException {
        Map<String, String> out = new HashMap<>();
        for (String pair : body.split("&")) {
            int eq = pair.indexOf('=');
            if (eq > 0) {
                out.put(URLDecoder.decode(pair.substring(0, eq), "UTF-8"),
                        URLDecoder.decode(pair.substring(eq + 1), "UTF-8"));
            }
        }
        return out;
    }

    /** A phone's own secret. Names the table uses for itself are refused. */
    private static String token(Map<String, String> in) {
        String t = in.get("token");
        if (t != null && t.equals("watch")) return t;
        return t != null && t.matches("p[a-z0-9]{12,40}") ? t : "guest";
    }

    private void post(OutputStream out, String path, Map<String, String> in, boolean local) throws IOException {
        if (path.equals("/act") && in.get("m") != null) {
            boolean ok = token(in).startsWith("p") && hub.act(token(in), in.get("m"));
            send(out, "200 OK", "application/json", bytes("{\"ok\":" + ok + "}"));
        } else if (path.equals("/publish") && local) {
            hub.publish(in);
            send(out, "200 OK", "application/json", bytes("{\"ok\":true}"));
        } else {
            send(out, "404 Not Found", "text/plain", new byte[0]);
        }
    }

    private static final String STREAM = "HTTP/1.1 200 OK\r\nContent-Type: text/event-stream\r\n"
            + "Cache-Control: no-store\r\nConnection: close\r\n\r\nretry: 1000\n\n";

    /** Sends a phone its view, then a new one every time it changes. */
    private void events(OutputStream out, String token) throws IOException, InterruptedException {
        boolean known = token.startsWith("p");
        if (known) hub.opened(token);
        try {
            out.write(bytes(STREAM));
            String sent = "";
            while (running) {
                String now = hub.awaitView(token, sent, 4000);
                out.write(bytes(now.equals(sent) ? ":\n\n" : "data: " + now + "\n\n"));
                out.flush();
                sent = now;
            }
        } finally {
            if (known) hub.closed(token);
        }
    }

    /** Sends the table page everything the phones do, in order. */
    private void inbox(OutputStream out) throws IOException, InterruptedException {
        int id = hub.openTable();
        try {
            out.write(bytes(STREAM));
            while (running) {
                String m = hub.awaitMessage(id, 4000);
                out.write(bytes(m == null ? "event: replaced\ndata: 1\n\n" : m.isEmpty() ? ":\n\n" : "data: " + m + "\n\n"));
                out.flush();
                if (m == null) return;
            }
        } finally {
            hub.closeTable(id);
        }
    }

    private void file(OutputStream out, String path) throws IOException {
        String name = path.equals("/") ? "phone.html" : path.equals("/table") ? "table.html" : path.equals("/watch") ? "watch.html" : path.substring(1);
        if (name.equals("table.html") && !path.equals("/table")) name = "";
        if (!name.matches("[a-z0-9-]+\\.(html|css|js|woff2)")) {
            send(out, "404 Not Found", "text/plain", bytes("Not found"));
            return;
        }
        byte[] data;
        try {
            data = read(name);
        } catch (IOException e) {
            send(out, "404 Not Found", "text/plain", bytes("Not found"));
            return;
        }
        String type = name.endsWith(".html") ? "text/html; charset=utf-8"
                : name.endsWith(".css") ? "text/css; charset=utf-8"
                : name.endsWith(".js") ? "text/javascript; charset=utf-8" : "font/woff2";
        send(out, "200 OK", type, data);
    }

    private byte[] read(String name) throws IOException {
        ByteArrayOutputStream data = new ByteArrayOutputStream();
        try (InputStream in = files.open(name)) {
            byte[] buffer = new byte[8192];
            for (int n = in.read(buffer); n >= 0; n = in.read(buffer)) data.write(buffer, 0, n);
        }
        return data.toByteArray();
    }

    private static void send(OutputStream out, String status, String type, byte[] body) throws IOException {
        out.write(bytes("HTTP/1.1 " + status + "\r\nContent-Type: " + type + "\r\nContent-Length: "
                + body.length + "\r\nCache-Control: no-cache\r\nConnection: close\r\n\r\n"));
        out.write(body);
        out.flush();
    }

    private static byte[] bytes(String s) {
        return s.getBytes(StandardCharsets.UTF_8);
    }
}
