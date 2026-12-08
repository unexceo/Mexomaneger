package com.mexo.fileopener;

import android.app.Activity;
import android.app.AlertDialog;
import android.graphics.Color;
import android.os.Bundle;
import android.os.Environment;
import android.view.View;
import android.view.ViewGroup;
import android.widget.BaseAdapter;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.TextView;
import android.widget.Toast;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;

/** Recycle Bin - deleted files land here first.
 *  Restore puts a file back where it was deleted from. */
public class RecycleActivity extends Activity {

    public static File binDir() {
        File d = new File(Environment.getExternalStorageDirectory(), "MexoFileOpener/RecycleBin");
        d.mkdirs();
        return d;
    }

    private static File indexFile() { return new File(binDir(), "index.txt"); }

    /** Move a file/folder into the recycle bin and remember its original path. */
    public static void moveToBin(File f) throws Exception {
        File dest = FileOps.uniqueDest(binDir(), f.getName());
        String orig = f.getAbsolutePath();
        FileOps.moveRec(f, binDir());
        // moveRec may rename on clash - find the actual landed file
        File landed = new File(binDir(), f.getName());
        if (!landed.exists()) landed = dest;
        String line = landed.getName() + "|" + orig + "\n";
        Files.write(indexFile().toPath(), line.getBytes(StandardCharsets.UTF_8),
                java.nio.file.StandardOpenOption.CREATE, java.nio.file.StandardOpenOption.APPEND);
    }

    private final List<File> items = new ArrayList<>();
    private BinAdapter adapter;
    private TextView info;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(Color.parseColor("#121212"));

        TextView title = new TextView(this);
        title.setText("🗑 Recycle Bin");
        title.setTextColor(Color.WHITE);
        title.setTextSize(18);
        title.setPadding(24, 26, 24, 4);
        root.addView(title);

        info = new TextView(this);
        info.setTextColor(Color.parseColor("#AAAAAA"));
        info.setTextSize(12);
        info.setPadding(24, 0, 24, 10);
        root.addView(info);

        Button empty = new Button(this);
        empty.setText("Empty Recycle Bin (delete forever)");
        empty.setOnClickListener(v -> new AlertDialog.Builder(this)
            .setTitle("Delete everything forever?")
            .setNegativeButton("Cancel", null)
            .setPositiveButton("Delete", (d, w) -> {
                File[] all = binDir().listFiles();
                if (all != null) for (File f : all) FileUtil.deleteRec(f);
                reload();
            }).show());
        root.addView(empty);

        ListView list = new ListView(this);
        adapter = new BinAdapter();
        list.setAdapter(adapter);
        list.setOnItemClickListener((p, v, pos, id) -> {
            File f = items.get(pos);
            String[] opts = {"↩ Restore", "🗑 Delete forever", "ℹ Original location"};
            new AlertDialog.Builder(this).setTitle(f.getName()).setItems(opts, (d, w) -> {
                if (w == 0) restore(f);
                else if (w == 1) { FileUtil.deleteRec(f); removeIndex(f); reload(); }
                else Toast.makeText(this, originalPath(f), Toast.LENGTH_LONG).show();
            }).show();
        });
        root.addView(list, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1));
        setContentView(root);
        reload();
    }

    private void reload() {
        items.clear();
        File[] all = binDir().listFiles();
        if (all != null) for (File f : all) {
            if (!f.getName().equals("index.txt")) items.add(f);
        }
        long total = 0;
        for (File f : items) total += f.isDirectory() ? FileOps.folderSize(f) : f.length();
        info.setText(items.size() + " items • " + FileUtil.sizeStr(total) + " • Tap an item to restore or delete");
        adapter.notifyDataSetChanged();
    }

    private String originalPath(File binFile) {
        try {
            List<String> lines = Files.readAllLines(indexFile().toPath(), StandardCharsets.UTF_8);
            for (String ln : lines) {
                String[] parts = ln.split("\\|", 2);
                if (parts.length == 2 && parts[0].equals(binFile.getName())) return parts[1];
            }
        } catch (Exception ignored) {}
        return "(unknown - it was in the bin before v3 or the index was cleared)";
    }

    private void removeIndex(File binFile) {
        try {
            List<String> lines = Files.readAllLines(indexFile().toPath(), StandardCharsets.UTF_8);
            List<String> keep = new ArrayList<>();
            for (String ln : lines) if (!ln.startsWith(binFile.getName() + "|")) keep.add(ln);
            Files.write(indexFile().toPath(), keep, StandardCharsets.UTF_8);
        } catch (Exception ignored) {}
    }

    private void restore(File f) {
        String orig = originalPath(f);
        new Thread(() -> {
            String msg;
            try {
                File dest = orig.startsWith("/") ? new File(orig) : null;
                if (dest == null) throw new Exception("original path unknown");
                if (dest.getParentFile() != null) dest.getParentFile().mkdirs();
                if (dest.exists()) dest = FileOps.uniqueDest(dest.getParentFile(), dest.getName());
                if (!f.renameTo(dest)) {
                    FileOps.copyRec(f, dest.getParentFile());
                    FileUtil.deleteRec(f);
                }
                removeIndex(f);
                msg = "Restored to: " + dest.getAbsolutePath();
            } catch (Exception e) {
                msg = "Restore failed: " + e.getMessage();
            }
            final String m = msg;
            runOnUiThread(() -> { Toast.makeText(this, m, Toast.LENGTH_LONG).show(); reload(); });
        }).start();
    }

    class BinAdapter extends BaseAdapter {
        public int getCount() { return items.size(); }
        public Object getItem(int i) { return items.get(i); }
        public long getItemId(int i) { return i; }
        public View getView(int pos, View cv, ViewGroup parent) {
            TextView tv;
            if (cv == null) {
                tv = new TextView(RecycleActivity.this);
                tv.setTextColor(Color.WHITE);
                tv.setTextSize(15);
                tv.setPadding(24, 18, 24, 18);
            } else tv = (TextView) cv;
            File f = items.get(pos);
            tv.setText(FileUtil.icon(f.getName(), f.isDirectory()) + "  " + f.getName()
                    + "\n     " + FileUtil.sizeStr(f.isDirectory() ? FileOps.folderSize(f) : f.length()));
            return tv;
        }
    }
}
