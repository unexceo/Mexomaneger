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
        infoTv.setText("List padhi ja rahi hai...");
        root.addView(infoTv);

        Button all = new Button(this);
        all.setText("📂 Sab Extract karo");
        all.setOnClickListener(v -> extractAll());
        root.addView(all);

        list = new ListView(this);
        adapter = new EntryAdapter();
        list.setAdapter(adapter);
        list.setOnItemClickListener((p, v, pos, id) -> {
            Entry e = entries.get(pos);
            if (!e.dir) extractOne(e);
        });
        root.addView(list, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1));

        setContentView(root);
        new Thread(() -> {
            try {
                List<Entry> got = readList();
                runOnUiThread(() -> {
                    entries.clear(); entries.addAll(got);
                    adapter.notifyDataSetChanged();
                    infoTv.setText(entries.size() + " files/folders  •  Archive size: " + FileUtil.sizeStr(file.length()) + "  •  Kisi file par tap karo, wo khul jayegi");
                    if (entries.isEmpty()) infoTv.setText("Is archive me kuch nahi mila (password wala ho sakta hai)");
                });
            } catch (Exception ex) {
                runOnUiThread(() -> {
                    infoTv.setText("List nahi padh paya: " + ex.getMessage());
                    Toast.makeText(this, "Archive khul nahi paya - password wala ya kharab ho sakta hai", Toast.LENGTH_LONG).show();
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
        Toast.makeText(this, "Nikaala ja raha hai: " + e.name, Toast.LENGTH_SHORT).show();
        new Thread(() -> {
            try {
                File out = doExtract(e.name);
                runOnUiThread(() -> {
                    if (out != null && out.exists()) FileUtil.open(this, out);
                    else Toast.makeText(this, "File nahi nikal payi", Toast.LENGTH_LONG).show();
                });
            } catch (Exception ex) {
                runOnUiThread(() -> Toast.makeText(this, "Extract fail: " + ex.getMessage(), Toast.LENGTH_LONG).show());
            }
        }).start();
    }

    private void extractAll() {
        String[] opts = {"📂 Archive wale folder me hi", "🗂 App ke cache me"};
        new AlertDialog.Builder(this)
            .setTitle("Sab kahan extract karein?")
            .setItems(opts, (d, w) -> {
                final File targetDir = (w == 0)
                    ? new File(file.getParentFile(), file.getName().replaceAll("\\.[^.]+$", "") + "_extracted")
                    : extractDir();
                Toast.makeText(this, "Extract shuru...", Toast.LENGTH_SHORT).show();
                new Thread(() -> {
                    int ok = 0;
                    for (Entry e : entries) {
                        if (e.dir) continue;
                        try { if (doExtractTo(e.name, targetDir) != null) ok++; } catch (Exception ignored) {}
                    }
                    final int done = ok;
                    runOnUiThread(() -> {
                        Toast.makeText(this, done + " files nikal gayi", Toast.LENGTH_LONG).show();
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
                .setTitle("Extract ho gaya ✅")
                .setMessage("Files yahan nikli hain:\n" + dir.getAbsolutePath() + "\n\nApp ke cache me hain - kisi ek file ko kholne ke liye upar list me usi naam par tap karo.")
                .setPositiveButton("Theek hai", null)
                .show();
        }
    }

    class EntryAdapter extends BaseAdapter {
        public int getCount() { return entries.size(); }
        public Object getItem(int p) { return entries.get(p); }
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
            Entry e = entries.get(p);
            name.setText(FileUtil.icon(e.name, e.dir) + "  " + e.name);
            sub.setText(e.dir ? "Folder" : (e.size >= 0 ? FileUtil.sizeStr(e.size) : "Size andar hai"));
            return row;
        }
    }
}
