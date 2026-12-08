package com.mexo.fileopener;

import java.io.ByteArrayInputStream;
import java.io.File;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

/** Minimal binary AndroidManifest.xml (AXML) decoder.
 *  Reads the string pool and start/end element chunks and prints readable XML.
 *  Beta: unusual typed values may print as raw numbers. */
public class AxmlUtil {

    public static String decodeManifestFromApk(File apk) throws Exception {
        try (ZipFile zf = new ZipFile(apk)) {
            ZipEntry e = zf.getEntry("AndroidManifest.xml");
            if (e == null) return "(AndroidManifest.xml not found in this APK)";
            try (InputStream is = zf.getInputStream(e)) {
                byte[] data = readAll(is);
                return decode(data);
            }
        }
    }

    private static byte[] readAll(InputStream is) throws Exception {
        java.io.ByteArrayOutputStream bos = new java.io.ByteArrayOutputStream();
        byte[] buf = new byte[8192]; int n;
        while ((n = is.read(buf)) > 0) bos.write(buf, 0, n);
        return bos.toByteArray();
    }

    private static int u16(byte[] d, int o) { return (d[o] & 0xFF) | ((d[o + 1] & 0xFF) << 8); }
    private static int u32(byte[] d, int o) {
        return (d[o] & 0xFF) | ((d[o + 1] & 0xFF) << 8) | ((d[o + 2] & 0xFF) << 16) | ((d[o + 3] & 0xFF) << 24);
    }

    public static String decode(byte[] data) {
        List<String> strings = new ArrayList<>();
        StringBuilder out = new StringBuilder();
        int pos = 8; // file header
        int depth = 0;
        while (pos + 8 <= data.length) {
            int type = u16(data, pos);
            int size = u32(data, pos + 4);
            if (size <= 0) break;
            if (type == 0x0001) { // string pool
                parseStringPool(data, pos, strings);
            } else if (type == 0x0102) { // start element
                int attrStart = u16(data, pos + 24);
                int attrSize = u16(data, pos + 26);
                int attrCount = u16(data, pos + 28);
                int nameIdx = u32(data, pos + 20);
                indent(out, depth);
                out.append('<').append(str(strings, nameIdx));
                int aoff = pos + 16 + attrStart;
                for (int i = 0; i < attrCount; i++) {
                    int ao = aoff + i * attrSize;
                    if (ao + 20 > data.length) break;
                    int aName = u32(data, ao + 4);
                    int aRaw = u32(data, ao + 8);
                    int aType = data[ao + 15] & 0xFF;
                    int aData = u32(data, ao + 16);
                    out.append(' ').append(str(strings, aName)).append("=\"")
                       .append(value(strings, aRaw, aType, aData)).append('"');
                }
                out.append(">\n");
                depth++;
            } else if (type == 0x0103) { // end element
                depth = Math.max(0, depth - 1);
                int nameIdx = u32(data, pos + 20);
                indent(out, depth);
                out.append("</").append(str(strings, nameIdx)).append(">\n");
            } else if (type == 0x0104) { // text
                int idx = u32(data, pos + 16);
                indent(out, depth);
                out.append(str(strings, idx)).append('\n');
            }
            pos += size;
        }
        return out.length() == 0 ? "(Could not decode - unsupported AXML variant)" : out.toString();
    }

    private static void indent(StringBuilder out, int depth) {
        for (int i = 0; i < depth; i++) out.append("  ");
    }

    private static String str(List<String> pool, int idx) {
        if (idx < 0 || idx >= pool.size()) return "?";
        return pool.get(idx);
    }

    private static String value(List<String> pool, int raw, int type, int dataVal) {
        if (raw >= 0) return str(pool, raw);
        switch (type) {
            case 0x03: return str(pool, dataVal); // string
            case 0x10: return String.valueOf(dataVal); // int dec
            case 0x11: return "0x" + Integer.toHexString(dataVal); // int hex
            case 0x12: return dataVal != 0 ? "true" : "false"; // boolean
            case 0x01: return "@" + Integer.toHexString(dataVal); // reference
            case 0x02: return "?" + Integer.toHexString(dataVal); // attribute ref
            default: return "0x" + Integer.toHexString(dataVal);
        }
    }

    private static void parseStringPool(byte[] d, int chunkStart, List<String> strings) {
        int count = u32(d, chunkStart + 8);
        int flags = u32(d, chunkStart + 16);
        int stringsStart = u32(d, chunkStart + 20);
        boolean utf8 = (flags & (1 << 8)) != 0;
        int offsetsPos = chunkStart + 28;
        for (int i = 0; i < count; i++) {
            int off = u32(d, offsetsPos + i * 4);
            int p = chunkStart + stringsStart + off;
            try {
                if (utf8) {
                    // skip u8 length(s)
                    int len = d[p] & 0xFF; p++;
                    if ((len & 0x80) != 0) p++;
                    int blen = d[p] & 0xFF; p++;
                    if ((blen & 0x80) != 0) { blen = ((blen & 0x7F) << 8) | (d[p] & 0xFF); p++; }
                    strings.add(new String(d, p, Math.max(0, blen), StandardCharsets.UTF_8));
                } else {
                    int len = u16(d, p); p += 2;
                    if ((len & 0x8000) != 0) { len = ((len & 0x7FFF) << 16) | u16(d, p); p += 2; }
                    strings.add(new String(d, p, len * 2, StandardCharsets.UTF_16LE));
                }
            } catch (Exception e) {
                strings.add("");
            }
        }
    }
}
