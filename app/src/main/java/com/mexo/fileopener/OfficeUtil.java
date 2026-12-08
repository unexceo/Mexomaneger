package com.mexo.fileopener;

import java.io.BufferedInputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

/** DOCX / XLSX / PPTX andar se ZIP hote hain - unke XML se text nikaalna.
 *  Koi bahari library nahi, isiliye halka aur tez hai.
 *  Limit: sirf text/content dikhega, asal formatting/design nahi. */
public class OfficeUtil {

    public static String extractText(File f, int maxChars) throws Exception {
        String e = FileUtil.extOf(f);
        if (e.equals("docx")) return docx(f, maxChars);
        if (e.equals("xlsx")) return xlsx(f, maxChars);
        if (e.equals("pptx")) return pptx(f, maxChars);
        return "Is format (" + e + ") ka andar ka text nikaalna v1 me nahi hai.\n'Dusri app se kholo' wala raasta try karo.";
    }

    private static String readEntry(File f, String wanted) throws Exception {
        try (ZipInputStream zis = new ZipInputStream(new BufferedInputStream(new FileInputStream(f)))) {
            ZipEntry en;
            byte[] buf = new byte[8192];
            while ((en = zis.getNextEntry()) != null) {
                if (en.getName().equals(wanted)) {
                    StringBuilder sb = new StringBuilder();
                    int n;
                    while ((n = zis.read(buf)) > 0) {
                        sb.append(new String(buf, 0, n, "UTF-8"));
                        if (sb.length() > 8 * 1024 * 1024) break; // 8MB se badi XML rok do
                    }
                    return sb.toString();
                }
            }
        }
        return null;
    }

    private static List<String> readSheets(File f) throws Exception {
        List<String> names = new ArrayList<>();
        try (ZipInputStream zis = new ZipInputStream(new BufferedInputStream(new FileInputStream(f)))) {
            ZipEntry en;
            while ((en = zis.getNextEntry()) != null) {
                String n = en.getName();
                if (n.startsWith("xl/worksheets/sheet") && n.endsWith(".xml")) names.add(n);
                if (n.startsWith("ppt/slides/slide") && n.endsWith(".xml")) names.add(n);
            }
        }
        return names;
    }

    /** XML tags ke beech ka text nikaalo - <w:t>, <a:t>, <v>, <t> sab ke liye kaam karega */
    private static String textBetweenTags(String xml, String closeMarker) {
        StringBuilder out = new StringBuilder();
        // </w:p> aur row/slide markers par nayi line
        String s = xml.replace(closeMarker, closeMarker + "\n@@NL@@");
        int i = 0;
        while (i < s.length()) {
            int lt = s.indexOf('<', i);
            if (lt < 0) break;
            // text node = pichhle '>' ke baad se is '<' tak
            if (lt > i) {
                String txt = unescape(s.substring(i, lt).trim());
                if (!txt.isEmpty()) {
                    if (txt.equals("@@NL@@")) out.append('\n');
                    else { out.append(txt); out.append(' '); }
                }
            }
            int gt = s.indexOf('>', lt);
            if (gt < 0) break;
            i = gt + 1;
        }
        return out.toString().replace("@@NL@@", "\n");
    }

    private static String unescape(String s) {
        return s.replace("&amp;", "&").replace("&lt;", "<").replace("&gt;", ">")
                .replace("&quot;", "\"").replace("&apos;", "'");
    }

    private static String docx(File f, int max) throws Exception {
        String xml = readEntry(f, "word/document.xml");
        if (xml == null) return "document.xml nahi mila - file kharab ho sakti hai.";
        String t = textBetweenTags(xml, "</w:p>");
        return t.length() > max ? t.substring(0, max) + "\n\n... (aage ka text kata - file bahut badi hai)" : t;
    }

    private static String xlsx(File f, int max) throws Exception {
        String shared = readEntry(f, "xl/sharedStrings.xml");
        List<String> sharedVals = new ArrayList<>();
        if (shared != null) {
            // <si> blocks se values
            String[] parts = shared.split("</si>");
            for (String p : parts) {
                String v = textBetweenTags(p + "</si>", "###none###").trim();
                sharedVals.add(v);
            }
        }
        StringBuilder out = new StringBuilder();
        List<String> sheets = readSheets(f);
        for (String sheet : sheets) {
            out.append("\n===== ").append(sheet).append(" =====\n");
            String xml = readEntry(f, sheet);
            if (xml == null) continue;
            // Har row </row> par khatam
            String[] rows = xml.split("</row>");
            int rowNo = 0;
            for (String row : rows) {
                rowNo++;
                StringBuilder line = new StringBuilder();
                // cells: <c ...><v>123</v> ya <c t="s"><v>index</v>
                int idx = 0;
                while (true) {
                    int vStart = row.indexOf("<v>", idx);
                    if (vStart < 0) break;
                    int vEnd = row.indexOf("</v>", vStart);
                    if (vEnd < 0) break;
                    String val = row.substring(vStart + 3, vEnd).trim();
                    // shared string index hai to asli text lo
                    int cStart = row.lastIndexOf("<c ", vStart);
                    if (cStart >= 0 && row.substring(cStart, Math.min(vStart, cStart + 80)).contains("t=\"s\"")) {
                        try {
                            int si = Integer.parseInt(val);
                            if (si >= 0 && si < sharedVals.size()) val = sharedVals.get(si);
                        } catch (Exception ignored) {}
                    }
                    if (line.length() > 0) line.append(" | ");
                    line.append(val);
                    idx = vEnd + 4;
                }
                // inline strings <is><t>text</t>
                if (line.length() == 0) {
                    String t = textBetweenTags(row, "###none###").trim();
                    if (!t.isEmpty()) line.append(t);
                }
                if (line.length() > 0) out.append(line).append('\n');
                if (out.length() > max) return out.substring(0, max) + "\n... (kata - badi file)";
                if (rowNo > 5000) { out.append("... (5000 rows ke baad roka)\n"); break; }
            }
        }
        return out.length() == 0 ? "Sheet me koi text/number nahi mila." : out.toString();
    }

    private static String pptx(File f, int max) throws Exception {
        StringBuilder out = new StringBuilder();
        List<String> slides = readSheets(f);
        java.util.Collections.sort(slides);
        int no = 0;
        for (String slide : slides) {
            no++;
            out.append("\n===== Slide ").append(no).append(" =====\n");
            String xml = readEntry(f, slide);
            if (xml == null) continue;
            out.append(textBetweenTags(xml, "</a:p>")).append('\n');
            if (out.length() > max) return out.substring(0, max) + "\n... (kata - badi file)";
        }
        return out.length() == 0 ? "Slides me text nahi mila." : out.toString();
    }
}
