package com.mexo.fileopener;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.os.Bundle;
import android.os.Environment;
import android.view.View;
import android.view.ViewGroup;
import android.widget.BaseAdapter;
import android.widget.ListView;
import android.widget.TextView;
import android.widget.Toast;

import java.io.File;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/** Plugin Manager - lists plugin files kept in the Plugins folder.
 *  Honest scope: plugins can be viewed, enabled/disabled and opened
 *  (as archive/text). This app does not execute plugin code. */
public class PluginsActivity extends Activity {

    public static File pluginDir() {
        File d = new File(Environment.getExternalStorageDirectory(), "MexoFileOpener/Plugins");
        d.mkdirs();
        return d;
    }

    private final List<File> items = new ArrayList<>();
    private PluginAdapter adapter;
    private Set<String> enabled;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        SharedPreferences sp = getSharedPreferences("plugins", MODE_PRIVATE);
        enabled = new HashSet<>(sp.getStringSet("enabled", new HashSet<>()));

        android.widget.LinearLayout root = new android.widget.LinearLayout(this);
        root.setOrientation(android.widget.LinearLayout.VERTICAL);
        root.setBackgroundColor(Color.parseColor("#121212"));

        TextView title = new TextView(this);
        title.setText("🧩 Plugin Manager");
        title.setTextColor(Color.WHITE);
        title.setTextSize(18);
        title.setPadding(24, 26, 24, 4);
        root.addView(title);

        TextView info = new TextView(this);
        info.setTextColor(Color.parseColor("#AAAAAA"));
        info.setTextSize(12);
        info.setPadding(24, 0, 24, 12);
        info.setText("Put plugin files (.jar / .zip / .mtplugin) in:\n" + pluginDir().getAbsolutePath()
                + "\nTap a plugin to enable/disable or view its contents. Plugin code is not executed by this app.");
        root.addView(info);

        ListView list = new ListView(this);
        adapter = new PluginAdapter();
        list.setAdapter(adapter);
        list.setOnItemClickListener((p, v, pos, id) -> {
            File f = items.get(pos);
            String[] opts = {enabled.contains(f.getName()) ? "Disable" : "Enable", "View contents", "Delete"};
            new AlertDialog.Builder(this).setTitle(f.getName()).setItems(opts, (d, w) -> {
                if (w == 0) {
                    if (enabled.contains(f.getName())) enabled.remove(f.getName()); else enabled.add(f.getName());
                    getSharedPreferences("plugins", MODE_PRIVATE).edit()
                            .putStringSet("enabled", new HashSet<>(enabled)).apply();
                    adapter.notifyDataSetChanged();
                } else if (w == 1) FileUtil.openAs(this, f, 4);
                else { FileUtil.deleteRec(f); reload(); }
            }).show();
        });
        root.addView(list, new android.widget.LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1));
        setContentView(root);
        reload();
    }

    private void reload() {
        items.clear();
        File[] all = pluginDir().listFiles();
        if (all != null) for (File f : all) if (f.isFile()) items.add(f);
        adapter.notifyDataSetChanged();
        if (items.isEmpty()) Toast.makeText(this, "No plugins found in the Plugins folder", Toast.LENGTH_SHORT).show();
    }

    class PluginAdapter extends BaseAdapter {
        public int getCount() { return items.size(); }
        public Object getItem(int i) { return items.get(i); }
        public long getItemId(int i) { return i; }
        public View getView(int pos, View cv, ViewGroup parent) {
            TextView tv;
            if (cv == null) {
                tv = new TextView(PluginsActivity.this);
                tv.setTextColor(Color.WHITE);
                tv.setTextSize(15);
                tv.setPadding(24, 18, 24, 18);
            } else tv = (TextView) cv;
            File f = items.get(pos);
            tv.setText("🧩  " + f.getName() + "\n     " + FileUtil.sizeStr(f.length())
                    + (enabled.contains(f.getName()) ? " • Enabled ✅" : " • Disabled"));
            return tv;
        }
    }
}
