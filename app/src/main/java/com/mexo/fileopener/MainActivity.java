package com.mexo.fileopener;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageInfo;
import android.content.pm.Signature;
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
import android.util.DisplayMetrics;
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
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.security.MessageDigest;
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

/** Mexo File Opener v3 - MT Manager style layout.
 *  Header with path + counts, side drawer with tools, dual pane,
 *  bottom bar (back / forward / new / swap / up), developer link at bottom. */
public class MainActivity extends Activity {

    public static final String DEV_TELEGRAM = "https://t.me/mexopro";

    private static final List<File> clipboard = new ArrayList<>();
    private static boolean clipCut = false;

    private Pane left, right, active;
    private LinearLayout miniBar;
    private TextView miniTitle;
    private Button miniPlayBtn;
    private boolean dual = true;
    private boolean selectMode = false;
    private LinearLayout panesBox, selBar, drawer;
    private FrameLayout rootFrame;
    private EditText searchBox;
    private TextView headerPath, headerSub;
    private int sortMode = 0;
    private boolean showHidden = false;
    private int filterMode = 0; // 0 All, 1 Images, 2 Video, 3 Audio, 4 Docs, 5 Archives, 6 APK
    private static final String[] FILTER_NAMES = {"All", "Images", "Video", "Audio", "Documents", "Archives", "APK"};

    class Pane {
        File dir;
        final List<File> shown = new ArrayList<>();
        final Set<File> selected = new LinkedHashSet<>();
        final List<File> backStack = new ArrayList<>();
        final List<File> fwdStack = new ArrayList<>();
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
                row.setPadding(12, 10, 12, 10);
                row.setGravity(android.view.Gravity.CENTER_VERTICAL);
                FrameLayout box = new FrameLayout(MainActivity.this);
                emoji = new TextView(MainActivity.this);
                emoji.setTextSize(22);
                emoji.setGravity(android.view.Gravity.CENTER);
                emoji.setTag("e");
                thumb = new ImageView(MainActivity.this);
                thumb.setScaleType(ImageView.ScaleType.CENTER_CROP);
                thumb.setTag("t");
                box.addView(emoji, new FrameLayout.LayoutParams(96, 96));
                box.addView(thumb, new FrameLayout.LayoutParams(96, 96));
                row.addView(box);
                LinearLayout texts = new LinearLayout(MainActivity.this);
                texts.setOrientation(LinearLayout.VERTICAL);
                texts.setPadding(14, 0, 0, 0);
                name = new TextView(MainActivity.this);
                name.setTextColor(Color.WHITE);
                name.setTextSize(14);
                name.setTag("n");
                name.setSingleLine(true);
                name.setEllipsize(android.text.TextUtils.TruncateAt.MIDDLE);
                sub = new TextView(MainActivity.this);
                sub.setTextColor(Color.parseColor("#999999"));
                sub.setTextSize(11);
                sub.setTag("s");
                texts.addView(name); texts.addView(sub);
                row.addView(texts, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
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
                sub.setText(dateStr(f));
                thumb.setImageBitmap(null); thumb.setVisibility(View.GONE);
            } else {
                sub.setText(FileUtil.sizeStr(f.length()) + "  •  " + dateStr(f));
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
                        bmp = Bitmap.createScaledBitmap(bmp, 96,
                                Math.max(1, bmp.getHeight() * 96 / bmp.getWidth()), false);
                    }
                }
            } catch (Exception ignored) {}
            final Bitmap b2 = bmp;
            runOnUiThread(() -> {
                if (b2 != null && f.getAbsolutePath().equals(thumb.getTag())) thumb.setImageBitmap(b2);
            });
        }).start();
    }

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

    // ---------------- UI ----------------
    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        SharedPreferences prefs = getSharedPreferences("settings", MODE_PRIVATE);
        sortMode = prefs.getInt("sort", 0);
        showHidden = prefs.getBoolean("hidden", false);

        rootFrame = new FrameLayout(this);
        rootFrame.setBackgroundColor(Color.parseColor("#121212"));

        LinearLayout content = new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);
        rootFrame.addView(content, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        // Header: hamburger | path + subtitle | dots
        LinearLayout header = new LinearLayout(this);
        header.setOrientation(LinearLayout.HORIZONTAL);
        header.setGravity(android.view.Gravity.CENTER_VERTICAL);
        header.setPadding(6, 14, 6, 10);
        header.setBackgroundColor(Color.parseColor("#1A1A1A"));
        Button ham = new Button(this);
        ham.setText("☰");
        ham.setTextSize(18);
        ham.setOnClickListener(v -> toggleDrawer());
        header.addView(ham, new LinearLayout.LayoutParams(130, ViewGroup.LayoutParams.WRAP_CONTENT));
        LinearLayout hTexts = new LinearLayout(this);
        hTexts.setOrientation(LinearLayout.VERTICAL);
        hTexts.setPadding(10, 0, 0, 0);
        headerPath = new TextView(this);
        headerPath.setTextColor(Color.WHITE);
        headerPath.setTextSize(16);
        headerPath.setSingleLine(true);
        headerPath.setEllipsize(android.text.TextUtils.TruncateAt.START);
        headerSub = new TextView(this);
        headerSub.setTextColor(Color.parseColor("#AAAAAA"));
        headerSub.setTextSize(11);
        headerSub.setSingleLine(true);
        hTexts.addView(headerPath); hTexts.addView(headerSub);
        header.addView(hTexts, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
        Button dots = new Button(this);
        dots.setText("⋮");
        dots.setTextSize(20);
        dots.setOnClickListener(v -> topMenu());
        header.addView(dots, new LinearLayout.LayoutParams(120, ViewGroup.LayoutParams.WRAP_CONTENT));
        content.addView(header);

        // Shortcut strip
        HorizontalScrollView hsv = new HorizontalScrollView(this);
        LinearLayout sc = new LinearLayout(this);
        sc.setOrientation(LinearLayout.HORIZONTAL);
        sc.setPadding(8, 2, 8, 2);
        sc.addView(shortBtn("🏠 Home", null));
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
        content.addView(hsv);

        searchBox = new EditText(this);
        searchBox.setHint("Search in this folder...");
        searchBox.setHintTextColor(Color.parseColor("#777777"));
        searchBox.setTextColor(Color.WHITE);
        searchBox.setSingleLine(true);
        searchBox.setPadding(24, 10, 24, 10);
        searchBox.addTextChangedListener(new TextWatcher() {
            public void beforeTextChanged(CharSequence s, int a, int c, int d) {}
            public void onTextChanged(CharSequence s, int a, int c, int d) {
                if (active != null && !active.searchMode) refreshPane(active);
            }
            public void afterTextChanged(Editable s) {}
        });
        content.addView(searchBox);

        selBar = new LinearLayout(this);
        selBar.setOrientation(LinearLayout.HORIZONTAL);
        selBar.setPadding(8, 2, 8, 2);
        selBar.setBackgroundColor(Color.parseColor("#263238"));
        selBar.addView(barBtn("Copy", v -> setClip(false)), lp1());
        selBar.addView(barBtn("Cut", v -> setClip(true)), lp1());
        selBar.addView(barBtn("ZIP", v -> zipSelected()), lp1());
        selBar.addView(barBtn("Share", v -> shareSelected()), lp1());
        selBar.addView(barBtn("Delete", v -> deleteSelected()), lp1());
        selBar.addView(barBtn("Done", v -> exitSelect()), lp1());
        selBar.setVisibility(View.GONE);
        content.addView(selBar);

        // Mini player bar (background audio)
        miniBar = new LinearLayout(this);
        miniBar.setOrientation(LinearLayout.HORIZONTAL);
        miniBar.setGravity(android.view.Gravity.CENTER_VERTICAL);
        miniBar.setPadding(14, 6, 14, 6);
        miniBar.setBackgroundColor(Color.parseColor("#263238"));
        miniTitle = new TextView(this);
        miniTitle.setTextColor(Color.WHITE);
        miniTitle.setTextSize(13);
        miniTitle.setSingleLine(true);
        miniTitle.setEllipsize(android.text.TextUtils.TruncateAt.MIDDLE);
        miniBar.addView(miniTitle, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
        miniPlayBtn = new Button(this);
        miniPlayBtn.setText("⏸");
        miniPlayBtn.setOnClickListener(v -> { MiniPlayer.toggle(); updateMiniBar(); });
        miniBar.addView(miniPlayBtn);
        Button miniNext = new Button(this);
        miniNext.setText("⏭");
        miniNext.setOnClickListener(v -> MiniPlayer.next(this));
        miniBar.addView(miniNext);
        Button miniClose = new Button(this);
        miniClose.setText("✕");
        miniClose.setOnClickListener(v -> MiniPlayer.stop());
        miniBar.addView(miniClose);
        miniBar.setVisibility(View.GONE);
        MiniPlayer.onChange = () -> runOnUiThread(this::updateMiniBar);

        panesBox = new LinearLayout(this);
        panesBox.setOrientation(LinearLayout.HORIZONTAL);
        left = makePane();
        right = makePane();
        active = left;
        panesBox.addView(left.root, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1));
        panesBox.addView(right.root, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1));
        content.addView(panesBox, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1));
        content.addView(miniBar);

        // Bottom bar: back, forward, new, swap, up
        LinearLayout bottom = new LinearLayout(this);
        bottom.setOrientation(LinearLayout.HORIZONTAL);
        bottom.setBackgroundColor(Color.parseColor("#1A1A1A"));
        bottom.setPadding(8, 4, 8, 2);
        bottom.addView(barBtn("‹", v -> goBack()), lp1());
        bottom.addView(barBtn("›", v -> goForward()), lp1());
        bottom.addView(barBtn("＋", v -> newMenu()), lp1());
        bottom.addView(barBtn("⇄", v -> swapWindows()), lp1());
        bottom.addView(barBtn("↑", v -> goUp()), lp1());
        content.addView(bottom);

        // Developer link at the very bottom
        TextView dev = new TextView(this);
        dev.setText("Developer • Telegram: @mexopro");
        dev.setTextColor(Color.parseColor("#90CAF9"));
        dev.setTextSize(12);
        dev.setGravity(android.view.Gravity.CENTER);
        dev.setPadding(0, 6, 0, 12);
        dev.setBackgroundColor(Color.parseColor("#1A1A1A"));
        dev.setOnClickListener(v -> openDev());
        content.addView(dev);

        buildDrawer();
        rootFrame.addView(drawer);
        setContentView(rootFrame);

        File home = homeFolder();
        left.dir = home;
        right.dir = home;
        refreshPane(left);
        refreshPane(right);
        markActive();
        updateHeader();

        if (handleIncomingIntent()) return;
        if (!hasAccess()) Toast.makeText(this, "Allow All Files Access: ⋮ menu → Preferences → Permission", Toast.LENGTH_LONG).show();
    }

    private void updateMiniBar() {
        if (miniBar == null) return;
        if (MiniPlayer.hasTrack()) {
            miniBar.setVisibility(View.VISIBLE);
            miniTitle.setText("🎵 " + MiniPlayer.current.getName());
            miniPlayBtn.setText(MiniPlayer.isPlaying() ? "⏸" : "▶");
        } else {
            miniBar.setVisibility(View.GONE);
        }
    }

    private File homeFolder() {
        String h = getSharedPreferences("settings", MODE_PRIVATE).getString("home_path", null);
        if (h != null && new File(h).isDirectory()) return new File(h);
        return Environment.getExternalStorageDirectory();
    }

    private void openDev() {
        try { startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(DEV_TELEGRAM))); }
        catch (Exception ignored) {}
    }

    // ---------------- Drawer ----------------
    private void buildDrawer() {
        drawer = new LinearLayout(this);
        drawer.setOrientation(LinearLayout.VERTICAL);
        drawer.setBackgroundColor(Color.parseColor("#1F1F1F"));
        FrameLayout.LayoutParams dlp = new FrameLayout.LayoutParams(620, ViewGroup.LayoutParams.MATCH_PARENT);
        drawer.setLayoutParams(dlp);
        drawer.setVisibility(View.GONE);

        ScrollView sv = new ScrollView(this);
        LinearLayout inner = new LinearLayout(this);
        inner.setOrientation(LinearLayout.VERTICAL);
        inner.setPadding(28, 30, 28, 20);

        TextView appName = new TextView(this);
        appName.setText("📂 Mexo File Opener");
        appName.setTextColor(Color.WHITE);
        appName.setTextSize(18);
        inner.addView(appName);
        TextView ver = new TextView(this);
        ver.setText("Version 4.0 • Clean UI, English");
        ver.setTextColor(Color.parseColor("#999999"));
        ver.setTextSize(12);
        ver.setPadding(0, 2, 0, 16);
        inner.addView(ver);

        inner.addView(sectionLabel("Local"));
        inner.addView(drawerItem("📱  Root Directory", v -> { closeDrawer(); openInPane(active, new File("/")); }));
        inner.addView(drawerItem("💾  Storage Directory", v -> { closeDrawer(); openInPane(active, Environment.getExternalStorageDirectory()); }));
        TextView usage = new TextView(this);
        try {
            StatFs sf = new StatFs(Environment.getExternalStorageDirectory().getPath());
            long used = sf.getTotalBytes() - sf.getAvailableBytes();
            usage.setText("     " + FileUtil.sizeStr(used) + " used, " + FileUtil.sizeStr(sf.getAvailableBytes()) + " available");
        } catch (Exception ignored) {}
        usage.setTextColor(Color.parseColor("#90CAF9"));
        usage.setTextSize(12);
        usage.setPadding(0, 0, 0, 14);
        inner.addView(usage);

        inner.addView(sectionLabel("Tools"));
        inner.addView(drawerItem("🗑  Recycle Bin", v -> { closeDrawer(); startActivity(new Intent(this, RecycleActivity.class)); }));
        inner.addView(drawerItem("🧩  Plugin Manager", v -> { closeDrawer(); startActivity(new Intent(this, PluginsActivity.class)); }));
        inner.addView(drawerItem("🌐  Remote Manager", v -> { closeDrawer(); openTransfer(); }));
        inner.addView(drawerItem("📡  Quick Transfer", v -> { closeDrawer(); openTransfer(); }));
        inner.addView(drawerItem("📱  Installed Apps", v -> { closeDrawer(); startActivity(new Intent(this, AppsActivity.class)); }));
        inner.addView(drawerItem("📝  Text Editor", v -> { closeDrawer(); openNotesEditor(); }));
        inner.addView(drawerItem("⌨  Terminal Simulator", v -> { closeDrawer(); openTerminal(); }));
        inner.addView(drawerItem("🔌  MCP Service", v -> { closeDrawer(); openTransfer(); }));
        inner.addView(drawerItem("🔍  UI Analysis", v -> { closeDrawer(); uiAnalysis(); }));
        inner.addView(drawerItem("•••  More Tools", v -> { closeDrawer(); moreTools(); }));

        sv.addView(inner);
        drawer.addView(sv, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1));

        Button devBtn = new Button(this);
        devBtn.setText("✈ Developer on Telegram — @mexopro");
        devBtn.setOnClickListener(v -> openDev());
        drawer.addView(devBtn);
    }

    private TextView sectionLabel(String t) {
        TextView tv = new TextView(this);
        tv.setText(t);
        tv.setTextColor(Color.parseColor("#AAAAAA"));
        tv.setTextSize(13);
        tv.setPadding(0, 12, 0, 8);
        return tv;
    }

    private TextView drawerItem(String t, View.OnClickListener l) {
        TextView tv = new TextView(this);
        tv.setText(t);
        tv.setTextColor(Color.WHITE);
        tv.setTextSize(15);
        tv.setPadding(6, 18, 6, 18);
        tv.setOnClickListener(l);
        return tv;
    }

    private void toggleDrawer() {
        if (drawer.getVisibility() == View.VISIBLE) closeDrawer();
        else drawer.setVisibility(View.VISIBLE);
    }

    private void closeDrawer() { drawer.setVisibility(View.GONE); }

    private void openTransfer() {
        Intent i = new Intent(this, TransferActivity.class);
        if (active != null && active.dir != null) i.putExtra("path", active.dir.getAbsolutePath());
        startActivity(i);
    }

    private void openTerminal() {
        Intent i = new Intent(this, TerminalActivity.class);
        if (active != null && active.dir != null) i.putExtra("path", active.dir.getAbsolutePath());
        startActivity(i);
    }

    private void openNotesEditor() {
        new Thread(() -> {
            try {
                File dir = new File(Environment.getExternalStorageDirectory(), "MexoFileOpener");
                dir.mkdirs();
                File notes = new File(dir, "Notes.txt");
                if (!notes.exists()) notes.createNewFile();
                runOnUiThread(() -> {
                    Intent i = new Intent(this, EditorActivity.class);
                    i.putExtra("path", notes.getAbsolutePath());
                    startActivity(i);
                });
            } catch (Exception e) {
                runOnUiThread(() -> Toast.makeText(this, "Could not open notes", Toast.LENGTH_SHORT).show());
            }
        }).start();
    }

    // ---------------- Top (3-dot) menu - MT style ----------------
    private void topMenu() {
        String[] opts = {
            "↻  Refresh",
            "🔍  Search",
            "☑  Select all",
            "🫧  Filter: " + FILTER_NAMES[filterMode],
            "⇅  Sort: " + new String[]{"Name", "Size (largest first)", "Date (newest first)", "Type"}[sortMode],
            "⌨  Open terminal",
            (showHidden ? "👁  Hidden files: ON" : "👁  Hidden files: OFF"),
            "⭐  Add bookmark",
            "🏠  Set as Home",
            "⇄  Swap windows",
            "📋  Paste here",
            "⇄  Copy selected to other pane",
            "⚙  Preferences",
            "🚪  Exit"
        };
        new AlertDialog.Builder(this).setTitle("Menu")
            .setItems(opts, (d, w) -> {
                SharedPreferences prefs = getSharedPreferences("settings", MODE_PRIVATE);
                switch (w) {
                    case 0: refreshPane(left); if (dual) refreshPane(right); break;
                    case 1: searchBox.requestFocus(); break;
                    case 2: selectAll(); break;
                    case 3: cycleFilter(); break;
                    case 4:
                        sortMode = (sortMode + 1) % 4;
                        prefs.edit().putInt("sort", sortMode).apply();
                        refreshPane(left); if (dual) refreshPane(right);
                        break;
                    case 5: openTerminal(); break;
                    case 6:
                        showHidden = !showHidden;
                        prefs.edit().putBoolean("hidden", showHidden).apply();
                        refreshPane(active);
                        break;
                    case 7: addBookmark(active.dir); break;
                    case 8:
                        if (active.dir != null) {
                            prefs.edit().putString("home_path", active.dir.getAbsolutePath()).apply();
                            Toast.makeText(this, "Home set to this folder", Toast.LENGTH_SHORT).show();
                        }
                        break;
                    case 9: swapWindows(); break;
                    case 10: pasteHere(); break;
                    case 11: copyToOtherPane(); break;
                    case 12: preferences(); break;
                    case 13: finishAffinity(); break;
                }
            }).show();
    }

    private void preferences() {
        String[] opts = {
            "🔓 Permission (All Files Access)",
            "▦ Dual pane: " + (dual ? "ON" : "OFF"),
            "🗑 Recycle Bin",
            "🧹 Clear extracted/opened cache",
            "ℹ About this app"
        };
        new AlertDialog.Builder(this).setTitle("Preferences")
            .setItems(opts, (d, w) -> {
                if (w == 0) askPermission();
                else if (w == 1) toggleDual();
                else if (w == 2) startActivity(new Intent(this, RecycleActivity.class));
                else if (w == 3) {
                    new Thread(() -> {
                        FileUtil.deleteRec(new File(getCacheDir(), "extracted"));
                        FileUtil.deleteRec(new File(getCacheDir(), "opened"));
                        runOnUiThread(() -> Toast.makeText(this, "Cache cleared", Toast.LENGTH_SHORT).show());
                    }).start();
                } else if (w == 4) {
                    new AlertDialog.Builder(this).setTitle("Mexo File Opener")
                        .setMessage("Version 4.0\nA clean all-in-one file manager and opener.\n\nDeveloper: @mexopro on Telegram")
                        .setPositiveButton("Open Telegram", (dd, ww) -> openDev())
                        .setNegativeButton("Close", null).show();
                }
            }).show();
    }

    private void cycleFilter() {
        filterMode = (filterMode + 1) % FILTER_NAMES.length;
        Toast.makeText(this, "Filter: " + FILTER_NAMES[filterMode], Toast.LENGTH_SHORT).show();
        refreshPane(active);
    }

    private void selectAll() {
        selectMode = true;
        active.selected.addAll(active.shown);
        active.adapter.notifyDataSetChanged();
        updateSelBar();
        Toast.makeText(this, active.selected.size() + " selected", Toast.LENGTH_SHORT).show();
    }

    private void swapWindows() {
        if (!dual) { toggleDual(); }
        File tmp = left.dir;
        left.dir = right.dir;
        right.dir = tmp;
        left.selected.clear(); right.selected.clear();
        left.recentMode = right.recentMode = false;
        left.searchMode = right.searchMode = false;
        refreshPane(left); refreshPane(right);
        active = left; markActive(); updateHeader();
        Toast.makeText(this, "Windows swapped", Toast.LENGTH_SHORT).show();
    }

    // ---------------- More Tools (from drawer) ----------------
    private void moreTools() {
        String[] tools = {
            "🎨 Screen Color Picker",
            "🔑 Signing Key",
            "🔓 Common Passwords",
            "🎵 Music Player",
            "🎬 Streaming Media Player",
            "📖 Smali Instructions",
            "💣 Remote Payload"
        };
        new AlertDialog.Builder(this).setTitle("More Tools")
            .setItems(tools, (d, w) -> {
                if (w == 0) startActivity(new Intent(this, ColorActivity.class));
                else if (w == 1) signingKey();
                else if (w == 2) commonPasswords();
                else if (w == 3) musicPicker();
                else if (w == 4) streamingPlayer();
                else if (w == 5) smaliHelp();
                else if (w == 6) new AlertDialog.Builder(this).setTitle("Remote Payload")
                        .setMessage("Not included. Injecting payloads into other apps is not supported in this app.")
                        .setPositiveButton("OK", null).show();
            }).show();
    }

    private void signingKey() {
        new Thread(() -> {
            String text;
            try {
                PackageInfo pi = getPackageManager().getPackageInfo(getPackageName(),
                        android.content.pm.PackageManager.GET_SIGNATURES);
                Signature sig = pi.signatures[0];
                byte[] cert = sig.toByteArray();
                text = "This app's signing certificate:\n\nSHA-1:\n" + hexDigest(cert, "SHA-1")
                        + "\n\nMD5:\n" + hexDigest(cert, "MD5")
                        + "\n\nSHA-256:\n" + hexDigest(cert, "SHA-256");
            } catch (Exception e) {
                text = "Could not read: " + e.getMessage();
            }
            final String t = text;
            runOnUiThread(() -> new AlertDialog.Builder(this).setTitle("🔑 Signing Key")
                    .setMessage(t).setPositiveButton("Close", null).show());
        }).start();
    }

    private String hexDigest(byte[] data, String algo) {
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

    private void commonPasswords() {
        String[] pw = {"admin", "password", "123456", "12345678", "1234", "qwerty", "letmein",
                "admin123", "root", "user", "guest", "0000", "1111", "changeme", "default"};
        new AlertDialog.Builder(this).setTitle("🔓 Common Passwords")
            .setItems(pw, (d, w) -> Toast.makeText(this, pw[w], Toast.LENGTH_SHORT).show())
            .setNegativeButton("Close", null).show();
    }

    private void musicPicker() {
        List<File> audios = new ArrayList<>();
        if (active.dir != null) {
            File[] kids = active.dir.listFiles();
            if (kids != null) for (File k : kids) if (k.isFile() && FileUtil.isAudio(FileUtil.extOf(k))) audios.add(k);
        }
        if (audios.isEmpty()) { Toast.makeText(this, "No audio files in this folder - open a music file from the list instead", Toast.LENGTH_LONG).show(); return; }
        String[] names = new String[audios.size()];
        for (int i = 0; i < audios.size(); i++) names[i] = audios.get(i).getName();
        new AlertDialog.Builder(this).setTitle("🎵 Music Player - pick a song")
            .setItems(names, (d, w) -> FileUtil.open(this, audios.get(w))).show();
    }

    private void streamingPlayer() {
        EditText in = new EditText(this);
        in.setHint("Paste a media URL (http...)");
        in.setSingleLine(true);
        new AlertDialog.Builder(this).setTitle("🎬 Streaming Media Player").setView(in)
            .setNegativeButton("Cancel", null)
            .setPositiveButton("Play", (d, w) -> {
                String url = in.getText().toString().trim();
                if (url.startsWith("http")) {
                    Intent i = new Intent(this, PlayerActivity.class);
                    i.putExtra("url", url);
                    startActivity(i);
                } else Toast.makeText(this, "Please paste a valid http link", Toast.LENGTH_SHORT).show();
            }).show();
    }

    private void smaliHelp() {
        String text = "Common Smali instructions:\n\n"
            + "const/4 v0, 0x1  - put a small number in a register\n"
            + "const-string v0, \"text\"  - put text in a register\n"
            + "move-result v0  - take the result of the last call\n"
            + "invoke-virtual {p0}, Lclass;->method()V  - call a method\n"
            + "invoke-static {}, Lclass;->method()V  - call a static method\n"
            + "return-void  - return from a void method\n"
            + "return v0  - return a value\n"
            + "if-eqz v0, :label  - jump if value is zero/null\n"
            + "if-nez v0, :label  - jump if value is not zero\n"
            + "goto :label  - jump to a label\n"
            + "iget / iput  - read/write an object field\n"
            + "sget / sput  - read/write a static field\n"
            + "new-instance v0, Lclass;  - create an object\n"
            + ".method ... .end method  - a method block\n"
            + ".locals N  - number of local registers\n\n"
            + "Full editing of DEX/Smali is not part of this app.";
        TextView tv = new TextView(this);
        tv.setText(text);
        tv.setTextSize(13);
        tv.setPadding(40, 30, 40, 30);
        ScrollView sv = new ScrollView(this);
        sv.addView(tv);
        new AlertDialog.Builder(this).setTitle("📖 Smali Instructions")
            .setView(sv).setPositiveButton("Close", null).show();
    }

    private void uiAnalysis() {
        DisplayMetrics dm = getResources().getDisplayMetrics();
        String text = "Device & UI info:\n\n"
            + "Model: " + android.os.Build.MODEL + "\n"
            + "Android: " + android.os.Build.VERSION.RELEASE + " (API " + android.os.Build.VERSION.SDK_INT + ")\n"
            + "Screen: " + dm.widthPixels + " x " + dm.heightPixels + " px\n"
            + "Density: " + dm.densityDpi + " dpi\n"
            + "App version: 4.0\n\n"
            + "Note: analysing other apps' UI needs an Accessibility service, which this app does not use.";
        new AlertDialog.Builder(this).setTitle("🔍 UI Analysis")
            .setMessage(text).setPositiveButton("Close", null).show();
    }

    // ---------------- Panes ----------------
    private LinearLayout.LayoutParams lp1() {
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1);
        p.setMargins(3, 0, 3, 0);
        return p;
    }

    private Button barBtn(String t, View.OnClickListener l) {
        Button b = new Button(this);
        b.setText(t); b.setTextSize(13);
        b.setOnClickListener(l);
        return b;
    }

    private Button shortBtn(String t, File dir) {
        Button b = new Button(this);
        b.setText(t); b.setTextSize(12);
        b.setOnClickListener(v -> {
            if (dir == null) openInPane(active, homeFolder());
            else if (dir != null) openInPane(active, dir);
        });
        return b;
    }

    private Pane makePane() {
        Pane p = new Pane();
        p.root = new LinearLayout(this);
        p.root.setOrientation(LinearLayout.VERTICAL);
        p.pathTv = new TextView(this);
        p.pathTv.setTextColor(Color.parseColor("#90CAF9"));
        p.pathTv.setTextSize(11);
        p.pathTv.setPadding(12, 8, 12, 5);
        p.pathTv.setSingleLine(true);
        p.pathTv.setEllipsize(android.text.TextUtils.TruncateAt.START);
        p.root.addView(p.pathTv);
        p.list = new ListView(this);
        p.adapter = new PaneAdapter(p);
        p.list.setAdapter(p.adapter);
        p.list.setOnItemClickListener((parent, view, pos, id) -> {
            active = p; markActive(); updateHeader();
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
            active = p; markActive(); updateHeader();
            longMenu(p, p.shown.get(pos));
            return true;
        });
        p.root.addView(p.list, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1));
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
        Toast.makeText(this, dual ? "Dual pane ON" : "Dual pane OFF", Toast.LENGTH_SHORT).show();
    }

    private void openInPane(Pane p, File dir) { openInPane(p, dir, true); }

    private void openInPane(Pane p, File dir, boolean pushHistory) {
        if (pushHistory && p.dir != null && !p.dir.equals(dir)) {
            p.backStack.add(p.dir);
            p.fwdStack.clear();
        }
        p.recentMode = false; p.searchMode = false;
        p.dir = dir; p.selected.clear();
        refreshPane(p);
        if (p == active) updateHeader();
    }

    private void goBack() {
        Pane p = active;
        if (p.backStack.isEmpty()) { Toast.makeText(this, "No back history", Toast.LENGTH_SHORT).show(); return; }
        File prev = p.backStack.remove(p.backStack.size() - 1);
        if (p.dir != null) p.fwdStack.add(p.dir);
        p.recentMode = false; p.searchMode = false;
        p.dir = prev; p.selected.clear();
        refreshPane(p); updateHeader();
    }

    private void goForward() {
        Pane p = active;
        if (p.fwdStack.isEmpty()) { Toast.makeText(this, "No forward history", Toast.LENGTH_SHORT).show(); return; }
        File next = p.fwdStack.remove(p.fwdStack.size() - 1);
        if (p.dir != null) p.backStack.add(p.dir);
        p.recentMode = false; p.searchMode = false;
        p.dir = next; p.selected.clear();
        refreshPane(p); updateHeader();
    }

    private boolean matchesFilter(File f) {
        if (f.isDirectory() || filterMode == 0) return true;
        String e = FileUtil.extOf(f);
        switch (filterMode) {
            case 1: return FileUtil.isImage(e);
            case 2: return FileUtil.isVideo(e);
            case 3: return FileUtil.isAudio(e);
            case 4: return e.equals("pdf") || FileUtil.isText(e) || FileUtil.isOffice(e);
            case 5: return FileUtil.isArchive(f.getName());
            case 6: return e.equals("apk");
            default: return true;
        }
    }

    private void refreshPane(Pane p) {
        if (p == null || p.dir == null) return;
        if (p.recentMode) { showRecentList(p); return; }
        if (p.searchMode) return;
        p.pathTv.setText(p.dir.getAbsolutePath());
        p.shown.clear();
        File[] files = p.dir.listFiles();
        if (files != null) {
            String q = (p == active && searchBox != null) ? searchBox.getText().toString().trim().toLowerCase() : "";
            List<File> all = new ArrayList<>();
            for (File f : files) {
                if (!showHidden && f.getName().startsWith(".")) continue;
                if (!matchesFilter(f)) continue;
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
        if (p == active) updateHeader();
    }

    private void updateHeader() {
        if (active == null || active.dir == null || headerPath == null) return;
        headerPath.setText(active.recentMode ? "Recent files" : active.dir.getAbsolutePath());
        int folders = 0, files = 0;
        File[] kids = active.dir.listFiles();
        if (kids != null) for (File k : kids) { if (k.isDirectory()) folders++; else files++; }
        String disk = "";
        try {
            StatFs sf = new StatFs(active.dir.getPath());
            disk = "Disk: " + FileUtil.sizeStr(sf.getTotalBytes() - sf.getAvailableBytes()) + "/" + FileUtil.sizeStr(sf.getTotalBytes());
        } catch (Exception ignored) {}
        headerSub.setText("Folders: " + folders + "   Files: " + files + "   " + disk
                + (filterMode > 0 ? "   Filter: " + FILTER_NAMES[filterMode] : ""));
    }

    private void showRecent(Pane p) {
        p.recentMode = true; p.searchMode = false;
        showRecentList(p);
        updateHeader();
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
        if (p.shown.isEmpty()) Toast.makeText(this, "No recent files yet", Toast.LENGTH_SHORT).show();
    }

    private void goUp() {
        if (active.recentMode || active.searchMode) {
            active.recentMode = false; active.searchMode = false;
            refreshPane(active); updateHeader();
            return;
        }
        File parent = active.dir != null ? active.dir.getParentFile() : null;
        if (parent != null && parent.canRead()) openInPane(active, parent);
    }

    private void deepSearch() {
        String q = searchBox.getText().toString().trim().toLowerCase();
        if (q.isEmpty()) { Toast.makeText(this, "Type a name in the search box first", Toast.LENGTH_SHORT).show(); return; }
        Toast.makeText(this, "Deep search running...", Toast.LENGTH_SHORT).show();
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
                p.pathTv.setText("🔍 '" + q + "' - " + results.size() + " found (press Up to go back)");
                p.adapter.notifyDataSetChanged();
            });
        }).start();
    }

    // ---------------- Item menus ----------------
    private void newMenu() {
        String[] opts = {"📁 New Folder", "📄 New File", "🔍 Deep Search (all sub-folders)"};
        new AlertDialog.Builder(this).setTitle("Create / Search")
            .setItems(opts, (d, w) -> {
                if (w == 2) { deepSearch(); return; }
                askName(w == 0 ? "Folder name" : "File name", name -> {
                    File f = new File(active.dir, name);
                    try {
                        boolean ok = (w == 0) ? f.mkdirs() : f.createNewFile();
                        Toast.makeText(this, ok ? "Created" : "Could not create (name already exists?)", Toast.LENGTH_SHORT).show();
                    } catch (Exception e) {
                        Toast.makeText(this, "Failed: " + e.getMessage(), Toast.LENGTH_SHORT).show();
                    }
                    refreshPane(active);
                });
            }).show();
    }

    private void longMenu(Pane p, File f) {
        List<String> opts = new ArrayList<>(Arrays.asList(
            "▶ Open", "↗ Open As...", "☑ Select", "📄 Copy", "✂ Cut",
            "✏ Rename", "ℹ Properties", "↗ Share", "🗑 Delete"));
        if (f.isDirectory()) opts.add("⭐ Bookmark folder");
        if (f.getName().toLowerCase().endsWith(".zip")) opts.add("🗜 Extract here");
        String extLow = FileUtil.extOf(f);
        if (extLow.equals("apk")) { opts.add("🛡 APK Audit"); opts.add("📲 Install APK"); }
        if (FileUtil.isAudio(extLow)) opts.add("🎵 Play in mini player");
        if (FileUtil.isText(extLow)) opts.add("🔀 Compare with...");
        if (f.isFile() && f.getName().toLowerCase().endsWith(".mexo")) opts.add("🔓 Decrypt file");
        else if (f.isFile()) opts.add("🔐 Encrypt file");
        new AlertDialog.Builder(this).setTitle(f.getName())
            .setItems(opts.toArray(new String[0]), (d, w) -> {
                String o = opts.get(w);
                if (o.startsWith("▶")) FileUtil.open(this, f);
                else if (o.startsWith("↗ Open")) openAs(f);
                else if (o.startsWith("☑")) { selectMode = true; p.selected.add(f); p.adapter.notifyDataSetChanged(); updateSelBar(); }
                else if (o.startsWith("📄")) { clipboard.clear(); clipboard.add(f); clipCut = false; Toast.makeText(this, "Copied - go to a folder and use Paste", Toast.LENGTH_SHORT).show(); }
                else if (o.startsWith("✂")) { clipboard.clear(); clipboard.add(f); clipCut = true; Toast.makeText(this, "Cut - go to a folder and use Paste", Toast.LENGTH_SHORT).show(); }
                else if (o.startsWith("✏")) askName("New name", name -> {
                    File dest = new File(f.getParentFile(), name);
                    Toast.makeText(this, f.renameTo(dest) ? "Renamed" : "Rename failed", Toast.LENGTH_SHORT).show();
                    refreshPane(p);
                });
                else if (o.startsWith("ℹ")) properties(f);
                else if (o.startsWith("↗ Share")) FileUtil.share(this, f);
                else if (o.startsWith("🗑")) deleteWithChoice(f, () -> refreshPane(p));
                else if (o.startsWith("⭐")) addBookmark(f);
                else if (o.startsWith("🗜")) zipExtractHere(f, p);
                else if (o.startsWith("🛡")) {
                    Intent ai = new Intent(this, ApkAuditActivity.class);
                    ai.putExtra("path", f.getAbsolutePath());
                    startActivity(ai);
                }
                else if (o.startsWith("📲")) FileUtil.openExternal(this, f);
                else if (o.startsWith("🎵")) playInMini(f);
                else if (o.startsWith("🔀")) comparePicker(f);
                else if (o.startsWith("🔓")) cryptoDialog(f, false, p);
                else if (o.startsWith("🔐")) cryptoDialog(f, true, p);
            }).show();
    }

    /** Delete = Recycle Bin by default, permanent is a clear second choice. */
    private void deleteWithChoice(File f, Runnable after) {
        String[] opts = {"🗑 Move to Recycle Bin", "❌ Delete forever"};
        new AlertDialog.Builder(this).setTitle("Delete: " + f.getName())
            .setItems(opts, (d, w) -> {
                new Thread(() -> {
                    String msg;
                    try {
                        if (w == 0) { RecycleActivity.moveToBin(f); msg = "Moved to Recycle Bin"; }
                        else { FileUtil.deleteRec(f); msg = "Deleted forever"; }
                    } catch (Exception e) { msg = "Delete failed: " + e.getMessage(); }
                    final String m = msg;
                    runOnUiThread(() -> { Toast.makeText(this, m, Toast.LENGTH_SHORT).show(); if (after != null) after.run(); });
                }).start();
            }).show();
    }

    private void playInMini(File f) {
        List<File> songs = new ArrayList<>();
        File dir = f.getParentFile();
        if (dir != null) {
            File[] kids = dir.listFiles();
            if (kids != null) {
                Arrays.sort(kids, (a, b) -> a.getName().compareToIgnoreCase(b.getName()));
                for (File k : kids) if (k.isFile() && FileUtil.isAudio(FileUtil.extOf(k))) songs.add(k);
            }
        }
        if (songs.isEmpty()) songs.add(f);
        MiniPlayer.play(this, songs, Math.max(0, songs.indexOf(f)));
        updateMiniBar();
        Toast.makeText(this, "Playing in mini player 🎵", Toast.LENGTH_SHORT).show();
    }

    private void comparePicker(File first) {
        List<File> texts = new ArrayList<>();
        File dir = first.getParentFile();
        if (dir != null) {
            File[] kids = dir.listFiles();
            if (kids != null) for (File k : kids) {
                if (k.isFile() && !k.equals(first) && FileUtil.isText(FileUtil.extOf(k))) texts.add(k);
            }
        }
        if (texts.isEmpty()) { Toast.makeText(this, "No other text file in this folder to compare with", Toast.LENGTH_LONG).show(); return; }
        String[] names = new String[texts.size()];
        for (int i = 0; i < texts.size(); i++) names[i] = texts.get(i).getName();
        new AlertDialog.Builder(this).setTitle("Compare with which file?")
            .setItems(names, (d, w) -> {
                Intent ci = new Intent(this, CompareActivity.class);
                ci.putExtra("path1", first.getAbsolutePath());
                ci.putExtra("path2", texts.get(w).getAbsolutePath());
                startActivity(ci);
            }).show();
    }

    /** File encrypt/decrypt with a password (AES-256). Encrypted file gets .mexo added. */
    private void cryptoDialog(File f, boolean encrypt, Pane p) {
        EditText in = new EditText(this);
        in.setHint("Password");
        in.setSingleLine(true);
        in.setInputType(android.text.InputType.TYPE_CLASS_TEXT | android.text.InputType.TYPE_TEXT_VARIATION_PASSWORD);
        new AlertDialog.Builder(this)
            .setTitle(encrypt ? "🔐 Encrypt: " + f.getName() : "🔓 Decrypt: " + f.getName())
            .setMessage(encrypt ? "A new file " + f.getName() + ".mexo will be created. If you forget this password, the file can never be opened again."
                                : "The original file will be restored next to this one.")
            .setView(in)
            .setNegativeButton("Cancel", null)
            .setPositiveButton(encrypt ? "Encrypt" : "Decrypt", (d, w) -> {
                String pw = in.getText().toString();
                if (pw.length() < 4) { Toast.makeText(this, "Password must be at least 4 characters", Toast.LENGTH_SHORT).show(); return; }
                final File dest = encrypt
                        ? new File(f.getParentFile(), f.getName() + ".mexo")
                        : new File(f.getParentFile(), f.getName().replaceAll("(?i)\\.mexo$", ""));
                Toast.makeText(this, "Working...", Toast.LENGTH_SHORT).show();
                new Thread(() -> {
                    String msg;
                    try {
                        if (encrypt) FileOps.encryptFile(f, dest, pw.toCharArray());
                        else FileOps.decryptFile(f, dest, pw.toCharArray());
                        msg = "Done: " + dest.getName();
                    } catch (Exception e) {
                        msg = "Failed: " + (encrypt ? e.getMessage() : "wrong password or damaged file");
                    }
                    final String m = msg;
                    runOnUiThread(() -> { Toast.makeText(this, m, Toast.LENGTH_LONG).show(); refreshPane(p); });
                }).start();
            }).show();
    }

    private void openAs(File f) {
        String[] types = {"Text / Editor", "Photo", "Video / Audio", "PDF", "Archive (as ZIP)", "Hex", "Another app"};
        new AlertDialog.Builder(this).setTitle("Open as...")
            .setItems(types, (d, w) -> FileUtil.openAs(this, f, w)).show();
    }

    private void properties(File f) {
        TextView tv = new TextView(this);
        tv.setPadding(40, 30, 40, 10);
        tv.setTextSize(14);
        StringBuilder sb = new StringBuilder();
        sb.append("Name: ").append(f.getName()).append('\n');
        sb.append("Path: ").append(f.getAbsolutePath()).append('\n');
        sb.append("Type: ").append(f.isDirectory() ? "Folder" : FileUtil.extOf(f).toUpperCase()).append('\n');
        sb.append("Modified: ").append(dateStr(f)).append('\n');
        tv.setText(sb.toString());
        new AlertDialog.Builder(this).setTitle("ℹ Properties")
            .setView(tv).setPositiveButton("Close", null).show();
        new Thread(() -> {
            if (f.isDirectory()) {
                int[] c = FileOps.countItems(f);
                long sz = FileOps.folderSize(f);
                runOnUiThread(() -> tv.append("Size: " + FileUtil.sizeStr(sz)
                    + "\nContains: " + c[0] + " files, " + c[1] + " folders"));
            } else {
                String md5 = FileOps.hash(f, "MD5");
                String sha1 = FileOps.hash(f, "SHA-1");
                String sha256 = FileOps.hash(f, "SHA-256");
                runOnUiThread(() -> tv.append("Size: " + FileUtil.sizeStr(f.length())
                    + "\nMD5: " + md5 + "\nSHA1: " + sha1 + "\nSHA-256: " + sha256));
            }
        }).start();
    }

    private void askName(String title, NameCallback cb) {
        EditText in = new EditText(this);
        in.setSingleLine(true);
        new AlertDialog.Builder(this).setTitle(title).setView(in)
            .setNegativeButton("Cancel", null)
            .setPositiveButton("OK", (d, w) -> {
                String name = in.getText().toString().trim();
                if (!name.isEmpty()) cb.onName(name);
            }).show();
    }

    interface NameCallback { void onName(String name); }

    // ---------------- Clipboard / selection ----------------
    private void setClip(boolean cut) {
        if (active.selected.isEmpty()) { Toast.makeText(this, "Select a file first", Toast.LENGTH_SHORT).show(); return; }
        clipboard.clear();
        clipboard.addAll(active.selected);
        clipCut = cut;
        Toast.makeText(this, clipboard.size() + " files ready to " + (cut ? "move" : "copy"), Toast.LENGTH_SHORT).show();
        exitSelect();
    }

    private void pasteHere() {
        if (clipboard.isEmpty()) { Toast.makeText(this, "Clipboard is empty - Copy or Cut a file first", Toast.LENGTH_LONG).show(); return; }
        doPaste(active.dir);
    }

    private void doPaste(File destDir) {
        final List<File> items = new ArrayList<>(clipboard);
        final boolean cut = clipCut;
        Toast.makeText(this, "Pasting...", Toast.LENGTH_SHORT).show();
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
                Toast.makeText(this, done + " files pasted", Toast.LENGTH_SHORT).show();
                if (cut) clipboard.clear();
                refreshPane(active); refreshPane(other());
            });
        }).start();
    }

    private void copyToOtherPane() {
        if (!dual) toggleDual();
        List<File> items = new ArrayList<>(active.selected);
        if (items.isEmpty()) { Toast.makeText(this, "Select files in this pane first (long-press → Select)", Toast.LENGTH_LONG).show(); return; }
        clipboard.clear(); clipboard.addAll(items); clipCut = false;
        Pane target = other();
        // paste into the other pane folder
        final File destDir = target.dir;
        Toast.makeText(this, "Copying to the other pane...", Toast.LENGTH_SHORT).show();
        new Thread(() -> {
            int ok = 0;
            for (File src : items) { try { FileOps.copyRec(src, destDir); ok++; } catch (Exception ignored) {} }
            final int done = ok;
            runOnUiThread(() -> { Toast.makeText(this, done + " files copied to the other pane", Toast.LENGTH_SHORT).show(); refreshPane(target); });
        }).start();
    }

    private void zipSelected() {
        if (active.selected.isEmpty()) return;
        final List<File> items = new ArrayList<>(active.selected);
        askName("ZIP file name (.zip will be added)", name -> {
            String fn = name.endsWith(".zip") ? name : name + ".zip";
            final File dest = new File(active.dir, fn);
            Toast.makeText(this, "Creating ZIP...", Toast.LENGTH_SHORT).show();
            new Thread(() -> {
                try {
                    FileOps.zipFiles(items, dest);
                    runOnUiThread(() -> { Toast.makeText(this, "ZIP created: " + dest.getName(), Toast.LENGTH_LONG).show(); exitSelect(); refreshPane(active); });
                } catch (Exception e) {
                    runOnUiThread(() -> Toast.makeText(this, "ZIP failed: " + e.getMessage(), Toast.LENGTH_LONG).show());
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
            .setTitle("Move " + items.size() + " files to Recycle Bin?")
            .setNegativeButton("Cancel", null)
            .setNeutralButton("Delete forever", (d, w) -> {
                new Thread(() -> { for (File f : items) FileUtil.deleteRec(f);
                    runOnUiThread(() -> { exitSelect(); refreshPane(active); }); }).start();
            })
            .setPositiveButton("Recycle Bin", (d, w) -> {
                new Thread(() -> {
                    for (File f : items) { try { RecycleActivity.moveToBin(f); } catch (Exception ignored) {} }
                    runOnUiThread(() -> { Toast.makeText(this, "Moved to Recycle Bin", Toast.LENGTH_SHORT).show(); exitSelect(); refreshPane(active); });
                }).start();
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
        if (n > 0) selectMode = true;
        selBar.setVisibility(selectMode ? View.VISIBLE : View.GONE);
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
        Toast.makeText(this, "Bookmarked ⭐", Toast.LENGTH_SHORT).show();
    }

    private void showBookmarks() {
        String s = getSharedPreferences("bookmarks", MODE_PRIVATE).getString("list", "");
        if (s.isEmpty()) { Toast.makeText(this, "No saved folders - long-press a folder → Bookmark", Toast.LENGTH_LONG).show(); return; }
        String[] items = s.split("\n");
        new AlertDialog.Builder(this).setTitle("⭐ Saved folders")
            .setItems(items, (d, w) -> {
                File f = new File(items[w]);
                if (f.isDirectory()) openInPane(active, f);
            })
            .setNegativeButton("Close", null).show();
    }

    private void zipExtractHere(File zip, Pane p) {
        File destDir = new File(zip.getParentFile(),
                zip.getName().replaceAll("(?i)\\.zip$", "") + "_extracted");
        Toast.makeText(this, "Extracting...", Toast.LENGTH_SHORT).show();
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
                runOnUiThread(() -> Toast.makeText(this, "Extract failed: " + msg, Toast.LENGTH_LONG).show());
                return;
            }
            final int done = ok;
            runOnUiThread(() -> {
                Toast.makeText(this, done + " files extracted to " + destDir.getName(), Toast.LENGTH_LONG).show();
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
        updateMiniBar();
        if (left != null && left.shown.isEmpty()) { refreshPane(left); updateHeader(); }
    }

    @Override
    public void onBackPressed() {
        if (drawer != null && drawer.getVisibility() == View.VISIBLE) { closeDrawer(); return; }
        if (selectMode) { exitSelect(); return; }
        if (active != null && !active.backStack.isEmpty()) { goBack(); return; }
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
            Toast.makeText(this, "Preparing file...", Toast.LENGTH_SHORT).show();
            new Thread(() -> {
                File out = copyUriToCache(uri);
                runOnUiThread(() -> {
                    if (out != null) FileUtil.open(this, out);
                    else Toast.makeText(this, "Could not read that file", Toast.LENGTH_LONG).show();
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
