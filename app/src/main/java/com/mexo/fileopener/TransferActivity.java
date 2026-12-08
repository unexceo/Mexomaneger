package com.mexo.fileopener;

import android.app.Activity;
import android.graphics.Color;
import android.os.Bundle;
import android.os.Environment;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileInputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.Inet4Address;
import java.net.InetAddress;
import java.net.NetworkInterface;
import java.net.ServerSocket;
import java.net.Socket;
import java.net.URLDecoder;
import java.util.Enumeration;

/** Quick Transfer / Remote Manager / MCP service -
 *  a small local WiFi web server for the shared folder.
 *  Browser: list + download files. API: GET /api/list returns JSON.
 *  Anyone on the same WiFi can open the link while the server is ON. */
public class TransferActivity extends Activity {

    private ServerSocket server;
    private Thread serverThread;
    private volatile boolean running = false;
    private TextView status, urlTv;
    private File shared;
    private int port = 8080;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        String p = getIntent().getStringExtra("path");
        shared = (p != null && new File(p).isDirectory()) ? new File(p)
                : Environment.getExternalStorageDirectory();

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(Color.parseColor("#121212"));
        root.setPadding(28, 30, 28, 20);

        TextView title = new TextView(this);
        title.setText("📡 Quick Transfer / Remote");
        title.setTextColor(Color.WHITE);
        title.setTextSize(19);
        root.addView(title);

        TextView info = new TextView(this);
        info.setTextColor(Color.parseColor("#AAAAAA"));
        info.setTextSize(13);
        info.setPadding(0, 14, 0, 14);
        info.setText("Shared folder: " + shared.getAbsolutePath()
                + "\n\nStart the server, then open the link below in any browser on the SAME WiFi - files can be viewed and downloaded there."
                + "\n\nMCP / API: add /api/list at the end of the link to get the file list as JSON."
                + "\nWarning: while ON, anyone on this WiFi can download from this folder. Stop it when done.");
        root.addView(info);

        status = new TextView(this);
        status.setText("Server: OFF");
        status.setTextColor(Color.parseColor("#FFAB91"));
        status.setTextSize(15);
        root.addView(status);

        urlTv = new TextView(this);
        urlTv.setTextColor(Color.parseColor("#90CAF9"));
        urlTv.setTextSize(16);
        urlTv.setPadding(0, 10, 0, 20);
        root.addView(urlTv);

        Button toggle = new Button(this);
        toggle.setText("Start / Stop Server");
        toggle.setOnClickListener(v -> { if (running) stopServer(); else startServer(); });
        root.addView(toggle, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        setContentView(root);
    }

    private String wifiIp() {
        try {
            Enumeration<NetworkInterface> nis = NetworkInterface.getNetworkInterfaces();
            while (nis.hasMoreElements()) {
                NetworkInterface ni = nis.nextElement();
                if (!ni.isUp() || ni.isLoopback()) continue;
                Enumeration<InetAddress> addrs = ni.getInetAddresses();
                while (addrs.hasMoreElements()) {
                    InetAddress a = addrs.nextElement();
                    if (a instanceof Inet4Address && a.isSiteLocalAddress()) return a.getHostAddress();
                }
            }
        } catch (Exception ignored) {}
        return null;
    }

    private void startServer() {
        new Thread(() -> {
            try {
                try { server = new ServerSocket(port); }
                catch (Exception e) { port = 8888; server = new ServerSocket(port); }
                running = true;
                String ip = wifiIp();
                runOnUiThread(() -> {
                    status.setText("Server: ON");
                    status.setTextColor(Color.parseColor("#A5D6A7"));
                    urlTv.setText(ip != null ? "http://" + ip + ":" + port : "No WiFi IP found - connect to WiFi first");
                });
                while (running) {
                    try {
                        Socket s = server.accept();
                        new Thread(() -> handle(s)).start();
                    } catch (Exception e) { break; }
                }
            } catch (Exception e) {
                runOnUiThread(() -> Toast.makeText(this, "Server failed: " + e.getMessage(), Toast.LENGTH_LONG).show());
            }
        }).start();
    }

    private void stopServer() {
        running = false;
        try { if (server != null) server.close(); } catch (Exception ignored) {}
        status.setText("Server: OFF");
        status.setTextColor(Color.parseColor("#FFAB91"));
        urlTv.setText("");
    }

    private void handle(Socket s) {
        try (Socket sock = s;
             BufferedReader br = new BufferedReader(new InputStreamReader(sock.getInputStream()));
             OutputStream os = sock.getOutputStream()) {
            String line = br.readLine();
            if (line == null) return;
            String[] parts = line.split(" ");
            String target = parts.length > 1 ? parts[1] : "/";
            // baaki headers khaali hone tak padho
            while ((line = br.readLine()) != null && !line.isEmpty()) {}

            if (target.startsWith("/api/list")) {
                StringBuilder json = new StringBuilder("{\"folder\":\"" + esc(shared.getName()) + "\",\"files\":[");
                File[] kids = shared.listFiles();
                boolean first = true;
                if (kids != null) for (File k : kids) {
                    if (!first) json.append(',');
                    first = false;
                    json.append("{\"name\":\"").append(esc(k.getName())).append("\",\"dir\":").append(k.isDirectory())
                        .append(",\"size\":").append(k.isDirectory() ? 0 : k.length()).append('}');
                }
                json.append("]}");
                byte[] body = json.toString().getBytes("UTF-8");
                os.write(("HTTP/1.1 200 OK\r\nContent-Type: application/json\r\nContent-Length: " + body.length + "\r\n\r\n").getBytes("UTF-8"));
                os.write(body);
                return;
            }
            if (target.startsWith("/file/")) {
                String rel = URLDecoder.decode(target.substring(6), "UTF-8");
                File f = FileUtil.safeChild(shared, rel);
                if (!f.isFile()) { sendText(os, 404, "Not found"); return; }
                String mime = FileUtil.mimeOf(f);
                os.write(("HTTP/1.1 200 OK\r\nContent-Type: " + mime + "\r\nContent-Length: " + f.length()
                        + "\r\nContent-Disposition: attachment; filename=\"" + f.getName() + "\"\r\n\r\n").getBytes("UTF-8"));
                try (FileInputStream fis = new FileInputStream(f)) {
                    byte[] buf = new byte[64 * 1024]; int n;
                    while ((n = fis.read(buf)) > 0) os.write(buf, 0, n);
                }
                return;
            }
            // Home page - file list
            StringBuilder html = new StringBuilder("<html><head><meta charset='utf-8'><title>Mexo File Opener</title></head><body style='font-family:sans-serif;background:#121212;color:#eee'>");
            html.append("<h2>📂 ").append(esc(shared.getName())).append("</h2><ul>");
            File[] kids = shared.listFiles();
            if (kids != null) {
                java.util.Arrays.sort(kids, (x, y) -> x.getName().compareToIgnoreCase(y.getName()));
                for (File k : kids) {
                    if (k.isDirectory()) html.append("<li>📁 ").append(esc(k.getName())).append("</li>");
                    else html.append("<li>📄 <a style='color:#90CAF9' href='/file/").append(java.net.URLEncoder.encode(k.getName(), "UTF-8"))
                            .append("'>").append(esc(k.getName())).append("</a> (").append(FileUtil.sizeStr(k.length())).append(")</li>");
                }
            }
            html.append("</ul><p>Mexo File Opener - Quick Transfer</p></body></html>");
            byte[] body = html.toString().getBytes("UTF-8");
            os.write(("HTTP/1.1 200 OK\r\nContent-Type: text/html; charset=utf-8\r\nContent-Length: " + body.length + "\r\n\r\n").getBytes("UTF-8"));
            os.write(body);
        } catch (Exception ignored) {}
    }

    private void sendText(OutputStream os, int code, String msg) throws Exception {
        byte[] body = msg.getBytes("UTF-8");
        os.write(("HTTP/1.1 " + code + " X\r\nContent-Type: text/plain\r\nContent-Length: " + body.length + "\r\n\r\n").getBytes("UTF-8"));
        os.write(body);
    }

    private String esc(String s) {
        return s.replace("&", "&amp;").replace("<", "&lt;").replace("\"", "'");
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        stopServerQuiet();
    }

    private void stopServerQuiet() {
        running = false;
        try { if (server != null) server.close(); } catch (Exception ignored) {}
    }
}
