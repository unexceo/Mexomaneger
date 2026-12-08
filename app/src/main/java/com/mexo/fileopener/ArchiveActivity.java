package com.mexo.fileopener;

import android.app.Activity;
import android.app.AlertDialog;
import android.graphics.Color;
import android.os.Bundle;
import android.view.View;
import android.view.ViewGroup;
import android.widget.BaseAdapter;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.TextView;
import android.widget.Toast;

import com.github.junrar.Archive;
import com.github.junrar.rarfile.FileHeader;

import org.apache.commons.compress.archivers.sevenz.SevenZArchiveEntry;
import org.apache.commons.compress.archivers.sevenz.SevenZFile;
import org.apache.commons.compress.archivers.tar.TarArchiveEntry;
import org.apache.commons.compress.archivers.tar.TarArchiveInputStream;
import org.apache.commons.compress.compressors.bzip2.BZip2CompressorInputStream;
import org.apache.commons.compress.compressors.gzip.GzipCompressorInputStream;
import org.apache.commons.compress.compressors.xz.XZCompressorInputStream;

import java.io.BufferedInputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;
import java.util.zip.ZipInputStream;

/** ZIP / 7Z / RAR / TAR / GZ / BZ2 / XZ viewer.
 *  Pehle sirf list dikhti hai (badi file bhi tez khulti hai).
 *  Kisi entry par tap = wo ek file cache me nikal kar khul jayegi.
 *  'Sab Extract karo' = saari files cache folder me, phir wahi se kholo. */
public class ArchiveActivity extends Activity {

    static class Entry {
        String name; long size; boolean dir;
        Entry(String n, long s, boolean d) { name = n; size = s; dir = d; }
    }

    private File file;
    private final List<Entry> entries = new ArrayList<>();
    private final List<Entry> shown = new ArrayList<>();
    private String prefix = "";
    private android.widget.EditText searchBox;
    private TextView infoTv;
    private ListView list;
    private EntryAdapter adapter;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        file = new File(getIntent().getStringExtra("path"));

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(Color.parseColor("#121212"));

        TextView title = new TextView(this);
        title.setText("🗜️ " + file.getName());
        title.setTextColor(Color.WHITE);
        title.setTextSize(15);
        title.setPadding(24, 24, 24, 4);
        root.addView(title);

        infoTv = new TextView(this);
        infoTv.setTextColor(Color.parseColor("#AAAAAA"));
        infoTv.setTextSize(12);
        infoTv.setPadding(24, 0, 24, 12);
        infoTv.setText("Reading list...");
        root.addView(infoTv);

        Button all = new Button(this);
        all.setText("📂 Extract All");
        all.setOnClickListener(v -> extractAll());
        root.addView(all);

        searchBox = new android.widget.EditText(this);
        searchBox.setHint("Search inside this archive...");
        searchBox.setHintTextColor(Color.parseColor("#777777"));
        searchBox.setTextColor(Color.WHITE);
        searchBox.setSingleLine(true);
        searchBox.setPadding(24, 8, 24, 8);
        searchBox.addTextChangedListener(new android.text.TextWatcher() {
            public void beforeTextChanged(CharSequence s, int a, int c, int d) {}
            public void onTextChanged(CharSequence s, int a, int c, int d) { buildShown(); }
            public void afterTextChanged(android.text.Editable s) {}
        });
        root.addView(searchBox);

        list = new ListView(this);
        adapter = new EntryAdapter();
        list.setAdapter(adapter);
        list.setOnItemClickListener((p, v, pos, id) -> {
            Entry e = shown.get(pos);
            if (e.name.equals("..")) { goUpLevel(); return; }
            if (e.dir) { prefix = e.name; buildShown(); }
            else extractOne(e);
        });
        root.addView(list, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1));

        setContentView(root);
        new Thread(() -> {
            try {
                List<Entry> got = readList();
                runOnUiThread(() -> {
                    entries.clear(); entries.addAll(got);
                    buildShown();
                    infoTv.setText(entries.size() + " files/folders  •  Archive size: " + FileUtil.sizeStr(file.length()) + "  •  Folders open like normal folders, tap a file to open it");
                    if (entries.isEmpty()) infoTv.setText("Nothing found in this archive (it may be password-protected)");
                });
            } catch (Exception ex) {
                runOnUiThread(() -> {
                    infoTv.setText("Could not read list: " + ex.getMessage());
                    Toast.makeText(this, "Archive could not open - it may be password-protected or damaged", Toast.LENGTH_LONG).show();
                });
            }
        }).start();
    }

    private String kind() {
        String n = file.getName().toLowerCase(Locale.US);
        if (n.endsWith(".zip") || n.endsWith(".jar") || n.endsWith(".cbz") || n.endsWith(".apk")) return "zip";
        if (n.endsWith(".7z")) return "7z";
        if (n.endsWith(".rar")) return "rar";
        if (n.endsWith(".tar")) return "tar";
        if (n.endsWith(".tar.gz") || n.endsWith(".tgz")) return "tar.gz";
        if (n.endsWith(".tar.bz2")) return "tar.bz2";
        if (n.endsWith(".tar.xz")) return "tar.xz";
        if (n.endsWith(".gz")) return "gz";
        if (n.endsWith(".bz2")) return "bz2";
        if (n.endsWith(".xz")) return "xz";
        return "zip";
    }

    private List<Entry> readList() throws Exception {
        List<Entry> out = new ArrayList<>();
        switch (kind()) {
            case "zip": {
                try (ZipFile zf = new ZipFile(file)) {
                    java.util.Enumeration<? extends ZipEntry> en = zf.entries();
                    while (en.hasMoreElements()) {
                        ZipEntry ze = en.nextElement();
                        out.add(new Entry(ze.getName(), ze.getSize(), ze.isDirectory()));
                        if (out.size() > 5000) break;
                    }
                }
                break;
            }
            case "7z": {
                try (SevenZFile sz = new SevenZFile(file)) {
                    SevenZArchiveEntry en;
                    while ((en = sz.getNextEntry()) != null) {
                        out.add(new Entry(en.getName(), en.getSize(), en.isDirectory()));
                        if (out.size() > 5000) break;
                    }
                }
                break;
            }
            case "rar": {
                try (Archive ar = new Archive(file)) {
                    for (FileHeader fh : ar.getFileHeaders()) {
                        out.add(new Entry(fh.getFileName(), fh.getFullUnpackSize(), fh.isDirectory()));
                        if (out.size() > 5000) break;
                    }
                }
                break;
            }
            case "tar": case "tar.gz": case "tar.bz2": case "tar.xz": {
                try (InputStream raw = openCompressed();
                     TarArchiveInputStream tis = new TarArchiveInputStream(raw)) {
                    TarArchiveEntry en;
                    while ((en = tis.getNextEntry()) != null) {
                        out.add(new Entry(en.getName(), en.getSize(), en.isDirectory()));
                        if (out.size() > 5000) break;
                    }
                }
                break;
            }
            default: { // gz / bz2 / xz - andar ek hi file hoti hai
                String inner = file.getName();
                inner = inner.substring(0, inner.lastIndexOf('.'));
                out.add(new Entry(inner, -1, false));
            }
        }
        return out;
    }

    private InputStream openCompressed() throws Exception {
        InputStream fis = new BufferedInputStream(new FileInputStream(file));
        switch (kind()) {
            case "tar.gz": case "gz": return new GzipCompressorInputStream(fis);
            case "tar.bz2": case "bz2": return new BZip2CompressorInputStream(fis);
            case "tar.xz": case "xz": return new XZCompressorInputStream(fis);
            default: return fis;
        }
    }

    private File extractDir() {
        File d = new File(getCacheDir(), "extracted/" + file.getName().replaceAll("[^a-zA-Z0-9._-]", "_"));
        d.mkdirs();
        return d;
    }

    private void extractOne(Entry e) {
        Toast.makeText(this, "Extracting: " + e.name, Toast.LENGTH_SHORT).show();
        new Thread(() -> {
            try {
                File out = doExtract(e.name);
                runOnUiThread(() -> {
                    if (out != null && out.exists()) FileUtil.open(this, out);
                    else Toast.makeText(this, "File could not be extracted", Toast.LENGTH_LONG).show();
                });
            } catch (Exception ex) {
                runOnUiThread(() -> Toast.makeText(this, "Extract fail: " + ex.getMessage(), Toast.LENGTH_LONG).show());
            }
        }).start();
    }

    private void extractAll() {
        String[] opts = {"📂 In the same folder as the archive", "🗂 In the app cache"};
        new AlertDialog.Builder(this)
            .setTitle("Extract everything where?")
            .setItems(opts, (d, w) -> {
                final File targetDir = (w == 0)
                    ? new File(file.getParentFile(), file.getName().replaceAll("\\.[^.]+$", "") + "_extracted")
                    : extractDir();
                Toast.makeText(this, "Extracting...", Toast.LENGTH_SHORT).show();
                new Thread(() -> {
                    int ok = 0;
                    for (Entry e : entries) {
                        if (e.dir) continue;
                        try { if (doExtractTo(e.name, targetDir) != null) ok++; } catch (Exception ignored) {}
                    }
                    final int done = ok;
                    runOnUiThread(() -> {
                        Toast.makeText(this, done + " files extracted", Toast.LENGTH_LONG).show();
                        IntentLike.openFolder(this, targetDir);
                    });
                }).start();
            }).show();
    }

    private File doExtractTo(String wanted, File targetDir) throws Exception {
        // doExtract cache me nikalta hai - wahi code target ke liye dobara chalana
        // asaan raasta: pehle purana tareeka, agar target cache se alag hai to wahan copy
        File cached = doExtract(wanted);
        if (cached == null) return null;
        if (cached.getParentFile() != null && targetDir.getAbsolutePath().equals(extractDir().getAbsolutePath())) return cached;
        File out = FileUtil.safeChild(targetDir, wanted);
        if (out.getParentFile() != null) out.getParentFile().mkdirs();
        try (java.io.InputStream is = new java.io.FileInputStream(cached);
             java.io.OutputStream os = new FileOutputStream(out)) {
            byte[] buf = new byte[64 * 1024]; int n;
            while ((n = is.read(buf)) > 0) os.write(buf, 0, n);
        }
        return out;
    }

    /** Ek entry ko cache folder me nikalo, File return karo. */
    private File doExtract(String wanted) throws Exception {
        File dir = extractDir();
        File out = FileUtil.safeChild(dir, wanted);
        if (out.getParentFile() != null) out.getParentFile().mkdirs();
        switch (kind()) {
            case "zip": {
                try (ZipInputStream zis = new ZipInputStream(new BufferedInputStream(new FileInputStream(file)))) {
                    ZipEntry en;
                    while ((en = zis.getNextEntry()) != null) {
                        if (en.getName().equals(wanted) && !en.isDirectory()) {
                            copy(zis, out); return out;
                        }
                    }
                }
                break;
            }
            case "7z": {
                try (SevenZFile sz = new SevenZFile(file)) {
                    SevenZArchiveEntry en;
                    while ((en = sz.getNextEntry()) != null) {
                        if (en.getName().equals(wanted) && !en.isDirectory()) {
                            try (InputStream is = sz.getInputStream(en);
                                 OutputStream os = new FileOutputStream(out)) {
                                byte[] buf = new byte[64 * 1024]; int n;
                                while ((n = is.read(buf)) > 0) os.write(buf, 0, n);
                            }
                            return out;
                        }
                    }
                }
                break;
            }
            case "rar": {
                try (Archive ar = new Archive(file)) {
                    for (FileHeader fh : ar.getFileHeaders()) {
                        if (fh.getFileName().equals(wanted) && !fh.isDirectory()) {
                            try (OutputStream os = new FileOutputStream(out)) {
                                ar.extractFile(fh, os);
                            }
                            return out;
                        }
                    }
                }
                break;
            }
            case "tar": case "tar.gz": case "tar.bz2": case "tar.xz": {
                try (InputStream raw = openCompressed();
                     TarArchiveInputStream tis = new TarArchiveInputStream(raw)) {
                    TarArchiveEntry en;
                    while ((en = tis.getNextEntry()) != null) {
                        if (en.getName().equals(wanted) && !en.isDirectory()) {
                            copy(tis, out); return out;
                        }
                    }
                }
                break;
            }
            default: { // gz/bz2/xz single
                try (InputStream is = openCompressed()) { copy(is, out); return out; }
            }
        }
        return null;
    }

    private void copy(InputStream is, File out) throws Exception {
        try (OutputStream os = new FileOutputStream(out)) {
            byte[] buf = new byte[64 * 1024];
            int n;
            while ((n = is.read(buf)) > 0) os.write(buf, 0, n);
        }
    }

    /** Extracted folder MainActivity me dikhane ke liye chhota helper */
    static class IntentLike {
        static void openFolder(Activity act, File dir) {
            // MainActivity dobara kholo - wo storage root se shuru hota hai,
            // isiliye extracted file ko seedha list me dikhana mushkil hai.
            // Simplest: user ko path bata do aur pehli extracted file kholne ko kaho.
            new AlertDialog.Builder(act)
                .setTitle("Extracted ✅")
                .setMessage("Files were extracted here:\n" + dir.getAbsolutePath() + "\n\nThey are in the app cache - tap a file name in the list above to open it.")
                .setPositiveButton("OK", null)
                .show();
        }
    }

    /** Archive ko folder ki tarah dikhao: current prefix ke andar ke folders pehle,
     *  phir files. Search chal raha ho to poori archive me dhundho. */
    private void buildShown() {
        shown.clear();
        String q = searchBox != null ? searchBox.getText().toString().trim().toLowerCase(Locale.US) : "";
        if (!q.isEmpty()) {
            for (Entry e : entries) if (e.name.toLowerCase(Locale.US).contains(q)) shown.add(e);
        } else {
            if (!prefix.isEmpty()) shown.add(new Entry("..", -1, true));
            java.util.Set<String> folders = new java.util.LinkedHashSet<>();
            List<Entry> filesHere = new ArrayList<>();
            for (Entry e : entries) {
                if (!e.name.startsWith(prefix)) continue;
                String rel = e.name.substring(prefix.length());
                if (rel.isEmpty()) continue;
                int slash = rel.indexOf('/');
                if (slash >= 0) folders.add(prefix + rel.substring(0, slash + 1));
                else if (!e.dir) filesHere.add(e);
            }
            for (String f : folders) shown.add(new Entry(f, -1, true));
            shown.addAll(filesHere);
        }
        adapter.notifyDataSetChanged();
        if (infoTv != null && !entries.isEmpty()) {
            infoTv.setText("📂 " + (prefix.isEmpty() ? "/" : prefix) + "  •  " + entries.size()
                    + " total entries  •  Archive size: " + FileUtil.sizeStr(file.length()));
        }
    }

    private void goUpLevel() {
        String p = prefix.endsWith("/") ? prefix.substring(0, prefix.length() - 1) : prefix;
        int slash = p.lastIndexOf('/');
        prefix = slash >= 0 ? p.substring(0, slash + 1) : "";
        buildShown();
    }

    @Override
    public void onBackPressed() {
        if (searchBox != null && searchBox.getText().length() > 0) { searchBox.setText(""); return; }
        if (!prefix.isEmpty()) { goUpLevel(); return; }
        super.onBackPressed();
    }

    class EntryAdapter extends BaseAdapter {
        public int getCount() { return shown.size(); }
        public Object getItem(int p) { return shown.get(p); }
        public long getItemId(int p) { return p; }
        public View getView(int p, View cv, ViewGroup parent) {
            LinearLayout row;
            TextView name, sub;
            if (cv == null) {
                row = new LinearLayout(ArchiveActivity.this);
                row.setOrientation(LinearLayout.VERTICAL);
                row.setPadding(28, 18, 28, 18);
                name = new TextView(ArchiveActivity.this);
                name.setTextColor(Color.WHITE); name.setTextSize(15); name.setTag("n");
                sub = new TextView(ArchiveActivity.this);
                sub.setTextColor(Color.parseColor("#999999")); sub.setTextSize(12); sub.setTag("s");
                row.addView(name); row.addView(sub);
            } else {
                row = (LinearLayout) cv;
                name = (TextView) row.findViewWithTag("n");
                sub = (TextView) row.findViewWithTag("s");
            }
            Entry e = shown.get(p);
            String display = e.name;
            if (!e.name.equals("..") && (searchBox == null || searchBox.getText().length() == 0)) {
                display = e.name.substring(prefix.length());
                if (display.endsWith("/")) display = display.substring(0, display.length() - 1);
                if (display.isEmpty()) display = e.name;
            }
            name.setText(FileUtil.icon(e.name, e.dir) + "  " + display);
            sub.setText(e.name.equals("..") ? "Go up" : (e.dir ? "Folder" : (e.size >= 0 ? FileUtil.sizeStr(e.size) : "Compressed size")));
            return row;
        }
    }
}
