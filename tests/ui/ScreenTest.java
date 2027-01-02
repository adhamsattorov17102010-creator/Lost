package app.lost.offline;
import android.app.*;
import android.content.*;
import android.graphics.*;
import android.widget.*;
import android.view.*;
import java.io.*;
import java.util.*;
import org.junit.*;
import static org.junit.Assert.*;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.annotation.*;
import org.robolectric.shadows.ShadowDialog;
import org.robolectric.android.controller.ActivityController;
@RunWith(RobolectricTestRunner.class)
@Config(sdk=35,qualifiers="w360dp-h772dp-mdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public class ScreenTest {
  static void draw(View v,String name) throws Exception {
    Bitmap b=Bitmap.createBitmap(v.getWidth(),v.getHeight(),Bitmap.Config.ARGB_8888);
    v.draw(new Canvas(b));
    try(FileOutputStream f=new FileOutputStream(name+".png")){b.compress(Bitmap.CompressFormat.PNG,100,f);}
  }
  static List<View> children(View v){
    ArrayList<View> all=new ArrayList<>(); all.add(v);
    if(v instanceof ViewGroup)for(int i=0;i<((ViewGroup)v).getChildCount();i++) all.addAll(children(((ViewGroup)v).getChildAt(i)));
    return all;
  }
  static TextView choice(AlertDialog dialog,int index) {
      for (View view:children(dialog.getWindow().getDecorView())) {
          if (view instanceof PlaylistScroll) {
              LinearLayout body=(LinearLayout)((PlaylistScroll)view).getChildAt(0);
              return (TextView)body.getChildAt(index);
          }
      }
      throw new AssertionError("Missing menu");
  }
  private static void idle(){
    Shadows.shadowOf(android.os.Looper.getMainLooper()).idle();
  }
  @Test @Config(qualifiers="w320dp-h594dp-mdpi")
  public void compact() throws Exception {
      Music m=Robolectric.buildService(Music.class).create().get();
      Shadows.shadowOf(RuntimeEnvironment.getApplication()).setComponentNameAndServiceForBindService(new ComponentName(m, Music.class),m.onBind(new Intent()));
      ActivityController<Lost> c=Robolectric.buildActivity(Lost.class).setup();
      Lost a=c.get(); idle();
      draw(a.sky,"compact");
      View mini=null,close=null;
      for(View v:children(a.sky)) {
        if("Open floating mini-player".equals(v.getContentDescription())) mini=v;
        if("Exit".equals(v.getContentDescription())) close=v;
      }
      assertNotNull(mini);assertNotNull(close);assertTrue(mini.getRight()<=close.getLeft());
      mini.performClick();idle();
      assertNotNull(ShadowDialog.getLatestDialog());
      ShadowDialog.getLatestDialog().dismiss();
      org.robolectric.shadows.ShadowSettings.setCanDrawOverlays(true);
      mini.performClick();idle();
      assertNotNull(m.bubble);
      long start=android.os.SystemClock.uptimeMillis();
      m.bubble.dispatchTouchEvent(MotionEvent.obtain(start,start,0,20,20,0));
      Shadows.shadowOf(android.os.Looper.getMainLooper()).idleFor(java.time.Duration.ofMillis(750));
      m.bubble.dispatchTouchEvent(MotionEvent.obtain(start,start+780,2,120,20,0));
      m.bubble.dispatchTouchEvent(MotionEvent.obtain(start,start+800,1,120,20,0));idle();
      assertEquals(144,m.prefs.getInt("miniWidth",0));assertEquals(44,m.prefs.getInt("miniHeight",0));
      draw(m.bubble,"stretched");
      m.remove();
      assertTrue(m.mini());idle();
      assertEquals(144,m.bubble.getWidth());
      m.bubble.dispatchTouchEvent(MotionEvent.obtain(start,start+860,0,20,20,0));
      Shadows.shadowOf(android.os.Looper.getMainLooper()).idleFor(java.time.Duration.ofMillis(750));
      m.bubble.dispatchTouchEvent(MotionEvent.obtain(start,start+1700,1,20,20,0));idle();
      assertEquals(44,m.prefs.getInt("miniWidth",0));
      m.remove();
      for(int[] wh : new int[][]{{180,32},{32,144},{128,128},{68,120},{150,110},{90,44}}){
          MiniArt art=new MiniArt(a);art.layout(0,0,wh[0],wh[1]);
          draw(art,"art"+wh[0]+"x"+wh[1]);
      }
      close.performClick();idle();assertTrue(m.quit);
      c.pause().stop().destroy();
  }
  @Test public void glassMenu() throws Exception {
      Music m=Robolectric.buildService(Music.class).create().get();
      Shadows.shadowOf(RuntimeEnvironment.getApplication()).setComponentNameAndServiceForBindService(new ComponentName(m, Music.class),m.onBind(new Intent()));
      ActivityController<Lost> c=Robolectric.buildActivity(Lost.class).setup();
      Lost a=c.get(); idle();
      for(View v:children(a.sky)) if(v instanceof TextView && "•••".equals(((TextView)v).getText().toString())) v.performClick();
      idle();
      AlertDialog menu=(AlertDialog)ShadowDialog.getLatestDialog();
      assertEquals("Transparency",choice(menu,1).getText().toString());
      choice(menu,1).performClick(); idle();
      AlertDialog dialog=(AlertDialog)ShadowDialog.getLatestDialog();
      assertNotSame(menu, dialog);
      ArrayList<SeekBar> bars=new ArrayList<>();
      for (View v:children(dialog.getWindow().getDecorView())) if(v instanceof SeekBar) bars.add((SeekBar)v);
      assertEquals(2,bars.size());
      for(int pct : new int[]{0,25,65,80}){
          bars.get(0).setProgress(pct);idle();
          View root=a.getWindow().getDecorView();
          Bitmap b=Bitmap.createBitmap(root.getWidth(), root.getHeight(),Bitmap.Config.ARGB_8888);
          root.draw(new Canvas(b));
          int alpha=Color.alpha(b.getPixel(1,b.getHeight()/2));
          System.out.println("Player background at "+pct+"% transparency has alpha "+alpha);
          assertEquals(Math.round(255*Glass.opacity(pct)),alpha,4);
      }
      bars.get(1).setProgress(58);dialog.getButton(-1).performClick(); idle();
      a.ui(); idle();
      assertEquals(80,a.mainTransparency); assertEquals(58,a.miniTransparency);
      m.exit(); c.pause().stop().destroy();
  }
  private static void touch(View v, long start, long elapsed, int action, float x, float y) {
    MotionEvent e=MotionEvent.obtain(start,start+elapsed,action,x,y,0);
    try { assertTrue(v.dispatchTouchEvent(e)); }
    finally { e.recycle(); }
  }
  private static void verifyOpacity(MiniArt bubble, int percent) {
    WindowManager.LayoutParams lp=(WindowManager.LayoutParams)bubble.getLayoutParams();
    assertEquals("Input window must stay at normal alpha",1f,lp.alpha,.0001f);
    assertEquals(0,lp.flags & WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE);
    assertEquals(1f,bubble.getAlpha(),.0001f);
    int w=bubble.getWidth(), h=bubble.getHeight();
    Bitmap b=Bitmap.createBitmap(w,h,Bitmap.Config.ARGB_8888);
    bubble.draw(new Canvas(b));
    int expected=Math.round((100-percent)*2.55f);
    assertEquals("Artwork opacity at "+percent,expected,Color.alpha(b.getPixel(w/2,h/2)),1);
    assertEquals(0,Color.alpha(b.getPixel(0,0)));
    b.recycle();
  }
  @Test public void transparentOverlayTaps() throws Exception {
    Music m=Robolectric.buildService(Music.class).create().get();
    org.robolectric.shadows.ShadowSettings.setCanDrawOverlays(true);
    org.robolectric.shadows.ShadowApplication app=Shadows.shadowOf(RuntimeEnvironment.getApplication());
    for(int[] shape:new int[][]{{44,44},{144,44},{32,124},{32,32}}) {
      for(int pct:new int[]{0,30,49,50,51,55,60,65,70,75,79,80}) {
        m.prefs.edit().putInt("miniTransparency",pct).putInt("miniWidth",shape[0])
            .putInt("miniHeight",shape[1]).apply();
        assertTrue(m.mini());idle();
        MiniArt v=m.bubble;
        assertTrue(v.isShown());assertTrue(v.isClickable());
        verifyOpacity(v,pct);
        float x=v.getWidth()*.5f,y=v.getHeight()*.5f;
        long now=android.os.SystemClock.uptimeMillis();
        touch(v,now,0,MotionEvent.ACTION_DOWN,x,y);
        touch(v,now,30,MotionEvent.ACTION_MOVE,x+1,y+1);
        touch(v,now,65,MotionEvent.ACTION_UP,x+1,y+1);
        idle();
        Intent launch=app.getNextStartedActivity();
        assertNotNull("Tap at "+pct+"% should request Lost",launch);
        assertEquals(new ComponentName(m,Lost.class),launch.getComponent());
        assertTrue((launch.getFlags() & Intent.FLAG_ACTIVITY_NEW_TASK)!=0);
        assertNull("Tap must open Lost exactly once",app.getNextStartedActivity());
        m.remove();idle();
      }
      System.out.println("Tap and opacity checks passed for "+shape[0]+"x"+shape[1]);
    }
    m.exit();
  }
  @Test public void restoreAfterDragAtMaximumTransparency() throws Exception {
    Music m=Robolectric.buildService(Music.class).create().get();
    org.robolectric.shadows.ShadowSettings.setCanDrawOverlays(true);
    org.robolectric.shadows.ShadowApplication app=Shadows.shadowOf(RuntimeEnvironment.getApplication());
    app.setComponentNameAndServiceForBindService(new ComponentName(m, Music.class),m.onBind(new Intent()));
    m.prefs.edit().putInt("miniTransparency",80).putBoolean("miniHelp",true).apply();
    ActivityController<Lost> c=Robolectric.buildActivity(Lost.class).setup();
    Lost a=c.get(); idle();
    assertEquals(80,a.miniTransparency);
    a.hidePlayer();idle();c.pause().stop();
    MiniArt v=m.bubble;
    verifyOpacity(v,80);
    long start=android.os.SystemClock.uptimeMillis();
    touch(v,start,0,MotionEvent.ACTION_DOWN,21,21);
    touch(v,start,50,MotionEvent.ACTION_MOVE,70,64);
    touch(v,start,75,MotionEvent.ACTION_UP,70,64);
    idle(); assertNull(app.getNextStartedActivity());
    assertTrue(m.prefs.getInt("miniX",0)>12);
    start=android.os.SystemClock.uptimeMillis();
    touch(v,start,0,MotionEvent.ACTION_DOWN,20,20);
    Shadows.shadowOf(android.os.Looper.getMainLooper()).idleFor(java.time.Duration.ofMillis(750));
    touch(v,start,780,MotionEvent.ACTION_MOVE,103,35);
    touch(v,start,830,MotionEvent.ACTION_UP,103,35);
    idle(); assertNull(app.getNextStartedActivity());
    assertEquals(127,v.getWidth()); verifyOpacity(v,80);
    start=android.os.SystemClock.uptimeMillis();
    touch(v,start,0,MotionEvent.ACTION_DOWN,60,24);
    touch(v,start,80,MotionEvent.ACTION_CANCEL,60,24);
    idle();assertNull(app.getNextStartedActivity());
    touch(v,start+90,0,MotionEvent.ACTION_DOWN,60,24);
    touch(v,start+90,50,MotionEvent.ACTION_UP,60,24);
    idle();
    Intent open=app.getNextStartedActivity();
    assertNotNull(open);assertEquals(new ComponentName(m,Lost.class),open.getComponent());
    c.restart().start().newIntent(open).resume().visible();
    idle();
    assertTrue(a.visible); assertNull(m.bubble);
    assertEquals(80,a.miniTransparency);
    assertTrue(m.q.songs.isEmpty());
    m.exit(); c.pause().stop().destroy();
  }
  @Test public void layout() throws Exception {
    Music m=Robolectric.buildService(Music.class).create().get();
    Shadows.shadowOf(RuntimeEnvironment.getApplication()).setComponentNameAndServiceForBindService(new ComponentName(m, Music.class),m.onBind(new Intent()));
    ActivityController<Lost> c=Robolectric.buildActivity(Lost.class).setup();
    Lost a=c.get();
    a.m=m;a.refresh();a.sky.requestLayout();
    Shadows.shadowOf(android.os.Looper.getMainLooper()).idle();
    assertTrue(m.q.songs.isEmpty());
    draw(a.sky,"main");
    a.transparency();
    Shadows.shadowOf(android.os.Looper.getMainLooper()).idle();
    AlertDialog d=(AlertDialog)ShadowDialog.getLatestDialog();
    List<SeekBar> bars=new ArrayList<>();
    for(View v:children(d.getWindow().getDecorView())) if(v instanceof SeekBar)bars.add((SeekBar)v);
    assertEquals(2,bars.size());
    bars.get(0).setProgress(45);bars.get(1).setProgress(30);
    assertEquals(45,a.mainTransparency);assertEquals(30,a.miniTransparency);
    Shadows.shadowOf(android.os.Looper.getMainLooper()).idle();
    draw(d.getWindow().getDecorView(),"sliders");
    d.dismiss();
    Shadows.shadowOf(android.os.Looper.getMainLooper()).idle();
    assertEquals(45,m.prefs.getInt("mainTransparency",-1));
    assertEquals(30,m.prefs.getInt("miniTransparency",-1));
    assertTrue(m.mini());
    Shadows.shadowOf(android.os.Looper.getMainLooper()).idle();
    verifyOpacity(m.bubble,30);
    draw(m.bubble,"mini");
    m.remove();
    a.transparency();
    ((AlertDialog)ShadowDialog.getLatestDialog()).getButton(-3).performClick();
    assertEquals(Glass.MAIN,a.mainTransparency);assertEquals(Glass.MINI,a.miniTransparency);
    m.exit();c.pause().stop().destroy();
  }
}
