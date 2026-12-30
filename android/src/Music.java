package app.lost.offline;
import android.app.*;
import android.content.*;
import android.content.res.*;
import android.graphics.*;
import android.media.*;
import android.media.session.*;
import android.net.Uri;
import android.os.*;
import android.view.*;
import android.widget.*;
import java.io.*;
import java.util.*;
public class Music extends Service {
    Queue q;
    int index;
    MediaPlayer player;
    SharedPreferences prefs;
    AudioManager am;
    AudioFocusRequest focus;
    MediaSession session;
    boolean foreground, resume, quit, busy;
    volatile boolean gone;
    WindowManager wm;
    ImageView bubble;
    Handler h = new Handler(Looper.getMainLooper());
    class Link extends Binder {
        Music get() {
            return Music.this;
        }
    }
    public IBinder onBind(Intent i) {
        return new Link();
    }
    Queue.Song current() {
        return index < 0 || index >= q.songs.size() ? null : q.songs.get(index);
    }
    boolean playing() {
        return player != null && player.isPlaying();
    }
    int pos() {
        return player == null ? 0 : player.getCurrentPosition();
    }
    int duration() {
        return player == null ? 0 : player.getDuration();
    }
    void save() {
        if (current() != null)
            prefs.edit().putString("track", current().key).putInt("time", pos()).apply();
    }
    BroadcastReceiver headphones = new BroadcastReceiver() {
        public void onReceive(Context c, Intent i) {
            pause();
        }
    };
    public void onCreate() {
        super.onCreate();
        prefs = getSharedPreferences("lost", 0);
        try {
            q = new Queue(getFilesDir());
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
        am = getSystemService(AudioManager.class);
        wm = getSystemService(WindowManager.class);
        getSystemService(NotificationManager.class)
            .createNotificationChannel(new NotificationChannel("music", "Playback", 2));
        focus = new AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN)
                    .setAudioAttributes(attrs())
                    .setOnAudioFocusChangeListener(c -> {
                        if (c == AudioManager.AUDIOFOCUS_GAIN) {
                            if (resume)
                                play();
                        } else if (c == AudioManager.AUDIOFOCUS_LOSS)
                            pause();
                        else if (playing()) {
                            resume = true;
                            player.pause();
                            update();
                        }
                    })
                    .build();
        session = new MediaSession(this, "Lost");
        session.setCallback(new MediaSession.Callback() {
            public void onPlay() {
                play();
            }
            public void onPause() {
                pause();
            }
            public void onSkipToNext() {
                step(1);
            }
            public void onSkipToPrevious() {
                step(-1);
            }
            public void onSeekTo(long ms) {
                seek((int) ms);
            }
            public void onStop() {
                pause();
            }
        });
        session.setActive(true);
        registerReceiver(headphones, new IntentFilter(AudioManager.ACTION_AUDIO_BECOMING_NOISY));
        int j = q.find(prefs.getString("track", ""));
        load(Math.max(0, j), false, j < 0 ? 0 : prefs.getInt("time", 0));
        h.postDelayed(new Runnable() {
            public void run() {
                if (playing())
                    save();
                h.postDelayed(this, 5000);
            }
        }, 5000);
    }
    AudioAttributes attrs() {
        return new AudioAttributes.Builder()
            .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
            .setUsage(AudioAttributes.USAGE_MEDIA)
            .build();
    }
    void edit(String key, String op, int to, String name, List<Queue.Song> added) {
        String old = current() == null ? "" : current().key;
        boolean on = playing();
        try {
            q.change(key, op, to, name, added);
        } catch (Exception e) {
            toast("Could not save playlist. Check available storage.");
            return;
        }
        int j = q.find(old);
        if (j < 0)
            load(Math.max(0, Math.min(index, q.songs.size() - 1)), on, 0);
        else {
            index = j;
            update();
        }
        save();
    }
    void toast(String s) {
        Toast.makeText(this, s, Toast.LENGTH_SHORT).show();
    }
    void load(int n, boolean start, int at) {
        if (player != null)
            player.release();
        player = null;
        resume = false;
        if (q.songs.isEmpty()) {
            index = -1;
            pause();
            return;
        }
        index = n;
        MediaPlayer m = player = new MediaPlayer();
        try {
            m.setWakeMode(this, PowerManager.PARTIAL_WAKE_LOCK);
            m.setAudioAttributes(attrs());
            m.setDataSource(new File(getFilesDir(), current().key).getAbsolutePath());
            m.prepare();
            if (at > 0 && at < duration() - 300)
                m.seekTo(at);
            m.setOnCompletionListener(p -> {
                if (p == player) {
                    if (Queue.continueAfter(index, q.songs.size(), looping()))
                        step(1);
                    else {
                        pause();
                        load(0, false, 0);
                    }
                }
            });
            m.setOnErrorListener((p, a, b) -> {
                if (p == player) {
                    player = null;
                    p.release();
                    pause();
                    toast("Playback failed");
                }
                return true;
            });
            if (start)
                play();
            else
                update();
        } catch (Exception e) {
            m.release();
            player = null;
            pause();
            toast("Cannot open this track");
        }
    }
    void step(int d) {
        int n = q.songs.size();
        if (n > 0)
            load((index + d + n) % n, true, 0);
    }
    void seek(int t) {
        if (player != null) {
            player.seekTo(t, MediaPlayer.SEEK_CLOSEST);
            update();
        }
    }
    void toggle() {
        if (playing())
            pause();
        else
            play();
    }
    void play() {
        if (current() == null)
            return;
        if (player == null)
            load(index, false, 0);
        if (player == null)
            return;
        ensure();
        resume = false;
        if (am.requestAudioFocus(focus) == AudioManager.AUDIOFOCUS_REQUEST_GRANTED)
            player.start();
        update();
    }
    void pause() {
        resume = false;
        if (playing())
            player.pause();
        am.abandonAudioFocusRequest(focus);
        save();
        update();
    }
    Intent open() {
        return new Intent(this, Lost.class)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
    }
    PendingIntent command(String s) {
        return PendingIntent.getService(
            this, 0, new Intent(this, Music.class).setAction(s), PendingIntent.FLAG_IMMUTABLE);
    }
    String title() {
        return current() == null ? "Lost" : current().name;
    }
    Notification notification() {
        return new Notification.Builder(this, "music")
            .setSmallIcon(android.R.drawable.ic_media_play)
            .setContentTitle(title())
            .setContentText("Lost")
            .setOnlyAlertOnce(true)
            .setOngoing(playing())
            .setContentIntent(PendingIntent.getActivity(this, 1, open(), PendingIntent.FLAG_IMMUTABLE))
            .addAction(android.R.drawable.ic_media_previous, "Previous", command("back"))
            .addAction(playing() ? android.R.drawable.ic_media_pause : android.R.drawable.ic_media_play,
                playing() ? "Pause" : "Play", command("toggle"))
            .addAction(android.R.drawable.ic_media_next, "Next", command("next"))
            .addAction(android.R.drawable.ic_menu_close_clear_cancel, "Exit", command("exit"))
            .setStyle(new Notification.MediaStyle()
                    .setMediaSession(session.getSessionToken())
                    .setShowActionsInCompactView(0, 1, 2))
            .build();
    }
    void ensure() {
        if (!foreground) {
            startService(new Intent(this, Music.class));
            startForeground(23, notification());
            foreground = true;
        }
    }
    void update() {
        if (quit)
            return;
        session.setMetadata(new MediaMetadata.Builder()
                .putString(MediaMetadata.METADATA_KEY_TITLE, title())
                .putString(MediaMetadata.METADATA_KEY_ALBUM, "Lost")
                .putLong(MediaMetadata.METADATA_KEY_DURATION, duration())
                .build());
        session.setPlaybackState(new PlaybackState.Builder()
                .setActions(PlaybackState.ACTION_PLAY | PlaybackState.ACTION_PAUSE
                    | PlaybackState.ACTION_PLAY_PAUSE | PlaybackState.ACTION_SKIP_TO_NEXT
                    | PlaybackState.ACTION_SKIP_TO_PREVIOUS | PlaybackState.ACTION_SEEK_TO)
                .setState(playing() ? PlaybackState.STATE_PLAYING : PlaybackState.STATE_PAUSED, pos(),
                    playing() ? 1 : 0)
                .build());
        if (foreground)
            getSystemService(NotificationManager.class).notify(23, notification());
    }
    public int onStartCommand(Intent i, int f, int id) {
        String a = i == null ? null : i.getAction();
        if ("next".equals(a))
            step(1);
        if ("back".equals(a))
            step(-1);
        if ("toggle".equals(a))
            toggle();
        if ("exit".equals(a)) {
            exit();
            for (ActivityManager.AppTask t : getSystemService(ActivityManager.class).getAppTasks())
                t.finishAndRemoveTask();
        }
        return START_NOT_STICKY;
    }
    void remove() {
        if (bubble != null) {
            try {
                wm.removeView(bubble);
            } catch (Exception ignored) {
            }
            bubble = null;
        }
    }
    boolean looping() {
        return prefs.getBoolean("playlistLoop", false);
    }
    void flipLoop() {
        prefs.edit().putBoolean("playlistLoop", !looping()).apply();
    }

    void mini() {
        ensure();
        remove();
        final float density = getResources().getDisplayMetrics().density;
        final int min = Math.round(32 * density), standard = Math.round(44 * density);
        final int maxW = Math.round(180 * density), maxH = Math.round(144 * density);
        int width = Math.round(prefs.getInt("miniWidth", 44) * density);
        int height = Math.round(prefs.getInt("miniHeight", 44) * density);
        WindowManager.LayoutParams l = new WindowManager.LayoutParams(width, height,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE, PixelFormat.TRANSLUCENT);
        l.gravity = Gravity.TOP | Gravity.LEFT;
        l.x = prefs.getInt("miniX", Math.round(12 * density));
        l.y = prefs.getInt("miniY", Math.round(125 * density));
        bubble = new ImageView(this);
        bubble.setScaleType(ImageView.ScaleType.FIT_CENTER);
        bubble.setImageResource(R.drawable.icon);
        bubble.setContentDescription("Open Lost. Hold and drag to resize.");
        int pad = Math.round(3 * density);
        bubble.setPadding(pad, pad, pad, pad);
        android.graphics.drawable.GradientDrawable shell =
            new android.graphics.drawable.GradientDrawable(
                android.graphics.drawable.GradientDrawable.Orientation.TL_BR,
                new int[] {0xff242b30, 0xff050509});
        shell.setCornerRadius(Math.min(width, height) / 2f);
        shell.setStroke(Math.max(1, Math.round(density)), 0x9991ffe1);
        bubble.setBackground(shell);
        bubble.setOnClickListener(v -> startActivity(open()));
        bubble.setOnTouchListener(new View.OnTouchListener() {
            float x, y;
            int left, top, w, h0;
            boolean moved, resizing, down;
            final int slop = ViewConfiguration.get(Music.this).getScaledTouchSlop();
            final Runnable hold = () -> {
                if (!down || moved || bubble == null)
                    return;
                resizing = true;
                shell.setStroke(Math.round(2 * density), 0xff74ffd3);
                bubble.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS);
                toast("Drag to resize or release to reset");
            };
            void layout(View view) {
                l.x =
                    Math.max(0, Math.min(getResources().getDisplayMetrics().widthPixels - l.width, l.x));
                l.y = Math.max(
                    0, Math.min(getResources().getDisplayMetrics().heightPixels - l.height, l.y));
                shell.setCornerRadius(Math.min(l.width, l.height) / 2f);
                if (view.isAttachedToWindow())
                    wm.updateViewLayout(view, l);
            }
            public boolean onTouch(View view, MotionEvent e) {
                switch (e.getActionMasked()) {
                    case MotionEvent.ACTION_DOWN:
                        x = e.getRawX();
                        y = e.getRawY();
                        left = l.x;
                        top = l.y;
                        w = l.width;
                        h0 = l.height;
                        moved = resizing = false;
                        down = true;
                        view.postDelayed(hold, ViewConfiguration.getLongPressTimeout());
                        break;
                    case MotionEvent.ACTION_MOVE:
                        if (!down)
                            break;
                        int dx = Math.round(e.getRawX() - x), dy = Math.round(e.getRawY() - y);
                        if (!moved && Math.hypot(dx, dy) < slop)
                            break;
                        moved = true;
                        view.removeCallbacks(hold);
                        if (resizing) {
                            l.width = Math.max(min, Math.min(maxW, w + dx));
                            l.height = Math.max(min, Math.min(maxH, h0 + dy));
                        } else {
                            l.x = left + dx;
                            l.y = top + dy;
                        }
                        layout(view);
                        break;
                    case MotionEvent.ACTION_UP:
                    case MotionEvent.ACTION_CANCEL:
                        down = false;
                        view.removeCallbacks(hold);
                        shell.setStroke(Math.max(1, Math.round(density)), 0x9991ffe1);
                        if (e.getActionMasked() == MotionEvent.ACTION_CANCEL)
                            break;
                        if (!moved && !resizing) {
                            view.performClick();
                            break;
                        }
                        if (!moved) {
                            l.width = l.height = standard;
                            layout(view);
                        }
                        prefs.edit()
                            .putInt("miniWidth", Math.round(l.width / density))
                            .putInt("miniHeight", Math.round(l.height / density))
                            .putInt("miniX", l.x)
                            .putInt("miniY", l.y)
                            .apply();
                        break;
                }
                return true;
            }
        });
        try {
            l.x = Math.max(0, Math.min(getResources().getDisplayMetrics().widthPixels - l.width, l.x));
            l.y = Math.max(0, Math.min(getResources().getDisplayMetrics().heightPixels - l.height, l.y));
            wm.addView(bubble, l);
            if (!prefs.getBoolean("miniHelp", false)) {
                toast("Hold the circle, then drag to change its shape");
                prefs.edit().putBoolean("miniHelp", true).apply();
            }
        } catch (Exception e) {
            bubble = null;
            toast("Reopen Lost from the notification");
        }
    }
    void add(List<Uri> uris) {
        if (busy)
            return;
        busy = true;
        new Thread(() -> {
            List<Queue.Song> songs = new ArrayList<>();
            for (Uri u : uris) {
                if (gone)
                    break;
                File dest = new File(getFilesDir(), "local-" + UUID.randomUUID() + ".audio");
                try {
                    String t = "Song";
                    try (android.database.Cursor c = getContentResolver().query(
                             u, new String[] {"_display_name"}, null, null, null)) {
                        if (c != null && c.moveToFirst() && c.getString(0) != null)
                            t = c.getString(0);
                    }
                    int dot = t.lastIndexOf('.');
                    if (dot > 0)
                        t = t.substring(0, dot);
                    try (InputStream in = getContentResolver().openInputStream(u);
                        FileOutputStream out = new FileOutputStream(dest)) {
                        byte[] buf = new byte[65536];
                        int n;
                        while ((n = in.read(buf)) != -1) out.write(buf, 0, n);
                    }
                    MediaPlayer p = new MediaPlayer();
                    int secs;
                    try {
                        p.setDataSource(dest.getAbsolutePath());
                        p.prepare();
                        secs = Math.round(p.getDuration() / 1000f);
                        if (secs < 1)
                            throw new IOException();
                    } finally {
                        p.release();
                    }
                    songs.add(new Queue.Song(
                        dest.getName(), t, String.format(Locale.US, "%d:%02d", secs / 60, secs % 60)));
                } catch (Exception e) {
                    dest.delete();
                }
            }
            h.post(() -> {
                busy = false;
                if (gone)
                    return;
                int n = q.songs.size();
                if (!songs.isEmpty())
                    edit("", "add", 0, "", songs);
                toast("Added " + (q.songs.size() - n) + " of " + uris.size() + " songs");
            });
        }).start();
    }
    void exit() {
        pause();
        quit = true;
        remove();
        foreground = false;
        stopForeground(true);
        stopSelf();
    }
    public void onTaskRemoved(Intent i) {
        exit();
        super.onTaskRemoved(i);
    }
    public void onDestroy() {
        gone = true;
        save();
        h.removeCallbacksAndMessages(null);
        remove();
        unregisterReceiver(headphones);
        am.abandonAudioFocusRequest(focus);
        session.release();
        if (player != null)
            player.release();
        super.onDestroy();
    }
}
