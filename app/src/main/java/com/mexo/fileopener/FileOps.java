package com.mexo.fileopener;

import java.io.BufferedInputStream;
import java.io.BufferedOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.security.MessageDigest;
import java.util.List;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

/** File operations - copy / move / zip banana / hash. Pure Java IO. */
public class FileOps {

    public static File uniqueDest(File dir, String name) {
        File f = new File(dir, name);
        if (!f.exists()) return f;
        String base = name, ext = "";
        int i = name.lastIndexOf('.');
        if (i > 0) { base = name.substring(0, i); ext = name.substring(i); }
        int n = 1;
        while (true) {
            File c = new File(dir, base + " (" + n + ")" + ext);
            if (!c.exists()) return c;
            n++;
        }
    }

    public static void copyRec(File src, File destDir) throws Exception {
        File dest = uniqueDest(destDir, src.getName());
        copyTo(src, dest);
    }

    private static void copyTo(File src, File dest) throws Exception {
        if (src.isDirectory()) {
            if (!dest.exists()) dest.mkdirs();
            File[] kids = src.listFiles();
            if (kids != null) for (File k : kids) copyTo(k, new File(dest, k.getName()));
        } else {
            if (dest.getParentFile() != null) dest.getParentFile().mkdirs();
            try (InputStream is = new BufferedInputStream(new FileInputStream(src));
                 FileOutputStream os = new FileOutputStream(dest)) {
                byte[] buf = new byte[64 * 1024];
                int n;
                while ((n = is.read(buf)) > 0) os.write(buf, 0, n);
            }
            dest.setLastModified(src.lastModified());
        }
    }

    public static void moveRec(File src, File destDir) throws Exception {
        File dest = new File(destDir, src.getName());
        if (dest.exists()) dest = uniqueDest(destDir, src.getName());
        if (!src.renameTo(dest)) {
            copyTo(src, dest);
            FileUtil.deleteRec(src);
        }
    }

    public static long folderSize(File f) {
        if (f == null || !f.exists()) return 0;
        if (!f.isDirectory()) return f.length();
        long total = 0;
        File[] kids = f.listFiles();
        if (kids != null) for (File k : kids) total += folderSize(k);
        return total;
    }

    public static int[] countItems(File f) {
        int[] c = new int[2]; // [files, folders]
        if (f == null || !f.exists()) return c;
        if (!f.isDirectory()) { c[0] = 1; return c; }
        File[] kids = f.listFiles();
        if (kids != null) for (File k : kids) {
            if (k.isDirectory()) { c[1]++; int[] sub = countItems(k); c[0] += sub[0]; c[1] += sub[1]; }
            else c[0]++;
        }
        return c;
    }

    public static String hash(File f, String algo) {
        try {
            MessageDigest md = MessageDigest.getInstance(algo);
            try (InputStream is = new BufferedInputStream(new FileInputStream(f))) {
                byte[] buf = new byte[64 * 1024];
                int n;
                while ((n = is.read(buf)) > 0) md.update(buf, 0, n);
            }
            StringBuilder sb = new StringBuilder();
            for (byte b : md.digest()) sb.append(String.format("%02x", b));
            return sb.toString();
        } catch (Exception e) {
            return "(could not calculate)";
        }
    }

    /** Chuni hui files/folders ko ek ZIP me daalo. destZip = pura path. */
    public static void zipFiles(List<File> items, File destZip) throws Exception {
        try (ZipOutputStream zos = new ZipOutputStream(
                new BufferedOutputStream(new FileOutputStream(destZip)))) {
            for (File item : items) addToZip(zos, item, item.getName());
        }
    }

    private static void addToZip(ZipOutputStream zos, File f, String entryName) throws Exception {
        if (f.isDirectory()) {
            File[] kids = f.listFiles();
            if (kids == null || kids.length == 0) {
                zos.putNextEntry(new ZipEntry(entryName + "/"));
                zos.closeEntry();
            } else {
                for (File k : kids) addToZip(zos, k, entryName + "/" + k.getName());
            }
            return;
        }
        zos.putNextEntry(new ZipEntry(entryName));
        try (InputStream is = new BufferedInputStream(new FileInputStream(f))) {
            byte[] buf = new byte[64 * 1024];
            int n;
            while ((n = is.read(buf)) > 0) zos.write(buf, 0, n);
        }
        zos.closeEntry();
    }
}
