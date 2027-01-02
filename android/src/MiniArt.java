package app.lost.offline;

import android.content.Context;
import android.graphics.*;
import android.view.View;

// Rebuild the texture only if the size changes. Dragging and alpha changes reuse it.
final class MiniArt extends View implements TouchFeedback.Receiver {
    private boolean pressed;
    public void pressure(float level, boolean down) {
        pressed = down;
        setScaleX(1 - .079f*level);
        setScaleY(1 - .079f*level);
        invalidate();
    }
    private static int[] source;
    private static int side;
    private final Paint art = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
    private final Paint rim = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final float density;
    private boolean resizing;
    private int pictureAlpha = 255;
    private int[] pixels;
    MiniArt(Context context) {
        super(context);
        density = getResources().getDisplayMetrics().density;
        rim.setStyle(Paint.Style.STROKE);
        if (source == null) {
            Bitmap icon = BitmapFactory.decodeResource(getResources(), R.drawable.icon);
            side = icon.getWidth();
            source = new int[side * side];
            icon.getPixels(source, 0, side, 0, 0, side, side);
        }
    }
    // Composite the disc and rim together. Keep both the touch target and
    // the overlay window at normal alpha, independent of the saved setting.
    void setTransparency(int percent) {
        pictureAlpha = Math.round(255 * Glass.opacity(percent));
        invalidate();
    }
    void highlight(boolean enabled) {
        resizing = enabled;
        invalidate();
    }
    @Override protected void onSizeChanged(int w, int h, int oldw, int oldh) {
        if (w <= 0 || h <= 0) return;
        // Supersample the note on small overlays. Limit work on high-DPI displays.
        int factor = Math.min(w, h) < 128 ? 2 : 1;
        w *= factor;
        h *= factor;
        if (pixels == null || pixels.length < w*h)
            pixels = new int[w*h + w*h/3];
        Glass.render(source, side, pixels, w, h);
        Bitmap texture = Bitmap.createBitmap(pixels, w, h, Bitmap.Config.ARGB_8888);
        BitmapShader shader = new BitmapShader(texture, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP);
        if (factor > 1) {
            Matrix scale = new Matrix();
            scale.setScale(1f / factor, 1f / factor);
            shader.setLocalMatrix(scale);
        }
        art.setShader(shader);
    }
    @Override protected void onDraw(Canvas c) {
        float r = Math.min(getWidth(), getHeight()) * .5f;
        int layer = pictureAlpha == 255 ? -1 :
            c.saveLayerAlpha(0, 0, getWidth(), getHeight(), pictureAlpha);
        c.drawRoundRect(0, 0, getWidth(), getHeight(), r, r, art);
        float inset = Math.max(.5f, (resizing ? 1.25f : pressed ? 1.0f : .37f) * density);
        rim.setStrokeWidth(2 * inset);
        rim.setColor(resizing ? 0xff74ffd3 : pressed ? 0xfff1fffb : 0x8891ffe1);
        c.drawRoundRect(inset, inset, getWidth()-inset, getHeight()-inset,
                        r-inset, r-inset, rim);
        if (layer != -1) c.restoreToCount(layer);
    }
}
