package com.mexo.fileopener;

import android.app.Activity;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.graphics.Color;
import android.os.Bundle;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.SeekBar;
import android.widget.TextView;
import android.widget.Toast;

/** Screen Color Picker tool - pick a color with RGB sliders, copy its hex code. */
public class ColorActivity extends Activity {

    private View preview;
    private TextView hexTv;
    private int r = 30, g = 136, b = 229;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(Color.parseColor("#121212"));
        root.setPadding(28, 30, 28, 20);

        TextView title = new TextView(this);
        title.setText("🎨 Screen Color Picker");
        title.setTextColor(Color.WHITE);
        title.setTextSize(19);
        root.addView(title);

        preview = new View(this);
        LinearLayout.LayoutParams plp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 260);
        plp.setMargins(0, 20, 0, 10);
        root.addView(preview, plp);

        hexTv = new TextView(this);
        hexTv.setTextColor(Color.WHITE);
        hexTv.setTextSize(18);
        hexTv.setGravity(android.view.Gravity.CENTER);
        root.addView(hexTv);

        root.addView(slider("Red", 0));
        root.addView(slider("Green", 1));
        root.addView(slider("Blue", 2));

        Button copy = new Button(this);
        copy.setText("Copy Hex Code");
        copy.setOnClickListener(v -> {
            ClipboardManager cm = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
            cm.setPrimaryClip(ClipData.newPlainText("color", hexTv.getText().toString()));
            Toast.makeText(this, "Copied: " + hexTv.getText(), Toast.LENGTH_SHORT).show();
        });
        LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        clp.setMargins(0, 22, 0, 0);
        root.addView(copy, clp);

        setContentView(root);
        update();
    }

    private LinearLayout slider(String label, int channel) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.VERTICAL);
        TextView tv = new TextView(this);
        tv.setText(label);
        tv.setTextColor(Color.parseColor("#CCCCCC"));
        tv.setTextSize(13);
        row.addView(tv);
        SeekBar sb = new SeekBar(this);
        sb.setMax(255);
        sb.setProgress(channel == 0 ? r : channel == 1 ? g : b);
        sb.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            public void onProgressChanged(SeekBar s, int p, boolean fromUser) {
                if (channel == 0) r = p; else if (channel == 1) g = p; else b = p;
                update();
            }
            public void onStartTrackingTouch(SeekBar s) {}
            public void onStopTrackingTouch(SeekBar s) {}
        });
        row.addView(sb);
        return row;
    }

    private void update() {
        int c = Color.rgb(r, g, b);
        preview.setBackgroundColor(c);
        hexTv.setText(String.format("#%02X%02X%02X", r, g, b));
    }
}
