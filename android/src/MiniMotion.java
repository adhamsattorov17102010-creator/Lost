package app.lost.offline;

import android.animation.ValueAnimator;
import android.os.SystemClock;
import android.provider.Settings;
import android.util.DisplayMetrics;
import android.view.*;

final class MiniMotion implements View.OnTouchListener, Choreographer.FrameCallback {
    final Music music;
    final MiniArt art;
    final WindowManager.LayoutParams layout;
    final TouchFeedback press;
    final float density;
    final int min, standard, maxW, maxH, slop;
    final Kinetics.Spring sx=new Kinetics.Spring(), sy=new Kinetics.Spring();
    final Kinetics.Spring sw=new Kinetics.Spring(), sh=new Kinetics.Spring();
    private boolean moving, caught, down, dragged, sizing, reduced, returning;
    private float pressX, pressY;
    private int startX, startY, width, height;
    private long last;
    private VelocityTracker tracker;

    MiniMotion(Music service, MiniArt face, WindowManager.LayoutParams params,
               int minimum, int normal, int maxWidth, int maxHeight) {
        music=service; art=face; layout=params;
        min=minimum; standard=normal; maxW=maxWidth; maxH=maxHeight;
        density=service.getResources().getDisplayMetrics().density;
        slop=ViewConfiguration.get(service).getScaledTouchSlop();
        press=new TouchFeedback(art,0,0,0,0,0,false);
        syncMotion();
    }
    void syncMotion() {
        boolean off=music.prefs.getBoolean("reduceMotion",false) || !ValueAnimator.areAnimatorsEnabled()
            || Settings.Global.getFloat(music.getContentResolver(),Settings.Global.ANIMATOR_DURATION_SCALE,1f)<=0;
        if (off==reduced) return;
        reduced=off;
        press.reset(off);
        if (off && (moving || caught)) {
            stop(); caught=false;
            if (returning) layout.width=layout.height=standard;
            returning=false;
            update(); save();
        }
    }
    private int xMax() {return Math.max(0,metrics().widthPixels-layout.width);}
    private int yMax() {return Math.max(0,metrics().heightPixels-layout.height);}
    private DisplayMetrics metrics() {return music.getResources().getDisplayMetrics();}
    private void update() {
        layout.x=Math.min(xMax(),Math.max(0,layout.x));
        layout.y=Math.min(yMax(),Math.max(0,layout.y));
        if (art.isAttachedToWindow() && music.bubble==art)
            music.wm.updateViewLayout(art,layout);
    }
    private void save() {
        music.prefs.edit().putInt("miniWidth",Math.round((returning ? standard:layout.width)/density))
             .putInt("miniHeight",Math.round((returning ? standard:layout.height)/density))
             .putInt("miniX",layout.x).putInt("miniY",layout.y).apply();
    }
    private void start() {
        if (moving || reduced) return;
        moving=true; last=SystemClock.uptimeMillis()*1000000L;
        Choreographer.getInstance().postFrameCallback(this);
    }
    private void stop() {
        if (moving) Choreographer.getInstance().removeFrameCallback(this);
        moving=false;
    }
    private void recycle() {
        if (tracker!=null) {tracker.recycle();tracker=null;}
    }
    void dispose() {
        art.removeCallbacks(hold);
        if (moving || caught) save();
        stop(); recycle(); press.reset(reduced);
    }
    @Override public void doFrame(long now) {
        if (!moving || music.bubble!=art) return;
        double dt=Math.max(0,now-last)*1e-9;
        last=Math.max(last,now);
        boolean more;
        if (returning) {
            more=sw.glide(dt,min,maxW) | sh.glide(dt,min,maxH);
            layout.width=(int)Math.round(sw.x);
            layout.height=(int)Math.round(sh.x);
        } else {
            more=sx.glide(dt,0,xMax()) | sy.glide(dt,0,yMax());
            layout.x=(int)Math.round(sx.x);
            layout.y=(int)Math.round(sy.x);
        }
        update();
        if (more) Choreographer.getInstance().postFrameCallback(this);
        else { moving=returning=false; save(); }
    }
    private final Runnable hold=new Runnable() {
        public void run() {
            if (!down || dragged || music.bubble!=art) return;
            sizing=true;
            press.press(false);
            art.highlight(true);
            art.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS);
            music.toast("Drag to resize or release to reset");
        }
    };
    private void sample(MotionEvent e) {
        // Global finger coordinates remain meaningful while the window itself moves.
        MotionEvent copy=MotionEvent.obtain(e);
        copy.offsetLocation(e.getRawX()-e.getX(),e.getRawY()-e.getY());
        tracker.addMovement(copy);
        copy.recycle();
    }
    @Override public boolean onTouch(View v,MotionEvent e) {
        int action=e.getActionMasked();
        if (action==MotionEvent.ACTION_DOWN) {
            syncMotion();
            caught=moving;
            stop(); recycle();
            tracker=VelocityTracker.obtain(); sample(e);
            pressX=e.getRawX(); pressY=e.getRawY();
            startX=layout.x; startY=layout.y; width=layout.width; height=layout.height;
            dragged=sizing=false; down=true;
            press.press(true);
            art.postDelayed(hold,ViewConfiguration.getLongPressTimeout());
            return true;
        }
        if (!down || tracker==null) return true;
        sample(e);
        if (action==MotionEvent.ACTION_MOVE) {
            int dx=Math.round(e.getRawX()-pressX),dy=Math.round(e.getRawY()-pressY);
            if (!dragged && Math.hypot(dx,dy)<slop) return true;
            dragged=true;
            art.removeCallbacks(hold);
            if (sizing) {
                layout.width=Math.max(min,Math.min(maxW,width+dx));
                layout.height=Math.max(min,Math.min(maxH,height+dy));
            } else { layout.x=startX+dx; layout.y=startY+dy; }
            update();
        } else if (action==MotionEvent.ACTION_UP || action==MotionEvent.ACTION_CANCEL) {
            down=false; art.removeCallbacks(hold);
            press.press(false); art.highlight(false);
            tracker.computeCurrentVelocity(1000);
            float vx=tracker.getXVelocity(), vy=tracker.getYVelocity();
            recycle();
            boolean resume=caught && !sizing && !dragged;
            caught=false;
            if (action==MotionEvent.ACTION_CANCEL) { returning=false; save(); return true; }
            if (resume) { start(); return true; }
            returning=false;
            if (!dragged && !sizing) { art.performClick(); return true; }
            if (!dragged) {
                if (reduced) { layout.width=layout.height=standard; update(); }
                else {
                    returning=true;
                    sw.reset(layout.width); sh.reset(layout.height);
                    sw.target=sh.target=standard;
                    start();
                }
            } else if (!sizing && !reduced) {
                sx.toss(layout.x,vx,0,xMax(),density);
                sy.toss(layout.y,vy,0,yMax(),density);
                if (sx.v!=0 || sy.v!=0) start();
            }
            save();
        }
        return true;
    }
}
