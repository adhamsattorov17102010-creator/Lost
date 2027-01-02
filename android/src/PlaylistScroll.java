package app.lost.offline;

import android.content.Context;
import android.view.*;
import android.widget.ScrollView;

/** Keep ScrollView's focus and accessibility semantics; own touch physics only. */
final class PlaylistScroll extends ScrollView implements Choreographer.FrameCallback {
    final Kinetics.Travel travel = new Kinetics.Travel();
    private final int slop, maximumSpeed;
    private final float density;
    private boolean intercept, dragged, scheduled, childTracking;
    private int pointer = -1;
    private float first, previous;
    private VelocityTracker tracker;
    private long last;

    PlaylistScroll(Context context, boolean reduced) {
        super(context);
        ViewConfiguration config = ViewConfiguration.get(context);
        slop = config.getScaledTouchSlop();
        maximumSpeed = config.getScaledMaximumFlingVelocity();
        density = getResources().getDisplayMetrics().density;
        travel.reduced = reduced;
        setOverScrollMode(OVER_SCROLL_NEVER);
        setSmoothScrollingEnabled(false);
        setVerticalScrollBarEnabled(false);
    }
    private void updateBounds() {
        int content = getChildCount() == 0 ? 0 : getChildAt(0).getHeight();
        travel.bounds(content - getHeight(), getHeight(), density);
    }
    private void display() {
        if (getChildCount() == 0) return;
        int y = (int)Math.round(travel.bound(travel.axis.x));
        if (getScrollY() != y) super.scrollTo(0, y);
        View list = getChildAt(0);
        float pull = (float)travel.pull();
        // One edge yields under the finger. The header and player stay anchored.
        list.setPivotY(pull >= 0 ? 0 : list.getHeight());
        list.setTranslationY(.28f * pull);
        list.setScaleY(1f + .72f * Math.abs(pull) / Math.max(1, getHeight()));
    }
    @Override protected void onLayout(boolean changed, int l, int t, int r, int b) {
        // ScrollView may call scrollTo during layout (e.g. a new time label).
        // A layout pass must not cancel a drag or discard a moving spring.
        layingOut = true;
        try { super.onLayout(changed,l,t,r,b); }
        finally { layingOut = false; }
        updateBounds();
        display();
    }
    private boolean layingOut;
    @Override public void scrollTo(int x,int y) {
        if (layingOut || travel == null) { super.scrollTo(x,y); return; }
        stopFrame();
        updateBounds();
        travel.stopAt(y);
        display();
    }
    void reveal(View row) {
        if (row == null) return;
        updateBounds();
        travel.focus(row.getTop() + (row.getHeight() - getHeight()) * .5);
        display();
        schedule();
    }
    @Override public void fling(int speed) {
        updateBounds();
        travel.release(true, Math.max(-maximumSpeed, Math.min(maximumSpeed, speed)), false);
        schedule();
    }
    private void stopFrame() {
        if (scheduled) Choreographer.getInstance().removeFrameCallback(this);
        scheduled = false;
    }
    private void schedule() {
        if (scheduled || !travel.active()) return;
        scheduled = true;
        last = android.os.SystemClock.uptimeMillis() * 1000000L;
        Choreographer.getInstance().postFrameCallback(this);
    }
    @Override public void doFrame(long time) {
        if (!scheduled) return;
        if (time > last) {
            travel.step((time-last)*1e-9);
            last = time;
            display();
        }
        if (travel.active()) Choreographer.getInstance().postFrameCallback(this);
        else scheduled = false;
    }
    void reset(boolean reduce) {
        stopFrame();
        discardTracker();
        intercept = dragged = false;
        travel.reduced = reduce;
        travel.stopAt(getScrollY());
        display();
    }
    @Override protected void onDetachedFromWindow() {
        reset(travel.reduced);
        super.onDetachedFromWindow();
    }
    private void discardTracker() {
        pointer = -1;
        if (tracker != null) { tracker.recycle(); tracker = null; }
    }
    @Override public void requestDisallowInterceptTouchEvent(boolean disallow) {
        // A slider may own the horizontal gesture in a settings sheet.
        childTracking = disallow;
        super.requestDisallowInterceptTouchEvent(disallow);
    }
    @Override public boolean onInterceptTouchEvent(MotionEvent event) { return intercept; }
    @Override public boolean onTouchEvent(MotionEvent event) { return true; }
    @Override public boolean dispatchTouchEvent(MotionEvent e) {
        int action = e.getActionMasked();
        if (action == MotionEvent.ACTION_DOWN) {
            childTracking = false;
            updateBounds();
            intercept = travel.active();
            stopFrame();
            travel.grab();
            discardTracker();
            tracker = VelocityTracker.obtain();
            pointer = e.getPointerId(0);
            first = previous = e.getY();
            dragged = false;
        }
        if (tracker == null) return super.dispatchTouchEvent(e);
        tracker.addMovement(e);
        if (action == MotionEvent.ACTION_POINTER_UP && e.getPointerId(e.getActionIndex()) == pointer) {
            int other = e.getActionIndex() == 0 ? 1 : 0;
            pointer = e.getPointerId(other);
            first = previous = e.getY(other);
            tracker.clear();
        }
        if (action == MotionEvent.ACTION_MOVE && !childTracking) {
            int idx = e.findPointerIndex(pointer);
            if (idx >= 0) {
                float y = e.getY(idx);
                if (!dragged && Math.abs(y - first) > slop) {
                    intercept = dragged = true;
                    previous = first + Math.copySign(slop, y - first);
                }
                if (dragged) {
                    travel.move(previous - y);
                    previous = y;
                    display();
                }
            }
        }
        // Android sends CANCEL to the touched row when interception begins.
        boolean result = super.dispatchTouchEvent(e);
        if ((action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL) && tracker != null) {
            tracker.computeCurrentVelocity(1000, maximumSpeed);
            travel.release(dragged, -tracker.getYVelocity(pointer), action == MotionEvent.ACTION_CANCEL);
            discardTracker();
            intercept = dragged = false;
            display();
            schedule();
        }
        return result;
    }
}
