package com.spoon579.bloodroyale;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayDeque;
import java.util.Arrays;
import java.util.HashMap;
import java.util.Map;
import java.util.TreeMap;

/**
 * Passes messages between the phones and the table page, which runs the game.
 * It knows no rules: it holds the latest view for each phone and the saved game.
 */
final class Hub {

    private static final int MAX_WAITING = 500;

    private final File file;
    private final Map<String, String> views = new HashMap<>();
    /** How many pages each phone has open. Those with any are online. */
    private final Map<String, Integer> open = new TreeMap<>();
    private final ArrayDeque<String> inbox = new ArrayDeque<>();
    private String url = "", pages = "", state = "";
    /** Goes up whenever a table page connects, so an older one knows to stop. */
    private int table;
    private boolean tableOpen;
    private boolean unsaved;

    Hub(File file) {
        this.file = file;
        if (file == null || !file.exists()) return;
        try (InputStream in = new FileInputStream(file)) {
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            byte[] buffer = new byte[8192];
            for (int n = in.read(buffer); n >= 0; n = in.read(buffer)) out.write(buffer, 0, n);
            state = new String(out.toByteArray(), StandardCharsets.UTF_8);
        } catch (IOException e) {
            state = "";
        }
    }

    synchronized void setPages(String pages) {
        this.pages = pages;
    }

    synchronized void setUrl(String url) {
        if (url.equals(this.url)) return;
        this.url = url;
        push("{\"url\":" + quote(url) + "}");
    }

    // ---- Phones ----

    synchronized void opened(String token) {
        Integer n = open.get(token);
        open.put(token, n == null ? 1 : n + 1);
        if (n == null) presence();
    }

    synchronized void closed(String token) {
        Integer n = open.get(token);
        if (n == null) return;
        if (n > 1) {
            open.put(token, n - 1);
        } else {
            open.remove(token);
            presence();
        }
    }

    private String online() {
        StringBuilder sb = new StringBuilder("[");
        for (String t : open.keySet()) sb.append(sb.length() > 1 ? "," : "").append(quote(t));
        return sb.append(']').toString();
    }

    private void presence() {
        push("{\"on\":" + online() + "}");
    }

    /** What a phone should be showing now. */
    private String view(String token) {
        String v = views.get(token);
        if (v == null) v = views.get("guest");
        return "{\"pages\":" + quote(pages) + ",\"table\":" + tableOpen + ",\"view\":" + (v == null ? "null" : v) + "}";
    }

    /** Waits until that differs from what was last sent, or the time is up. */
    synchronized String awaitView(String token, String have, long millis) throws InterruptedException {
        long end = System.currentTimeMillis() + millis;
        String now = view(token);
        while (now.equals(have)) {
            long left = end - System.currentTimeMillis();
            if (left <= 0) break;
            wait(left);
            now = view(token);
        }
        return now;
    }

    synchronized boolean act(String token, String message) {
        if (!tableOpen) return false;
        push("{\"token\":" + quote(token) + ",\"m\":" + quote(message) + "}");
        return true;
    }

    // ---- The table page ----

    private void push(String message) {
        if (!tableOpen) return;
        if (inbox.size() < MAX_WAITING) inbox.add(message);
        notifyAll();
    }

    synchronized int openTable() {
        table++;
        tableOpen = true;
        inbox.clear();
        inbox.add("{\"url\":" + quote(url) + ",\"on\":" + online() + "}");
        notifyAll();
        return table;
    }

    synchronized void closeTable(int id) {
        if (id != table) return;
        tableOpen = false;
        notifyAll();
    }

    /** The next message for the table, "" if none came in time, or null if another table took over. */
    synchronized String awaitMessage(int id, long millis) throws InterruptedException {
        if (id == table && inbox.isEmpty()) wait(millis);
        if (id != table) return null;
        String m = inbox.poll();
        return m == null ? "" : m;
    }

    synchronized void publish(Map<String, String> in) {
        for (Map.Entry<String, String> e : in.entrySet()) {
            if (e.getKey().equals("state")) {
                state = e.getValue();
                unsaved = true;
            } else if (!e.getKey().equals("seats")) {
                views.put(e.getKey(), e.getValue());
            }
        }
        // Phones that no longer have a seat go back to the page for choosing one.
        if (in.get("seats") != null) views.keySet().retainAll(Arrays.asList(in.get("seats").split(",")));
        notifyAll();
    }

    synchronized String state() {
        return state;
    }

    void save() {
        String s;
        synchronized (this) {
            if (file == null || !unsaved) return;
            unsaved = false;
            s = state;
        }
        File temp = new File(file.getPath() + ".new");
        try {
            try (FileOutputStream out = new FileOutputStream(temp)) {
                out.write(s.getBytes(StandardCharsets.UTF_8));
            }
            if (!temp.renameTo(file)) throw new IOException("rename failed");
        } catch (IOException e) {
            synchronized (this) {
                unsaved = true;        // try again shortly
            }
        }
    }

    static String quote(String s) {
        StringBuilder sb = new StringBuilder("\"");
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (c == '"' || c == '\\') sb.append('\\').append(c);
            else if (c < ' ' || c == 0x2028 || c == 0x2029) sb.append(String.format("\\u%04x", (int) c));
            else sb.append(c);
        }
        return sb.append('"').toString();
    }
}
