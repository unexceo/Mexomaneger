package com.mexo.fileopener;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.graphics.drawable.Drawable;
import android.net.Uri;
import android.os.Bundle;
import android.os.Environment;
import android.provider.Settings;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.View;
import android.view.ViewGroup;
import android.widget.BaseAdapter;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.TextView;
import android.widget.Toast;

import java.io.File;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** Installed Apps - list, open, extract APK, share APK, uninstall. */
public class AppsActivity extends Activity {

    private final List<ApplicationInfo> all = new ArrayList<>();
    private final List<ApplicationInfo> shown = new ArrayList<>();
    private AppsAdapter adapter;
    private PackageManager pm;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        pm = getPackageManager();

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(Color.parseColor("#121212"));

        TextView title = new TextView(this);
        title.setText("📱 Installed Apps");
        title.setTextColor(Color.WHITE);
        title.setTextSize(18);
        title.setPadding(24, 26, 24, 8);
        root.addView(title);

        EditText search = new EditText(this);
        search.setHint("Search apps...");
        search.setHintTextColor(Color.parseColor("#777777"));
        search.setTextColor(Color.WHITE);
        search.setSingleLine(true);
        search.setPadding(24, 10, 24, 10);
        search.addTextChangedListener(new TextWatcher() {
            public void beforeTextChanged(CharSequence s, int a, int c, int d) {}
            public void onTextChanged(CharSequence s, int a, int c, int d) { filter(s.toString()); }
            public void afterTextChanged(Editable s) {}
        });
        root.addView(search);

        ListView list = new ListView(this);
        adapter = new AppsAdapter();
        list.setAdapter(adapter);
        list.setOnItemClickListener((p, v, pos, id) -> appMenu(shown.get(pos)));
        root.addView(list, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1));
        setContentView(root);

        new Thread(() -> {
            List<ApplicationInfo> apps = pm.getInstalledApplications(0);
            Collections.sort(apps, (x, y) -> pm.getApplicationLabel(x).toString()
                    .compareToIgnoreCase(pm.getApplicationLabel(y).toString()));
            runOnUiThread(() -> { all.clear(); all.addAll(apps); filter(""); });
        }).start();
    }

    private void filter(String q) {
        shown.clear();
        String query = q.trim().toLowerCase();
        for (ApplicationInfo a : all) {
            if (query.isEmpty() || pm.getApplicationLabel(a).toString().toLowerCase().contains(query)
                    || a.packageName.toLowerCase().contains(query)) shown.add(a);
        }
        adapter.notifyDataSetChanged();
    }

    private void appMenu(ApplicationInfo a) {
        String label = pm.getApplicationLabel(a).toString();
        String[] opts = {"▶ Open app", "📦 Extract APK", "↗ Share APK", "ℹ App settings", "🗑 Uninstall"};
        new AlertDialog.Builder(this).setTitle(label + "\n" + a.packageName)
            .setItems(opts, (d, w) -> {
                if (w == 0) {
                    Intent i = pm.getLaunchIntentForPackage(a.packageName);
                    if (i != null) startActivity(i);
                    else Toast.makeText(this, "This app cannot be opened directly", Toast.LENGTH_SHORT).show();
                } else if (w == 1) extractApk(a, label);
                else if (w == 2) FileUtil.share(this, new File(a.sourceDir));
                else if (w == 3) {
                    Intent i = new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS);
                    i.setData(Uri.parse("package:" + a.packageName));
                    startActivity(i);
                } else if (w == 4) {
                    Intent i = new Intent(Intent.ACTION_DELETE);
                    i.setData(Uri.parse("package:" + a.packageName));
                    startActivity(i);
                }
            }).show();
    }

    private void extractApk(ApplicationInfo a, String label) {
        Toast.makeText(this, "Extracting APK...", Toast.LENGTH_SHORT).show();
        new Thread(() -> {
            String msg;
            try {
                File dir = new File(Environment.getExternalStorageDirectory(), "Download/MexoApks");
                dir.mkdirs();
                String safe = label.replaceAll("[^a-zA-Z0-9._-]", "_") + ".apk";
                File dest = new File(dir, safe);
                try (java.io.InputStream is = new java.io.FileInputStream(a.sourceDir);
                     java.io.FileOutputStream os = new java.io.FileOutputStream(dest)) {
                    byte[] buf = new byte[64 * 1024]; int n;
                    while ((n = is.read(buf)) > 0) os.write(buf, 0, n);
                }
                msg = "APK saved: " + dest.getAbsolutePath();
            } catch (Exception e) {
                msg = "Extract failed: " + e.getMessage();
            }
            final String m = msg;
            runOnUiThread(() -> Toast.makeText(this, m, Toast.LENGTH_LONG).show());
        }).start();
    }

    class AppsAdapter extends BaseAdapter {
        public int getCount() { return shown.size(); }
        public Object getItem(int i) { return shown.get(i); }
        public long getItemId(int i) { return i; }
        public View getView(int pos, View cv, ViewGroup parent) {
            LinearLayout row;
            ImageView icon;
            TextView name, sub;
            if (cv == null) {
                row = new LinearLayout(AppsActivity.this);
                row.setOrientation(LinearLayout.HORIZONTAL);
                row.setPadding(18, 12, 18, 12);
                row.setGravity(android.view.Gravity.CENTER_VERTICAL);
                icon = new ImageView(AppsActivity.this);
                icon.setTag("i");
                row.addView(icon, new LinearLayout.LayoutParams(110, 110));
                LinearLayout texts = new LinearLayout(AppsActivity.this);
                texts.setOrientation(LinearLayout.VERTICAL);
                texts.setPadding(16, 0, 0, 0);
                name = new TextView(AppsActivity.this);
                name.setTextColor(Color.WHITE); name.setTextSize(15); name.setTag("n");
                sub = new TextView(AppsActivity.this);
                sub.setTextColor(Color.parseColor("#999999")); sub.setTextSize(11); sub.setTag("s");
                texts.addView(name); texts.addView(sub);
                row.addView(texts);
            } else {
                row = (LinearLayout) cv;
                icon = (ImageView) row.findViewWithTag("i");
                LinearLayout texts = (LinearLayout) row.getChildAt(1);
                name = (TextView) texts.findViewWithTag("n");
                sub = (TextView) texts.findViewWithTag("s");
            }
            ApplicationInfo a = shown.get(pos);
            name.setText(pm.getApplicationLabel(a).toString());
            File apk = new File(a.sourceDir);
            sub.setText(a.packageName + " • " + FileUtil.sizeStr(apk.length()));
            try {
                Drawable dr = pm.getApplicationIcon(a);
                icon.setImageDrawable(dr);
            } catch (Exception ignored) { icon.setImageDrawable(null); }
            return row;
        }
    }
}
