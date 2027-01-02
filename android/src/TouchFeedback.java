package app.lost.offline;

import android.graphics.drawable.GradientDrawable;
import android.view.*;

/** One press spring per surface. Only moving springs request display frames. */
final class TouchFeedback implements View.OnTouchListener, View.OnKeyListener,
        View.OnAttachStateChangeListener, Choreographer.FrameCallback {
    interface Receiver { void pressure(float level, boolean down); }
    private final View view;
    private final Kinetics.Spring spring = new Kinetics.Spring();
    private final GradientDrawable highlight = new GradientDrawable();
    private final float shrinkX, shrinkY;
    private final int intensity;
    private boolean down, reduced, running;
    private long last;
    TouchFeedback(View view, int radius, int color, float sx, float sy, int intensity, boolean reduce) {
        this.view = view;
        this.shrinkX = sx;
        this.shrinkY = sy;
        this.intensity = intensity;
        reduced = reduce;
        if (!(view instanceof Receiver)) {
            highlight.setColor(color);
            highlight.setCornerRadius(radius);
            highlight.setAlpha(0);
            view.setForeground(highlight);
        }
        view.setOnTouchListener(this);
        view.setOnKeyListener(this);
        view.addOnAttachStateChangeListener(this);
    }
    private void draw() {
        float p = reduced ? 0 : Math.max(-.05f, Math.min(1.05f, (float)spring.x));
        if (view instanceof Receiver) {
            ((Receiver)view).pressure(p, down);
        } else {
            view.setScaleX(1 - p*shrinkX);
            view.setScaleY(1 - p*shrinkY);
            highlight.setAlpha(Math.round(intensity * (down ? 1f : Math.max(0, .8f * p))));
        }
    }
    void reset(boolean reduce) {
        if (running) Choreographer.getInstance().removeFrameCallback(this);
        running = down = false;
        reduced = reduce;
        spring.reset(0);
        draw();
    }
    private void advance(long time) {
        if (time <= last) return;
        spring.step((time-last)*1e-9, 38, .755, .001);
        last = time;
    }
    void press(boolean pressed) {
        if (pressed == down) return;
        long now = android.os.SystemClock.uptimeMillis() * 1000000L;
        if (running) advance(now);
        down = pressed;
        spring.target = down ? 1 : 0;
        // Tint changes on the event itself, even in a scrolling parent.
        draw();
        if (!reduced && !running) {
            running = true;
            last = now;
            Choreographer.getInstance().postFrameCallback(this);
        }
    }
    @Override public void doFrame(long time) {
        if (!running) return;
        advance(time);
        draw();
        if (spring.x == spring.target && spring.v == 0) running = false;
        else Choreographer.getInstance().postFrameCallback(this);
    }
    @Override public boolean onTouch(View v, MotionEvent e) {
        switch(e.getActionMasked()) {
            case MotionEvent.ACTION_DOWN: press(v.isEnabled()); break;
            case MotionEvent.ACTION_MOVE:
                if (e.getX() < 0 || e.getY() < 0 || e.getX() > v.getWidth() || e.getY() > v.getHeight())
                    press(false);
                break;
            case MotionEvent.ACTION_UP:
            case MotionEvent.ACTION_CANCEL: press(false); break;
        }
        return false; // Keep click, accessibility, long press and scrubbing native.
    }
    @Override public boolean onKey(View v, int code, KeyEvent event) {
        if (code == KeyEvent.KEYCODE_SPACE || code == KeyEvent.KEYCODE_ENTER ||
            code == KeyEvent.KEYCODE_DPAD_CENTER)
            press(event.getAction() == KeyEvent.ACTION_DOWN);
        return false;
    }
    @Override public void onViewAttachedToWindow(View v) {}
    @Override public void onViewDetachedFromWindow(View v) { reset(reduced); }
}
