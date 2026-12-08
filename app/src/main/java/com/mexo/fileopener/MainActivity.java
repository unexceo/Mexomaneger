package com.mexo.fileopener;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.database.Cursor;
import android.graphics.Color;
import android.net.Uri;
import android.os.Bundle;
import android.os.Environment;
import android.provider.OpenableColumns;
import android.provider.Settings;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.BaseAdapter;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.TextView;
import android.widget.Toast;

import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

public class MainActivity extends Activity {

    private File current;
    private ListView list;
    private FileAdapter adapter;
    private final List<File> shown = new ArrayList<>();
    private TextView pathTv;
    private EditText searchBox;
    private boolean showingRecent = false;

    // ---------- Recent ----------
    public static void addRecent(Context ctx, String path) {
        try {
            SharedPreferences sp = ctx.getSharedPreferences("recent", MODE_PRIVATE);
            String old = sp.getString("list", "");
            List<String> items = new ArrayList<>();
            items.add(path);
            if (!old.isEmpty()) {
                for (String s : old.split("\n")) {
                    if (!s.equals(path) && items.size() < 30) items.add(s);
                }
            }
            StringBuilder sb = new StringBuilder();
            for (String s : items) { if (sb.length() > 0) sb.append('\n'); sb.append(s); }
            sp.edit().putString("list", sb.toString()).apply();
        } catch (Exception ignored) {}
    }

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(Color.parseColor("#121212"));

        TextView title = new TextView(this);
        title.setText("📂 Mexo File Opener");
        title.setTextColor(Color.WHITE);
        title.setTextSize(20);
        title.setPadding(28, 32, 28, 8);
        root.addView(title);

        pathTv = new TextView(this);
        pathTv.setTextColor(Color.parseColor("#AAAAAA"));
        pathTv.setTextSize(12);
        pathTv.setPadding(28, 0, 28, 12);
        root.addView(pathTv);

        LinearLayout bar = new LinearLayout(this);
        bar.setOrientation(LinearLayout.HORIZONTAL);
        bar.setPadding(20, 4, 20, 4);

        Button upBtn = btn("⬆ Up");
        upBtn.setOnClickListener(v -> {
            if (showingRecent) { showFolder(current); return; }
            File p = current != null ? current.getParentFile() : null;
            if (p != null && p.canRead()) showFolder(p);
        });
        bar.addView(upBtn);

        Button recentBtn = btn("🕘 Recent");
        recentBtn.setOnClickListener(v -> showRecent());
        bar.addView(recentBtn);

        Button permBtn = btn("🔓 Permission");
        permBtn.setOnClickListener(v -> askPermission());
        bar.addView(permBtn);
        root.addView(bar);

        searchBox = new EditText(this);
        searchBox.setHint("Is folder me search...");
        searchBox.setHintTextColor(Color.parseColor("#888888"));
        searchBox.setTextColor(Color.WHITE);
        searchBox.setSingleLine(true);
        searchBox.setPadding(28, 16, 28, 16);
        searchBox.addTextChangedListener(new TextWatcher() {
            public void beforeTextChanged(CharSequence s, int a, int c, int d) {}
            public void onTextChanged(CharSequence s, int a, int c, int d) { applyFilter(); }
            public void afterTextChanged(Editable s) {}
        });
        root.addView(searchBox);

        list = new ListView(this);
        list.setBackgroundColor(Color.parseColor("#121212"));
        adapter = new FileAdapter();
        list.setAdapter(adapter);
        list.setOnItemClickListener((parent, view, pos, id) -> {
            File f = shown.get(pos);
            if (f.isDirectory()) showFolder(f);
            else FileUtil.open(this, f);
        });
        list.setOnItemLongClickListener((parent, view, pos, id) -> {
            File f = shown.get(pos);
            String[] opts = {"Dusri app se kholo", "Share karo", "Delete karo"};
            new AlertDialog.Builder(this).setTitle(f.getName()).setItems(opts, (d, w) -> {
                if (w == 0) FileUtil.openExternal(this, f);
                else if (w == 1) FileUtil.share(this, f);
                else if (w == 2) FileUtil.confirmDelete(this, f, () -> {
                    if (showingRecent) showRecent(); else showFolder(current);
                });
            }).show();
            return true;
        });
        root.addView(list, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1));

        setContentView(root);

        // Bahar se "Open with" aaya hai to pehle wo file kholo
        if (handleIncomingIntent()) return;

        current = Environment.getExternalStorageDirectory();
        showFolder(current);
        if (!hasAccess()) {
            Toast.makeText(this, "Files dekhne ke liye Permission dabakar All Files Access do", Toast.LENGTH_LONG).show();
        }
    }

    private Button btn(String t) {
        Button b = new Button(this);
        b.setText(t);
        b.setTextSize(13);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1);
        lp.setMargins(6, 0, 6, 0);
        b.setLayoutParams(lp);
        return b;
    }

    private boolean hasAccess() {
        if (android.os.Build.VERSION.SDK_INT >= 30) return Environment.isExternalStorageManager();
        return checkSelfPermission(android.Manifest.permission.READ_EXTERNAL_STORAGE)
                == android.content.pm.PackageManager.PERMISSION_GRANTED;
    }

    private void askPermission() {
        if (android.os.Build.VERSION.SDK_INT >= 30) {
            try {
                Intent i = new Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION);
                i.setData(Uri.parse("package:" + getPackageName()));
                startActivity(i);
            } catch (Exception e) {
                startActivity(new Intent(Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION));
            }
        } else {
            requestPermissions(new String[]{android.Manifest.permission.READ_EXTERNAL_STORAGE}, 7);
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        // Permission dekar wapas aane par list refresh
        if (current != null && !showingRecent && adapter != null && shown.isEmpty()) showFolder(current);
    }

    private void showFolder(File dir) {
        if (dir == null) return;
        showingRecent = false;
        current = dir;
        pathTv.setText(dir.getAbsolutePath());
        shown.clear();
        File[] files = dir.listFiles();
        if (files != null) {
            List<File> all = Arrays.asList(files);
            Collections.sort(all, (a, b2) -> {
                if (a.isDirectory() != b2.isDirectory()) return a.isDirectory() ? -1 : 1;
                return a.getName().compareToIgnoreCase(b2.getName());
            });
            shown.addAll(all);
        }
        applyFilter();
    }

    private void showRecent() {
        showingRecent = true;
        pathTv.setText("Recent files");
        shown.clear();
        SharedPreferences sp = getSharedPreferences("recent", MODE_PRIVATE);
        String s = sp.getString("list", "");
        if (!s.isEmpty()) {
            for (String p : s.split("\n")) {
                File f = new File(p);
                if (f.exists()) shown.add(f);
            }
        }
        adapter.notifyDataSetChanged();
        if (shown.isEmpty()) Toast.makeText(this, "Abhi koi recent file nahi hai", Toast.LENGTH_SHORT).show();
    }

    private void applyFilter() {
        // Search sirf display filter hai - asal list dobara padho
        if (showingRecent) { adapter.notifyDataSetChanged(); return; }
        String q = searchBox.getText().toString().trim().toLowerCase();
        if (q.isEmpty()) { adapter.notifyDataSetChanged(); return; }
        // filter ke liye shown ko dobara banao
        File[] files = current != null ? current.listFiles() : null;
        shown.clear();
        if (files != null) {
            List<File> all = Arrays.asList(files);
            Collections.sort(all, (a, b2) -> a.getName().compareToIgnoreCase(b2.getName()));
            for (File f : all) if (f.getName().toLowerCase().contains(q)) shown.add(f);
        }
        adapter.notifyDataSetChanged();
    }

    // ---------- Bahar se aayi file (content:// ya file://) ----------
    private boolean handleIncomingIntent() {
        Intent in = getIntent();
        if (in == null || !Intent.ACTION_VIEW.equals(in.getAction())) return false;
        Uri uri = in.getData();
        if (uri == null) return false;
        if ("file".equals(uri.getScheme()) && uri.getPath() != null) {
            FileUtil.open(this, new File(uri.getPath()));
            return true;
        }
        if ("content".equals(uri.getScheme())) {
            // content wali file ko pehle cache me copy karo (badi file = background me)
            Toast.makeText(this, "File taiyaar ho rahi hai...", Toast.LENGTH_SHORT).show();
            new Thread(() -> {
                File out = copyUriToCache(uri);
                runOnUiThread(() -> {
                    if (out != null) FileUtil.open(this, out);
                    else Toast.makeText(this, "File padh nahi paya", Toast.LENGTH_LONG).show();
                });
            }).start();
            return true;
        }
        return false;
    }

    private File copyUriToCache(Uri uri) {
        try {
            String name = "opened_file";
            try (Cursor c = getContentResolver().query(uri, null, null, null, null)) {
                if (c != null && c.moveToFirst()) {
                    int idx = c.getColumnIndex(OpenableColumns.DISPLAY_NAME);
                    if (idx >= 0) name = c.getString(idx);
                }
            } catch (Exception ignored) {}
            File dir = new File(getCacheDir(), "opened");
            dir.mkdirs();
            File out = FileUtil.safeChild(dir, name);
            if (out.getParentFile() != null) out.getParentFile().mkdirs();
            try (InputStream is = getContentResolver().openInputStream(uri);
                 FileOutputStream fos = new FileOutputStream(out)) {
                byte[] buf = new byte[64 * 1024];
                int n;
                while (is != null && (n = is.read(buf)) > 0) fos.write(buf, 0, n);
            }
            return out;
        } catch (Exception e) {
            return null;
        }
    }

    // ---------- List adapter ----------
    class FileAdapter extends BaseAdapter {
        public int getCount() { return shown.size(); }
        public Object getItem(int p) { return shown.get(p); }
        public long getItemId(int p) { return p; }
        public View getView(int p, View cv, ViewGroup parent) {
            LinearLayout row;
            TextView name, sub;
            if (cv == null) {
                row = new LinearLayout(MainActivity.this);
                row.setOrientation(LinearLayout.VERTICAL);
                row.setPadding(28, 20, 28, 20);
                name = new TextView(MainActivity.this);
                name.setTextColor(Color.WHITE);
                name.setTextSize(16);
                name.setTag("n");
                sub = new TextView(MainActivity.this);
                sub.setTextColor(Color.parseColor("#999999"));
                sub.setTextSize(12);
                sub.setTag("s");
                row.addView(name); row.addView(sub);
            } else {
                row = (LinearLayout) cv;
                name = (TextView) row.findViewWithTag("n");
                sub = (TextView) row.findViewWithTag("s");
            }
            File f = shown.get(p);
            name.setText(FileUtil.icon(f.getName(), f.isDirectory()) + "  " + f.getName());
            name.setGravity(Gravity.START);
            sub.setText(f.isDirectory() ? "Folder" : FileUtil.sizeStr(f.length()));
            return row;
        }
    }
}
