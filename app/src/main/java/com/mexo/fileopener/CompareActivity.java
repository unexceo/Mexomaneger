package com.mexo.fileopener;

import android.app.Activity;
import android.graphics.Color;
import android.os.Bundle;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.List;

/** Compare Text - simple line-by-line comparison of two text files.
 *  Lines only in file 1 are marked with -, only in file 2 with +. */
public class CompareActivity extends Activity {

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        File f1 = new File(getIntent().getStringExtra("path1"));
        File f2 = new File(getIntent().getStringExtra("path2"));

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(Color.parseColor("#121212"));

        TextView title = new TextView(this);
        title.setText("🔀 Compare Text");
        title.setTextColor(Color.WHITE);
        title.setTextSize(16);
        title.setPadding(24, 26, 24, 4);
        root.addView(title);

        TextView sub = new TextView(this);
        sub.setText("- " + f1.getName() + "     + " + f2.getName());
        sub.setTextColor(Color.parseColor("#AAAAAA"));
        sub.setTextSize(12);
        sub.setPadding(24, 0, 24, 10);
        root.addView(sub);

        ScrollView sv = new ScrollView(this);
        TextView tv = new TextView(this);
        tv.setTextColor(Color.parseColor("#E0E0E0"));
        tv.setTextSize(12);
        tv.setTypeface(android.graphics.Typeface.MONOSPACE);
        tv.setPadding(24, 8, 24, 24);
        tv.setText("Comparing...");
        sv.addView(tv);
        root.addView(sv, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1));
        setContentView(root);

        new Thread(() -> {
            String out;
            try {
                List<String> a = Files.readAllLines(f1.toPath(), StandardCharsets.UTF_8);
                List<String> c = Files.readAllLines(f2.toPath(), StandardCharsets.UTF_8);
                out = diff(a, c);
            } catch (Exception e) {
                out = "Compare failed: " + e.getMessage() + "\n(Both files must be readable text, max ~2 MB each works best.)";
            }
            final String o = out;
            runOnUiThread(() -> tv.setText(o));
        }).start();
    }

    /** Small LCS-based diff, capped for phone-sized files. */
    private String diff(List<String> a, List<String> b) {
        int n = a.size(), m = b.size();
        if ((long) n * m > 4_000_000L) {
            // Bahut badi files - seedha line-number compare
            StringBuilder sb = new StringBuilder("(Files are large - simple line-by-line compare)\n\n");
            int max = Math.max(n, m);
            int diffs = 0;
            for (int i = 0; i < max; i++) {
                String x = i < n ? a.get(i) : null;
                String y = i < m ? b.get(i) : null;
                if (x == null) { sb.append("+ ").append(y).append('\n'); diffs++; }
                else if (y == null) { sb.append("- ").append(x).append('\n'); diffs++; }
                else if (!x.equals(y)) { sb.append("- ").append(x).append('\n').append("+ ").append(y).append('\n'); diffs++; }
                if (diffs > 2000) { sb.append("... (too many differences, stopped)\n"); break; }
            }
            if (diffs == 0) sb.append("Files are identical ✅");
            return sb.toString();
        }
        int[][] dp = new int[n + 1][m + 1];
        for (int i = n - 1; i >= 0; i--)
            for (int j = m - 1; j >= 0; j--)
                dp[i][j] = a.get(i).equals(b.get(j)) ? dp[i + 1][j + 1] + 1 : Math.max(dp[i + 1][j], dp[i][j + 1]);
        StringBuilder sb = new StringBuilder();
        int i = 0, j = 0, diffs = 0, same = 0;
        while (i < n && j < m) {
            if (a.get(i).equals(b.get(j))) { i++; j++; same++; }
            else if (dp[i + 1][j] >= dp[i][j + 1]) { sb.append("- ").append(a.get(i)).append('\n'); i++; diffs++; }
            else { sb.append("+ ").append(b.get(j)).append('\n'); j++; diffs++; }
        }
        while (i < n) { sb.append("- ").append(a.get(i)).append('\n'); i++; diffs++; }
        while (j < m) { sb.append("+ ").append(b.get(j)).append('\n'); j++; diffs++; }
        if (diffs == 0) return "Files are identical ✅";
        return "Same lines: " + same + "  •  Different lines: " + diffs + "\n\n" + sb;
    }
}
