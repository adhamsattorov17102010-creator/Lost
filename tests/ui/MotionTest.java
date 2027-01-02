package app.lost.offline;
import android.view.*;
import android.os.*;
import android.app.*;
import android.content.*;
import android.provider.Settings;
import android.graphics.*;
import android.widget.*;
import org.junit.*;
import static org.junit.Assert.*;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.annotation.*;
import org.robolectric.shadows.*;
import org.robolectric.android.controller.ActivityController;
import java.time.Duration;

@RunWith(RobolectricTestRunner.class)
@Config(sdk=35, qualifiers="w360dp-h772dp-mdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public class MotionTest {
    Lost a;
    Music m;
    ActivityController<Lost> c;
    long start;
    void waitFor(int ms) { while(ms>0) { Shadows.shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(Math.min(8,ms)));ms-=8; } }
    @Before public void setup() {
        ShadowMediaPlayer.setMediaInfoProvider(source -> new ShadowMediaPlayer.MediaInfo(160000, 0));
        TestLibrary.populate();
        m=Robolectric.buildService(Music.class).create().get();
        Shadows.shadowOf(RuntimeEnvironment.getApplication()).setComponentNameAndServiceForBindService(
            new ComponentName(m,Music.class),m.onBind(new Intent()));
        c=Robolectric.buildActivity(Lost.class).setup();
        a=c.get();
        ShadowChoreographer.setPaused(true);
        ShadowChoreographer.setFrameDelay(Duration.ofMillis(16));
        waitFor(48);
        assertFalse(a.reduce);
    }
    @After public void cleanup() {
        if(a!=null) { m.exit(); c.pause().stop().destroy(); }
    }
    void send(View v,int action,float x,float y) {
        long now=SystemClock.uptimeMillis();
        if(action==0) start=now;
        MotionEvent e=MotionEvent.obtain(start,now,action,x,y,0);
        try { assertTrue(v.dispatchTouchEvent(e)); } finally { e.recycle(); }
    }
    @Test public void eachSurfaceAndScrub() {
        int seen=0;
        for (View control : ScreenTest.children(a.sky)) {
            if(!control.isClickable() || control instanceof SeekBar) continue;
            if (control == a.scroll || control instanceof android.widget.ScrollView) continue;
            assertTrue("Missing feedback on "+control,control.getTag() instanceof TouchFeedback);
            send(control,0,3,4);
            assertTrue(control.getForeground().getAlpha()>0);
            send(control,3,3,4);
            seen++;
        }
        assertTrue("Control count "+seen,seen>=27);
        System.out.println("Checked touch-down and cancellation on "+seen+" controls and cards.");
        waitFor(360);
        Lost.WaveSeek bar=(Lost.WaveSeek)a.seek;
        send(bar,0,bar.getWidth()*.35f,16);
        assertTrue(bar.touching);
        waitFor(112);
        assertTrue(bar.pressure>.91f);
        send(bar,2,bar.getWidth()*.70f,16);
        send(bar,1,bar.getWidth()*.70f,16);
        assertFalse(bar.touching);
        waitFor(450);
        assertFalse(a.drag);
        assertTrue("Time "+m.pos()+" duration "+m.duration(),m.pos()>m.duration()*.60f);
        assertEquals(0,bar.pressure,.001);
    }
    @Test public void nowPlayingMovesAndCatches() {
        a.scroll.scrollTo(0,9999);
        int bottom=a.scroll.getScrollY();
        assertTrue(bottom>0);
        View card=a.sky.getChildAt(a.sky.getChildCount()-1);
        card.performClick(); waitFor(64);
        int y=a.scroll.getScrollY();
        assertTrue(y>0 && y<bottom);
        send(a.scroll,0,80,70);
        waitFor(75);
        assertEquals(y,a.scroll.getScrollY());
        send(a.scroll,1,80,70); waitFor(800);
        assertEquals(0,a.scroll.getScrollY());
        assertEquals(0,m.index); assertFalse(m.playing());
    }
    @Test public void manualReduceOnAndOff() {
        a.settings();waitFor(48);
        AlertDialog dialog=(AlertDialog)ShadowDialog.getLatestDialog();
        ScreenTest.choice(dialog,3).performClick();waitFor(32);
        assertTrue(a.reduce);
        assertTrue(m.prefs.getBoolean("reduceMotion",false));
        a.ui();waitFor(48);
        send(a.repeat,0,32,20);waitFor(125);
        assertTrue(a.repeat.getForeground().getAlpha()>0);
        assertEquals(1,a.repeat.getScaleX(),.001);
        send(a.repeat,1,32,20);waitFor(32);
        assertTrue(m.looping());
        a.settings();waitFor(48);
        dialog=(AlertDialog)ShadowDialog.getLatestDialog();
        ScreenTest.choice(dialog,3).performClick();waitFor(32);
        assertFalse(a.reduce);
    }
    private void pressChoice(int i) {
        AlertDialog d=(AlertDialog)ShadowDialog.getLatestDialog();
        View choice=ScreenTest.choice(d,i);
        assertTrue(choice.getWidth()>0);
        send(choice,0,56,20);
        assertTrue(choice.getForeground().getAlpha()>0);
        waitFor(92);
        if(!a.reduce) assertTrue(choice.getScaleY()<.965f);
        send(choice,1,56,20);
        waitFor(90);
    }
    @Test public void sheetSelectionAndInterruption() throws Exception {
        a.settings();waitFor(100);
        ScreenTest.draw(a.openSheet.getWindow().getDecorView(),"settings19");
        pressChoice(0);
        ScreenTest.draw(a.openSheet.getWindow().getDecorView(),"theme19");
        pressChoice(2);
        assertEquals(2,a.theme);
        assertEquals(2,m.prefs.getInt("theme",-1));
        a.options(m.q.songs.get(0));waitFor(80);
        pressChoice(1); // position
        AlertDialog d=(AlertDialog)ShadowDialog.getLatestDialog();
        View item=ScreenTest.choice(d,0);
        PlaylistScroll holder=(PlaylistScroll)item.getParent().getParent();
        ScreenTest.draw(d.getWindow().getDecorView(),"positions19");
        assertTrue(holder.travel.max>0);
        send(holder,0,75,30);waitFor(30);send(holder,2,75,188);
        assertTrue(holder.travel.pull()>0);
        send(holder,1,75,188);waitFor(72);
        double velocity=holder.travel.axis.v;
        send(holder,0,99,75);waitFor(60);send(holder,1,99,75);
        assertEquals(velocity,holder.travel.axis.v,.001);
        waitFor(700);
        assertTrue(d.isShowing());
        String first=m.q.songs.get(0).key;
        pressChoice(2);
        assertEquals(2,m.q.find(first));
        assertEquals(first,m.current().key);
    }
    @Test public void miniFlickAndRegrab() {
        m.prefs.edit().putInt("miniTransparency",80).apply();
        assertTrue(m.mini());waitFor(80);
        MiniArt v=m.bubble;
        WindowManager.LayoutParams w=(WindowManager.LayoutParams)v.getLayoutParams();
        send(v,0,19,21);
        for(int i=1;i<=6;i++){waitFor(16);send(v,2,19+i*14,21+i*5);}
        assertTrue(v.getScaleX()<.95);
        int at=w.x;
        send(v,1,103,51);waitFor(48);
        assertTrue("bubble should glide "+w.x+" from "+at,w.x>at);
        int caught=w.x;
        send(v,0,20,22);waitFor(90);
        assertEquals(caught,w.x);send(v,1,20,22);waitFor(110);
        assertTrue("bubble should continue",w.x>caught);
        waitFor(700);
        assertTrue(w.x+w.width<=360);
        assertEquals(1f,w.alpha,.001f);
        assertEquals(w.x,m.prefs.getInt("miniX",-1));
        m.prefs.edit().putBoolean("reduceMotion",true).apply();a.syncMotion();
        send(v,0,18,24);
        for(int i=1;i<=5;i++){waitFor(16);send(v,2,18-i*12,24);}
        assertEquals(1,v.getScaleX(),.001);
        int held=w.x;
        send(v,1,18-60,24);waitFor(550);
        assertEquals(held,w.x);
        m.remove();
    }
    @Test public void renameAndRestore() {
        Queue.Song song=m.q.songs.get(0);
        a.options(song);waitFor(90);pressChoice(2);
        AlertDialog d=(AlertDialog)ShadowDialog.getLatestDialog();
        assertTrue(d.isShowing());
        EditText name=null;
        for(View v:ScreenTest.children(d.getWindow().getDecorView()))
            if(v instanceof EditText)name=(EditText)v;
        assertNotNull(name);
        name.setText("Overnight");
        Button save=d.getButton(DialogInterface.BUTTON_POSITIVE);
        send(save,0,14,20);waitFor(80);assertTrue(save.getScaleX()<.95);
        send(save,1,14,20);waitFor(120);
        assertEquals("Overnight",m.q.songs.get(0).name);
        a.options(m.q.songs.get(0));waitFor(80);pressChoice(3);
        assertEquals(TestLibrary.COUNT - 1,m.q.songs.size());
        a.restore();waitFor(80);pressChoice(0);
        assertEquals(TestLibrary.COUNT,m.q.songs.size());
        assertTrue(m.q.find(song.key)>=0);
    }
    @Test public void pressImmediatelyAndRetarget() {
        send(a.play,0,20,25);
        assertTrue(a.play.getForeground().getAlpha()>0);
        assertFalse(m.playing());
        waitFor(96);
        assertTrue("play must compress "+a.play.getScaleX(),a.play.getScaleX()<.93);
        send(a.play,3,20,25);waitFor(32);
        float initial=a.play.getScaleX();
        send(a.play,0,20,25);
        assertEquals(initial,a.play.getScaleX(),.002);
        waitFor(96);
        assertTrue(a.play.getScaleX()<.93);
        send(a.play,1,20,25);
        waitFor(600);
        assertEquals(1,a.play.getScaleX(),.0001);
        assertTrue("Play click should still work",m.playing());
    }
    @Test public void stableRowsAndLongPress() {
        View second=a.list.getChildAt(1);
        send(a.scroll,0,120,83);
        assertTrue(second.getForeground().getAlpha()>0);
        waitFor(115);
        assertTrue(second.getScaleY()<.96);
        send(a.scroll,1,120,83);waitFor(16);
        assertEquals(1,m.index);
        assertSame(second,a.list.getChildAt(1));
        assertTrue(second.isSelected());
        waitFor(500);assertEquals(1,second.getScaleY(),.001);
        send(a.scroll,0,120,144);waitFor(680);
        assertNotNull(ShadowDialog.getLatestDialog());
        send(a.scroll,1,120,144);waitFor(24);assertEquals(1,m.index);
        ShadowDialog.getLatestDialog().dismiss();
    }
    @Test public void stretchAndGrab() {
        send(a.scroll,0,100,24); waitFor(32);
        send(a.scroll,2,100,95);waitFor(32);
        send(a.scroll,2,100,143);waitFor(80);
        assertTrue(a.list.getScaleY()>1.04);
        send(a.scroll,1,100,143); waitFor(48);
        double speed=a.scroll.travel.axis.v, frozen=a.scroll.travel.axis.x;
        assertTrue("spring should be coming home",speed>20 && frozen<0);
        send(a.scroll,0,100,150);waitFor(110);
        assertEquals(frozen,a.scroll.travel.axis.x,.001);
        send(a.scroll,1,100,150);
        assertEquals(speed,a.scroll.travel.axis.v,.001);
        waitFor(650);assertEquals(1,a.list.getScaleY(),.001);
        assertEquals(0,a.scroll.getScrollY());
        assertEquals(0,m.index);assertFalse(m.playing());
        a.scroll.scrollTo(0,99999);
        int end=a.scroll.getScrollY();
        send(a.scroll,0,110,230);waitFor(20);
        send(a.scroll,2,110,80); waitFor(75);
        assertTrue(a.list.getTranslationY()<0);
        send(a.scroll,1,110,80);waitFor(820);
        assertEquals(end,a.scroll.getScrollY());assertEquals(0,a.list.getTranslationY(),.001);
    }
    @Test public void coastCatchAndReverse() {
        send(a.scroll,0,80,320);
        for(int i=1;i<=6;i++) {waitFor(16);send(a.scroll,2,80,320-20*i);}
        send(a.scroll,1,80,200);
        waitFor(48);
        assertTrue("velocity "+a.scroll.travel.axis.v,a.scroll.travel.axis.v>150);
        send(a.scroll,0,110,190);
        double speed=a.scroll.travel.axis.v;
        int position=a.scroll.getScrollY();
        waitFor(100);assertEquals(position,a.scroll.getScrollY());
        send(a.scroll,1,110,190);
        assertEquals(speed,a.scroll.travel.axis.v,.001);
        waitFor(64);assertTrue(position<a.scroll.getScrollY());
        send(a.scroll,0,80,100);
        for(int i=1;i<=6;i++) {waitFor(16);send(a.scroll,2,80,100+15*i);}
        send(a.scroll,1,80,190);
        assertTrue(a.scroll.travel.axis.v<0);
        waitFor(1000);assertEquals(0,m.index);assertFalse(m.playing());
    }
    @Test public void reduceLive() {
        send(a.play,0,20,22);waitFor(80);
        assertTrue(a.play.getScaleX()<.94);
        Settings.Global.putFloat(a.getContentResolver(),Settings.Global.ANIMATOR_DURATION_SCALE,0);
        a.syncMotion();waitFor(48);
        assertTrue(a.reduce);assertEquals(1,a.play.getScaleX(),.001);
        send(a.play,3,20,22);
        send(a.scroll,0,100,24);
        assertTrue(a.list.getChildAt(0).getForeground().getAlpha()>0);
        waitFor(88);assertEquals(1,a.list.getChildAt(0).getScaleX(),.001);
        send(a.scroll,2,100,210);waitFor(32);
        assertEquals(1,a.list.getScaleY(),.001);
        assertEquals(0,a.list.getTranslationY(),.001);
        send(a.scroll,1,100,210);
        assertFalse(a.scroll.travel.active());
        Settings.Global.putFloat(a.getContentResolver(),Settings.Global.ANIMATOR_DURATION_SCALE,1);
    }
}
