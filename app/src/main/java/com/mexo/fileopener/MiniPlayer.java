package com.mexo.fileopener;

import android.content.Context;
import android.media.MediaPlayer;

import java.io.File;
import java.util.ArrayList;
import java.util.List;

/** Background mini player - one shared MediaPlayer for the whole app.
 *  Audio keeps playing while you browse files; the mini bar in MainActivity controls it.
 *  (If the app is closed from Recents, playback stops - there is no foreground service.) */
public class MiniPlayer {

    public static MediaPlayer player;
    public static File current;
    public static List<File> queue = new ArrayList<>();
    public static int index = -1;
    public static Runnable onChange;

    public static void play(Context ctx, List<File> songs, int start) {
        queue = new ArrayList<>(songs);
        index = start;
        startCurrent(ctx);
    }

    private static void startCurrent(Context ctx) {
        if (index < 0 || index >= queue.size()) { stop(); return; }
        current = queue.get(index);
        try {
            if (player != null) player.release();
            player = new MediaPlayer();
            player.setDataSource(current.getAbsolutePath());
            player.setOnCompletionListener(mp -> next(ctx));
            player.prepare();
            player.start();
        } catch (Exception e) {
            stop();
        }
        notifyChange();
    }

    public static void next(Context ctx) {
        if (queue.isEmpty()) return;
        index = (index + 1) % queue.size();
        startCurrent(ctx);
    }

    public static void toggle() {
        if (player == null) return;
        if (player.isPlaying()) player.pause(); else player.start();
        notifyChange();
    }

    public static boolean isPlaying() { return player != null && player.isPlaying(); }
    public static boolean hasTrack() { return current != null && player != null; }

    public static void stop() {
        try { if (player != null) { player.stop(); player.release(); } } catch (Exception ignored) {}
        player = null; current = null; index = -1; queue.clear();
        notifyChange();
    }

    private static void notifyChange() { if (onChange != null) onChange.run(); }
}
