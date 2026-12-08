package com.mexo.fileopener;

import android.app.Activity;
import android.app.AlertDialog;
import android.graphics.Color;
import android.graphics.Typeface;
import android.os.Bundle;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;

/** Text Editor - MT Manager jaisa: padho, badlo, Save karo, text me dhundho.
 *  Limit: 2 MB se badi file edit nahi hogi (padhne ke liye Text viewer hai). */
public class EditorActivity extends Activity {

    private File file;
    private EditText edit;
    private String lastQuery = "";
    private int findPos = 0;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        file = new File(getIntent().getStringExtra("path"));

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(Color.parseColor("#121212"));

        TextView title = new TextView(this);
        title.setText("✏️ " + file.getName());
        title.setTextColor(Color.WHITE);
        title.setTextSize(15);
        title.setPadding(24, 24, 24, 8);
        root.addView(title);

        LinearLayout bar = new LinearLayout(this);
        bar.setOrientation(LinearLayout.HORIZONTAL);
        bar.setPadding(12, 4, 12, 8);
        Button find = new Button(this); find.setText("🔍 Dhundho");
        find.setOnClickListener(v -> askFind());
        bar.addView(find, lp());
        Button save = new Button(this); save.setText("💾 Save");
        save.setOnClickListener(v -> save());
        bar.addView(save, lp());
        root.addView(bar);

        edit = new EditText(this);
        edit.setTextColor(Color.parseColor("#E8E8E8"));
        edit.setTextSize(13);
        edit.setTypeface(Typeface.MONOSPACE);
        edit.setGravity(android.view.Gravity.TOP | android.view.Gravity.START);
        edit.setPadding(20, 16, 20, 16);
        root.addView(edit, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1));

        setContentView(root);

        if (file.length() > 2 * 1024 * 1024) {
            edit.setText("");
            Toast.makeText(this, "File 2 MB se badi hai - edit nahi hogi, viewer me padho", Toast.LENGTH_LONG).show();
            edit.setEnabled(false);
            return;
        }
        new Thread(() -> {
            try {
                String text = new String(Files.readAllBytes(file.toPath()), StandardCharsets.UTF_8);
                runOnUiThread(() -> edit.setText(text));
            } catch (Exception e) {
                runOnUiThread(() -> Toast.makeText(this, "File padh nahi paya", Toast.LENGTH_LONG).show());
            }
        }).start();
    }

    private LinearLayout.LayoutParams lp() {
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1);
        p.setMargins(4, 0, 4, 0);
        return p;
    }

    private void askFind() {
        EditText in = new EditText(this);
        in.setText(lastQuery);
        new AlertDialog.Builder(this)
            .setTitle("Kya dhundhna hai?")
            .setView(in)
            .setNegativeButton("Band", null)
            .setPositiveButton("Dhundho", (d, w) -> {
                lastQuery = in.getText().toString();
                findNext();
            }).show();
    }

    private void findNext() {
        if (lastQuery.isEmpty()) return;
        String all = edit.getText().toString();
        int idx = all.toLowerCase().indexOf(lastQuery.toLowerCase(), findPos);
        if (idx < 0) {
            findPos = 0;
            idx = all.toLowerCase().indexOf(lastQuery.toLowerCase(), 0);
        }
        if (idx < 0) {
            Toast.makeText(this, "Nahi mila: " + lastQuery, Toast.LENGTH_SHORT).show();
            return;
        }
        findPos = idx + lastQuery.length();
        edit.requestFocus();
        edit.setSelection(idx, idx + lastQuery.length());
    }

    private void save() {
        new Thread(() -> {
            try {
                Files.write(file.toPath(), edit.getText().toString().getBytes(StandardCharsets.UTF_8));
                runOnUiThread(() -> Toast.makeText(this, "Save ho gaya ✅", Toast.LENGTH_SHORT).show());
            } catch (Exception e) {
                runOnUiThread(() -> Toast.makeText(this, "Save fail: " + e.getMessage(), Toast.LENGTH_LONG).show());
            }
        }).start();
    }
}
