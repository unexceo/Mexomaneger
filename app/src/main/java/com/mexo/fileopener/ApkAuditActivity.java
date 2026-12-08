package com.mexo.fileopener;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.pm.ActivityInfo;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.content.pm.ProviderInfo;
import android.content.pm.ServiceInfo;
import android.content.pm.Signature;
import android.graphics.Color;
import android.os.Bundle;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.io.File;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.Enumeration;
import java.util.List;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

/** APK Privacy Audit - info, permissions (dangerous marked), components,
 *  DEX files, native libs, signature, and packer/protection detection. */
public class ApkAuditActivity extends Activity {

    private File apk;
    private TextView tv;

    private static final String[][] PACKERS = {
        {"libjiagu", "Jiagu (360)"}, {"libjiagu_art", "Jiagu (360)"},
        {"libDexHelper", "Bangcle / SecShell"}, {"libsecexe", "Bangcle / SecShell"},
        {"libprotect", "DexProtector"}, {"dexprotect", "DexProtector"},
        {"libshell", "Tencent Legu"}, {"libtup", "Tencent Legu"}, {"libtosprotection", "Tencent Legu"},
        {"libexecmain", "Ijiami"}, {"ijiami", "Ijiami"},
        {"libbaiduprotect", "Baidu Protect"}, {"baiduprotect", "Baidu Protect"},
        {"libnqshield", "NQ Shield"}, {"libkwscmm", "Arxan / DexGuard"}, {"libtos", "Tencent"},
        {"libapktool", "Unknown protector"}, {"libmobisec", "Mobisec"},
    };

    private static boolean isDangerous(String perm) {
        return perm.contains("SMS") || perm.contains("LOCATION") || perm.contains("CAMERA")
            || perm.contains("RECORD_AUDIO") || perm.contains("CONTACTS") || perm.contains("CALL_LOG")
            || perm.contains("CALENDAR") || perm.contains("BODY_SENSORS") || perm.contains("STORAGE")
            || perm.contains("PHONE") || perm.contains("INSTALL_PACKAGES") || perm.contains("DELETE_PACKAGES")
            || perm.contains("SYSTEM_ALERT_WINDOW") || perm.contains("REQUEST_INSTALL")
            || perm.contains("BIND_ACCESSIBILITY") || perm.contains("BIND_DEVICE_ADMIN");
    }

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        apk = new File(getIntent().getStringExtra("path"));

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(Color.parseColor("#121212"));

        TextView title = new TextView(this);
        title.setText("🛡 APK Audit: " + apk.getName());
        title.setTextColor(Color.WHITE);
        title.setTextSize(16);
        title.setPadding(24, 26, 24, 8);
        root.addView(title);

        Button manifestBtn = new Button(this);
        manifestBtn.setText("📄 View AndroidManifest.xml (decoded)");
        manifestBtn.setOnClickListener(v -> showManifest());
        root.addView(manifestBtn);

        ScrollView sv = new ScrollView(this);
        tv = new TextView(this);
        tv.setTextColor(Color.parseColor("#E0E0E0"));
        tv.setTextSize(13);
        tv.setPadding(24, 12, 24, 24);
        tv.setText("Auditing...");
        sv.addView(tv);
        root.addView(sv, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1));
        setContentView(root);

        new Thread(this::audit).start();
    }

    private void audit() {
        StringBuilder sb = new StringBuilder();
        PackageManager pm = getPackageManager();
        try {
            int flags = PackageManager.GET_PERMISSIONS | PackageManager.GET_ACTIVITIES
                    | PackageManager.GET_SERVICES | PackageManager.GET_RECEIVERS
                    | PackageManager.GET_PROVIDERS | PackageManager.GET_SIGNATURES
                    | PackageManager.GET_META_DATA;
            PackageInfo pi = pm.getPackageArchiveInfo(apk.getAbsolutePath(), flags);
            if (pi == null) { setText("Could not parse this APK."); return; }
            sb.append("App: ").append(pi.applicationInfo != null ? pm.getApplicationLabel(pi.applicationInfo) : "?").append('\n');
            sb.append("Package: ").append(pi.packageName).append('\n');
            sb.append("Version: ").append(pi.versionName).append(" (").append(pi.getLongVersionCode()).append(")\n");
            if (pi.applicationInfo != null) {
                sb.append("Min SDK: ").append(pi.applicationInfo.minSdkVersion)
                  .append("  Target SDK: ").append(pi.applicationInfo.targetSdkVersion).append('\n');
            }
            sb.append("APK size: ").append(FileUtil.sizeStr(apk.length())).append("\n\n");

            // Signature
            sb.append("— SIGNATURE —\n");
            if (pi.signatures != null && pi.signatures.length > 0) {
                for (Signature sig : pi.signatures) {
                    byte[] cert = sig.toByteArray();
                    sb.append("SHA-1: ").append(digest(cert, "SHA-1")).append('\n');
                    sb.append("MD5: ").append(digest(cert, "MD5")).append('\n');
                }
            } else sb.append("(not readable)\n");

            // Permissions
            sb.append("\n— PERMISSIONS (").append(pi.requestedPermissions != null ? pi.requestedPermissions.length : 0).append(") —\n");
            int danger = 0;
            if (pi.requestedPermissions != null) for (String p : pi.requestedPermissions) {
                boolean d = isDangerous(p);
                if (d) danger++;
                sb.append(d ? "⚠ " : "• ").append(p.replace("android.permission.", "")).append('\n');
            }
            sb.append("Sensitive permissions: ").append(danger).append("\n");

            // Components
            sb.append("\n— COMPONENTS —\n");
            sb.append("Activities: ").append(pi.activities != null ? pi.activities.length : 0).append('\n');
            sb.append("Services: ").append(pi.services != null ? pi.services.length : 0).append('\n');
            sb.append("Receivers: ").append(pi.receivers != null ? pi.receivers.length : 0).append('\n');
            sb.append("Providers: ").append(pi.providers != null ? pi.providers.length : 0).append('\n');
            if (pi.activities != null) {
                int exported = 0;
                for (ActivityInfo a : pi.activities) if (a.exported) exported++;
                sb.append("Exported activities: ").append(exported).append('\n');
            }
        } catch (Exception e) {
            sb.append("Package info error: ").append(e.getMessage()).append('\n');
        }

        // ZIP-level: dex, libs, packer
        try (ZipFile zf = new ZipFile(apk)) {
            List<String> dex = new ArrayList<>();
            List<String> libs = new ArrayList<>();
            List<String> detections = new ArrayList<>();
            Enumeration<? extends ZipEntry> en = zf.entries();
            while (en.hasMoreElements()) {
                ZipEntry ze = en.nextElement();
                String n = ze.getName();
                if (n.matches("classes\\d*\\.dex")) dex.add(n + " (" + FileUtil.sizeStr(ze.getSize()) + ")");
                if (n.startsWith("lib/") && n.endsWith(".so")) libs.add(n);
                String low = n.toLowerCase();
                for (String[] pk : PACKERS) {
                    if (low.contains(pk[0].toLowerCase())) {
                        String det = "🛡 Protection detected: " + pk[1] + "  (" + n + ")";
                        if (!detections.contains(det)) detections.add(det);
                    }
                }
            }
            sb.append("\n— DEX FILES (").append(dex.size()).append(") —\n");
            for (String d : dex) sb.append("• ").append(d).append('\n');
            sb.append("\n— NATIVE LIBS (").append(libs.size()).append(") —\n");
            for (String l : libs) sb.append("• ").append(l).append('\n');
            sb.append("\n— PROTECTION —\n");
            if (detections.isEmpty()) sb.append("No known packer/protector found.\n");
            else for (String d : detections) sb.append(d).append('\n');
        } catch (Exception e) {
            sb.append("\nZIP read error: ").append(e.getMessage());
        }
        setText(sb.toString());
    }

    private void setText(String t) { runOnUiThread(() -> tv.setText(t)); }

    private String digest(byte[] data, String algo) {
        try {
            byte[] d = MessageDigest.getInstance(algo).digest(data);
            StringBuilder sb = new StringBuilder();
            for (int i = 0; i < d.length; i++) {
                if (i > 0) sb.append(':');
                sb.append(String.format("%02X", d[i]));
            }
            return sb.toString();
        } catch (Exception e) { return "?"; }
    }

    private void showManifest() {
        Toast.makeText(this, "Decoding manifest...", Toast.LENGTH_SHORT).show();
        new Thread(() -> {
            String xml;
            try { xml = AxmlUtil.decodeManifestFromApk(apk); }
            catch (Exception e) { xml = "Decode failed: " + e.getMessage(); }
            final String x = xml;
            runOnUiThread(() -> {
                TextView t = new TextView(this);
                t.setText(x);
                t.setTextSize(11);
                t.setPadding(30, 20, 30, 20);
                ScrollView sv = new ScrollView(this);
                sv.addView(t);
                new AlertDialog.Builder(this).setTitle("AndroidManifest.xml (decoded, beta)")
                    .setView(sv).setPositiveButton("Close", null).show();
            });
        }).start();
    }
}
