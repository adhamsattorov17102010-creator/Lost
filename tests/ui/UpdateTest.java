package app.lost.offline;

import android.app.*;
import android.content.*;
import android.media.*;
import android.os.*;
import android.view.*;
import android.widget.*;
import org.junit.*;
import static org.junit.Assert.*;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.annotation.*;
import org.robolectric.shadows.*;
import org.robolectric.android.controller.ActivityController;
import java.time.Duration;
import java.util.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk=35, qualifiers="w360dp-h772dp-mdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public class UpdateTest {
    Lost a;
    Music m;
    ActivityController<Lost> c;
    void advance(int ms) {
        while (ms>0) {
            Shadows.shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(Math.min(8,ms)));
            ms-=8;
        }
    }
    @Before public void setup() {
        ShadowMediaPlayer.setMediaInfoProvider(source -> new ShadowMediaPlayer.MediaInfo(160000, 35));
        TestLibrary.populate();
        m=Robolectric.buildService(Music.class).create().get();
        Shadows.shadowOf(RuntimeEnvironment.getApplication()).setComponentNameAndServiceForBindService(
            new ComponentName(m,Music.class),m.onBind(new Intent()));
        c=Robolectric.buildActivity(Lost.class).setup();
        a=c.get();
        ShadowChoreographer.setPaused(true);
        ShadowChoreographer.setFrameDelay(Duration.ofMillis(16));
        advance(100);
        a.refresh();
    }
    @After public void cleanup() {
        if(a!=null) { m.exit(); c.pause().stop().destroy(); }
    }
    void enterName(String name) {
        AlertDialog dialog=a.openSheet;
        for(View v:ScreenTest.children(dialog.getWindow().getDecorView()))
            if(v instanceof EditText) ((EditText)v).setText(name);
        dialog.getButton(DialogInterface.BUTTON_POSITIVE).performClick();
        advance(84);
    }
    void button(String label) {
        for(View v:ScreenTest.children(a.sky))
            if(label.equals(v.getContentDescription())) { v.performClick(); advance(56); return; }
        fail("Missing button "+label);
    }
    @Test public void createAddSwitchAndReturn() throws Exception {
        a.list.getChildAt(1).performClick();
        advance(100);
        assertTrue(m.playing());
        MediaPlayer original=m.player;
        button("New playlist");
        enterName("Night");
        Queue night=m.shown;
        assertTrue(night.songs.isEmpty());
        assertEquals("Night",night.title);
        assertSame(original,m.player);
        assertEquals(-1,a.active);
        button("Add from other playlists");
        ScreenTest.choice(a.openSheet,5).performClick();
        ScreenTest.choice(a.openSheet,1).performClick();
        a.openSheet.getButton(DialogInterface.BUTTON_POSITIVE).performClick();
        advance(180);
        assertEquals("local-6.wav",night.songs.get(0).key);
        assertEquals("local-2.wav",night.songs.get(1).key);
        assertSame(original,m.player);
        assertEquals(TestLibrary.COUNT,m.q.songs.size());
        a.list.getChildAt(0).performClick();
        advance(100);
        assertSame(night,m.q);
        assertEquals(0,a.active);
        assertTrue(m.playing());
        m.seek(97000);
        advance(500);
        a.refresh();
        advance(120);
        ScreenTest.draw(a.sky,"tabs20");
        a.tabRow.getChildAt(0).performClick();
        advance(100);
        assertTrue(m.playing());
        assertNotSame(night,m.shown);
        assertEquals(-1,a.active);
        ScreenTest.draw(a.sky,"browse20");
        a.sky.getChildAt(a.sky.getChildCount()-1).performClick();
        advance(100);
        assertSame(night,m.shown);
        assertEquals(0,a.active);
        m.save();
        assertEquals(night.id,m.prefs.getString("playingList",""));
        assertEquals(night.id,m.prefs.getString("tab",""));
        Playlists saved=new Playlists(m.getFilesDir());
        assertEquals("Night",saved.get(night.id).title);
        assertEquals(2,saved.get(night.id).songs.size());
    }
    @Test public void longPressAndArchiveRestore() throws Exception {
        a.list.getChildAt(0).performLongClick();
        advance(50);
        assertEquals("Add to playlist",ScreenTest.choice(a.openSheet,4).getText().toString());
        ScreenTest.choice(a.openSheet,4).performClick();
        advance(70);
        ScreenTest.choice(a.openSheet,0).performClick();
        advance(50);
        enterName("Evening");
        Queue evening=m.shown;
        assertEquals(1,evening.songs.size());
        assertEquals("local-1.wav",evening.songs.get(0).key);
        a.tabRow.getChildAt(1).performLongClick(); advance(50);
        ScreenTest.choice(a.openSheet,0).performClick(); advance(50);
        enterName("Evenings");
        assertEquals("Evenings",evening.title);
        a.archive(evening,true); advance(64);
        assertEquals(1,a.tabRow.getChildCount());
        assertSame(m.shown,m.tabs.original);
        a.listSwitcher(); advance(48);
        ScreenTest.choice(a.openSheet,1).performClick(); advance(64);
        assertSame(evening,m.shown);
        assertEquals(1,evening.songs.size());
        assertEquals(2,a.tabRow.getChildCount());
    }
    @Test public void fastTapCancellationAndStandby() {
        assertFalse(m.playing());
        m.choose(m.shown,1);
        m.choose(m.shown,3);
        m.choose(m.shown,5);
        assertTrue(m.preparing);
        m.toggle();
        advance(120);
        assertFalse(m.playing());
        assertEquals(5,m.index);
        m.toggle();
        advance(480);
        assertTrue(m.standbyReady);
        MediaPlayer next=m.standby;
        m.step(1);
        assertSame(next,m.player);
        assertTrue(m.playing());
        assertFalse(m.preparing);
        assertEquals(6,m.index);
        m.choose(m.shown,0);
        m.seek(90000);
        advance(200);
        assertTrue(m.pos()>=90000);
        assertEquals(0,m.index);
        assertTrue(m.playing());
    }
    @Test public void reducedAndPausedWaveStops() throws Exception {
        m.play(); m.seek(104000); advance(500);
        a.refresh();
        Lost.WaveSeek bar=(Lost.WaveSeek)a.seek;
        ScreenTest.draw(a.sky,"wave20");
        float f=bar.phase;
        advance(130); ScreenTest.draw(a.sky,"wave20b");
        assertTrue(bar.running);
        assertNotEquals(f,bar.phase,.001);
        m.pause(); a.refresh();
        float p=bar.phase; advance(90); ScreenTest.draw(a.sky,"still20");
        assertEquals(p,bar.phase,.00001);
        m.prefs.edit().putBoolean("reduceMotion",true).apply(); a.syncMotion();
        m.play(); a.refresh(); advance(160);
        ScreenTest.draw(a.sky,"reduced20");
        assertTrue(a.reduce); assertFalse(bar.running);
        assertEquals(p,bar.phase,.00001);
    }
    @Test public void importPreservesBytesAndSticksToChosenTab() throws Exception {
        Queue target=m.tabs.create("Imported");
        a.switchTab(target);
        android.net.Uri uri=android.net.Uri.parse("content://lost.test/album/test");
        ShadowContentResolver docs=Shadows.shadowOf(m.getContentResolver());
        org.robolectric.fakes.RoboCursor cursor=new org.robolectric.fakes.RoboCursor();
        cursor.setColumnNames(Arrays.asList("_display_name"));
        cursor.setResults(new Object[][]{{"Original.m4a"}});
        docs.setCursor(uri,cursor);
        byte[] source=new byte[131091];
        new Random(22).nextBytes(source);
        docs.registerInputStream(uri,new java.io.ByteArrayInputStream(source));
        m.add(Collections.singletonList(uri));
        a.switchTab(m.tabs.original);
        for(int i=0;i<500 && m.busy;i++) {Thread.sleep(10); advance(10);}
        assertFalse(m.busy);
        assertEquals(1,target.songs.size());
        assertEquals(TestLibrary.COUNT,m.shown.songs.size());
        Queue.Song imported=target.songs.get(0);
        assertTrue(imported.key.endsWith(".m4a"));
        assertArrayEquals(source,java.nio.file.Files.readAllBytes(m.getFileStreamPath(imported.key).toPath()));
        // Reopen by private file descriptor, without access to the provider.
        docs.registerInputStreamSupplier(uri,()->{throw new AssertionError("Provider queried again");});
        a.switchTab(target);
        a.list.getChildAt(0).performClick();
        advance(100);
        assertTrue(m.playing());
        assertEquals(imported.key,m.current().key);
        assertEquals(imported.key,new Playlists(m.getFilesDir()).get(target.id).songs.get(0).key);
    }
    @Test @Config(qualifiers="w360dp-h772dp-xhdpi")
    public void fullResolutionLayout() throws Exception {
        Queue extra=m.tabs.create("Night");
        m.edit(extra,"","add",0,"",new ArrayList<>(m.q.songs.subList(3,8)));
        m.play(); m.seek(104000); advance(540);
        a.refresh();advance(64);
        ScreenTest.draw(a.sky,"Lost-Android");
        assertTrue(a.tabRow.getChildCount()==2);
        assertTrue(a.seek.getProgress()>100000);
        if(Boolean.getBoolean("lost.preview")) record();
    }
    // Optional silent UI capture. The test clock, input events and app views supply every frame.
    void record() throws Exception {
        View control=null;
        long first=0;
        java.io.File folder=new java.io.File("preview");
        folder.mkdirs();
        for(int frame=0;frame<210;frame++) {
            int action=-1;
            if(frame==45 || frame==100 || frame==139 || frame==170) {
                control=frame==45 ? a.tabRow.getChildAt(1) :
                    frame==100 ? a.sky.getChildAt(a.sky.getChildCount()-1) : a.play;
                action=MotionEvent.ACTION_DOWN;
                first=SystemClock.uptimeMillis();
            } else if (frame==50 || frame==105 || frame==144 || frame==175) {
                action=MotionEvent.ACTION_UP;
            }
            if(action!=-1) {
                MotionEvent e=MotionEvent.obtain(first,SystemClock.uptimeMillis(),action,
                    control.getWidth()/2f,control.getHeight()*(frame>=100 && frame<=105 ? .19f : .5f),0);
                control.dispatchTouchEvent(e);
                e.recycle();
            }
            advance(frame%3==0 ? 34 : 33);
            ScreenTest.draw(a.sky,"preview/"+String.format(Locale.US,"%03d",frame));
            if(frame==60) assertEquals("Night",m.shown.title);
            if(frame==118) assertSame(m.q,m.shown);
            if(frame==155) assertFalse(m.playing());
            if(frame==190) assertTrue(m.playing());
        }
    }
}
