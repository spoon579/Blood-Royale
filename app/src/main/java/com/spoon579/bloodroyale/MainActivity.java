package com.spoon579.bloodroyale;

import android.app.Activity;
import android.graphics.Color;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.View;
import android.view.WindowManager;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.Toast;

import java.io.File;
import java.io.IOException;
import java.net.Inet4Address;
import java.net.InetAddress;
import java.net.NetworkInterface;
import java.util.Collections;

/** Runs the game server on the tablet and shows the table full screen. */
public class MainActivity extends Activity {

    // Clear of the ports the Trivia and ChromeCards apps use. The next few are tried if it is taken.
    private static final int FIRST_PORT = 8110, PORTS = 5;
    private static final long ADDRESS_CHECK_MS = 5000;

    private final Handler handler = new Handler(Looper.getMainLooper());
    private WebView webView;
    private Server server;
    private int port;
    private long lastBack;

    /** Keeps the QR code right if the Wi-Fi address changes. */
    private final Runnable addressCheck = new Runnable() {
        @Override
        public void run() {
            String ip = localIp();
            server.setUrl(ip == null ? "" : "http://" + ip + ":" + port);
            handler.postDelayed(this, ADDRESS_CHECK_MS);
        }
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);

        webView = new WebView(this);
        webView.setBackgroundColor(Color.rgb(0x1c, 0x0a, 0x14));
        WebSettings settings = webView.getSettings();
        settings.setJavaScriptEnabled(true);
        webView.setWebViewClient(new WebViewClient());
        setContentView(webView);

        File save = new File(getFilesDir(), "game.json");
        for (port = FIRST_PORT; port < FIRST_PORT + PORTS && server == null; port++) {
            Server s = new Server(save, name -> getAssets().open(name));
            try {
                s.start(port);
                server = s;
                break;
            } catch (IOException e) {
                // Taken by another app; try the next one.
            }
        }
        if (server == null) {
            webView.loadData("<body style='background:%235c1238;color:white;font:24px sans-serif;padding:2em'>"
                    + "The game couldn't start. Restart the tablet and open it again.", "text/html", "utf-8");
            return;
        }
        handler.post(addressCheck);
        webView.loadUrl("http://127.0.0.1:" + port + "/table");
    }

    @Override
    public void onWindowFocusChanged(boolean focused) {
        super.onWindowFocusChanged(focused);
        if (focused) {
            webView.setSystemUiVisibility(View.SYSTEM_UI_FLAG_FULLSCREEN | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
                    | View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY | View.SYSTEM_UI_FLAG_LAYOUT_STABLE);
        }
    }

    /** Back only leaves when pressed twice, so a stray tap doesn't stop everyone's game. */
    @Override
    public void onBackPressed() {
        long now = System.currentTimeMillis();
        if (now - lastBack < 2500) {
            super.onBackPressed();
        } else {
            lastBack = now;
            Toast.makeText(this, "Press Back again to close the table", Toast.LENGTH_SHORT).show();
        }
    }

    @Override
    protected void onStop() {
        super.onStop();
        if (server != null) server.save();
    }

    @Override
    protected void onDestroy() {
        handler.removeCallbacks(addressCheck);
        if (server != null) server.stop();
        webView.destroy();
        super.onDestroy();
    }

    private static String localIp() {
        try {
            for (NetworkInterface nif : Collections.list(NetworkInterface.getNetworkInterfaces())) {
                if (!nif.isUp() || nif.isLoopback()) continue;
                for (InetAddress addr : Collections.list(nif.getInetAddresses())) {
                    if (addr instanceof Inet4Address && addr.isSiteLocalAddress()) {
                        return addr.getHostAddress();
                    }
                }
            }
        } catch (IOException ignored) {
        }
        return null;
    }
}
