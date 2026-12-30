package app.lost.offline;
import android.app.*;
import android.content.*;
import android.graphics.*;
import android.graphics.drawable.*;
import android.net.Uri;
import android.os.*;
import android.provider.Settings;
import android.view.*;
import android.widget.*;
import java.util.*;
public class Lost extends Activity {
    Music m;
    int theme, bg, accent, version = -1, active = -2;
    boolean bound, visible, drag;
    final int white = 0xfff8f9ff, gray = 0xffb1b9c4;
    String[] styles = {"AMOLED", "Forest", "Purple", "Ocean", "Ember", "Rose"};
    int[] colors = {0xffffffff, 0xff6ffac0, 0xffcea2ff, 0xff7edaff, 0xffffb57c, 0xffff9fbe};
    int[] bases = {0xff000000, 0xff030e0b, 0xff0c0816, 0xff040c16, 0xff110a07, 0xff12080e};
    LinearLayout list;
    TextView play, title, left, right, count, add, status;
    SeekBar seek;
    ScrollView scroll;
    Handler h = new Handler(Looper.getMainLooper());
    int dp(int x) {
        return Math.round(x * getResources().getDisplayMetrics().density);
    }
    int tint(int a) {
        return (accent & 0xffffff) | (a << 24);
    }
    LinearLayout box(boolean vertical) {
        LinearLayout b = new LinearLayout(this);
        b.setOrientation(vertical ? 1 : 0);
        b.setGravity(Gravity.CENTER_VERTICAL);
        return b;
    }
    LinearLayout.LayoutParams size(int w, int ht) {
        return new LinearLayout.LayoutParams(w < 0 ? w : dp(w), ht < 0 ? ht : dp(ht));
    }
    LinearLayout.LayoutParams grow() {
        return new LinearLayout.LayoutParams(0, -2, 1);
    }
    TextView txt(String s, int n, int c) {
        TextView t = new TextView(this);
        t.setText(s);
        t.setTextColor(c);
        t.setTextSize(n);
        t.setGravity(Gravity.CENTER_VERTICAL);
        t.setSingleLine();
        t.setEllipsize(android.text.TextUtils.TruncateAt.END);
        return t;
    }
    TextView button(String s, int n, String desc, View.OnClickListener f) {
        TextView t = txt(s, n, white);
        t.setGravity(Gravity.CENTER);
        t.setContentDescription(desc);
        t.setOnClickListener(f);
        return t;
    }
    GradientDrawable glass(int r, int a, int b, int edge) {
        GradientDrawable d = new GradientDrawable(GradientDrawable.Orientation.TL_BR, new int[] {a, b});
        d.setCornerRadius(dp(r));
        d.setStroke(Math.max(1, dp(1)), edge);
        return d;
    }
    class Sky extends LinearLayout {
        Sky() {
            super(Lost.this);
            setOrientation(VERTICAL);
            setWillNotDraw(false);
        }
        protected void onDraw(Canvas c) {
            c.drawColor(bg);
            if (theme == 0)
                return;
            Paint p = new Paint(1);
            float w = getWidth(), y = getHeight();
            if (w < 1)
                return;
            p.setShader(
                new RadialGradient(w * .9f, 0, w * .94f, tint(47), tint(0), Shader.TileMode.CLAMP));
            c.drawRect(0, 0, w, y, p);
            p.setShader(new RadialGradient(0, y, w * .93f, tint(36), tint(0), Shader.TileMode.CLAMP));
            c.drawRect(0, 0, w, y, p);
        }
    }
    TextView repeat;
    void showLoop() {
        boolean enabled = m != null && m.looping();
        repeat.setText(enabled ? "Loop ✓" : "Loop");
        repeat.setTextColor(enabled ? accent : gray);
        repeat.setBackground(
            glass(19, tint(enabled ? 48 : 14), tint(enabled ? 22 : 6), tint(enabled ? 128 : 42)));
        repeat.setContentDescription(enabled ? "Playlist loop on" : "Playlist loop off");
        repeat.setSelected(enabled);
    }

    class WaveSeek extends SeekBar {
        final Paint pen = new Paint(Paint.ANTI_ALIAS_FLAG);
        final Path wave = new Path();
        final RectF handle = new RectF();
        WaveSeek() {
            super(Lost.this);
            setContentDescription("Track position");
            setPadding(dp(12), 0, dp(12), 0);
            setLayoutDirection(View.LAYOUT_DIRECTION_LTR);
            setMinimumHeight(dp(36));
            setBackground(null);
        }
        @Override
        protected synchronized void onDraw(Canvas c) {
            float d = getResources().getDisplayMetrics().density;
            float x = getPaddingLeft(), y = getHeight() * .5f,
                  length = getWidth() - x - getPaddingRight();
            if (length < 1)
                return;
            float end = x + length * (getMax() > 0 ? (float) getProgress() / getMax() : 0);
            wave.rewind();
            wave.moveTo(x, y);
            for (float i = 0; i < length; i += Math.max(1f, d * .75f)) {
                float envelope = Math.min(1, Math.min(i, length - i) / (9 * d));
                wave.lineTo(x + i, y + envelope * 3.4f * d * (float) Math.sin(Math.PI * i / (11 * d)));
            }
            wave.lineTo(x + length, y);
            pen.setStrokeCap(Paint.Cap.ROUND);
            pen.setStrokeJoin(Paint.Join.ROUND);
            pen.setStyle(Paint.Style.STROKE);
            pen.setStrokeWidth(1.8f * d);
            pen.setColor(tint(76));
            c.drawPath(wave, pen);
            c.save();
            c.clipRect(0, 0, end, getHeight());
            pen.setColor(accent);
            pen.setStrokeWidth(2.6f * d);
            c.drawPath(wave, pen);
            c.restore();
            float radius = (isPressed() ? 4 : 3) * d;
            handle.set(end - radius, y - 9 * d, end + radius, y + 9 * d);
            pen.setStyle(Paint.Style.FILL);
            pen.setColor(accent);
            c.drawRoundRect(handle, radius, radius, pen);
        }
    }
    class Disc extends View {
        Disc() {
            super(Lost.this);
        }
        protected void onDraw(Canvas c) {
            float r = getWidth() * .49f;
            Paint p = new Paint(1);
            c.translate(getWidth() / 2f, getHeight() / 2f);
            p.setShader(new SweepGradient(0, 0,
                new int[] {0xff080b10, tint(145), 0xff14191e, 0xff010205, 0xff515864, 0xff080b10},
                null));
            c.drawCircle(0, 0, r, p);
            p.setShader(null);
            p.setStyle(Paint.Style.STROKE);
            p.setColor(0x55ffffff);
            p.setStrokeWidth(1.2f);
            for (float k = .43f; k < 1; k += .09f) c.drawCircle(0, 0, r * k, p);
            p.setStyle(Paint.Style.FILL);
            p.setColor(accent);
            c.drawCircle(0, 0, r * .38f, p);
            p.setColor(bg);
            c.drawCircle(0, 0, r * .09f, p);
        }
    }
    void ui() {
        theme = getSharedPreferences("lost", 0).getInt("theme", 1);
        accent = colors[theme];
        bg = bases[theme];
        getWindow().setStatusBarColor(bg);
        getWindow().setNavigationBarColor(bg);
        int old = scroll == null ? 0 : scroll.getScrollY();
        Sky root = new Sky();
        root.setPadding(dp(15), dp(4), dp(12), dp(10));
        setContentView(root);
        LinearLayout head = box(false);
        root.addView(head, size(-1, 59));
        ImageView logo = new ImageView(this);
        logo.setImageResource(R.drawable.icon);
        head.addView(logo, size(38, 38));
        TextView brand = txt(" Lost", 27, white);
        brand.setTypeface(Typeface.DEFAULT_BOLD);
        head.addView(brand, grow());
        TextView menu = button("•••", 16, "Themes and removed songs", v -> settings());
        menu.setBackground(glass(24, 0x20ffffff, 0x06ffffff, 0x2fffffff));
        head.addView(menu, size(48, 44));
        head.addView(button("−", 24, "Minimize", v -> hidePlayer()), size(46, 48));
        head.addView(button("×", 23, "Exit", v -> {
            if (m != null && m.busy) {
                m.toast("Import in progress");
                return;
            }
            if (m != null)
                m.exit();
            finishAndRemoveTask();
        }), size(44, 48));
        LinearLayout tools = box(false);
        root.addView(tools, size(-1, 56));
        count = txt("  Playlist", 14, gray);
        tools.addView(count, grow());
        add = button("+  Add songs", 14, "Add songs", v -> choose());
        add.setTextColor(accent);
        add.setBackground(glass(24, tint(38), tint(12), tint(70)));
        tools.addView(add, size(114, 40));
        scroll = new ScrollView(this);
        scroll.setVerticalScrollBarEnabled(false);
        root.addView(scroll, new LinearLayout.LayoutParams(-1, 0, 1));
        list = box(true);
        scroll.addView(list);
        LinearLayout player = box(true);
        player.setPadding(dp(16), dp(14), dp(16), dp(9));
        player.setBackground(glass(31, tint(42), 0x10ffffff, 0x40ffffff));
        LinearLayout.LayoutParams panel = size(-1, -2);
        panel.topMargin = dp(8);
        root.addView(player, panel);
        LinearLayout line = box(false);
        player.addView(line, size(-1, 52));
        line.addView(new Disc(), size(48, 48));
        LinearLayout meta = box(true);
        meta.setPadding(dp(12), 0, 0, 0);
        line.addView(meta, grow());
        status = txt("NOW PLAYING", 11, accent);
        meta.addView(status);
        title = txt("Lost", 19, white);
        title.setTypeface(Typeface.DEFAULT_BOLD);
        meta.addView(title);
        repeat = button("Loop", 13, "Loop playlist", v -> {
            if (m != null) {
                m.flipLoop();
                showLoop();
            }
        });
        line.addView(repeat, size(68, 40));
        showLoop();
        LinearLayout bar = box(false);
        player.addView(bar, size(-1, 38));
        bar.addView(left = txt("0:00", 12, gray));
        seek = new WaveSeek();
        bar.addView(seek, grow());
        bar.addView(right = txt("0:00", 12, gray));
        seek.setProgressTintList(android.content.res.ColorStateList.valueOf(accent));
        seek.setThumbTintList(android.content.res.ColorStateList.valueOf(accent));
        seek.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            public void onStartTrackingTouch(SeekBar s) {
                drag = true;
            }
            public void onStopTrackingTouch(SeekBar s) {
                if (m != null)
                    m.seek(s.getProgress());
                drag = false;
            }
            public void onProgressChanged(SeekBar s, int p, boolean user) {
                if (user)
                    left.setText(clock(p));
            }
        });
        LinearLayout controls = box(false);
        controls.setGravity(Gravity.CENTER);
        player.addView(controls, size(-1, 62));
        controls.addView(button("◀◀", 16, "Previous", v -> {
            if (m != null)
                m.step(-1);
            refresh();
        }), size(86, 54));
        play = button("▶", 22, "Play", v -> {
            if (m != null && m.current() == null)
                choose();
            else if (m != null)
                m.toggle();
            refresh();
        });
        play.setTextColor(Color.BLACK);
        play.setBackground(glass(34, white, accent, 0x66ffffff));
        controls.addView(play, size(56, 56));
        controls.addView(button("▶▶", 16, "Next", v -> {
            if (m != null)
                m.step(1);
            refresh();
        }), size(86, 54));
        version = -1;
        active = -2;
        refresh();
        scroll.post(() -> scroll.scrollTo(0, old));
    }
    void render() {
        version = m.q.revision;
        active = m.index;
        list.removeAllViews();
        int n = m.q.songs.size();
        count.setText("  Playlist   ·   " + n + " tracks");
        if (n == 0) {
            TextView first = button("Choose music on this device", 15, "Import music", v -> choose());
            first.setTextColor(accent);
            first.setBackground(glass(21, tint(35), tint(12), tint(60)));
            list.addView(first, size(-1, 52));
        }
        if (n == 0 && !m.q.hidden.isEmpty())
            list.addView(
                button("Restore removed songs", 16, "Restore songs", v -> restore()), size(-1, 58));
        for (int j = 0; j < n; j++) {
            final Queue.Song song = m.q.songs.get(j);
            boolean on = active == j;
            LinearLayout r = box(false);
            r.setPadding(dp(13), 0, dp(12), 0);
            LinearLayout.LayoutParams lp = size(-1, 53);
            lp.bottomMargin = dp(4);
            list.addView(r, lp);
            r.setBackground(on ? glass(21, tint(53), tint(18), tint(98))
                               : glass(20, 0x0effffff, 0x05ffffff, 0x0affffff));
            r.addView(txt(on ? "♫" : String.format(Locale.US, "%02d", j + 1), 14, on ? accent : gray),
                size(35, 48));
            TextView name = txt(song.name, 16, on ? accent : white);
            if (on)
                name.setTypeface(Typeface.DEFAULT_BOLD);
            r.addView(name, grow());
            r.addView(txt("  " + song.time, 13, gray));
            r.setOnClickListener(v -> {
                if (m == null)
                    return;
                int k = m.q.find(song.key);
                if (k == m.index)
                    m.toggle();
                else if (k >= 0)
                    m.load(k, true, 0);
                refresh();
            });
            r.setOnLongClickListener(v -> {
                options(song);
                return true;
            });
        }
    }
    void options(Queue.Song song) {
        if (m == null)
            return;
        int j = m.q.find(song.key);
        if (j < 0)
            return;
        ArrayList<String> opts = new ArrayList<>();
        if (j > 0)
            opts.add("Move up");
        if (j + 1 < m.q.songs.size())
            opts.add("Move down");
        opts.add("Choose position");
        opts.add("Rename");
        opts.add("Remove from playlist");
        new AlertDialog.Builder(this)
            .setTitle(song.name)
            .setItems(opts.toArray(new String[0]),
                (d, k) -> {
                    String action = opts.get(k);
                    if (action.equals("Rename")) {
                        EditText input = new EditText(this);
                        input.setSingleLine();
                        input.setText(song.name);
                        input.selectAll();
                        new AlertDialog.Builder(this)
                            .setTitle("Rename song")
                            .setView(input)
                            .setNegativeButton("Cancel", null)
                            .setPositiveButton(
                                "Save", (a, b) -> edit(song, "rename", 0, input.getText().toString()))
                            .show();
                    } else if (action.equals("Choose position")) {
                        String[] titles = new String[m.q.songs.size()];
                        for (int i = 0; i < titles.length; i++)
                            titles[i] = (i + 1) + "    " + m.q.songs.get(i).name;
                        new AlertDialog.Builder(this)
                            .setTitle("Choose position")
                            .setItems(titles, (a, b) -> edit(song, "move", b, ""))
                            .show();
                    } else if (action.startsWith("Remove"))
                        edit(song, "remove", 0, "");
                    else
                        edit(song, "move", j + (action.endsWith("up") ? -1 : 1), "");
                })
            .show();
    }
    void edit(Queue.Song song, String op, int to, String title) {
        if (m == null)
            return;
        m.edit(song.key, op, to, title, null);
        refresh();
        int j = m.q.find(song.key);
        if (j >= 0) {
            View target = list.getChildAt(j);
            if (target != null)
                target.post(()
                                -> target.requestRectangleOnScreen(
                                    new Rect(0, 0, target.getWidth(), target.getHeight())));
        }
        if (op.equals("remove"))
            m.toast("Removed. Restore from ••• → Removed songs");
    }
    void settings() {
        new AlertDialog.Builder(this)
            .setTitle("Lost")
            .setItems(new String[] {"Theme   ·   " + styles[theme], "Removed songs"},
                (a, i) -> {
                    if (i == 1)
                        restore();
                    else
                        new AlertDialog.Builder(this)
                            .setTitle("Theme")
                            .setSingleChoiceItems(styles, theme,
                                (d, k) -> {
                                    getSharedPreferences("lost", 0).edit().putInt("theme", k).apply();
                                    d.dismiss();
                                    ui();
                                })
                            .show();
                })
            .show();
    }
    void restore() {
        if (m == null)
            return;
        List<Queue.Song> removed = new ArrayList<>(m.q.hidden);
        if (removed.isEmpty()) {
            m.toast("No removed songs");
            return;
        }
        String[] titles = new String[removed.size()];
        for (int i = 0; i < titles.length; i++) titles[i] = removed.get(i).name;
        new AlertDialog.Builder(this)
            .setTitle("Restore a song")
            .setItems(titles, (d, i) -> edit(removed.get(i), "restore", 0, ""))
            .show();
    }
    void choose() {
        if (m != null && !m.busy)
            startActivityForResult(new Intent(Intent.ACTION_OPEN_DOCUMENT)
                                       .addCategory(Intent.CATEGORY_OPENABLE)
                                       .setType("audio/*")
                                       .putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true),
                44);
    }
    List<Uri> waiting;
    protected void onActivityResult(int code, int result, Intent data) {
        super.onActivityResult(code, result, data);
        if (code != 44 || result != RESULT_OK || data == null)
            return;
        ArrayList<Uri> uris = new ArrayList<>();
        if (data.getClipData() != null) {
            ClipData clips = data.getClipData();
            for (int j = 0; j < clips.getItemCount(); j++) uris.add(clips.getItemAt(j).getUri());
        } else if (data.getData() != null)
            uris.add(data.getData());
        if (m != null)
            m.add(uris);
        else
            waiting = uris;
    }
    String clock(int ms) {
        int t = ms / 1000;
        return t / 60 + ":" + (t % 60 < 10 ? "0" : "") + t % 60;
    }
    void refresh() {
        if (m == null)
            return;
        if (m.quit) {
            finishAndRemoveTask();
            return;
        }
        if (repeat.isSelected() != m.looping())
            showLoop();
        if (version != m.q.revision || active != m.index)
            render();
        add.setText(m.busy ? "Adding…" : "+  Add songs");
        title.setText(m.current() == null ? "Add your first song" : m.title());
        right.setText(clock(m.duration()));
        boolean on = m.playing();
        status.setText(m.current() == null ? "OFFLINE PLAYER" : on ? "NOW PLAYING" : "PAUSED");
        play.setText(on ? "Ⅱ" : "▶");
        play.setContentDescription(on ? "Pause" : "Play");
        if (!drag) {
            seek.setMax(m.duration());
            seek.setProgress(m.pos());
            left.setText(clock(m.pos()));
        }
    }
    ServiceConnection connection = new ServiceConnection() {
        public void onServiceConnected(ComponentName n, IBinder b) {
            m = ((Music.Link) b).get();
            version = -1;
            if (visible)
                m.remove();
            if (waiting != null) {
                m.add(waiting);
                waiting = null;
            }
            refresh();
        }
        public void onServiceDisconnected(ComponentName n) {
            m = null;
        }
    };
    public void onCreate(Bundle b) {
        super.onCreate(b);
        setVolumeControlStream(3);
        ui();
        bound = bindService(new Intent(this, Music.class), connection, BIND_AUTO_CREATE);
    }
    Runnable tick = new Runnable() {
        public void run() {
            refresh();
            if (visible)
                h.postDelayed(this, 400);
        }
    };
    public void onResume() {
        super.onResume();
        visible = true;
        if (m != null)
            m.remove();
        h.post(tick);
    }
    public void onPause() {
        visible = false;
        h.removeCallbacks(tick);
        if (m != null)
            m.save();
        super.onPause();
    }
    public void onDestroy() {
        if (bound)
            unbindService(connection);
        super.onDestroy();
    }
    public void onBackPressed() {
        moveTaskToBack(true);
    }
    void hidePlayer() {
        if (m == null)
            return;
        if (Settings.canDrawOverlays(this)) {
            m.mini();
            moveTaskToBack(true);
            return;
        }
        new AlertDialog.Builder(this)
            .setTitle("Floating player")
            .setMessage("Allow Lost to display over other apps, then return and tap minimize.")
            .setPositiveButton("Settings",
                (d, w) -> {
                    try {
                        startActivity(new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                            Uri.parse("package:" + getPackageName())));
                    } catch (Exception e) {
                        m.toast("Open special app access in Settings");
                    }
                })
            .setNegativeButton("Hide without circle", (d, w) -> moveTaskToBack(true))
            .show();
    }
}
