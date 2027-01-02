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
    Playlists tabs;
    Queue q, shown;
    boolean preparing, requested;
    int pendingPosition, collectionRevision;
    MediaPlayer standby;
    String standbyKey;
    boolean standbyReady;
    boolean wantsPlay() { return preparing ? requested : playing(); }
    void select(Queue list) {
        shown = list;
        prefs.edit().putString("tab",list.id).apply();
    }
    void choose(Queue list, int n) {
        if (list == q && n == index) { toggle(); return; }
        q = list;
        load(n,true,0);
    }
    int index;
    MediaPlayer player;
    SharedPreferences prefs;
    AudioManager am;
    AudioFocusRequest focus;
    MediaSession session;
    boolean foreground, resume, quit, busy;
    volatile boolean gone;
    WindowManager wm;
    MiniArt bubble;
    MiniMotion floating;
    void syncMiniMotion() { if (floating != null) floating.syncMotion(); }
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
        return player != null && !preparing && player.isPlaying();
    }
    int pos() {
        return preparing ? pendingPosition : player == null ? 0 : player.getCurrentPosition();
    }
    int duration() {
        return player == null || preparing ? 0 : Math.max(0, player.getDuration());
    }
    void save() {
        SharedPreferences.Editor edit=prefs.edit().putString("playingList",q.id);
        if (current()!=null) edit.putString("track", current().key).putInt("time",pos());
        else edit.remove("track").remove("time");
        edit.apply();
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
            tabs = new Playlists(getFilesDir());
            q = tabs.get(prefs.getString("playingList",""));
            shown = tabs.get(prefs.getString("tab",""));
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
                        else if (wantsPlay()) {
                            resume = true;
                            requested = false;
                            if (!preparing) player.pause();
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
        index = q.songs.isEmpty() ? -1 : Math.max(0,j);
        pendingPosition = j < 0 ? 0 : prefs.getInt("time",0);
        // Let the service bind before opening the resume track. A tap can beat this post.
        h.post(() -> {
            if (!gone && !quit && player == null && current() != null)
                load(index,false,pendingPosition);
        });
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
    void edit(Queue target, String key, String op, int to, String name, List<Queue.Song> added) {
        String old = current() == null ? "" : current().key;
        boolean on = wantsPlay();
        try {
            target.change(key, op, to, name, added);
            collectionRevision++;
        } catch (Exception e) {
            toast("Could not save playlist. Check available storage.");
            return;
        }
        if (target != q) {
            if (current() == null && !target.songs.isEmpty()) {
                q = target;
                load(0,false,0);
            }
            return;
        }
        int j = q.find(old);
        if (j < 0)
            load(Math.max(0, Math.min(index, q.songs.size() - 1)), on, 0);
        else {
            index = j;
            if (playing()) scheduleNext();
            update();
        }
        save();
    }
    void toast(String s) {
        Toast.makeText(this, s, Toast.LENGTH_SHORT).show();
    }
    // Opening a local descriptor avoids querying a document provider again.
    void source(MediaPlayer m,Queue.Song song) throws IOException {
        m.setWakeMode(this,PowerManager.PARTIAL_WAKE_LOCK);
        m.setAudioAttributes(attrs());
        try (FileInputStream stream = openFileInput(song.key)) {
            m.setDataSource(stream.getFD(),0,stream.getChannel().size());
        }
    }
    void discardNext() {
        if (standby != null) standby.release();
        standby = null;
        standbyReady = false;
        standbyKey = null;
    }
    final Runnable prefetch = this::prepareNext;
    void scheduleNext() {
        h.removeCallbacks(prefetch);
        h.postDelayed(prefetch,350);
    }
    // Only one standby decoder, never audible. Optional work begins after the selected song starts.
    void prepareNext() {
        if (gone || quit || !playing()) return;
        if (q.songs.size() < 2) { discardNext(); return; }
        Queue.Song song = q.songs.get((index+1)%q.songs.size());
        if (song.key.equals(standbyKey)) return;
        discardNext();
        try {
            MediaPlayer next = standby = new MediaPlayer();
            standbyKey = song.key;
            source(next,song);
            next.setOnPreparedListener(p -> { if(p==standby) standbyReady=true; });
            next.setOnErrorListener((p,x,y) -> { if(p==standby) discardNext(); return true; });
            next.prepareAsync();
        } catch (Exception e) { discardNext(); }
    }
    void prepared(MediaPlayer m) {
        if (m != player || gone || quit) return;
        preparing = false;
        if (pendingPosition > 0 && pendingPosition < duration()-300)
            m.seekTo(pendingPosition,MediaPlayer.SEEK_CLOSEST);
        pendingPosition = 0;
        if (requested) play(); else update();
    }
    void load(int n, boolean start, int at) {
        h.removeCallbacks(prefetch);
        if (player != null) player.release();
        player = null;
        preparing = resume = false;
        requested = start;
        pendingPosition = at;
        if (q.songs.isEmpty()) {
            index = -1;
            discardNext();
            pause();
            return;
        }
        index = n;
        boolean cached = current().key.equals(standbyKey);
        boolean ready = cached && standbyReady;
        try {
            MediaPlayer m = player = cached ? standby : new MediaPlayer();
            if (cached) standby = null;
            discardNext();
            preparing = true;
            if (!cached) source(m,current());
            m.setOnPreparedListener(this::prepared);
            m.setOnCompletionListener(p -> {
                if (p != player || quit || gone) return;
                if (Queue.continueAfter(index,q.songs.size(),looping())) step(1);
                else { pause(); load(0,false,0); }
            });
            m.setOnErrorListener((p,a,b) -> {
                if (p == player && !gone && !quit) {
                    player = null;
                    preparing = false;
                    p.release();
                    pause();
                    toast("Playback failed");
                }
                return true;
            });
            if (ready) prepared(m);
            else if (!cached) m.prepareAsync();
        } catch (Exception e) {
            if (player != null) player.release();
            player = null;
            preparing = false;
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
        if (preparing) { pendingPosition=t; return; }
        if (player != null) {
            player.seekTo(t, MediaPlayer.SEEK_CLOSEST);
            update();
        }
    }
    void toggle() {
        if (wantsPlay())
            pause();
        else
            play();
    }
    void play() {
        if (current() == null)
            return;
        if (player == null) { load(index,true,pendingPosition); return; }
        requested = true;
        if (preparing) return;
        ensure();
        resume = false;
        if (am.requestAudioFocus(focus) == AudioManager.AUDIOFOCUS_REQUEST_GRANTED) {
            player.start();
            scheduleNext();
        }
        update();
    }
    void pause() {
        requested = resume = false;
        h.removeCallbacks(prefetch);
        if (playing()) player.pause();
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
        if (floating != null) {
            floating.dispose();
            floating = null;
        }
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

    boolean mini() {
        ensure();
        remove();
        final float density = getResources().getDisplayMetrics().density;
        final int min = Math.round(32 * density), standard = Math.round(44 * density);
        final int maxW = Math.round(180 * density), maxH = Math.round(144 * density);
        int width = Math.max(min, Math.min(maxW, Math.round(prefs.getInt("miniWidth", 44) * density)));
        int height = Math.max(min, Math.min(maxH, Math.round(prefs.getInt("miniHeight", 44) * density)));
        WindowManager.LayoutParams l = new WindowManager.LayoutParams(width, height,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE, PixelFormat.TRANSLUCENT);
        l.gravity = Gravity.TOP | Gravity.LEFT;
        l.x = prefs.getInt("miniX", Math.round(12 * density));
        l.y = prefs.getInt("miniY", Math.round(125 * density));
        bubble = new MiniArt(this);
        bubble.setTransparency(prefs.getInt("miniTransparency", Glass.MINI));
        bubble.setContentDescription("Open Lost. Hold and drag to resize.");
        bubble.setOnClickListener(v -> startActivity(open()));
        floating = new MiniMotion(this,bubble,l,min,standard,maxW,maxH);
        bubble.setOnTouchListener(floating);
        try {
            l.x = Math.max(0, Math.min(getResources().getDisplayMetrics().widthPixels - l.width, l.x));
            l.y = Math.max(0, Math.min(getResources().getDisplayMetrics().heightPixels - l.height, l.y));
            wm.addView(bubble, l);
            if (!prefs.getBoolean("miniHelp", false)) {
                toast("Hold the circle, then drag to change its shape");
                prefs.edit().putBoolean("miniHelp", true).apply();
            }
            return true;
        } catch (Exception e) {
            remove();
            toast("Could not open the mini-player. Check display over other apps.");
            return false;
        }
    }
    @Override public void onTrimMemory(int level) {
        super.onTrimMemory(level);
        if (level==TRIM_MEMORY_RUNNING_CRITICAL || level>=TRIM_MEMORY_BACKGROUND) {
            h.removeCallbacks(prefetch);
            discardNext();
        }
    }
    // Query metadata once during import. Some document types expose duration only via the decoder.
    int readSeconds(File file) throws IOException {
        try {
            MediaMetadataRetriever tags=new MediaMetadataRetriever();
            try {
                tags.setDataSource(file.getAbsolutePath());
                String value=tags.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION);
                if (value!=null && "yes".equals(tags.extractMetadata(MediaMetadataRetriever.METADATA_KEY_HAS_AUDIO))) {
                    int sec=Math.round(Long.parseLong(value)/1000f);
                    if (sec>0) return sec;
                }
            } finally { tags.release(); }
        } catch (Exception ignored) { }
        MediaPlayer probe=new MediaPlayer();
        try {
            probe.setDataSource(file.getAbsolutePath());
            probe.prepare(); // Worker thread only. The playback player never waits for this.
            int sec=Math.round(probe.getDuration()/1000f);
            if (sec<=0) throw new IOException();
            return sec;
        } finally { probe.release(); }
    }
    void add(List<Uri> uris) {
        if (busy)
            return;
        busy = true;
        final Queue target = shown;
        new Thread(() -> {
            List<Queue.Song> songs = new ArrayList<>();
            for (Uri u : uris) {
                if (gone)
                    break;
                File dest = null;
                try {
                    String t = "Song";
                    try (android.database.Cursor c = getContentResolver().query(
                             u, new String[] {"_display_name"}, null, null, null)) {
                        if (c != null && c.moveToFirst() && c.getString(0) != null)
                            t = c.getString(0);
                    }
                    int dot = t.lastIndexOf('.');
                    String ext = dot > 0 ? t.substring(dot+1).toLowerCase(Locale.ROOT) : "";
                    if (!ext.matches("[a-z0-9]{1,8}")) ext = "audio";
                    dest = new File(getFilesDir(),"local-"+UUID.randomUUID()+"."+ext);
                    if (dot > 0)
                        t = t.substring(0, dot);
                    try (InputStream in = getContentResolver().openInputStream(u);
                        FileOutputStream out = new FileOutputStream(dest)) {
                        byte[] buf = new byte[65536];
                        int n;
                        while ((n = in.read(buf)) != -1) out.write(buf, 0, n);
                    }
                    int secs=readSeconds(dest);
                    songs.add(new Queue.Song(
                        dest.getName(), t, String.format(Locale.US, "%d:%02d", secs / 60, secs % 60)));
                } catch (Exception e) {
                    if (dest != null) dest.delete();
                }
            }
            h.post(() -> {
                busy = false;
                if (gone)
                    return;
                int n = target.songs.size();
                if (!songs.isEmpty())
                    edit(target, "", "add", 0, "", songs);
                toast("Added " + (target.songs.size() - n) + " of " + uris.size() + " to " + target.title);
            });
        }).start();
    }
    void exit() {
        pause();
        quit = true;
        discardNext();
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
        discardNext();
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
