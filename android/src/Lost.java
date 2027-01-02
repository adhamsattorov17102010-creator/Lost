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
    Sky sky;
    int mainTransparency, miniTransparency;
    int backgroundColor() {
        return (bg & 0x00ffffff) | (Math.round(255 * Glass.opacity(mainTransparency)) << 24);
    }
    void updateGlass() {
        int color = backgroundColor();
        getWindow().setStatusBarColor(color);
        getWindow().setNavigationBarColor(color);
        sky.invalidate();
    }
    int theme, bg, accent, version = -1, active = -2;
    boolean bound, visible, drag;
    final int white = 0xfff8f9ff, gray = 0xffb1b9c4;
    String[] styles = {"AMOLED", "Forest", "Purple", "Ocean", "Ember", "Rose"};
    int[] colors = {0xffffffff, 0xff6ffac0, 0xffcea2ff, 0xff7edaff, 0xffffb57c, 0xffff9fbe};
    int[] bases = {0xff000000, 0xff030e0b, 0xff0c0816, 0xff040c16, 0xff110a07, 0xff12080e};
    LinearLayout list;
    TextView play, title, left, right, add, status;
    SeekBar seek;
    PlaylistScroll scroll;
    Handler h = new Handler(Looper.getMainLooper());
    boolean reduce, manualReduce;
    AlertDialog openSheet;
    void showSheet(AlertDialog dialog) {
        openSheet = dialog;
        Window window = dialog.getWindow();
        window.setWindowAnimations(0);
        dialog.show();
        window.setDimAmount(.25f);
        window.setBackgroundDrawable(glass(26, 0xff192429, bg, tint(82)));
        for (int id : new int[]{DialogInterface.BUTTON_POSITIVE,
                DialogInterface.BUTTON_NEUTRAL,DialogInterface.BUTTON_NEGATIVE}) {
            Button b = dialog.getButton(id);
            if (b == null || b.getVisibility() != View.VISIBLE) continue;
            b.setTextColor(accent);
            b.setBackground(null);
            feedback(b,21,.079f,.079f,48);
        }
        window.getDecorView().addOnAttachStateChangeListener(new View.OnAttachStateChangeListener() {
            public void onViewAttachedToWindow(View v) {}
            public void onViewDetachedFromWindow(View v) {
                if (openSheet == dialog) openSheet = null;
            }
        });
    }

    // The same scroll container as the playlist gives position and restore menus
    // identical momentum, interruption and edge behavior.
    void choices(String heading, String[] items, int marked, java.util.function.IntConsumer choose) {
        LinearLayout body = box(true);
        body.setPadding(dp(12),dp(8),dp(12),dp(12));
        PlaylistScroll holder = new PlaylistScroll(this,reduce);
        holder.addView(body);
        AlertDialog dialog = new AlertDialog.Builder(this).setTitle(heading).setView(holder).create();
        for (int i=0;i<items.length;i++) {
            final int idx = i;
            boolean selected = i==marked;
            TextView row = txt(items[i]+(selected ? "   ✓" : ""), 16, selected ? accent : white);
            row.setPadding(dp(13),dp(6),dp(13),dp(6));
            row.setMinHeight(dp(48));
            row.setSingleLine(false);
            row.setMaxLines(2);
            row.setSelected(selected);
            row.setFocusable(true);
            row.setContentDescription(items[i]);
            row.setBackground(glass(20, tint(selected ? 47 : 15), tint(selected ? 18 : 5),
                tint(selected ? 105 : 24)));
            row.setOnClickListener(v -> {
                if (!dialog.isShowing()) return;
                dialog.dismiss();
                choose.accept(idx);
            });
            feedback(row,20,.035f,.061f,48);
            LinearLayout.LayoutParams params = size(-1,-2);
            params.bottomMargin = dp(4);
            body.addView(row,params);
        }
        showSheet(dialog);
    }
    private final android.database.ContentObserver motionObserver = new android.database.ContentObserver(h) {
        @Override public void onChange(boolean selfChange) { syncMotion(); }
    };
    void syncMotion() {
        manualReduce = getSharedPreferences("lost", 0).getBoolean("reduceMotion", false);
        boolean enabled = android.animation.ValueAnimator.areAnimatorsEnabled()
            && Settings.Global.getFloat(getContentResolver(), Settings.Global.ANIMATOR_DURATION_SCALE, 1f) > 0f;
        boolean next = manualReduce || !enabled;
        if (reduce == next) return;
        reduce = next;
        resetFeedback(sky);
        if (seek!=null) seek.invalidate();
        if (openSheet != null) resetFeedback(openSheet.getWindow().getDecorView());
        if (m != null) m.syncMiniMotion();
    }
    void resetFeedback(View v) {
        if (v == null) return;
        if (v instanceof PlaylistScroll) ((PlaylistScroll)v).reset(reduce);
        if (v.getTag() instanceof TouchFeedback) ((TouchFeedback)v.getTag()).reset(reduce);
        if (v instanceof ViewGroup) {
            ViewGroup group = (ViewGroup)v;
            for (int i=0; i<group.getChildCount(); i++) resetFeedback(group.getChildAt(i));
        }
    }
    void feedback(View v, int radius, float x, float y, int strength) {
        v.setTag(new TouchFeedback(v, dp(radius), v == play ? 0xff06241b : accent,
                                   x, y, strength, reduce));
    }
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
        // Press feedback is independent of activation, so swiping through rows
        // never selects a song. Keep generous touch bounds for small controls.
        if (!"Play".equals(desc)) feedback(t, 28, .079f, .079f, 48);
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
            c.drawColor(backgroundColor());
            if (theme == 0)
                return;
            Paint p = new Paint(1);
            float w = getWidth(), y = getHeight();
            if (w < 1)
                return;
            p.setAlpha(Math.round(255 * Glass.opacity(mainTransparency)));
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

    class WaveSeek extends SeekBar implements TouchFeedback.Receiver {
        float pressure;
        boolean touching, running;
        float phase;
        long lastFrame;
        void setRunning(boolean on) {
            if (running==on) return;
            running=on;
            lastFrame=0;
            invalidate();
        }
        public void pressure(float strength, boolean down) {
            pressure = strength;
            touching = down;
            invalidate();
        }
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
            // A moving played section and a straight remainder, separated by the seek grip.
            boolean animate = running && !reduce && visible && !drag && isShown();
            long now = SystemClock.uptimeMillis();
            if (animate) {
                if (lastFrame != 0) phase = (phase + Math.min(50,now-lastFrame)/1000f) % 1f;
                postInvalidateOnAnimation();
            }
            lastFrame = animate ? now : 0;
            float radius = (2.2f + 1.35f * pressure) * d;
            float gap = radius + 5*d;
            float span = end - gap - x;
            pen.setStrokeCap(Paint.Cap.ROUND);
            pen.setStrokeJoin(Paint.Join.ROUND);
            pen.setStyle(Paint.Style.STROKE);
            if (end + gap < x + length) {
                pen.setColor(tint(72));
                pen.setStrokeWidth(3.4f*d);
                c.drawLine(end+gap,y,x+length,y,pen);
                pen.setColor(accent);
                pen.setStrokeWidth(4*d);
                c.drawPoint(x+length,y,pen);
            }
            if (span>0) {
                wave.rewind();
                wave.moveTo(x,y);
                for(float i=d*.75f;i<span;i+=Math.max(.8f,d*.75f)) {
                    float envelope=Math.min(1,Math.min(i,span-i)/(8*d));
                    wave.lineTo(x+i,y+envelope*3.25f*d*(float)Math.sin(2*Math.PI*(i/(20*d)-phase)));
                }
                wave.lineTo(x+span,y);
                pen.setStrokeWidth(3.55f*d);
                pen.setColor(accent);
                c.drawPath(wave,pen);
            }
            float half = (9 + 2 * pressure) * d;
            handle.set(end - radius, y - half, end + radius, y + half);
            pen.setStyle(Paint.Style.FILL);
            if (touching || pressure > 0) {
                pen.setColor(tint(touching ? 60 : Math.round(36*pressure)));
                c.drawCircle(end, y, (10 + 4 * pressure) * d, pen);
            }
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
        SharedPreferences prefs = getSharedPreferences("lost", MODE_PRIVATE);
        mainTransparency = Glass.clamp(prefs.getInt("mainTransparency", Glass.MAIN));
        miniTransparency = Glass.clamp(prefs.getInt("miniTransparency", Glass.MINI));
        int old = scroll == null ? 0 : scroll.getScrollY();
        Sky root = sky = new Sky();
        updateGlass();
        root.setPadding(dp(15), dp(4), dp(12), dp(10));
        setContentView(root);
        LinearLayout head = box(false);
        root.addView(head, size(-1, 59));
        MiniArt logo = new MiniArt(this);
        boolean narrow = getResources().getConfiguration().screenWidthDp < 360;
        int side = narrow ? 40 : 46;
        if (getResources().getConfiguration().screenWidthDp >= 310)
            head.addView(logo, size(narrow ? 30 : 38, narrow ? 30 : 38));
        TextView brand = txt(" Lost", narrow ? 21 : 26, white);
        brand.setAutoSizeTextTypeUniformWithConfiguration(13, narrow ? 21 : 26, 1,
            android.util.TypedValue.COMPLEX_UNIT_SP);
        brand.setTypeface(Typeface.DEFAULT_BOLD);
        head.addView(brand, new LinearLayout.LayoutParams(0, dp(48), 1));
        TextView menu = button("•••", 16, "Settings, transparency and removed songs", v -> settings());
        menu.setTextColor(gray);
        head.addView(menu, size(side, 40));
        TextView mini = button("Mini", 13, "Open floating mini-player", v -> hidePlayer());
        mini.setTextColor(accent);
        mini.setTypeface(Typeface.DEFAULT_BOLD);
        mini.setTooltipText("Floating mini-player");
        mini.setBackground(glass(22, tint(52), tint(18), tint(112)));
        GradientDrawable dot = new GradientDrawable();
        dot.setShape(GradientDrawable.OVAL);
        dot.setStroke(dp(1), accent);
        dot.setColor(tint(62));
        dot.setBounds(0, 0, dp(11), dp(11));
        mini.setCompoundDrawables(dot, null, null, null);
        mini.setCompoundDrawablePadding(dp(5));
        mini.setPadding(dp(9), 0, dp(7), 0);
        mini.setAutoSizeTextTypeUniformWithConfiguration(10, 13, 1,
            android.util.TypedValue.COMPLEX_UNIT_DIP);
        head.addView(mini, size(67, 40));
        head.addView(button("×", 23, "Exit", v -> {
            if (m != null && m.busy) {
                m.toast("Import in progress");
                return;
            }
            if (m != null)
                m.exit();
            finishAndRemoveTask();
        }), size(side, 48));
        LinearLayout tools = box(false);
        root.addView(tools, size(-1, 56));
        tabStrip = new HorizontalScrollView(this);
        tabStrip.setHorizontalScrollBarEnabled(false);
        tabStrip.setOverScrollMode(View.OVER_SCROLL_NEVER);
        tabStrip.setSmoothScrollingEnabled(false);
        tabRow = box(false);
        tabStrip.addView(tabRow);
        tools.addView(tabStrip,grow());
        TextView plus=button("+",24,"New playlist",v -> { if (m!=null) nameTab(null,null); });
        plus.setTextColor(accent);
        plus.setTooltipText("New playlist");
        plus.setOnLongClickListener(v -> { if (m!=null) listSwitcher(); return true; });
        tools.addView(plus,size(42,44));
        add = button("Add songs", 14, "Add songs", v -> addSongs());
        add.setTextColor(accent);
        add.setBackground(glass(24, tint(38), tint(12), tint(70)));
        tools.addView(add, size(narrow ? 90 : 100, 40));
        scroll = new PlaylistScroll(this, reduce);
        root.addView(scroll, new LinearLayout.LayoutParams(-1, 0, 1));
        list = box(true);
        scroll.addView(list);
        LinearLayout player = box(true);
        player.setPadding(dp(16), dp(14), dp(16), dp(9));
        player.setBackground(glass(31, tint(42), 0x10ffffff, 0x40ffffff));
        // Tap the title or disc to bring the current track back into view.
        player.setOnClickListener(v -> {
            if (m != null && m.current() != null) {
                if (m.shown != m.q) {
                    switchTab(m.q);
                    scroll.post(() -> { if (m!=null && m.shown==m.q) scroll.reveal(list.getChildAt(m.index)); });
                } else scroll.reveal(list.getChildAt(m.index));
            }
        });
        player.setTooltipText("Show current track");
        feedback(player, 31, .018f, .026f, 32);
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
        title.setHorizontallyScrolling(false);
        title.setMaxLines(1);
        title.setIncludeFontPadding(false);
        title.setAutoSizeTextTypeUniformWithConfiguration(14, 19, 1,
            android.util.TypedValue.COMPLEX_UNIT_SP);
        meta.addView(title, size(-1, 27));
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
        feedback(seek, 0, 0, 0, 0);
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
            if (m != null && m.current() == null) {
                if (m.shown.songs.isEmpty()) addSongs(); else m.choose(m.shown,0);
            }
            else if (m != null)
                m.toggle();
            refresh();
        });
        feedback(play, 30, .112f, .112f, 50);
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
    LinearLayout tabRow;
    HorizontalScrollView tabStrip;
    Queue rendered;
    int tabVersion;
    int selection() { return m.q == m.shown ? m.index : -1; }

    void switchTab(Queue target) {
        if (m == null) return;
        if (m.shown != target) {
            m.select(target);
            scroll.scrollTo(0,0);
        }
        version = -1;
        refresh();
    }
    void showTabs() {
        tabVersion=m.collectionRevision;
        tabRow.removeAllViews();
        for (Queue item:m.tabs.all) {
            if (item.archived) continue;
            boolean selected = item == m.shown;
            String count = "  ·  " + item.songs.size();
            TextView tab = button(item.title + count,14,item.title+", "+item.songs.size()+" songs",
                v -> { if (item != m.shown) switchTab(item); else manageTab(item); });
            tab.setSelected(selected);
            tab.setTypeface(selected ? Typeface.DEFAULT_BOLD : Typeface.DEFAULT);
            tab.setTextColor(selected ? bg : gray);
            tab.setMaxWidth(dp(140));
            tab.setPadding(dp(14),0,dp(14),0);
            tab.setBackground(selected ? glass(22,accent,tint(220),tint(150))
                : glass(22,tint(18),tint(5),tint(38)));
            tab.setOnLongClickListener(v -> { manageTab(item); return true; });
            LinearLayout.LayoutParams lp=size(-2,40);
            lp.rightMargin=dp(6);
            tabRow.addView(tab,lp);
            if (selected) tab.post(() -> {
                if (tab.getParent()==tabRow)
                    tabStrip.scrollTo(Math.max(0,tab.getLeft()-(tabStrip.getWidth()-tab.getWidth())/2),0);
            });
        }
    }
    void manageTab(Queue item) {
        if (m == null) return;
        if (item == m.tabs.original) { listSwitcher(); return; }
        choices(item.title,new String[]{"Rename playlist","Archive playlist","All playlists"},-1,i -> {
            if (i==0) nameTab(item,null);
            else if (i==1) archive(item,true);
            else listSwitcher();
        });
    }
    void listSwitcher() {
        ArrayList<Queue> choices=new ArrayList<>(m.tabs.all);
        String[] titles=new String[choices.size()+1];
        int i=0;
        for (Queue item:choices) titles[i++]=(item.archived ? "Restore  ·  " : "")+item.title;
        titles[i]="+  New playlist";
        choices("Playlists",titles,choices.indexOf(m.shown),j -> {
            if (j==choices.size()) { nameTab(null,null); return; }
            Queue item=choices.get(j);
            if (item.archived) archive(item,false); else switchTab(item);
        });
    }
    void archive(Queue item,boolean hide) {
        if (m == null) return;
        if (hide && item==m.q && m.wantsPlay()) { m.toast("Pause this playlist first"); return; }
        if (hide && m.busy) { m.toast("Wait for the import to finish"); return; }
        try {
            m.tabs.change(item,item.title,hide);
            if (hide && item==m.q) {
                m.q=m.tabs.original;
                m.load(0,false,0);
                m.save();
            }
            switchTab(hide ? (m.shown==item ? m.tabs.original : m.shown) : item);
            if (hide) m.toast("Archived. Restore from ••• → Playlists");
        } catch (java.io.IOException e) { m.toast("Could not save playlists"); }
    }
    void nameTab(Queue item,Queue.Song first) {
        EditText input=new EditText(this);
        input.setSingleLine();
        input.setHint("Playlist name");
        input.setFilters(new android.text.InputFilter[]{new android.text.InputFilter.LengthFilter(50)});
        if (item!=null) { input.setText(item.title); input.selectAll(); }
        LinearLayout wrap=box(true);
        wrap.setPadding(dp(20),dp(10),dp(20),0);
        wrap.addView(input,size(-1,54));
        AlertDialog dialog=new AlertDialog.Builder(this)
            .setTitle(item==null ? "New playlist" : "Rename playlist")
            .setView(wrap).setNegativeButton("Cancel",null)
            .setPositiveButton(item==null ? "Create" : "Save",null).create();
        showSheet(dialog);
        Button ok=dialog.getButton(AlertDialog.BUTTON_POSITIVE);
        ok.setOnClickListener(v -> {
            if (m==null) return;
            String title=input.getText().toString().trim();
            if (!m.tabs.available(title,item)) {
                input.setError(title.isEmpty() ? "Enter a name" : "That name is already in use");
                return;
            }
            try {
                Queue target = item==null ? m.tabs.create(title) : item;
                if (item!=null) m.tabs.change(item,title,false);
                if (first!=null) m.edit(target,"","add",0,"",Collections.singletonList(first));
                dialog.dismiss();
                switchTab(target);
            } catch (java.io.IOException e) { input.setError("Unable to save. Check storage."); }
        });
        input.setOnEditorActionListener((v,i,e) -> { ok.performClick(); return true; });
        input.requestFocus();
        dialog.getWindow().setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_VISIBLE);
    }
    void addTo(Queue.Song song) {
        ArrayList<Queue> targets=new ArrayList<>();
        ArrayList<String> labels=new ArrayList<>();
        for (Queue item:m.tabs.all) if (!item.archived && item!=m.shown && item.find(song.key)<0) {
            targets.add(item);
            labels.add(item.title);
        }
        labels.add("+  New playlist");
        choices("Add to playlist",labels.toArray(new String[0]),-1,i -> {
            if (i==targets.size()) nameTab(null,song);
            else {
                Queue target=targets.get(i);
                m.edit(target,"","add",0,"",Collections.singletonList(song));
                if (target.find(song.key)>=0) m.toast("Added to "+target.title);
                showTabs();
            }
        });
    }
    ArrayList<Queue.Song> availableSongs() {
        HashSet<String> seen=new HashSet<>();
        for (Queue.Song song:m.shown.songs) seen.add(song.key);
        ArrayList<Queue.Song> songs=new ArrayList<>();
        for (Queue item:m.tabs.all) if (!item.archived)
            for (Queue.Song song:item.songs) if (seen.add(song.key)) songs.add(song);
        return songs;
    }
    void addSongs() {
        if (m==null || m.busy) return;
        if (availableSongs().isEmpty()) { choose(); return; }
        choices("Add to "+m.shown.title,new String[]{"From this device","From other playlists"},-1,
            i -> { if(i==0) choose(); else libraryPicker(); });
    }
    void libraryPicker() {
        Queue target=m.shown;
        ArrayList<Queue.Song> selected=new ArrayList<>();
        LinearLayout rows=box(true);
        rows.setPadding(dp(12),dp(8),dp(12),dp(10));
        PlaylistScroll holder=new PlaylistScroll(this,reduce);
        holder.addView(rows);
        AlertDialog dialog=new AlertDialog.Builder(this).setTitle("Add to "+target.title).setView(holder)
            .setNegativeButton("Cancel",null).setPositiveButton("Add",(d,i)->{
                if (m!=null && !selected.isEmpty()) {
                    m.edit(target,"","add",0,"",selected);
                    refresh();
                }
            }).create();
        for (Queue.Song song:availableSongs()) {
            TextView row=txt("+    "+song.name,16,white);
            row.setPadding(dp(12),0,dp(12),0);
            row.setFocusable(true);
            row.setOnClickListener(v -> {
                if (!selected.remove(song)) selected.add(song);
                boolean checked=selected.contains(song);
                row.setSelected(checked);
                row.setText((checked ? "✓    " : "+    ")+song.name);
                row.setTextColor(checked ? accent : white);
                row.setBackground(checked ? glass(20,tint(42),tint(16),tint(66)) : null);
                Button add=dialog.getButton(AlertDialog.BUTTON_POSITIVE);
                add.setText("Add ("+selected.size()+")");
                add.setEnabled(!selected.isEmpty());
            });
            feedback(row,20,.035f,.061f,48);
            rows.addView(row,size(-1,48));
        }
        showSheet(dialog);
        dialog.getButton(AlertDialog.BUTTON_POSITIVE).setEnabled(false);
    }
    void render() {
        rendered = m.shown;
        version = rendered.revision;
        active = selection();
        showTabs();
        list.removeAllViews();
        int n = rendered.songs.size();
        if (n == 0) {
            if (!availableSongs().isEmpty()) {
                TextView existing = button("Add from other playlists",15,"Add from other playlists",v->libraryPicker());
                existing.setTextColor(accent);
                list.addView(existing,size(-1,58));
            }
            TextView first = button("Choose music on this device", 15, "Import music", v -> choose());
            first.setTextColor(accent);
            first.setBackground(glass(21, tint(35), tint(12), tint(60)));
            list.addView(first, size(-1, 52));
        }
        if (n == 0 && !m.shown.hidden.isEmpty())
            list.addView(
                button("Restore removed songs", 16, "Restore songs", v -> restore()), size(-1, 58));
        for (int j = 0; j < n; j++) {
            final Queue.Song song = m.shown.songs.get(j);

            LinearLayout r = box(false);
            r.setPadding(dp(13), 0, dp(12), 0);
            LinearLayout.LayoutParams lp = size(-1, 53);
            lp.bottomMargin = dp(4);
            list.addView(r, lp);
            feedback(r, 21, .035f, .061f, 48);
            r.addView(txt("", 14, gray), size(35, 48));
            r.addView(txt(song.name, 16, white), grow());
            r.addView(txt("  " + song.time, 13, gray));
            markTrack(j, active == j);
            r.setOnClickListener(v -> {
                if (m == null)
                    return;
                int k = m.shown.find(song.key);
                if (k >= 0) m.choose(m.shown,k);
                refresh();
            });
            r.setOnLongClickListener(v -> {
                options(song);
                return true;
            });
        }
    }
    void markTrack(int index, boolean selected) {
        if (index < 0 || index >= m.shown.songs.size()) return;
        LinearLayout row = (LinearLayout)list.getChildAt(index);
        TextView number = (TextView)row.getChildAt(0);
        TextView name = (TextView)row.getChildAt(1);
        row.setBackground(selected ? glass(21, tint(53), tint(18), tint(98))
                                   : glass(20, 0x0effffff, 0x05ffffff, 0x0affffff));
        number.setText(selected ? "♫" : String.format(Locale.US, "%02d", index + 1));
        number.setTextColor(selected ? accent : gray);
        name.setTextColor(selected ? accent : white);
        name.setTypeface(selected ? Typeface.DEFAULT_BOLD : Typeface.DEFAULT);
        row.setSelected(selected);
    }
    void options(Queue.Song song) {
        if (m == null)
            return;
        int j = m.shown.find(song.key);
        if (j < 0)
            return;
        ArrayList<String> opts = new ArrayList<>();
        if (j > 0)
            opts.add("Move up");
        if (j + 1 < m.shown.songs.size())
            opts.add("Move down");
        opts.add("Choose position");
        opts.add("Rename");
        opts.add("Remove from playlist");
        opts.add("Add to playlist");
        choices(song.name, opts.toArray(new String[0]), -1, k -> {
            String action = opts.get(k);
            if (action.equals("Add to playlist")) addTo(song);
            else if (action.equals("Rename")) {
                EditText input = new EditText(this);
                input.setSingleLine();
                input.setText(song.name);
                input.selectAll();
                showSheet(new AlertDialog.Builder(this)
                    .setTitle("Rename song")
                    .setView(input)
                    .setNegativeButton("Cancel", null)
                    .setPositiveButton(
                        "Save", (a, b) -> edit(song, "rename", 0, input.getText().toString()))
                    .create());
            } else if (action.equals("Choose position")) {
                String[] titles = new String[m.shown.songs.size()];
                for (int i = 0; i < titles.length; i++)
                    titles[i] = (i + 1) + "    " + m.shown.songs.get(i).name;
                choices("Choose position", titles, j, b -> edit(song, "move", b, ""));
            } else if (action.startsWith("Remove"))
                edit(song, "remove", 0, "");
            else
                edit(song, "move", j + (action.endsWith("up") ? -1 : 1), "");
        });
    }
    void edit(Queue.Song song, String op, int to, String title) {
        if (m == null)
            return;
        m.edit(m.shown,song.key, op, to, title, null);
        refresh();
        int j = m.shown.find(song.key);
        if (j >= 0) {
            View target = list.getChildAt(j);
            if (target != null)
                target.post(() -> {
                    if (target.getParent() == list) scroll.reveal(target);
                });
        }
        if (op.equals("remove"))
            m.toast("Removed. Restore from ••• → Removed songs");
    }
    void settings() {
        choices("Public · 2.0", new String[] {"Theme   ·   " + styles[theme],
            "Transparency", "Removed songs", "Reduce motion   ·   " +
            (manualReduce ? "On" : "System"), "Playlists", "Minimize to background"}, -1, i -> {
            if (i == 5) moveTaskToBack(true);
            else if (i == 4 && m!=null) listSwitcher();
            else if (i == 1) transparency();
            else if (i == 2) restore();
            else if (i == 3) {
                getSharedPreferences("lost",0).edit().putBoolean("reduceMotion",!manualReduce).apply();
                syncMotion();
                Toast.makeText(this, manualReduce ? "Reduced motion on" :
                    "Following system motion settings", Toast.LENGTH_SHORT).show();
            } else {
                choices("Theme",styles,theme,k -> {
                    getSharedPreferences("lost",0).edit().putInt("theme",k).apply();
                    ui();
                });
            }
        });
    }
    SeekBar transparencySlider(LinearLayout parent, String name, int start, java.util.function.IntConsumer apply) {
        LinearLayout line = box(false);
        parent.addView(line, size(-1, 30));
        line.addView(txt(name, 15, white), grow());
        TextView number = txt(start + "%", 15, accent);
        number.setTypeface(Typeface.DEFAULT_BOLD);
        line.addView(number);
        SeekBar bar = new SeekBar(this);
        feedback(bar,20,0,-.09f,24);
        bar.setMax(Glass.MAX);
        bar.setProgress(start);
        bar.setContentDescription(name + " transparency");
        bar.setProgressTintList(android.content.res.ColorStateList.valueOf(accent));
        bar.setThumbTintList(android.content.res.ColorStateList.valueOf(accent));
        bar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            public void onStartTrackingTouch(SeekBar s) {}
            public void onStopTrackingTouch(SeekBar s) {}
            public void onProgressChanged(SeekBar s, int p, boolean user) {
                number.setText(p + "%");
                apply.accept(p);
            }
        });
        parent.addView(bar, size(-1, 44));
        return bar;
    }

    void transparency() {
        LinearLayout panel = box(true);
        panel.setPadding(dp(20), dp(12), dp(20), dp(8));
        LinearLayout sample = box(false);
        sample.setGravity(Gravity.CENTER);
        sample.setBackground(glass(20, 0xff52637d, 0xff7ed6ae, 0x66ffffff));
        panel.addView(sample, size(-1, 76));
        TextView window = txt("  Lost     ▶  ", 15, white);
        window.setGravity(Gravity.CENTER);
        window.setTypeface(Typeface.DEFAULT_BOLD);
        window.setBackground(glass(14, backgroundColor(), backgroundColor(), 0x55ffffff));
        sample.addView(window, size(102, 46));
        MiniArt preview = new MiniArt(this);
        preview.setTransparency(miniTransparency);
        LinearLayout.LayoutParams art = size(66, 44);
        art.leftMargin = dp(16);
        sample.addView(preview, art);
        panel.addView(new View(this), size(-1, 13));
        SeekBar main = transparencySlider(panel, "Player background", mainTransparency, p -> {
            mainTransparency = p;
            updateGlass();
            window.setBackground(glass(14, backgroundColor(), backgroundColor(), 0x55ffffff));
        });
        SeekBar floating = transparencySlider(panel, "Mini-player", miniTransparency, p -> {
            miniTransparency = p;
            preview.setTransparency(p);
        });
        PlaylistScroll holder = new PlaylistScroll(this,reduce);
        holder.addView(panel);
        AlertDialog d = new AlertDialog.Builder(this)
            .setTitle("Transparency")
            .setView(holder)
            .setNeutralButton("Reset", null)
            .setPositiveButton("Done", null)
            .create();
        d.setOnDismissListener(v -> getSharedPreferences("lost", MODE_PRIVATE).edit()
            .putInt("mainTransparency", mainTransparency)
            .putInt("miniTransparency", miniTransparency).apply());
        showSheet(d);
        d.getButton(AlertDialog.BUTTON_NEUTRAL).setOnClickListener(v -> {
            main.setProgress(Glass.MAIN);
            floating.setProgress(Glass.MINI);
        });
        d.getWindow().setDimAmount(.14f);
        d.getWindow().setBackgroundDrawable(glass(26, 0xff192429, bg, tint(82)));
    }
    void restore() {
        if (m == null)
            return;
        List<Queue.Song> removed = new ArrayList<>(m.shown.hidden);
        if (removed.isEmpty()) {
            m.toast("No removed songs");
            return;
        }
        String[] titles = new String[removed.size()];
        for (int i = 0; i < titles.length; i++) titles[i] = removed.get(i).name;
        choices("Restore a song",titles,-1,i -> edit(removed.get(i), "restore", 0, ""));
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
    void label(TextView view,String value) {
        if (!android.text.TextUtils.equals(view.getText(),value)) view.setText(value);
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
        if (rendered != m.shown || version != m.shown.revision) {
            render();
        } else if (active != selection()) {
            markTrack(active, false);
            active = selection();
            markTrack(active, true);
        }
        if(tabVersion!=m.collectionRevision) showTabs();
        label(add,m.busy ? "Adding…" : "Add songs");
        label(title,m.current() == null ? "Add your first song" : m.title());
        int duration=m.duration();
        label(right,duration==0 && m.current()!=null ? m.current().time : clock(duration));
        boolean audible=m.playing(), on=m.preparing ? m.requested : audible;
        ((WaveSeek)seek).setRunning(audible && !reduce && visible);
        label(status,m.current()==null ? "OFFLINE PLAYER" :
            (on ? "NOW PLAYING" : "PAUSED") + (m.shown!=m.q ? "  ·  "+m.q.title : ""));
        label(play,on ? "Ⅱ" : "▶");
        String action=on ? "Pause" : "Play";
        if (!action.equals(play.getContentDescription())) play.setContentDescription(action);
        if (!drag) {
            int position=m.pos();
            if (seek.getMax()!=duration) seek.setMax(duration);
            if (seek.getProgress()!=position) seek.setProgress(position);
            label(left,clock(position));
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
        syncMotion();
        getContentResolver().registerContentObserver(
            Settings.Global.getUriFor(Settings.Global.ANIMATOR_DURATION_SCALE), false, motionObserver);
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
        syncMotion();
        visible = true;
        if (m != null)
            m.remove();
        h.post(tick);
    }
    public void onPause() {
        visible = false;
        ((WaveSeek)seek).setRunning(false);
        resetFeedback(sky);
        h.removeCallbacks(tick);
        if (m != null)
            m.save();
        super.onPause();
    }
    public void onDestroy() {
        getContentResolver().unregisterContentObserver(motionObserver);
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
            if (m.mini())
                moveTaskToBack(true);
            return;
        }
        showSheet(new AlertDialog.Builder(this)
            .setTitle("Floating player")
            .setMessage("Allow Lost to display over other apps, then return and tap Mini.")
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
            .create());
    }
}
