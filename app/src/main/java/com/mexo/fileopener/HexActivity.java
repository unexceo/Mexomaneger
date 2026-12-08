package com.mexo.fileopener;

import android.app.Activity;
import android.graphics.Color;
import android.graphics.Typeface;
import android.os.Bundle;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.io.File;
import java.io.RandomAccessFile;

/** Hex viewer - kisi bhi file ke andar ke bytes hex me dekho (MT jaisa).
 *  Ek baar me 16 KB, 'Aur dekho' se agla hissa. */
public class HexActivity extends Activity {

    private File file;
    private TextView tv;
    private long offset = 0;
    private static final int CHUNK = 16 * 1024;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        file = new File(getIntent().getStringExtra("path"));

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(Color.parseColor("#121212"));

        TextView title = new TextView(this);
        title.setText("🔢 Hex: " + file.getName() + " (" + FileUtil.sizeStr(file.length()) + ")");
        title.setTextColor(Color.WHITE);
        title.setTextSize(14);
        title.setPadding(24, 24, 24, 12);
        root.addView(title);

        ScrollView sv = new ScrollView(this);
        tv = new TextView(this);
        tv.setTextColor(Color.parseColor("#B9F6CA"));
        tv.setTextSize(11);
        tv.setTypeface(Typeface.MONOSPACE);
        tv.setPadding(16, 12, 16, 12);
        sv.addView(tv);
        root.addView(sv, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1));

        Button more = new Button(this);
        more.setText("⬇ Aur dekho (agla hissa)");
        more.setOnClickListener(v -> load());
        root.addView(more);

        setContentView(root);
        load();
    }

    private void load() {
        new Thread(() -> {
            try {
                String dump;
                try (RandomAccessFile raf = new RandomAccessFile(file, "r")) {
                    if (offset >= raf.length()) {
                        runOnUiThread(() -> Toast.makeText(this, "File khatam", Toast.LENGTH_SHORT).show());
                        return;
                    }
                    raf.seek(offset);
                    byte[] buf = new byte[CHUNK];
                    int n = raf.read(buf);
                    dump = dump(buf, n, offset);
                    offset += n;
                }
                final String d = dump;
                runOnUiThread(() -> tv.append(d));
            } catch (Exception e) {
                runOnUiThread(() -> Toast.makeText(this, "Padh nahi paya", Toast.LENGTH_SHORT).show());
            }
        }).start();
    }

    private String dump(byte[] buf, int n, long base) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < n; i += 16) {
            sb.append(String.format("%08x  ", base + i));
            StringBuilder ascii = new StringBuilder();
            for (int j = 0; j < 16; j++) {
                if (i + j < n) {
                    int v = buf[i + j] & 0xFF;
                    sb.append(String.format("%02x ", v));
                    ascii.append(v >= 32 && v < 127 ? (char) v : '.');
                } else sb.append("   ");
            }
            sb.append(" |").append(ascii).append("|\n");
        }
        return sb.toString();
    }
}
