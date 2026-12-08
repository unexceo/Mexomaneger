package com.mexo.fileopener;

import android.app.Activity;
import android.graphics.Color;
import android.graphics.Typeface;
import android.os.Bundle;
import android.os.Environment;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.io.BufferedReader;
import java.io.File;
import java.io.InputStreamReader;

/** Simple terminal simulator - runs /system/bin/sh commands inside storage.
 *  Note: Android limits what a normal app can do - no root commands. */
public class TerminalActivity extends Activity {

    private TextView out;
    private EditText input;
    private ScrollView sv;
    private File workDir;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        String start = getIntent().getStringExtra("path");
        workDir = (start != null && new File(start).isDirectory())
                ? new File(start) : Environment.getExternalStorageDirectory();

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(Color.BLACK);

        TextView title = new TextView(this);
        title.setText("> Terminal Simulator");
        title.setTextColor(Color.parseColor("#B9F6CA"));
        title.setTextSize(15);
        title.setPadding(24, 24, 24, 8);
        root.addView(title);

        sv = new ScrollView(this);
        out = new TextView(this);
        out.setTextColor(Color.parseColor("#E0E0E0"));
        out.setTextSize(12);
        out.setTypeface(Typeface.MONOSPACE);
        out.setPadding(20, 12, 20, 12);
        out.setText("Working folder: " + workDir.getAbsolutePath()
                + "\nTry: ls, pwd, cd Download, cat file.txt, mkdir test\n(No root access - normal app limits apply)\n\n");
        sv.addView(out);
        root.addView(sv, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1));

        LinearLayout bar = new LinearLayout(this);
        bar.setOrientation(LinearLayout.HORIZONTAL);
        bar.setPadding(12, 8, 12, 16);
        input = new EditText(this);
        input.setHint("Type a command...");
        input.setHintTextColor(Color.parseColor("#888888"));
        input.setTextColor(Color.WHITE);
        input.setSingleLine(true);
        input.setTypeface(Typeface.MONOSPACE);
        bar.addView(input, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
        Button run = new Button(this);
        run.setText("Run");
        run.setOnClickListener(v -> runCmd());
        bar.addView(run);
        root.addView(bar);

        setContentView(root);
    }

    private void runCmd() {
        String cmd = input.getText().toString().trim();
        if (cmd.isEmpty()) return;
        input.setText("");
        out.append("$ " + cmd + "\n");
        // Built-in cd handling so the working folder persists
        if (cmd.equals("cd") || cmd.startsWith("cd ")) {
            String target = cmd.length() > 3 ? cmd.substring(3).trim() : "";
            File dest = target.isEmpty() ? Environment.getExternalStorageDirectory()
                    : (target.startsWith("/") ? new File(target) : new File(workDir, target));
            if (dest.isDirectory()) { workDir = dest; out.append("Now in: " + workDir.getAbsolutePath() + "\n"); }
            else out.append("cd: no such folder\n");
            scrollDown();
            return;
        }
        if (cmd.equals("clear")) { out.setText(""); return; }
        new Thread(() -> {
            String result;
            try {
                Process p = new ProcessBuilder("/system/bin/sh", "-c", cmd)
                        .directory(workDir)
                        .redirectErrorStream(true)
                        .start();
                StringBuilder sb = new StringBuilder();
                try (BufferedReader br = new BufferedReader(new InputStreamReader(p.getInputStream()))) {
                    String line;
                    while ((line = br.readLine()) != null) {
                        sb.append(line).append('\n');
                        if (sb.length() > 200 * 1024) { sb.append("... (output cut)\n"); break; }
                    }
                }
                p.waitFor();
                result = sb.length() == 0 ? "(no output)\n" : sb.toString();
            } catch (Exception e) {
                result = "Error: " + e.getMessage() + "\n";
            }
            final String r = result;
            runOnUiThread(() -> { out.append(r); scrollDown(); });
        }).start();
    }

    private void scrollDown() {
        sv.post(() -> sv.fullScroll(ScrollView.FOCUS_DOWN));
    }
}
