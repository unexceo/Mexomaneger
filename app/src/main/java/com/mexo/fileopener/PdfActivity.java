package com.mexo.fileopener;

import android.app.Activity;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.graphics.pdf.PdfRenderer;
import android.os.Bundle;
import android.os.ParcelFileDescriptor;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import java.io.File;

/** PDF viewer - Android ke apne PdfRenderer par, ek page ek baar render hota hai. */
public class PdfActivity extends Activity {

    private PdfRenderer renderer;
    private PdfRenderer.Page page;
    private ImageView iv;
    private TextView pageTv;
    private int index = 0, count = 0;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        File file = new File(getIntent().getStringExtra("path"));

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(Color.parseColor("#212121"));

        TextView title = new TextView(this);
        title.setText("📕 " + file.getName());
        title.setTextColor(Color.WHITE);
        title.setTextSize(14);
        title.setPadding(24, 24, 24, 8);
        root.addView(title);

        iv = new ImageView(this);
        iv.setBackgroundColor(Color.WHITE);
        root.addView(iv, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1));

        LinearLayout bar = new LinearLayout(this);
        bar.setOrientation(LinearLayout.HORIZONTAL);
        bar.setPadding(16, 12, 16, 20);
        Button prev = new Button(this); prev.setText("⬅ Pichhla");
        prev.setOnClickListener(v -> { if (index > 0) { index--; showPage(); } });
        bar.addView(prev, lp());
        pageTv = new TextView(this);
        pageTv.setTextColor(Color.WHITE);
        pageTv.setTextSize(15);
        pageTv.setGravity(android.view.Gravity.CENTER);
        bar.addView(pageTv, lp());
        Button next = new Button(this); next.setText("Next ➡");
        next.setOnClickListener(v -> { if (index < count - 1) { index++; showPage(); } });
        bar.addView(next, lp());
        root.addView(bar);

        setContentView(root);

        try {
            ParcelFileDescriptor fd = ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY);
            renderer = new PdfRenderer(fd);
            count = renderer.getPageCount();
            showPage();
        } catch (Exception e) {
            Toast.makeText(this, "PDF could not open (it may be password-protected or damaged)", Toast.LENGTH_LONG).show();
        }
    }

    private LinearLayout.LayoutParams lp() {
        return new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1);
    }

    private void showPage() {
        if (renderer == null || count == 0) return;
        try {
            if (page != null) page.close();
            page = renderer.openPage(index);
            int w = page.getWidth() * 2, h = page.getHeight() * 2;
            // Bahut bade page ko seema me rakho
            while (w > 2600 || h > 2600) { w /= 2; h /= 2; }
            Bitmap bmp = Bitmap.createBitmap(Math.max(w, 1), Math.max(h, 1), Bitmap.Config.ARGB_8888);
            bmp.eraseColor(Color.WHITE);
            page.render(bmp, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY);
            iv.setImageBitmap(bmp);
            pageTv.setText((index + 1) + " / " + count);
        } catch (Exception e) {
            Toast.makeText(this, "Page did not render", Toast.LENGTH_SHORT).show();
        }
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        try { if (page != null) page.close(); } catch (Exception ignored) {}
        try { if (renderer != null) renderer.close(); } catch (Exception ignored) {}
    }
}
