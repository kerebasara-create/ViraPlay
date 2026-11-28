package com.viraplayer;

import android.Manifest;
import android.app.Activity;
import android.content.pm.PackageManager;
import android.content.res.ColorStateList;
import android.database.Cursor;
import android.graphics.Color;
import android.graphics.Typeface;
import android.media.MediaPlayer;
import android.media.audiofx.BassBoost;
import android.media.audiofx.Equalizer;
import android.media.audiofx.Virtualizer;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.provider.MediaStore;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.view.WindowInsets;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.TextView;
import android.widget.Toast;

import java.util.ArrayList;
import java.util.Locale;

public class MainActivity extends Activity {

    private final int BG = Color.rgb(15, 17, 27);
    private final int CARD = Color.rgb(29, 32, 46);
    private final int PURPLE = Color.rgb(139, 92, 246);
    private final int MUTED = 0xFFB8B8C8;

    private final ArrayList<Song> songs = new ArrayList<>();
    private final Handler handler = new Handler(Looper.getMainLooper());

    private MediaPlayer player;
    private Equalizer eq;
    private BassBoost bass;
    private Virtualizer virt;

    private short[] savedBands = null;
    private short savedBass = 0;
    private short savedVirt = 0;

    private int current = -1;
    private boolean isPrepared = false;
    private boolean isSeeking = false;
    private boolean inEqualizer = false;

    private TextView titleNow, artistNow, timeNow;
    private Button playPause;
    private SeekBar seek;

    static class Song {
        long id;
        String title, artist;

        Song(long i, String t, String a) {
            id = i;
            title = t;
            artist = a;
        }
    }

    private final Runnable progressTask = new Runnable() {
        @Override
        public void run() {
            if (!inEqualizer && player != null && isPrepared && !isSeeking && seek != null && timeNow != null) {
                try {
                    if (player.isPlaying()) {
                        int pos = player.getCurrentPosition();
                        int dur = Math.max(1, player.getDuration());
                        seek.setMax(dur);
                        seek.setProgress(pos);
                        timeNow.setText(formatTime(pos) + " / " + formatTime(dur));
                    }
                } catch (IllegalStateException ignored) {
                }
            }
            if (player != null && isPrepared) {
                handler.postDelayed(this, 500);
            }
        }
    };

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        getWindow().setStatusBarColor(BG);
        getWindow().setNavigationBarColor(BG);
        askPermission();
    }

    private int dp(int v) {
        return Math.round(v * getResources().getDisplayMetrics().density);
    }

    private void askPermission() {
        String p = Build.VERSION.SDK_INT >= 33
                ? Manifest.permission.READ_MEDIA_AUDIO
                : Manifest.permission.READ_EXTERNAL_STORAGE;
        if (checkSelfPermission(p) == PackageManager.PERMISSION_GRANTED) {
            loadSongs();
        } else {
            requestPermissions(new String[]{p}, 7);
        }
    }

    @Override
    public void onRequestPermissionsResult(int r, String[] p, int[] g) {
        super.onRequestPermissionsResult(r, p, g);
        if (r == 7 && g.length > 0 && g[0] == PackageManager.PERMISSION_GRANTED) {
            loadSongs();
        } else {
            permissionScreen();
        }
    }

    private LinearLayout root() {
        LinearLayout x = new LinearLayout(this);
        x.setOrientation(LinearLayout.VERTICAL);
        x.setBackgroundColor(BG);
        final int padH = dp(16);
        final int padV = dp(16);
        x.setPadding(padH, padV, padH, padV);
        x.setOnApplyWindowInsetsListener((v, insets) -> {
            if (Build.VERSION.SDK_INT >= 30) {
                android.graphics.Insets sys = insets.getInsets(WindowInsets.Type.systemBars());
                v.setPadding(padH + sys.left, padV + sys.top, padH + sys.right, padV + sys.bottom);
            } else {
                v.setPadding(
                        padH + insets.getSystemWindowInsetLeft(),
                        padV + insets.getSystemWindowInsetTop(),
                        padH + insets.getSystemWindowInsetRight(),
                        padV + insets.getSystemWindowInsetBottom()
                );
            }
            return insets;
        });
        return x;
    }

    private void showScreen(LinearLayout l) {
        setContentView(l);
        l.requestApplyInsets();
    }

    private TextView text(String s, int z, int c) {
        TextView t = new TextView(this);
        t.setText(s);
        t.setTextSize(z);
        t.setTextColor(c);
        return t;
    }

    private Button btn(String s) {
        Button b = new Button(this);
        b.setText(s);
        b.setTextColor(Color.WHITE);
        b.setAllCaps(false);
        b.setBackgroundTintList(ColorStateList.valueOf(PURPLE));
        return b;
    }

    private void permissionScreen() {
        inEqualizer = false;
        LinearLayout l = root();
        l.setGravity(Gravity.CENTER);
        TextView info = text("Izinkan akses audio agar Vira Player dapat menampilkan lagu di perangkat.", 17, Color.WHITE);
        info.setGravity(Gravity.CENTER);
        info.setPadding(dp(8), 0, dp(8), dp(20));
        l.addView(info);
        Button b = btn("IZINKAN AKSES");
        b.setOnClickListener(v -> askPermission());
        l.addView(b);
        showScreen(l);
    }

    private void loadSongs() {
        songs.clear();
        String[] cols = {
                MediaStore.Audio.Media._ID,
                MediaStore.Audio.Media.TITLE,
                MediaStore.Audio.Media.ARTIST
        };
        try (Cursor c = getContentResolver().query(
                MediaStore.Audio.Media.EXTERNAL_CONTENT_URI,
                cols,
                MediaStore.Audio.Media.IS_MUSIC + "!=0",
                null,
                MediaStore.Audio.Media.TITLE + " ASC")) {
            if (c != null) {
                while (c.moveToNext()) {
                    String title = c.getString(1);
                    String artist = c.getString(2);
                    if (title == null || title.trim().isEmpty()) title = "Tanpa Judul";
                    if (artist == null || artist.trim().isEmpty() || "<unknown>".equalsIgnoreCase(artist.trim())) {
                        artist = "Artis tidak diketahui";
                    }
                    songs.add(new Song(c.getLong(0), title, artist));
                }
            }
        } catch (Exception ignored) {
        }
        home();
    }

    private void home() {
        inEqualizer = false;
        LinearLayout l = root();

        TextView brand = text("VIRA PLAYER", 24, Color.WHITE);
        brand.setTypeface(null, Typeface.BOLD);
        l.addView(brand);
        l.addView(text("Pemutar musik", 13, MUTED));

        LinearLayout bar = new LinearLayout(this);
        bar.setGravity(Gravity.CENTER_VERTICAL);
        bar.setPadding(0, dp(10), 0, dp(10));
        TextView count = text("Semua lagu  •  " + songs.size(), 16, Color.WHITE);
        bar.addView(count, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1));
        Button e = btn("EQUALIZER");
        e.setOnClickListener(v -> equalizerScreen());
        bar.addView(e);
        l.addView(bar);

        ScrollView scroll = new ScrollView(this);
        LinearLayout list = new LinearLayout(this);
        list.setOrientation(LinearLayout.VERTICAL);

        if (songs.isEmpty()) {
            TextView empty = text("Belum ada lagu ditemukan. Simpan file audio di perangkat lalu buka kembali aplikasi.", 15, MUTED);
            empty.setPadding(dp(4), dp(24), dp(4), dp(24));
            list.addView(empty);
        } else {
            for (int i = 0; i < songs.size(); i++) {
                final int n = i;
                Song s = songs.get(i);
                LinearLayout row = new LinearLayout(this);
                row.setOrientation(LinearLayout.VERTICAL);
                row.setPadding(dp(14), dp(12), dp(14), dp(12));
                row.setBackgroundColor(CARD);
                LinearLayout.LayoutParams rp = new LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT,
                        LinearLayout.LayoutParams.WRAP_CONTENT
                );
                rp.bottomMargin = dp(8);
                TextView a = text(s.title, 15, Color.WHITE);
                a.setTypeface(null, Typeface.BOLD);
                a.setMaxLines(1);
                a.setEllipsize(TextUtils.TruncateAt.END);
                TextView art = text(s.artist, 13, MUTED);
                art.setMaxLines(1);
                art.setEllipsize(TextUtils.TruncateAt.END);
                row.addView(a);
                row.addView(art);
                row.setOnClickListener(v -> play(n));
                list.addView(row, rp);
            }
        }
        scroll.addView(list);
        l.addView(scroll, new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1));

        LinearLayout bottom = new LinearLayout(this);
        bottom.setOrientation(LinearLayout.VERTICAL);
        bottom.setPadding(dp(14), dp(12), dp(14), dp(10));
        bottom.setBackgroundColor(CARD);
        LinearLayout.LayoutParams bp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
        );
        bp.topMargin = dp(8);

        titleNow = text("Pilih lagu untuk diputar", 15, Color.WHITE);
        titleNow.setTypeface(null, Typeface.BOLD);
        titleNow.setMaxLines(1);
        titleNow.setEllipsize(TextUtils.TruncateAt.END);

        artistNow = text("Vira Player", 12, MUTED);
        artistNow.setMaxLines(1);
        artistNow.setEllipsize(TextUtils.TruncateAt.END);

        timeNow = text("00:00 / 00:00", 11, MUTED);
        timeNow.setPadding(0, dp(4), 0, 0);

        seek = new SeekBar(this);
        seek.setPadding(0, dp(6), 0, dp(6));

        bottom.addView(titleNow);
        bottom.addView(artistNow);
        bottom.addView(timeNow);
        bottom.addView(seek);

        LinearLayout controls = new LinearLayout(this);
        controls.setGravity(Gravity.CENTER);
        controls.setPadding(0, dp(4), 0, 0);

        Button prev = btn("⏮");
        playPause = btn("▶");
        Button next = btn("⏭");

        LinearLayout.LayoutParams btnSpace = new LinearLayout.LayoutParams(dp(64), dp(44));
        btnSpace.leftMargin = dp(8);
        btnSpace.rightMargin = dp(8);

        controls.addView(prev, new LinearLayout.LayoutParams(dp(64), dp(44)));
        controls.addView(playPause, btnSpace);
        controls.addView(next, new LinearLayout.LayoutParams(dp(64), dp(44)));
        bottom.addView(controls);

        prev.setOnClickListener(v -> {
            if (!songs.isEmpty()) play(current <= 0 ? songs.size() - 1 : current - 1);
        });
        next.setOnClickListener(v -> {
            if (!songs.isEmpty()) play((current + 1) % songs.size());
        });
        playPause.setOnClickListener(v -> {
            if (player != null && isPrepared) {
                if (player.isPlaying()) {
                    player.pause();
                } else {
                    player.start();
                    startProgressUpdates();
                }
                syncPlayerUi();
            } else if (!songs.isEmpty()) {
                play(current >= 0 ? current : 0);
            }
        });

        seek.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(SeekBar b, int p, boolean u) {
                if (u && player != null && isPrepared && timeNow != null) {
                    try {
                        timeNow.setText(formatTime(p) + " / " + formatTime(player.getDuration()));
                    } catch (IllegalStateException ignored) {
                    }
                }
            }

            @Override
            public void onStartTrackingTouch(SeekBar b) {
                isSeeking = true;
            }

            @Override
            public void onStopTrackingTouch(SeekBar b) {
                isSeeking = false;
                if (player != null && isPrepared) {
                    try {
                        player.seekTo(b.getProgress());
                    } catch (IllegalStateException ignored) {
                    }
                }
            }
        });

        l.addView(bottom, bp);
        showScreen(l);
        syncPlayerUi();
        if (player != null && isPrepared) {
            startProgressUpdates();
        }
    }

    private void syncPlayerUi() {
        if (inEqualizer || titleNow == null || artistNow == null || playPause == null || seek == null || timeNow == null) {
            return;
        }
        if (current >= 0 && current < songs.size()) {
            Song s = songs.get(current);
            titleNow.setText(s.title);
            artistNow.setText(s.artist);
        } else {
            titleNow.setText("Pilih lagu untuk diputar");
            artistNow.setText("Vira Player");
        }

        if (player != null && isPrepared) {
            try {
                int dur = Math.max(1, player.getDuration());
                int pos = player.getCurrentPosition();
                seek.setMax(dur);
                if (!isSeeking) seek.setProgress(pos);
                timeNow.setText(formatTime(pos) + " / " + formatTime(dur));
                playPause.setText(player.isPlaying() ? "⏸" : "▶");
            } catch (IllegalStateException ignored) {
            }
        } else {
            seek.setMax(100);
            seek.setProgress(0);
            timeNow.setText("00:00 / 00:00");
            playPause.setText("▶");
        }
    }

    private void startProgressUpdates() {
        handler.removeCallbacks(progressTask);
        handler.post(progressTask);
    }

    private void play(int n) {
        if (n < 0 || n >= songs.size()) return;
        releasePlayerOnly();
        Song s = songs.get(n);
        current = n;
        isPrepared = false;
        try {
            player = new MediaPlayer();
            Uri u = Uri.withAppendedPath(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, String.valueOf(s.id));
            player.setDataSource(this, u);
            player.setOnPreparedListener(mp -> {
                if (mp != player) return;
                isPrepared = true;
                mp.start();
                initEffects();
                syncPlayerUi();
                startProgressUpdates();
            });
            player.setOnCompletionListener(mp -> {
                if (!songs.isEmpty()) play((current + 1) % songs.size());
            });
            player.setOnErrorListener((mp, what, extra) -> {
                isPrepared = false;
                Toast.makeText(this, "Lagu tidak dapat diputar", Toast.LENGTH_SHORT).show();
                return true;
            });
            syncPlayerUi();
            player.prepareAsync();
        } catch (Exception ex) {
            isPrepared = false;
            Toast.makeText(this, "Lagu tidak dapat diputar", Toast.LENGTH_SHORT).show();
        }
    }

    private void initEffects() {
        releaseEffects();
        if (player == null) return;
        int id = player.getAudioSessionId();

        try {
            eq = new Equalizer(0, id);
            eq.setEnabled(true);
            short bands = eq.getNumberOfBands();
            if (savedBands != null && savedBands.length == bands) {
                for (short i = 0; i < bands; i++) {
                    eq.setBandLevel(i, savedBands[i]);
                }
            } else {
                savedBands = new short[bands];
                for (short i = 0; i < bands; i++) {
                    savedBands[i] = eq.getBandLevel(i);
                }
            }
        } catch (Exception e) {
            eq = null;
        }

        try {
            bass = new BassBoost(0, id);
            bass.setEnabled(true);
            if (bass.getStrengthSupported()) {
                bass.setStrength(savedBass);
            }
        } catch (Exception e) {
            bass = null;
        }

        try {
            virt = new Virtualizer(0, id);
            virt.setEnabled(true);
            if (virt.getStrengthSupported()) {
                virt.setStrength(savedVirt);
            }
        } catch (Exception e) {
            virt = null;
        }
    }

    private void equalizerScreen() {
        inEqualizer = true;
        LinearLayout l = root();

        TextView h = text("EQUALIZER", 22, Color.WHITE);
        h.setTypeface(null, Typeface.BOLD);
        l.addView(h);
        TextView sub = text("Atur efek suara saat musik diputar. Dukungan efek mengikuti perangkat.", 13, MUTED);
        sub.setPadding(0, dp(4), 0, dp(12));
        l.addView(sub);

        ScrollView scroll = new ScrollView(this);
        LinearLayout body = new LinearLayout(this);
        body.setOrientation(LinearLayout.VERTICAL);

        if (eq == null) {
            TextView msg = text("Putar lagu terlebih dahulu untuk mengaktifkan equalizer.", 15, Color.WHITE);
            msg.setPadding(0, dp(12), 0, dp(20));
            body.addView(msg);
        } else {
            short bands = eq.getNumberOfBands();
            final short[] range = eq.getBandLevelRange();
            final int min = range[0];
            final int span = Math.max(1, range[1] - range[0]);

            for (short i = 0; i < bands; i++) {
                final short band = i;
                int freqHz = eq.getCenterFreq(band) / 1000;
                TextView lbl = text("Band " + (i + 1) + " (" + freqHz + " Hz)", 14, Color.WHITE);
                lbl.setPadding(0, dp(8), 0, dp(2));
                body.addView(lbl);

                SeekBar sb = new SeekBar(this);
                sb.setMax(span);
                short curVal = (savedBands != null && i < savedBands.length) ? savedBands[i] : eq.getBandLevel(band);
                sb.setProgress(Math.max(0, Math.min(span, curVal - min)));
                sb.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
                    @Override
                    public void onProgressChanged(SeekBar b, int p, boolean u) {
                        if (u && eq != null) {
                            try {
                                short level = (short) (p + min);
                                eq.setBandLevel(band, level);
                                if (savedBands != null && band < savedBands.length) {
                                    savedBands[band] = level;
                                }
                            } catch (Exception ignored) {
                            }
                        }
                    }

                    @Override
                    public void onStartTrackingTouch(SeekBar b) {}

                    @Override
                    public void onStopTrackingTouch(SeekBar b) {}
                });
                body.addView(sb);
            }
        }

        if (bass != null) {
            addEffect(body, "Bass Boost", true, savedBass);
        }
        if (virt != null) {
            addEffect(body, "Virtualizer", false, savedVirt);
        }

        scroll.addView(body);
        l.addView(scroll, new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1));

        Button back = btn("KEMBALI");
        LinearLayout.LayoutParams bp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
        );
        bp.topMargin = dp(12);
        back.setOnClickListener(v -> home());
        l.addView(back, bp);

        showScreen(l);
    }

    private void addEffect(LinearLayout l, String name, boolean isBass, short initial) {
        TextView lbl = text(name, 15, Color.WHITE);
        lbl.setPadding(0, dp(10), 0, dp(2));
        l.addView(lbl);

        SeekBar s = new SeekBar(this);
        s.setMax(1000);
        s.setProgress(Math.max(0, Math.min(1000, initial)));
        s.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(SeekBar b, int p, boolean u) {
                if (!u) return;
                try {
                    short val = (short) p;
                    if (isBass && bass != null) {
                        savedBass = val;
                        bass.setStrength(val);
                    } else if (!isBass && virt != null) {
                        savedVirt = val;
                        virt.setStrength(val);
                    }
                } catch (Exception ignored) {
                }
            }

            @Override
            public void onStartTrackingTouch(SeekBar b) {}

            @Override
            public void onStopTrackingTouch(SeekBar b) {}
        });
        l.addView(s);
    }

    private String formatTime(int ms) {
        if (ms < 0) ms = 0;
        int totalSec = ms / 1000;
        return String.format(Locale.US, "%02d:%02d", totalSec / 60, totalSec % 60);
    }

    private void releasePlayerOnly() {
        handler.removeCallbacks(progressTask);
        isPrepared = false;
        if (player != null) {
            try {
                player.release();
            } catch (Exception ignored) {
            }
            player = null;
        }
    }

    private void releaseEffects() {
        if (eq != null) {
            try { eq.release(); } catch (Exception ignored) {}
            eq = null;
        }
        if (bass != null) {
            try { bass.release(); } catch (Exception ignored) {}
            bass = null;
        }
        if (virt != null) {
            try { virt.release(); } catch (Exception ignored) {}
            virt = null;
        }
    }

    @Override
    public void onBackPressed() {
        if (inEqualizer) {
            home();
        } else {
            super.onBackPressed();
        }
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        handler.removeCallbacksAndMessages(null);
        releaseEffects();
        releasePlayerOnly();
    }
  }
