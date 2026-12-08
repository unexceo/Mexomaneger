package com.mexo.fileopener;

import android.app.Activity;
import android.app.AlertDialog;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.graphics.Color;
import android.os.Bundle;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.io.File;
import java.util.ArrayList;
import java.util.List;

/** SQLite viewer - opens a .db/.sqlite file read-only, lists tables,
 *  tap a table to see its first 100 rows. */
public class SqliteActivity extends Activity {

    private File file;
    private TextView tv;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        file = new File(getIntent().getStringExtra("path"));

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(Color.parseColor("#121212"));

        TextView title = new TextView(this);
        title.setText("🗄 SQLite: " + file.getName());
        title.setTextColor(Color.WHITE);
        title.setTextSize(16);
        title.setPadding(24, 26, 24, 8);
        root.addView(title);

        TextView hint = new TextView(this);
        hint.setText("Tap a table name below to view its rows (read-only, first 100 rows).");
        hint.setTextColor(Color.parseColor("#AAAAAA"));
        hint.setTextSize(12);
        hint.setPadding(24, 0, 24, 10);
        root.addView(hint);

        ScrollView sv = new ScrollView(this);
        tv = new TextView(this);
        tv.setTextColor(Color.parseColor("#E0E0E0"));
        tv.setTextSize(13);
        tv.setPadding(24, 8, 24, 24);
        tv.setText("Opening database...");
        sv.addView(tv);
        root.addView(sv, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1));
        setContentView(root);

        new Thread(this::loadTables).start();
    }

    private SQLiteDatabase openDb() {
        return SQLiteDatabase.openDatabase(file.getAbsolutePath(), null, SQLiteDatabase.OPEN_READONLY);
    }

    private void loadTables() {
        try (SQLiteDatabase db = openDb();
             Cursor c = db.rawQuery("SELECT name FROM sqlite_master WHERE type='table' ORDER BY name", null)) {
            List<String> tables = new ArrayList<>();
            while (c.moveToNext()) tables.add(c.getString(0));
            runOnUiThread(() -> {
                if (tables.isEmpty()) { tv.setText("No tables found in this database."); return; }
                tv.setText("Tables (" + tables.size() + "):");
                tv.setOnClickListener(null);
                showTableDialog(tables);
                StringBuilder sb = new StringBuilder("Tables (" + tables.size() + "):\n\n");
                for (String t : tables) sb.append("• ").append(t).append('\n');
                sb.append("\nTap here to pick a table again.");
                tv.setText(sb.toString());
                tv.setOnClickListener(v -> showTableDialog(tables));
            });
        } catch (Exception e) {
            runOnUiThread(() -> tv.setText("Could not open database: " + e.getMessage()));
        }
    }

    private void showTableDialog(List<String> tables) {
        new AlertDialog.Builder(this).setTitle("Pick a table")
            .setItems(tables.toArray(new String[0]), (d, w) -> loadRows(tables.get(w)))
            .setNegativeButton("Close", null).show();
    }

    private void loadRows(String table) {
        tv.setText("Loading " + table + "...");
        new Thread(() -> {
            StringBuilder sb = new StringBuilder();
            try (SQLiteDatabase db = openDb();
                 Cursor c = db.rawQuery("SELECT * FROM \"" + table.replace("\"", "") + "\" LIMIT 100", null)) {
                String[] cols = c.getColumnNames();
                sb.append("Table: ").append(table).append("  •  Columns: ").append(cols.length).append("\n\n");
                for (String col : cols) sb.append(col).append(" | ");
                sb.append("\n————————————\n");
                int rows = 0;
                while (c.moveToNext()) {
                    for (int i = 0; i < cols.length; i++) {
                        try { sb.append(c.getString(i)); } catch (Exception e) { sb.append("(blob)"); }
                        sb.append(" | ");
                    }
                    sb.append('\n');
                    rows++;
                }
                sb.append("\n").append(rows).append(" rows shown (max 100).");
            } catch (Exception e) {
                sb.append("Could not read table: ").append(e.getMessage());
            }
            final String out = sb.toString();
            runOnUiThread(() -> tv.setText(out));
        }).start();
    }
}
