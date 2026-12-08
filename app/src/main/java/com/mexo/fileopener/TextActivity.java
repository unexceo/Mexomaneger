package com.mexo.fileopener;

import android.app.Activity;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.graphics.Typeface;
import android.os.Bundle;
import android.text.method.ScrollingMovementMethod;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileInputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;

/** Text / CSV / JSON / XML viewer + DOCX-XLSX-PPTX ka text + APK info.
 *  Badi file chunk me padhta hai - pehle 200KB, 'Aur padho' par agla hissa. */
public class TextActivity extends Activity {

    private File file;
    private TextView tv, infoTv;
    private long offset = 0;
    private static final int CHUNK = 200 * 1024;
    private boolean officeDone = false, apkDone = false;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        file = new File(getIntent().getStringExtra("path"));
        String e = FileUtil.extOf(file);

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(Color.parseColor("#121212"));

        TextView title = new TextView(this);
        title.setText(FileUtil.icon(file.getName(), false) + " " + file.getName());
        title.setTextColor(Color.WHITE);
        title.setTextSize(15);
        title.setPadding(24, 24, 24, 4);
        root.addView(title);

        infoTv = new TextView(this);
        infoTv.setTextColor(Color.parseColor("#AAAAAA"));
        infoTv.setTextSize(12);
        infoTv.setPadding(24, 0, 24, 12);
        infoTv.setText("Size: " + FileUtil.sizeStr(file.length()));
        root.addView(infoTv);

        ScrollView sv = new ScrollView(this);
        tv = new TextView(this);
        tv.setTextColor(Color.parseColor("#E8E8E8"));
        tv.setTextSize(13);
        tv.setTypeface(Typeface.MONOSPACE);
        tv.setPadding(24, 16, 24, 16);
        tv.setMovementMethod(new ScrollingMovementMethod());
        sv.addView(tv);
        root.addView(sv, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1));

        Button more = new Button(this);
        more.setText("⬇ Aur padho (agla hissa)");
        more.setOnClickListener(v -> loadMore());
        root.addView(more);

        if (FileUtil.isText(e)) {
            Button editBtn = new Button(this);
            editBtn.setText("✏ Edit karo (Editor)");
            editBtn.setOnClickListener(v -> {
                android.content.Intent i = new android.content.Intent(this, EditorActivity.class);
                i.putExtra("path", file.getAbsolutePath());
                startActivity(i);
            });
            root.addView(editBtn);
        }

        Button hexBtn = new Button(this);
        hexBtn.setText("🔢 Hex me dekho");
        hexBtn.setOnClickListener(v -> {
            android.content.Intent i = new android.content.Intent(this, HexActivity.class);
            i.putExtra("path", file.getAbsolutePath());
            startActivity(i);
        });
        root.addView(hexBtn);

        Button ext = new Button(this);
        ext.setText("↗ Dusri app se kholo");
        ext.setOnClickListener(v -> FileUtil.openExternal(this, file));
        root.addView(ext);

        setContentView(root);

        if (FileUtil.isOffice(e)) {
            loadOffice();
        } else if (e.equals("apk")) {
            loadApkInfo();
        } else if (e.equals("doc") || e.equals("xls") || e.equals("ppt")) {
            tv.setText("Ye purana Office format (" + e + ") hai - iska andar ka text nikaalna mushkil hai.\n\n'Dusri app se kholo' dabakar kisi Office app se kholo, ya file ko .docx/.xlsx me badal kar try karo.");
            officeDone = true;
        } else {
            loadMore();
        }
    }

    private void loadMore() {
        if (officeDone || apkDone) {
            Toast.makeText(this, "Poora content upar dikh raha hai", Toast.LENGTH_SHORT).show();
            return;
        }
        new Thread(() -> {
            try {
                String text = readChunk();
                runOnUiThread(() -> {
                    if (text == null) {
                        Toast.makeText(this, "File khatam ho gayi", Toast.LENGTH_SHORT).show();
                    } else {
                        tv.append(text);
                    }
                });
            } catch (Exception ex) {
                runOnUiThread(() -> Toast.makeText(this, "Padh nahi paya: " + ex.getMessage(), Toast.LENGTH_LONG).show());
            }
        }).start();
    }

    private String readChunk() throws Exception {
        String e = FileUtil.extOf(file);
        boolean isCsv = e.equals("csv") || e.equals("tsv");
        String sep = e.equals("tsv") ? "\t" : ",";
        try (BufferedReader br = new BufferedReader(
                new InputStreamReader(new FileInputStream(file), StandardCharsets.UTF_8))) {
            long skipped = br.skip(offset);
            if (skipped <= 0 && offset > 0) return null;
            StringBuilder sb = new StringBuilder();
            char[] buf = new char[8192];
            int total = 0;
            // CSV ko line-by-line padhkar " | " se jodo taaki table lage
            if (isCsv) {
                String line;
                int rows = 0;
                while ((line = br.readLine()) != null && rows < 800) {
                    sb.append(line.replace(sep, "  |  ")).append('\n');
                    total += line.length() + 1;
                    rows++;
                    if (total > CHUNK) break;
                }
                if (rows == 0) return null;
                offset += total;
                return sb.toString();
            }
            int n;
            while ((n = br.read(buf)) > 0) {
                sb.append(buf, 0, n);
                total += n;
                if (total >= CHUNK) break;
            }
            if (total == 0) return null;
            offset += total;
            return sb.toString();
        }
    }

    private void loadOffice() {
        infoTv.setText("Size: " + FileUtil.sizeStr(file.length()) + "  •  Office file ka text nikala ja raha hai...");
        new Thread(() -> {
            try {
                String text = OfficeUtil.extractText(file, 400 * 1024);
                runOnUiThread(() -> {
                    tv.setText(text);
                    officeDone = true;
                    infoTv.setText("Size: " + FileUtil.sizeStr(file.length()) + "  •  Sirf text dikh raha hai, design/formatting nahi");
                });
            } catch (Exception ex) {
                runOnUiThread(() -> {
                    tv.setText("Text nahi nikal paya: " + ex.getMessage() + "\n\n'Dusri app se kholo' try karo.");
                    officeDone = true;
                });
            }
        }).start();
    }

    private void loadApkInfo() {
        try {
            PackageManager pm = getPackageManager();
            PackageInfo pi = pm.getPackageArchiveInfo(file.getAbsolutePath(), 0);
            if (pi != null) {
                StringBuilder sb = new StringBuilder();
                sb.append("📦 APK Info\n\n");
                sb.append("Package: ").append(pi.packageName).append('\n');
                sb.append("Version: ").append(pi.versionName).append(" (").append(pi.getLongVersionCode()).append(")\n");
                sb.append("Size: ").append(FileUtil.sizeStr(file.length())).append('\n');
                if (pi.applicationInfo != null) {
                    pi.applicationInfo.sourceDir = file.getAbsolutePath();
                    pi.applicationInfo.publicSourceDir = file.getAbsolutePath();
                    sb.append("App naam: ").append(pm.getApplicationLabel(pi.applicationInfo)).append('\n');
                }
                sb.append("\nInstall karna hai to file par kisi file manager se tap karo, ya 'Dusri app se kholo' dabao.");
                tv.setText(sb.toString());
            } else {
                tv.setText("Ye APK padh nahi paya - file kharab ho sakti hai.");
            }
        } catch (Exception ex) {
            tv.setText("APK info nahi mili: " + ex.getMessage());
        }
        apkDone = true;
    }
}
