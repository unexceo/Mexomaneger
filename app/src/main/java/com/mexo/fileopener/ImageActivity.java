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
            final Bitmap[] holder = new Bitmap[1];
            new Thread(() -> {
                Bitmap bmp = decodeSampled(file);
                holder[0] = bmp;
                runOnUiThread(() -> {
                    if (bmp != null) iv.setImageBitmap(bmp);
                    else Toast.makeText(this, "This photo format did not open on this phone", Toast.LENGTH_LONG).show();
                });
            }).start();

            // Simple image editor + EXIF row
            LinearLayout tools = new LinearLayout(this);
            tools.setOrientation(LinearLayout.HORIZONTAL);
            tools.setPadding(10, 8, 10, 16);
            android.widget.Button rot = new android.widget.Button(this);
            rot.setText("↻ Rotate");
            rot.setOnClickListener(v -> {
                if (holder[0] == null) return;
                android.graphics.Matrix m = new android.graphics.Matrix();
                m.postRotate(90);
                holder[0] = Bitmap.createBitmap(holder[0], 0, 0, holder[0].getWidth(), holder[0].getHeight(), m, true);
                iv.setImageBitmap(holder[0]);
            });
            tools.addView(rot, toolLp());
            android.widget.Button flip = new android.widget.Button(this);
            flip.setText("⇋ Flip");
            flip.setOnClickListener(v -> {
                if (holder[0] == null) return;
                android.graphics.Matrix m = new android.graphics.Matrix();
                m.postScale(-1, 1);
                holder[0] = Bitmap.createBitmap(holder[0], 0, 0, holder[0].getWidth(), holder[0].getHeight(), m, true);
                iv.setImageBitmap(holder[0]);
            });
            tools.addView(flip, toolLp());
            android.widget.Button save = new android.widget.Button(this);
            save.setText("💾 Save copy");
            save.setOnClickListener(v -> saveCopy(file, holder[0]));
            tools.addView(save, toolLp());
            android.widget.Button exif = new android.widget.Button(this);
            exif.setText("ℹ EXIF");
            exif.setOnClickListener(v -> showExif(file));
            tools.addView(exif, toolLp());
            root.addView(tools);
        }
        setContentView(root);
    }

    private LinearLayout.LayoutParams toolLp() {
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1);
        p.setMargins(4, 0, 4, 0);
        return p;
    }

    private void saveCopy(File src, Bitmap bmp) {
        if (bmp == null) { Toast.makeText(this, "Image not loaded yet", Toast.LENGTH_SHORT).show(); return; }
        Toast.makeText(this, "Saving...", Toast.LENGTH_SHORT).show();
        new Thread(() -> {
            String msg;
            try {
                String base = src.getName().replaceAll("\\.[^.]+$", "");
                File dest = FileOps.uniqueDest(src.getParentFile(), base + "_edited.png");
                try (java.io.FileOutputStream os = new java.io.FileOutputStream(dest)) {
                    bmp.compress(Bitmap.CompressFormat.PNG, 100, os);
                }
                msg = "Saved: " + dest.getName();
            } catch (Exception ex) {
                msg = "Save failed: " + ex.getMessage();
            }
            final String m = msg;
            runOnUiThread(() -> Toast.makeText(this, m, Toast.LENGTH_LONG).show());
        }).start();
    }

    private void showExif(File file) {
        new Thread(() -> {
            StringBuilder sb = new StringBuilder();
            try {
                android.media.ExifInterface ex = new android.media.ExifInterface(file.getAbsolutePath());
                String[][] tags = {
                    {android.media.ExifInterface.TAG_DATETIME, "Date/Time"},
                    {android.media.ExifInterface.TAG_MAKE, "Camera make"},
                    {android.media.ExifInterface.TAG_MODEL, "Camera model"},
                    {android.media.ExifInterface.TAG_IMAGE_WIDTH, "Width"},
                    {android.media.ExifInterface.TAG_IMAGE_LENGTH, "Height"},
                    {android.media.ExifInterface.TAG_FOCAL_LENGTH, "Focal length"},
                    {android.media.ExifInterface.TAG_FLASH, "Flash"},
                    {android.media.ExifInterface.TAG_GPS_LATITUDE, "GPS latitude"},
                    {android.media.ExifInterface.TAG_GPS_LONGITUDE, "GPS longitude"},
                    {android.media.ExifInterface.TAG_IMAGE_DESCRIPTION, "Description"},
                };
                for (String[] t : tags) {
                    String v = ex.getAttribute(t[0]);
                    if (v != null) sb.append(t[1]).append(": ").append(v).append('\n');
                }
                if (sb.length() == 0) sb.append("No EXIF data found in this image.");
                sb.append("\nTo edit: use 'Edit EXIF' below to change the description.");
            } catch (Exception ex) {
                sb.append("EXIF could not be read: ").append(ex.getMessage());
            }
            final String text = sb.toString();
            runOnUiThread(() -> new android.app.AlertDialog.Builder(this)
                .setTitle("ℹ EXIF data")
                .setMessage(text)
                .setNegativeButton("Close", null)
                .setPositiveButton("Edit EXIF", (d, w) -> editExif(file))
                .show());
        }).start();
    }

    private void editExif(File file) {
        android.widget.EditText in = new android.widget.EditText(this);
        in.setHint("New image description");
        new android.app.AlertDialog.Builder(this)
            .setTitle("Edit EXIF description")
            .setMessage("Only the description is changed, and only for JPEG files. The original file is modified - keep a copy if needed.")
            .setView(in)
            .setNegativeButton("Cancel", null)
            .setPositiveButton("Save", (d, w) -> {
                new Thread(() -> {
                    String msg;
                    try {
                        android.media.ExifInterface ex = new android.media.ExifInterface(file.getAbsolutePath());
                        ex.setAttribute(android.media.ExifInterface.TAG_IMAGE_DESCRIPTION, in.getText().toString());
                        ex.saveAttributes();
                        msg = "EXIF updated ✅";
                    } catch (Exception ex) {
                        msg = "EXIF edit failed (JPEG only): " + ex.getMessage();
                    }
                    final String m = msg;
                    runOnUiThread(() -> Toast.makeText(this, m, Toast.LENGTH_LONG).show());
                }).start();
            }).show();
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
