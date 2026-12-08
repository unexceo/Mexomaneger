package com.mexo.fileopener;

import android.app.Activity;
import android.graphics.Color;
import android.media.MediaPlayer;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.SeekBar;
import android.widget.TextView;
import android.widget.Toast;
import android.widget.VideoView;

import java.io.File;
import java.util.Locale;

/** Video + Audio player - Android ke apne MediaPlayer/VideoView par.
 *  Badi file bhi stream hoti hai, pura load nahi hota. */
public class PlayerActivity extends Activity {

    private VideoView video;
    private MediaPlayer audioPlayer;
    private SeekBar seek;
    private TextView timeTv, titleTv;
    private Button playBtn;
    private boolean isAudio, ready = false;
    private final Handler h = new Handler();
    private File file;

    private final Runnable tick = new Runnable() {
        public void run() {
            try {
                int pos = isAudio ? (audioPlayer != null ? audioPlayer.getCurrentPosition() : 0)
                        : video.getCurrentPosition();
                int dur = isAudio ? (audioPlayer != null ? audioPlayer.getDuration() : 0)
                        : video.getDuration();
                if (dur > 0) {
                    seek.setMax(dur);
                    seek.setProgress(pos);
                    timeTv.setText(fmt(pos) + " / " + fmt(dur));
                }
            } catch (Exception ignored) {}
            h.postDelayed(this, 500);
        }
    };

    private String fmt(int ms) {
        int s = ms / 1000;
        return String.format(Locale.US, "%d:%02d", s / 60, s % 60);
    }

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        String urlExtra = getIntent().getStringExtra("url");
        if (urlExtra != null) {
            // Streaming mode - play directly from the link
            file = new File(urlExtra);
            isAudio = urlExtra.toLowerCase().matches(".*\\.(mp3|aac|m4a|ogg|wav|flac)(\\?.*)?$");
        } else {
            file = new File(getIntent().getStringExtra("path"));
            isAudio = FileUtil.isAudio(FileUtil.extOf(file));
        }

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(Color.BLACK);

        titleTv = new TextView(this);
        boolean streaming = getIntent().getStringExtra("url") != null;
        titleTv.setText((isAudio ? "🎵 " : "🎬 ") + (streaming ? "Streaming: " + getIntent().getStringExtra("url") : file.getName()));
        titleTv.setTextColor(Color.WHITE);
        titleTv.setTextSize(15);
        titleTv.setPadding(24, 24, 24, 12);
        root.addView(titleTv);

        video = new VideoView(this);
        LinearLayout.LayoutParams vlp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1);
        root.addView(video, vlp);
        if (isAudio) {
            TextView disc = new TextView(this);
            disc.setText("🎵");
            disc.setTextSize(90);
            disc.setTextColor(Color.WHITE);
            disc.setGravity(android.view.Gravity.CENTER);
            // Audio me video ki jagah bada icon dikhega - VideoView chhupa do
            video.setVisibility(android.view.View.GONE);
            root.addView(disc, 1, new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, 0, 1));
        }

        seek = new SeekBar(this);
        root.addView(seek);
        seek.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            public void onProgressChanged(SeekBar s, int p, boolean fromUser) {
                if (fromUser && ready) {
                    if (isAudio) { if (audioPlayer != null) audioPlayer.seekTo(p); }
                    else video.seekTo(p);
                }
            }
            public void onStartTrackingTouch(SeekBar s) {}
            public void onStopTrackingTouch(SeekBar s) {}
        });

        timeTv = new TextView(this);
        timeTv.setTextColor(Color.parseColor("#CCCCCC"));
        timeTv.setTextSize(13);
        timeTv.setPadding(24, 4, 24, 4);
        timeTv.setText("0:00 / 0:00");
        root.addView(timeTv);

        LinearLayout controls = new LinearLayout(this);
        controls.setOrientation(LinearLayout.HORIZONTAL);
        controls.setPadding(16, 8, 16, 24);

        Button back10 = new Button(this); back10.setText("⏪ 10s");
        back10.setOnClickListener(v -> seekBy(-10000));
        controls.addView(back10, lp());

        playBtn = new Button(this); playBtn.setText("⏸ Pause");
        playBtn.setOnClickListener(v -> toggle());
        controls.addView(playBtn, lp());

        Button fwd10 = new Button(this); fwd10.setText("10s ⏩");
        fwd10.setOnClickListener(v -> seekBy(10000));
        controls.addView(fwd10, lp());
        root.addView(controls);

        setContentView(root);

        Uri uri = streaming ? Uri.parse(getIntent().getStringExtra("url")) : Uri.fromFile(file);
        if (isAudio) {
            audioPlayer = new MediaPlayer();
            try {
                audioPlayer.setDataSource(this, uri);
                audioPlayer.setOnPreparedListener(mp -> { ready = true; mp.start(); });
                audioPlayer.setOnCompletionListener(mp -> playBtn.setText("▶ Play"));
                audioPlayer.setOnErrorListener((mp, w, e) -> {
                    Toast.makeText(this, "This audio format did not play on this phone", Toast.LENGTH_LONG).show();
                    return true;
                });
                audioPlayer.prepareAsync();
            } catch (Exception e) {
                Toast.makeText(this, "Audio could not open", Toast.LENGTH_LONG).show();
            }
        } else {
            video.setVideoURI(uri);
            video.setOnPreparedListener(mp -> { ready = true; video.start(); });
            video.setOnCompletionListener(mp -> playBtn.setText("▶ Play"));
            video.setOnErrorListener((mp, w, e) -> {
                Toast.makeText(this, "This video codec is not supported on this phone - try 'Open with another app'", Toast.LENGTH_LONG).show();
                return true;
            });
        }
        h.post(tick);
    }

    private LinearLayout.LayoutParams lp() {
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1);
        p.setMargins(6, 0, 6, 0);
        return p;
    }

    private void seekBy(int delta) {
        if (!ready) return;
        if (isAudio) { if (audioPlayer != null) audioPlayer.seekTo(Math.max(0, audioPlayer.getCurrentPosition() + delta)); }
        else video.seekTo(Math.max(0, video.getCurrentPosition() + delta));
    }

    private void toggle() {
        if (isAudio) {
            if (audioPlayer == null) return;
            if (audioPlayer.isPlaying()) { audioPlayer.pause(); playBtn.setText("▶ Play"); }
            else { audioPlayer.start(); playBtn.setText("⏸ Pause"); }
        } else {
            if (video.isPlaying()) { video.pause(); playBtn.setText("▶ Play"); }
            else { video.start(); playBtn.setText("⏸ Pause"); }
        }
    }

    @Override
    protected void onPause() {
        super.onPause();
        try {
            if (isAudio) { if (audioPlayer != null && audioPlayer.isPlaying()) audioPlayer.pause(); }
            else if (video.isPlaying()) video.pause();
        } catch (Exception ignored) {}
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        h.removeCallbacks(tick);
        if (audioPlayer != null) { audioPlayer.release(); audioPlayer = null; }
    }
}
