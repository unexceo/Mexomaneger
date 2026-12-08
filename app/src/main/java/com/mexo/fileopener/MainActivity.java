package com.mexo.fileopener;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.database.Cursor;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Color;
import android.media.MediaMetadataRetriever;
import android.net.Uri;
import android.os.Bundle;
import android.os.Environment;
import android.os.StatFs;
import android.provider.OpenableColumns;
import android.provider.Settings;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.View;
import android.view.ViewGroup;
import android.widget.BaseAdapter;
import android.widget.Button;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.TextView;
import android.widget.Toast;

import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Date;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.Stack;

/** Mexo File Opener v2 - MT Manager style file manager.
 *  Dual pane, copy/cut/paste, multi-select, ZIP banao, sort, hidden,
 *  deep search, bookmarks, thumbnails, properties, open-as. */
public class MainActivity extends Activity {

    // Clipboard (copy/cut ke liye)
    private static final List<File> clipboard = new ArrayList<>();
    private static boolean clipCut = false;

    private Pane left, right, active;
    private boolean dual = false;
    private boolean selectMode = false;
    private LinearLayout panesBox, selBar;
    private EditText searchBox;
    private int sortMode = 0; // 0 naam, 1 size, 2 date, 3 type
    private boolean showHidden = false;

    // ---------------- Pane ----------------
    class Pane {
        File dir;
        final List<File> shown = new ArrayList<>();
        final Set<File> selected = new LinkedHashSet<>();
        ListView list;
        TextView pathTv;
        PaneAdapter adapter;
        LinearLayout root;
        boolean recentMode = false;
        boolean searchMode = false;
    }

    class PaneAdapter extends BaseAdapter {
        final Pane pane;
        PaneAdapter(Pane p) { pane = p; }
        public int getCount() { return pane.shown.size(); }
        public Object getItem(int i) { return pane.shown.get(i); }
        public long getItemId(int i) { return i; }
        public View getView(int pos, View cv, ViewGroup parent) {
            LinearLayout row;
            TextView emoji, name, sub;
            ImageView thumb;
            if (cv == null) {
                row = new LinearLayout(MainActivity.this);
                row.setOrientation(LinearLayout.HORIZONTAL);
                row.setPadding(14, 12, 14, 12);
                row.setGravity(android.view.Gravity.CENTER_VERTICAL);
                FrameLayout box = new FrameLayout(MainActivity.this);
                emoji = new TextView(MainActivity.this);
                emoji.setTextSize(24);
                emoji.setGravity(android.view.Gravity.CENTER);
                emoji.setTag("e");
                thumb = new ImageView(MainActivity.this);
                thumb.setScaleType(ImageView.ScaleType.CENTER_CROP);
                thumb.setTag("t");
                box.addView(emoji, new FrameLayout.LayoutParams(110, 110));
                box.addView(thumb, new FrameLayout.LayoutParams(110, 110));
                row.addView(box);
                LinearLayout texts = new LinearLayout(MainActivity.this);
                texts.setOrientation(LinearLayout.VERTICAL);
                texts.setPadding(16, 0, 0, 0);
                name = new TextView(MainActivity.this);
                name.setTextColor(Color.WHITE);
                name.setTextSize(15);
                name.setTag("n");
                name.setSingleLine(true);
                name.setEllipsize(android.text.TextUtils.TruncateAt.MIDDLE);
                sub = new TextView(MainActivity.this);
                sub.setTextColor(Color.parseColor("#999999"));
                sub.setTextSize(11);
                sub.setTag("s");
                texts.addView(name); texts.addView(sub);
                row.addView(texts, new LinearLayout.LayoutParams(0,
                        ViewGroup.LayoutParams.WRAP_CONTENT, 1));
            } else {
                row = (LinearLayout) cv;
                FrameLayout box = (FrameLayout) row.getChildAt(0);
                emoji = (TextView) box.findViewWithTag("e");
                thumb = (ImageView) box.findViewWithTag("t");
                LinearLayout texts = (LinearLayout) row.getChildAt(1);
                name = (TextView) texts.findViewWithTag("n");
                sub = (TextView) texts.findViewWithTag("s");
            }
            File f = pane.shown.get(pos);
            boolean sel = pane.selected.contains(f);
            row.setBackgroundColor(sel ? Color.parseColor("#37474F") : Color.TRANSPARENT);
            emoji.setText(FileUtil.icon(f.getName(), f.isDirectory()));
            name.setText((sel ? "☑ " : "") + f.getName());
            if (f.isDirectory()) {
                sub.setText("Folder • " + dateStr(f));
                thumb.setImageBitmap(null); thumb.setVisibility(View.GONE);
            } else {
                sub.setText(FileUtil.sizeStr(f.length()) + " • " + dateStr(f));
                loadThumb(f, thumb);
            }
            return row;
        }
    }

    private String dateStr(File f) {
        return new SimpleDateFormat("dd MMM yyyy, hh:mm a", Locale.US).format(new Date(f.lastModified()));
    }

    private void loadThumb(File f, ImageView thumb) {
        String e = FileUtil.extOf(f);
        boolean isImg = FileUtil.isImage(e) && !e.equals("svg") && !e.equals("gif");
        boolean isVid = FileUtil.isVideo(e);
        if (!isImg && !isVid) { thumb.setImageBitmap(null); thumb.setVisibility(View.GONE); return; }
        thumb.setVisibility(View.VISIBLE);
        thumb.setTag(f.getAbsolutePath());
        thumb.setImageBitmap(null);
        new Thread(() -> {
            Bitmap bmp = null;
            try {
                if (isImg) {
                    BitmapFactory.Options o = new BitmapFactory.Options();
                    o.inSampleSize = 8;
                    bmp = BitmapFactory.decodeFile(f.getAbsolutePath(), o);
                } else {
                    MediaMetadataRetriever mmr = new MediaMetadataRetriever();
                    mmr.setDataSource(f.getAbsolutePath());
                    bmp = mmr.getFrameAtTime(0);
                    mmr.release();
                    if (bmp != null && bmp.getWidth() > 200) {
                        bmp = Bitmap.createScaledBitmap(bmp, 110,
                                Math.max(1, bmp.getHeight() * 110 / bmp.getWidth()), false);
                    }
                }
            } catch (Exception ignored) {}
            final Bitmap b2 = bmp;
            runOnUiThread(() -> {
                if (b2 != null && f.getAbsolutePath().equals(thumb.getTag())) thumb.setImageBitmap(b2);
            });
        }).start();
    }

    // ---------------- Recent ----------------
    public static void addRecent(Context ctx, String path) {
        try {
            SharedPreferences sp = ctx.getSharedPreferences("recent", MODE_PRIVATE);
            String old = sp.getString("list", "");
            List<String> items = new ArrayList<>();
            items.add(path);
            if (!old.isEmpty()) for (String s : old.split("\n")) {
                if (!s.equals(path) && items.size() < 30) items.add(s);
            }
            StringBuilder sb = new StringBuilder();
            for (String s : items) { if (sb.length() > 0) sb.append('\n'); sb.append(s); }
            sp.edit().putString("list", sb.toString()).apply();
        } catch (Exception ignored) {}
    }

    // ---------------- UI banao ----------------
    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        SharedPreferences prefs = getSharedPreferences("settings", MODE_PRIVATE);
        sortMode = prefs.getInt("sort", 0);
        showHidden = prefs.getBoolean("hidden", false);

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(Color.parseColor("#121212"));

        TextView title = new TextView(this);
        title.setText("📂 Mexo File Opener");
        title.setTextColor(Color.WHITE);
        title.setTextSize(19);
        title.setPadding(24, 26, 24, 4);
        root.addView(title);

        TextView storageTv = new TextView(this);
        try {
            StatFs sf = new StatFs(Environment.getExternalStorageDirectory().getPath());
            long total = sf.getTotalBytes(), free = sf.getAvailableBytes();
            storageTv.setText("Storage: " + FileUtil.sizeStr(free) + " khaali / " + FileUtil.sizeStr(total));
        } catch (Exception ignored) {}
        storageTv.setTextColor(Color.parseColor("#AAAAAA"));
        storageTv.setTextSize(12);
        storageTv.setPadding(24, 0, 24, 8);
        root.addView(storageTv);

        // Toolbar
        LinearLayout bar = new LinearLayout(this);
        bar.setOrientation(LinearLayout.HORIZONTAL);
        bar.setPadding(10, 2, 10, 2);
        bar.addView(barBtn("⬆ Up", v -> goUp()), lp1());
        bar.addView(barBtn("📋 Paste", v -> pasteHere()), lp1());
        bar.addView(barBtn("➕ New", v -> newMenu()), lp1());
        bar.addView(barBtn("▦ Dual", v -> toggleDual()), lp1());
        bar.addView(barBtn("⋮ More", v -> moreMenu()), lp1());
        root.addView(bar);

        // Shortcuts
        HorizontalScrollView hsv = new HorizontalScrollView(this);
        LinearLayout sc = new LinearLayout(this);
        sc.setOrientation(LinearLayout.HORIZONTAL);
        sc.setPadding(10, 2, 10, 2);
        sc.addView(shortBtn("🏠 Home", Environment.getExternalStorageDirectory()));
        sc.addView(shortBtn("⬇ Download", Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)));
        sc.addView(shortBtn("📷 DCIM", Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DCIM)));
        sc.addView(shortBtn("🖼 Pictures", Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_PICTURES)));
        sc.addView(shortBtn("🎬 Movies", Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_MOVIES)));
        Button recentB = new Button(this); recentB.setText("🕘 Recent"); recentB.setTextSize(12);
        recentB.setOnClickListener(v -> showRecent(active));
        sc.addView(recentB);
        Button bmB = new Button(this); bmB.setText("⭐ Saved"); bmB.setTextSize(12);
        bmB.setOnClickListener(v -> showBookmarks());
        sc.addView(bmB);
        hsv.addView(sc);
        root.addView(hsv);

        searchBox = new EditText(this);
        searchBox.setHint("Search (is folder me) — gehri search ke liye More → Deep Search");
        searchBox.setHintTextColor(Color.parseColor("#777777"));
        searchBox.setTextColor(Color.WHITE);
        searchBox.setSingleLine(true);
        searchBox.setPadding(24, 12, 24, 12);
        searchBox.addTextChangedListener(new TextWatcher() {
            public void beforeTextChanged(CharSequence s, int a, int c, int d) {}
            public void onTextChanged(CharSequence s, int a, int c, int d) {
                if (active != null && !active.searchMode) refreshPane(active);
            }
            public void afterTextChanged(Editable s) {}
        });
        root.addView(searchBox);

        // Select action bar
        selBar = new LinearLayout(this);
        selBar.setOrientation(LinearLayout.HORIZONTAL);
        selBar.setPadding(10, 2, 10, 2);
        selBar.setBackgroundColor(Color.parseColor("#263238"));
        selBar.addView(barBtn("Copy", v -> setClip(false)), lp1());
        selBar.addView(barBtn("Cut", v -> setClip(true)), lp1());
        selBar.addView(barBtn("ZIP", v -> zipSelected()), lp1());
        selBar.addView(barBtn("Share", v -> shareSelected()), lp1());
        selBar.addView(barBtn("Delete", v -> deleteSelected()), lp1());
        selBar.addView(barBtn("Ho gaya", v -> exitSelect()), lp1());
        selBar.setVisibility(View.GONE);
        root.addView(selBar);

        panesBox = new LinearLayout(this);
        panesBox.setOrientation(LinearLayout.HORIZONTAL);
        left = makePane();
        right = makePane();
        active = left;
        panesBox.addView(left.root, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1));
        panesBox.addView(right.root, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1));
        right.root.setVisibility(View.GONE);
        root.addView(panesBox, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1));

        setContentView(root);

        File home = Environment.getExternalStorageDirectory();
        left.dir = home;
        right.dir = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS);
        refreshPane(left);
        refreshPane(right);
        markActive();

        if (handleIncomingIntent()) return;
        if (!hasAccess()) Toast.makeText(this, "Permission ke liye More → Permission dabao", Toast.LENGTH_LONG).show();
    }

    private LinearLayout.LayoutParams lp1() {
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1);
        p.setMargins(3, 0, 3, 0);
        return p;
    }

    private Button barBtn(String t, View.OnClickListener l) {
        Button b = new Button(this);
        b.setText(t); b.setTextSize(12);
        b.setOnClickListener(l);
        return b;
    }

    private Button shortBtn(String t, File dir) {
        Button b = new Button(this);
        b.setText(t); b.setTextSize(12);
        b.setOnClickListener(v -> { if (dir != null) openInPane(active, dir); });
        return b;
    }

    private Pane makePane() {
        Pane p = new Pane();
        p.root = new LinearLayout(this);
        p.root.setOrientation(LinearLayout.VERTICAL);
        p.pathTv = new TextView(this);
        p.pathTv.setTextColor(Color.parseColor("#90CAF9"));
        p.pathTv.setTextSize(11);
        p.pathTv.setPadding(14, 10, 14, 6);
        p.pathTv.setSingleLine(true);
        p.pathTv.setEllipsize(android.text.TextUtils.TruncateAt.START);
        p.root.addView(p.pathTv);
        p.list = new ListView(this);
        p.adapter = new PaneAdapter(p);
        p.list.setAdapter(p.adapter);
        p.list.setOnItemClickListener((parent, view, pos, id) -> {
            active = p; markActive();
            File f = p.shown.get(pos);
            if (selectMode) {
                if (p.selected.contains(f)) p.selected.remove(f); else p.selected.add(f);
                p.adapter.notifyDataSetChanged();
                updateSelBar();
            } else if (f.isDirectory()) {
                openInPane(p, f);
            } else {
                FileUtil.open(this, f);
            }
        });
        p.list.setOnItemLongClickListener((parent, view, pos, id) -> {
            active = p; markActive();
            longMenu(p, p.shown.get(pos));
            return true;
        });
        p.root.addView(p.list, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1));
        return p;
    }

    private void markActive() {
        if (left == null) return;
        left.pathTv.setBackgroundColor(active == left ? Color.parseColor("#1E3A5F") : Color.TRANSPARENT);
        right.pathTv.setBackgroundColor(active == right ? Color.parseColor("#1E3A5F") : Color.TRANSPARENT);
    }

    private Pane other() { return active == left ? right : left; }

    private void toggleDual() {
        dual = !dual;
        right.root.setVisibility(dual ? View.VISIBLE : View.GONE);
        if (dual) refreshPane(right);
        Toast.makeText(this, dual ? "Dual pane ON — dusra side Downloads par hai" : "Dual pane OFF", Toast.LENGTH_SHORT).show();
    }

    // ---------------- List bharo ----------------
    private void openInPane(Pane p, File dir) {
        p.recentMode = false; p.searchMode = false;
        p.dir = dir; p.selected.clear();
        refreshPane(p);
    }

    private void refreshPane(Pane p) {
        if (p == null || p.dir == null) return;
        if (p.recentMode) { showRecentList(p); return; }
        if (p.searchMode) return; // deep search ke results bane rehne do
        p.pathTv.setText(p.dir.getAbsolutePath());
        p.shown.clear();
        File[] files = p.dir.listFiles();
        if (files != null) {
            String q = (p == active && searchBox != null) ? searchBox.getText().toString().trim().toLowerCase() : "";
            List<File> all = new ArrayList<>();
            for (File f : files) {
                if (!showHidden && f.getName().startsWith(".")) continue;
                if (!q.isEmpty() && !f.getName().toLowerCase().contains(q)) continue;
                all.add(f);
            }
            Collections.sort(all, (a, b) -> {
                if (a.isDirectory() != b.isDirectory()) return a.isDirectory() ? -1 : 1;
                switch (sortMode) {
                    case 1: return Long.compare(b.length(), a.length());
                    case 2: return Long.compare(b.lastModified(), a.lastModified());
                    case 3: {
                        int c = FileUtil.extOf(a).compareToIgnoreCase(FileUtil.extOf(b));
                        return c != 0 ? c : a.getName().compareToIgnoreCase(b.getName());
                    }
                    default: return a.getName().compareToIgnoreCase(b.getName());
                }
            });
            p.shown.addAll(all);
        }
        p.adapter.notifyDataSetChanged();
    }

    private void showRecent(Pane p) {
        p.recentMode = true; p.searchMode = false;
        showRecentList(p);
    }

    private void showRecentList(Pane p) {
        p.pathTv.setText("🕘 Recent files");
        p.shown.clear();
        String s = getSharedPreferences("recent", MODE_PRIVATE).getString("list", "");
        if (!s.isEmpty()) for (String path : s.split("\n")) {
            File f = new File(path);
            if (f.exists()) p.shown.add(f);
        }
        p.adapter.notifyDataSetChanged();
        if (p.shown.isEmpty()) Toast.makeText(this, "Koi recent file nahi hai", Toast.LENGTH_SHORT).show();
    }

    private void goUp() {
        if (active.recentMode || active.searchMode) {
            active.recentMode = false; active.searchMode = false;
            refreshPane(active);
            return;
        }
        File parent = active.dir != null ? active.dir.getParentFile() : null;
        if (parent != null && parent.canRead()) openInPane(active, parent);
    }

    // ---------------- Deep search ----------------
    private void deepSearch() {
        String q = searchBox.getText().toString().trim().toLowerCase();
        if (q.isEmpty()) { Toast.makeText(this, "Pehle search box me naam likho", Toast.LENGTH_SHORT).show(); return; }
        Toast.makeText(this, "Gehri search chal rahi hai...", Toast.LENGTH_SHORT).show();
        final File base = active.dir;
        final Pane p = active;
        new Thread(() -> {
            List<File> results = new ArrayList<>();
            Stack<File> stack = new Stack<>();
            if (base != null) stack.push(base);
            while (!stack.isEmpty() && results.size() < 1000) {
                File d = stack.pop();
                File[] kids = d.listFiles();
                if (kids == null) continue;
                for (File k : kids) {
                    if (!showHidden && k.getName().startsWith(".")) continue;
                    if (k.getName().toLowerCase().contains(q)) results.add(k);
                    if (k.isDirectory()) stack.push(k);
                    if (results.size() >= 1000) break;
                }
            }
            runOnUiThread(() -> {
                p.searchMode = true; p.recentMode = false;
                p.shown.clear(); p.shown.addAll(results);
                p.pathTv.setText("🔍 '" + q + "' — " + results.size() + " mile (Up dabane se wapas)");
                p.adapter.notifyDataSetChanged();
            });
        }).start();
    }

    // ---------------- Menus ----------------
    private void newMenu() {
        String[] opts = {"📁 Naya Folder", "📄 Nayi File"};
        new AlertDialog.Builder(this).setTitle("Kya banana hai?")
            .setItems(opts, (d, w) -> askName(w == 0 ? "Folder ka naam" : "File ka naam", name -> {
                File f = new File(active.dir, name);
                try {
                    boolean ok = (w == 0) ? f.mkdirs() : f.createNewFile();
                    Toast.makeText(this, ok ? "Ban gaya ✅" : "Nahi bana (naam pehle se hai?)", Toast.LENGTH_SHORT).show();
                } catch (Exception e) {
                    Toast.makeText(this, "Fail: " + e.getMessage(), Toast.LENGTH_SHORT).show();
                }
                refreshPane(active);
            })).show();
    }

    private void moreMenu() {
        String[] opts = {
            "⇅ Sort: " + new String[]{"Naam", "Size (bada pehle)", "Date (naya pehle)", "Type"}[sortMode],
            (showHidden ? "👁 Hidden files: ON" : "👁 Hidden files: OFF"),
            "🔍 Deep Search (sub-folders tak)",
            "➡ Selection ko dusre pane me copy",
            "⭐ Is folder ko Save (Bookmark) karo",
            "🔓 Permission (All Files Access)",
            "ℹ Storage jaankari"
        };
        new AlertDialog.Builder(this).setTitle("More")
            .setItems(opts, (d, w) -> {
                SharedPreferences prefs = getSharedPreferences("settings", MODE_PRIVATE);
                if (w == 0) {
                    sortMode = (sortMode + 1) % 4;
                    prefs.edit().putInt("sort", sortMode).apply();
                    refreshPane(left); if (dual) refreshPane(right);
                } else if (w == 1) {
                    showHidden = !showHidden;
                    prefs.edit().putBoolean("hidden", showHidden).apply();
                    refreshPane(active);
                } else if (w == 2) deepSearch();
                else if (w == 3) copyToOtherPane();
                else if (w == 4) addBookmark(active.dir);
                else if (w == 5) askPermission();
                else if (w == 6) storageInfo();
            }).show();
    }

    private void storageInfo() {
        try {
            StatFs sf = new StatFs(Environment.getExternalStorageDirectory().getPath());
            new AlertDialog.Builder(this).setTitle("Storage")
                .setMessage("Kul: " + FileUtil.sizeStr(sf.getTotalBytes())
                    + "\nKhaali: " + FileUtil.sizeStr(sf.getAvailableBytes())
                    + "\nBhara: " + FileUtil.sizeStr(sf.getTotalBytes() - sf.getAvailableBytes()))
                .setPositiveButton("Theek hai", null).show();
        } catch (Exception ignored) {}
    }

    private void longMenu(Pane p, File f) {
        List<String> opts = new ArrayList<>(Arrays.asList(
            "▶ Kholo", "↗ Open As...", "☑ Select karo", "📄 Copy", "✂ Cut",
            "✏ Rename", "ℹ Properties", "↗ Share", "🗑 Delete"));
        if (f.isDirectory()) opts.add("⭐ Bookmark karo");
        if (f.getName().toLowerCase().endsWith(".zip")) opts.add("🗜 Yahi Extract karo");
        new AlertDialog.Builder(this).setTitle(f.getName())
            .setItems(opts.toArray(new String[0]), (d, w) -> {
                String o = opts.get(w);
                if (o.startsWith("▶")) FileUtil.open(this, f);
                else if (o.startsWith("↗ Open")) openAs(f);
                else if (o.startsWith("☑")) { selectMode = true; p.selected.add(f); p.adapter.notifyDataSetChanged(); updateSelBar(); }
                else if (o.startsWith("📄")) { clipboard.clear(); clipboard.add(f); clipCut = false; Toast.makeText(this, "Copy taiyaar — jahan chahiye Paste dabao", Toast.LENGTH_SHORT).show(); }
                else if (o.startsWith("✂")) { clipboard.clear(); clipboard.add(f); clipCut = true; Toast.makeText(this, "Cut taiyaar — jahan chahiye Paste dabao", Toast.LENGTH_SHORT).show(); }
                else if (o.startsWith("✏")) askName("Naya naam", name -> {
                    File dest = new File(f.getParentFile(), name);
                    Toast.makeText(this, f.renameTo(dest) ? "Rename ho gaya ✅" : "Rename fail", Toast.LENGTH_SHORT).show();
                    refreshPane(p);
                });
                else if (o.startsWith("ℹ")) properties(f);
                else if (o.startsWith("↗ Share")) FileUtil.share(this, f);
                else if (o.startsWith("🗑")) FileUtil.confirmDelete(this, f, () -> refreshPane(p));
                else if (o.startsWith("⭐")) addBookmark(f);
                else if (o.startsWith("🗜")) zipExtractHere(f, p);
            }).show();
    }

    private void openAs(File f) {
        String[] types = {"Text / Editor", "Photo", "Video / Audio", "PDF", "Archive (ZIP jaisa)", "Hex", "Dusri app se"};
        new AlertDialog.Builder(this).setTitle("Kis roop me kholein?")
            .setItems(types, (d, w) -> FileUtil.openAs(this, f, w)).show();
    }

    private void properties(File f) {
        TextView tv = new TextView(this);
        tv.setPadding(40, 30, 40, 10);
        tv.setTextSize(14);
        StringBuilder sb = new StringBuilder();
        sb.append("Naam: ").append(f.getName()).append('\n');
        sb.append("Path: ").append(f.getAbsolutePath()).append('\n');
        sb.append("Type: ").append(f.isDirectory() ? "Folder" : FileUtil.extOf(f).toUpperCase()).append('\n');
        sb.append("Badla gaya: ").append(dateStr(f)).append('\n');
        tv.setText(sb.toString());
        AlertDialog dlg = new AlertDialog.Builder(this).setTitle("ℹ Properties")
            .setView(tv).setPositiveButton("Band", null).create();
        dlg.show();
        new Thread(() -> {
            if (f.isDirectory()) {
                int[] c = FileOps.countItems(f);
                long sz = FileOps.folderSize(f);
                runOnUiThread(() -> tv.append("Size: " + FileUtil.sizeStr(sz)
                    + "\nAndar: " + c[0] + " files, " + c[1] + " folders"));
            } else {
                String md5 = FileOps.hash(f, "MD5");
                String sha1 = FileOps.hash(f, "SHA-1");
                runOnUiThread(() -> tv.append("Size: " + FileUtil.sizeStr(f.length())
                    + "\nMD5: " + md5 + "\nSHA1: " + sha1));
            }
        }).start();
    }

    private void askName(String title, NameCallback cb) {
        EditText in = new EditText(this);
        in.setSingleLine(true);
        new AlertDialog.Builder(this).setTitle(title).setView(in)
            .setNegativeButton("Band", null)
            .setPositiveButton("OK", (d, w) -> {
                String name = in.getText().toString().trim();
                if (!name.isEmpty()) cb.onName(name);
            }).show();
    }

    interface NameCallback { void onName(String name); }

    // ---------------- Clipboard / select ops ----------------
    private void setClip(boolean cut) {
        if (active.selected.isEmpty()) { Toast.makeText(this, "Pehle file select karo", Toast.LENGTH_SHORT).show(); return; }
        clipboard.clear();
        clipboard.addAll(active.selected);
        clipCut = cut;
        Toast.makeText(this, clipboard.size() + " files " + (cut ? "cut" : "copy") + " taiyaar", Toast.LENGTH_SHORT).show();
        exitSelect();
    }

    private void pasteHere() {
        if (clipboard.isEmpty()) { Toast.makeText(this, "Clipboard khaali hai — pehle Copy/Cut karo", Toast.LENGTH_SHORT).show(); return; }
        final File destDir = active.dir;
        final List<File> items = new ArrayList<>(clipboard);
        final boolean cut = clipCut;
        Toast.makeText(this, "Paste ho raha hai...", Toast.LENGTH_SHORT).show();
        new Thread(() -> {
            int ok = 0;
            for (File src : items) {
                try {
                    if (src.getParentFile() != null && src.getParentFile().equals(destDir) && !cut) continue;
                    if (cut) FileOps.moveRec(src, destDir); else FileOps.copyRec(src, destDir);
                    ok++;
                } catch (Exception ignored) {}
            }
            final int done = ok;
            runOnUiThread(() -> {
                Toast.makeText(this, done + " files paste ho gaye ✅", Toast.LENGTH_SHORT).show();
                if (cut) clipboard.clear();
                refreshPane(active); refreshPane(other());
            });
        }).start();
    }

    private void copyToOtherPane() {
        if (!dual) { toggleDual(); }
        List<File> items = new ArrayList<>(active.selected);
        if (items.isEmpty()) { Toast.makeText(this, "Pehle is pane me file select karo (long-press → Select)", Toast.LENGTH_LONG).show(); return; }
        final File destDir = other().dir;
        Toast.makeText(this, "Dusre pane me copy ho raha hai...", Toast.LENGTH_SHORT).show();
        new Thread(() -> {
            int ok = 0;
            for (File src : items) { try { FileOps.copyRec(src, destDir); ok++; } catch (Exception ignored) {} }
            final int done = ok;
            runOnUiThread(() -> {
                Toast.makeText(this, done + " files copy ho gaye ✅", Toast.LENGTH_SHORT).show();
                refreshPane(other());
            });
        }).start();
    }

    private void zipSelected() {
        if (active.selected.isEmpty()) return;
        final List<File> items = new ArrayList<>(active.selected);
        askName("ZIP file ka naam (.zip khud lagega)", name -> {
            String fn = name.endsWith(".zip") ? name : name + ".zip";
            final File dest = new File(active.dir, fn);
            Toast.makeText(this, "ZIP ban raha hai...", Toast.LENGTH_SHORT).show();
            new Thread(() -> {
                try {
                    FileOps.zipFiles(items, dest);
                    runOnUiThread(() -> { Toast.makeText(this, "ZIP ban gaya ✅ " + dest.getName(), Toast.LENGTH_LONG).show(); exitSelect(); refreshPane(active); });
                } catch (Exception e) {
                    runOnUiThread(() -> Toast.makeText(this, "ZIP fail: " + e.getMessage(), Toast.LENGTH_LONG).show());
                }
            }).start();
        });
    }

    private void shareSelected() {
        if (active.selected.isEmpty()) return;
        if (active.selected.size() == 1) FileUtil.share(this, active.selected.iterator().next());
        else FileUtil.shareMultiple(this, new ArrayList<>(active.selected));
    }

    private void deleteSelected() {
        if (active.selected.isEmpty()) return;
        final List<File> items = new ArrayList<>(active.selected);
        new AlertDialog.Builder(this)
            .setTitle(items.size() + " files delete karein?")
            .setNegativeButton("Nahi", null)
            .setPositiveButton("Delete", (d, w) -> {
                for (File f : items) FileUtil.deleteRec(f);
                exitSelect();
                refreshPane(active);
            }).show();
    }

    private void exitSelect() {
        selectMode = false;
        left.selected.clear(); right.selected.clear();
        left.adapter.notifyDataSetChanged(); right.adapter.notifyDataSetChanged();
        updateSelBar();
    }

    private void updateSelBar() {
        int n = active.selected.size();
        selBar.setVisibility(selectMode || n > 0 ? View.VISIBLE : View.GONE);
        if (n > 0) selectMode = true;
    }

    // ---------------- Bookmarks ----------------
    private void addBookmark(File dir) {
        if (dir == null) return;
        SharedPreferences sp = getSharedPreferences("bookmarks", MODE_PRIVATE);
        String old = sp.getString("list", "");
        List<String> items = new ArrayList<>();
        if (!old.isEmpty()) items.addAll(Arrays.asList(old.split("\n")));
        if (!items.contains(dir.getAbsolutePath())) items.add(dir.getAbsolutePath());
        StringBuilder sb = new StringBuilder();
        for (String s : items) { if (sb.length() > 0) sb.append('\n'); sb.append(s); }
        sp.edit().putString("list", sb.toString()).apply();
        Toast.makeText(this, "Save ho gaya ⭐", Toast.LENGTH_SHORT).show();
    }

    private void showBookmarks() {
        String s = getSharedPreferences("bookmarks", MODE_PRIVATE).getString("list", "");
        if (s.isEmpty()) { Toast.makeText(this, "Koi saved folder nahi — folder par long-press → Bookmark", Toast.LENGTH_LONG).show(); return; }
        String[] items = s.split("\n");
        new AlertDialog.Builder(this).setTitle("⭐ Saved folders")
            .setItems(items, (d, w) -> {
                File f = new File(items[w]);
                if (f.isDirectory()) openInPane(active, f);
            })
            .setNegativeButton("Band", null).show();
    }

    // ---------------- ZIP yahi extract ----------------
    private void zipExtractHere(File zip, Pane p) {
        File destDir = new File(zip.getParentFile(),
                zip.getName().replaceAll("(?i)\\.zip$", "") + "_extracted");
        Toast.makeText(this, "Extract ho raha hai...", Toast.LENGTH_SHORT).show();
        new Thread(() -> {
            int ok = 0;
            try (java.util.zip.ZipInputStream zis = new java.util.zip.ZipInputStream(
                    new java.io.BufferedInputStream(new java.io.FileInputStream(zip)))) {
                java.util.zip.ZipEntry en;
                byte[] buf = new byte[64 * 1024];
                while ((en = zis.getNextEntry()) != null) {
                    File out = FileUtil.safeChild(destDir, en.getName());
                    if (en.isDirectory()) { out.mkdirs(); continue; }
                    if (out.getParentFile() != null) out.getParentFile().mkdirs();
                    try (FileOutputStream os = new FileOutputStream(out)) {
                        int n; while ((n = zis.read(buf)) > 0) os.write(buf, 0, n);
                    }
                    ok++;
                }
            } catch (Exception e) {
                final String msg = e.getMessage();
                runOnUiThread(() -> Toast.makeText(this, "Extract fail: " + msg, Toast.LENGTH_LONG).show());
                return;
            }
            final int done = ok;
            runOnUiThread(() -> {
                Toast.makeText(this, done + " files nikal gayi: " + destDir.getName(), Toast.LENGTH_LONG).show();
                refreshPane(p);
            });
        }).start();
    }

    // ---------------- Permission / incoming ----------------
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
        if (left != null && left.shown.isEmpty()) refreshPane(left);
    }

    @Override
    public void onBackPressed() {
        if (selectMode) { exitSelect(); return; }
        File parent = active != null && active.dir != null ? active.dir.getParentFile() : null;
        File home = Environment.getExternalStorageDirectory();
        if (parent != null && !active.dir.equals(home)) { goUp(); return; }
        super.onBackPressed();
    }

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
}
