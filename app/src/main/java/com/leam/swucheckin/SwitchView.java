package com.leam.swucheckin;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.view.HapticFeedbackConstants;
import android.view.MotionEvent;
import android.view.View;
import android.view.animation.DecelerateInterpolator;

/** iOS 风格的左右滑动开关：点击切换，也可以按住圆点左右拖动。 */
public class SwitchView extends View {

    public interface OnChangeListener {
        void onChange(boolean checked);
    }

    private static final int OFF_COLOR = 0xFFE5E5EA;
    private static final int ON_COLOR = 0xFF34C759;

    private final Paint track = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint thumb = new Paint(Paint.ANTI_ALIAS_FLAG);

    private boolean checked;
    private float pos; // 0 = 关，1 = 开
    private float downX;
    private boolean wasChecked;
    private boolean dragging;
    private boolean pressed;
    private ValueAnimator animator;
    private OnChangeListener listener;

    public SwitchView(Context context) {
        super(context);
        setClickable(true);
        setFocusable(true);
        thumb.setColor(Color.WHITE);
    }

    private float dp(float v) {
        return v * getResources().getDisplayMetrics().density;
    }

    public boolean isChecked() {
        return checked;
    }

    public void setOnChangeListener(OnChangeListener l) {
        this.listener = l;
    }

    public void setChecked(boolean value) {
        setChecked(value, false);
    }

    public void setChecked(boolean value, boolean animate) {
        boolean changed = checked != value;
        checked = value;
        if (animator != null) animator.cancel();
        float target = value ? 1f : 0f;
        if (!animate) {
            pos = target;
            invalidate();
        } else {
            animator = ValueAnimator.ofFloat(pos, target);
            animator.setDuration(170);
            animator.setInterpolator(new DecelerateInterpolator());
            animator.addUpdateListener(a -> {
                pos = (float) a.getAnimatedValue();
                invalidate();
            });
            animator.start();
        }
        if (changed && listener != null) listener.onChange(value);
    }

    @Override
    protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
        int w = (int) dp(51);
        int h = (int) dp(31);
        setMeasuredDimension(resolveSize(w, widthMeasureSpec), resolveSize(h, heightMeasureSpec));
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        float w = getWidth();
        float h = getHeight();
        float radius = h / 2f;
        track.setColor(blend(OFF_COLOR, ON_COLOR, pos));
        canvas.drawRoundRect(0, 0, w, h, radius, radius, track);

        float thumbR = radius - dp(2);
        if (pressed) thumbR *= 0.9f;          // 按住时圆点略微缩小，松手回弹
        float cx = radius + (w - 2 * radius) * pos;
        canvas.drawCircle(cx, radius, thumbR, thumb);
    }

    private static int blend(int a, int b, float t) {
        t = Math.max(0f, Math.min(1f, t));
        return Color.rgb(
                Math.round(Color.red(a) + (Color.red(b) - Color.red(a)) * t),
                Math.round(Color.green(a) + (Color.green(b) - Color.green(a)) * t),
                Math.round(Color.blue(a) + (Color.blue(b) - Color.blue(a)) * t));
    }

    @Override
    public boolean onTouchEvent(MotionEvent event) {
        switch (event.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                if (animator != null) animator.cancel();
                downX = event.getX();
                wasChecked = checked;
                dragging = false;
                pressed = true;
                invalidate();
                performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP);
                if (getParent() != null) getParent().requestDisallowInterceptTouchEvent(true);
                return true;
            case MotionEvent.ACTION_MOVE: {
                float span = getWidth() - getHeight();
                if (span <= 0) return true;
                if (!dragging && Math.abs(event.getX() - downX) > dp(4)) dragging = true;
                if (dragging) {
                    float f = (event.getX() - getHeight() / 2f) / span;
                    pos = Math.max(0f, Math.min(1f, f));
                    invalidate();
                }
                return true;
            }
            case MotionEvent.ACTION_UP:
            case MotionEvent.ACTION_CANCEL: {
                pressed = false;
                if (getParent() != null) getParent().requestDisallowInterceptTouchEvent(false);
                if (event.getActionMasked() == MotionEvent.ACTION_CANCEL) {
                    setChecked(wasChecked, true);
                    return true;
                }
                boolean value = dragging ? pos >= 0.5f : !checked;
                boolean changed = value != checked;
                setChecked(value, true);
                if (changed) performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY);
                performClick();
                return true;
            }
            default:
                return super.onTouchEvent(event);
        }
    }

    @Override
    protected void onDetachedFromWindow() {
        super.onDetachedFromWindow();
        if (animator != null) animator.cancel();
    }
}
