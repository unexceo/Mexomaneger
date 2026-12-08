package com.mexo.fileopener;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.webkit.MimeTypeMap;
import android.widget.Toast;

import java.io.File;
import java.util.ArrayList;
import java.util.Locale;

public class FileUtil {

    public static String ext(String name) {
        if (name == null) return "";
        int i = name.lastIndexOf('.');
        if (i < 0 || i == name.length() - 1) return "";
        return name.substring(i + 1).toLowerCase(Locale.US);
    }

    public static String extOf(File f) { return ext(f.getName()); }

    public static boolean isVideo(String e) {
        return e.equals("mp4") || e.equals("mkv") || e.equals("webm") || e.equals("mov")
            || e.equals("avi") || e.equals("3gp") || e.equals("m4v") || e.equals("ts")
            || e.equals("flv") || e.equals("wmv") || e.equals("mpg") || e.equals("mpeg");
    }
    public static boolean isAudio(String e) {
        return e.equals("mp3") || e.equals("m4a") || e.equals("aac") || e.equals("wav")
            || e.equals("flac") || e.equals("ogg") || e.equals("opus") || e.equals("amr")
            || e.equals("mid") || e.equals("midi") || e.equals("wma");
    }
    public static boolean isImage(String e) {
        return e.equals("jpg") || e.equals("jpeg") || e.equals("png") || e.equals("webp")
            || e.equals("gif") || e.equals("bmp") || e.equals("svg") || e.equals("heic")
            || e.equals("heif") || e.equals("avif") || e.equals("ico");
    }
    public static boolean isArchive(String name) {
        String n = name.toLowerCase(Locale.US);
        return n.endsWith(".zip") || n.endsWith(".7z") || n.endsWith(".rar")
            || n.endsWith(".tar") || n.endsWith(".tar.gz") || n.endsWith(".tgz")
            || n.endsWith(".tar.bz2") || n.endsWith(".tar.xz")
            || n.endsWith(".gz") || n.endsWith(".bz2") || n.endsWith(".xz")
            || n.endsWith(".jar") || n.endsWith(".cbz");
    }
    public static boolean isText(String e) {
        return e.equals("txt") || e.equals("csv") || e.equals("tsv") || e.equals("json")
            || e.equals("xml") || e.equals("html") || e.equals("htm") || e.equals("md")
            || e.equals("log") || e.equals("java") || e.equals("py") || e.equals("js")
            || e.equals("css") || e.equals("php") || e.equals("c") || e.equals("cpp")
            || e.equals("h") || e.equals("sh") || e.equals("yml") || e.equals("yaml")
            || e.equals("ini") || e.equals("properties") || e.equals("srt") || e.equals("vtt");
    }
    public static boolean isOffice(String e) {
        return e.equals("docx") || e.equals("xlsx") || e.equals("pptx")
            || e.equals("odt") || e.equals("ods") || e.equals("odp");
    }

    public static String icon(String name, boolean isDir) {
        if (isDir) return "📁";
        String e = ext(name);
        if (isVideo(e)) return "🎬";
        if (isAudio(e)) return "🎵";
        if (isImage(e)) return "🖼️";
        if (isArchive(name)) return "🗜️";
        if (e.equals("pdf")) return "📕";
        if (e.equals("csv") || e.equals("xlsx") || e.equals("xls")) return "📊";
        if (isOffice(e) || e.equals("doc")) return "📄";
        if (e.equals("apk")) return "📦";
        if (isText(e)) return "📝";
        return "📄";
    }

    public static String sizeStr(long s) {
        if (s < 1024) return s + " B";
        if (s < 1024 * 1024) return String.format(Locale.US, "%.1f KB", s / 1024.0);
        if (s < 1024L * 1024 * 1024) return String.format(Locale.US, "%.1f MB", s / (1024.0 * 1024));
        return String.format(Locale.US, "%.2f GB", s / (1024.0 * 1024 * 1024));
    }

    public static String mimeOf(File f) {
        String m = MimeTypeMap.getSingleton().getMimeTypeFromExtension(extOf(f));
        return m != null ? m : "*/*";
    }

    /** File ko uske type ke hisaab se sahi screen par kholo. */
    public static void open(Activity act, File f) {
        if (f == null || !f.exists()) {
            Toast.makeText(act, "File not found", Toast.LENGTH_SHORT).show();
            return;
        }
        MainActivity.addRecent(act, f.getAbsolutePath());
        String e = extOf(f);
        Intent i = null;
        if (isVideo(e) || isAudio(e)) {
            i = new Intent(act, PlayerActivity.class);
        } else if (isImage(e)) {
            i = new Intent(act, ImageActivity.class);
        } else if (e.equals("pdf")) {
            i = new Intent(act, PdfActivity.class);
        } else if (e.equals("db") || e.equals("sqlite") || e.equals("sqlite3")) {
            i = new Intent(act, SqliteActivity.class);
        } else if (isArchive(f.getName())) {
            i = new Intent(act, ArchiveActivity.class);
        } else if (isText(e) || isOffice(e) || e.equals("apk") || e.equals("doc") || e.equals("xls") || e.equals("ppt")) {
            i = new Intent(act, TextActivity.class);
        }
        if (i != null) {
            i.putExtra("path", f.getAbsolutePath());
            act.startActivity(i);
        } else {
            openExternal(act, f);
        }
    }

    /** Jo type app ke andar nahi khulta, use dusri installed app se kholo. */
    public static void openExternal(Context ctx, File f) {
        try {
            Uri uri = androidx.core.content.FileProvider.getUriForFile(ctx,
                    ctx.getPackageName() + ".fileprovider", f);
            Intent i = new Intent(Intent.ACTION_VIEW);
            i.setDataAndType(uri, mimeOf(f));
            i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
            ctx.startActivity(Intent.createChooser(i, "Open with which app?"));
        } catch (Exception ex) {
            // FileProvider na ho to seedha dusra raasta: system ko bol do
            try {
                Intent i = new Intent(Intent.ACTION_VIEW);
                i.setDataAndType(Uri.fromFile(f), mimeOf(f));
                ctx.startActivity(Intent.createChooser(i, "Open with which app?"));
            } catch (Exception ex2) {
                Toast.makeText(ctx, "No app found that can open this file", Toast.LENGTH_LONG).show();
            }
        }
    }

    /** Open As - type zabardasti chuno: 0 Text/Editor, 1 Photo, 2 Video/Audio, 3 PDF, 4 Archive, 5 Hex, 6 External */
    public static void openAs(Activity act, File f, int type) {
        addRecentSafe(act, f);
        Intent i;
        switch (type) {
            case 0:
                // Text file hai to editor, warna viewer
                if (isText(extOf(f)) && f.length() <= 2 * 1024 * 1024) i = new Intent(act, EditorActivity.class);
                else i = new Intent(act, TextActivity.class);
                break;
            case 1: i = new Intent(act, ImageActivity.class); break;
            case 2: i = new Intent(act, PlayerActivity.class); break;
            case 3: i = new Intent(act, PdfActivity.class); break;
            case 4: i = new Intent(act, ArchiveActivity.class); break;
            case 5: i = new Intent(act, HexActivity.class); break;
            default: openExternal(act, f); return;
        }
        i.putExtra("path", f.getAbsolutePath());
        act.startActivity(i);
    }

    private static void addRecentSafe(Context ctx, File f) {
        try { MainActivity.addRecent(ctx, f.getAbsolutePath()); } catch (Exception ignored) {}
    }

    public static void shareMultiple(Context ctx, java.util.List<File> files) {
        try {
            ArrayList<Uri> uris = new ArrayList<>();
            for (File f : files) {
                if (f.isFile()) uris.add(androidx.core.content.FileProvider.getUriForFile(ctx,
                        ctx.getPackageName() + ".fileprovider", f));
            }
            if (uris.isEmpty()) {
                Toast.makeText(ctx, "Select files only for sharing (folders cannot be shared)", Toast.LENGTH_LONG).show();
                return;
            }
            Intent i = new Intent(Intent.ACTION_SEND_MULTIPLE);
            i.setType("*/*");
            i.putParcelableArrayListExtra(Intent.EXTRA_STREAM, uris);
            i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
            ctx.startActivity(Intent.createChooser(i, "Share"));
        } catch (Exception ex) {
            Toast.makeText(ctx, "Share failed: " + ex.getMessage(), Toast.LENGTH_SHORT).show();
        }
    }

    public static void share(Context ctx, File f) {
        try {
            Uri uri = androidx.core.content.FileProvider.getUriForFile(ctx,
                    ctx.getPackageName() + ".fileprovider", f);
            Intent i = new Intent(Intent.ACTION_SEND);
            i.setType(mimeOf(f));
            i.putExtra(Intent.EXTRA_STREAM, uri);
            i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
            ctx.startActivity(Intent.createChooser(i, "Share"));
        } catch (Exception ex) {
            Toast.makeText(ctx, "Share failed: " + ex.getMessage(), Toast.LENGTH_SHORT).show();
        }
    }

    public static void confirmDelete(Activity act, File f, Runnable after) {
        new AlertDialog.Builder(act)
            .setTitle("Delete karein?")
            .setMessage(f.getName())
            .setNegativeButton("Nahi", null)
            .setPositiveButton("Delete", (d, w) -> {
                if (deleteRec(f)) Toast.makeText(act, "Deleted", Toast.LENGTH_SHORT).show();
                else Toast.makeText(act, "Delete failed", Toast.LENGTH_SHORT).show();
                if (after != null) after.run();
            }).show();
    }

    public static boolean deleteRec(File f) {
        if (f.isDirectory()) {
            File[] kids = f.listFiles();
            if (kids != null) for (File k : kids) deleteRec(k);
        }
        return f.delete();
    }

    /** Path traversal rokna - archive se nikalti file cache folder ke bahar na jaye. */
    public static File safeChild(File dir, String entryName) {
        String clean = entryName.replace('\\', '/');
        // ".." hisse hata do
        StringBuilder sb = new StringBuilder();
        for (String part : clean.split("/")) {
            if (part.equals("..") || part.equals(".")) continue;
            if (sb.length() > 0) sb.append('/');
            sb.append(part);
        }
        return new File(dir, sb.toString());
    }
}
