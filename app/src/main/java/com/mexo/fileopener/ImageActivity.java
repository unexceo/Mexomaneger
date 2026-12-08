package com.mexo.fileopener;

import android.app.Activity;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Color;
import android.os.Bundle;
import android.view.ViewGroup;
import android.webkit.WebView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import java.io.File;

/** Photo viewer - badi photo ko sample karke kholta hai taaki RAM full na ho.
 *  SVG ko WebView se dikhata hai. GIF BitmapFactory se pehla frame dikhega,
 *  animation ke liye WebView raasta use hota hai. */
public class ImageActivity extends Activity {

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        File file = new File(getIntent().getStringExtra("path"));
        String e = FileUtil.extOf(file);

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(Color.BLACK);

        TextView title = new TextView(this);
        title.setText("🖼️ " + file.getName() + "  (" + FileUtil.sizeStr(file.length()) + ")");
        title.setTextColor(Color.WHITE);
        title.setTextSize(14);
        title.setPadding(24, 24, 24, 12);
        root.addView(title);

        if (e.equals("svg") || e.equals("gif")) {
            WebView wv = new WebView(this);
            wv.setBackgroundColor(Color.BLACK);
            wv.getSettings().setBuiltInZoomControls(true);
            wv.getSettings().setDisplayZoomControls(false);
            String url = "file://" + file.getAbsolutePath();
            wv.loadUrl(url);
            root.addView(wv, new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, 0, 1));
        } else {
            ImageView iv = new ImageView(this);
            iv.setScaleType(ImageView.ScaleType.FIT_CENTER);
            root.addView(iv, new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, 0, 1));
            new Thread(() -> {
                Bitmap bmp = decodeSampled(file);
                runOnUiThread(() -> {
                    if (bmp != null) iv.setImageBitmap(bmp);
                    else Toast.makeText(this, "This photo format did not open on this phone", Toast.LENGTH_LONG).show();
                });
            }).start();
        }
        setContentView(root);
    }

    private Bitmap decodeSampled(File f) {
        try {
            BitmapFactory.Options o = new BitmapFactory.Options();
            o.inJustDecodeBounds = true;
            BitmapFactory.decodeFile(f.getAbsolutePath(), o);
            int scale = 1;
            while (o.outWidth / scale > 2048 || o.outHeight / scale > 2048) scale *= 2;
            BitmapFactory.Options o2 = new BitmapFactory.Options();
            o2.inSampleSize = scale;
            return BitmapFactory.decodeFile(f.getAbsolutePath(), o2);
        } catch (Exception e) {
            return null;
        }
    }
}
