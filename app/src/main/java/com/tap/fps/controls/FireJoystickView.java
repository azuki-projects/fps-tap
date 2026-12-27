package com.tap.fps.controls;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.util.AttributeSet;
import android.view.MotionEvent;
import android.view.View;

/**
 * Click-and-swipe tactical Fire button (not a joystick):
 * - Normal weapons: press/hold to fire, drag anywhere on the button to aim smoothly.
 * - Sniper rifles (release-to-fire): press/hold to open the big scope, drag to aim,
 *   release ("hands off") to fire the high-damage 1-hit shot.
 */
public class FireJoystickView extends View {
    public interface Listener {
        void onFireChanged(boolean fireHeld, boolean justPressed);
        void onAimDelta(float deltaYaw, float deltaPitch);
        void onScopeHoldChanged(boolean scopeHeld);
        void onReleaseShot();
    }

    private final Paint fillPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint ringPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint glowPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint iconPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint iconFillPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path bulletPath = new Path();

    private Listener listener;
    private float cx, cy, radius;
    private float lastX, lastY;
    private boolean pressed = false;
    private boolean tapToggleMode = false;
    private boolean toggleState = false;
    private boolean releaseToFireMode = false;
    private int activePointerId = -1;

    public FireJoystickView(Context context) {
        super(context);
        init();
    }

    public FireJoystickView(Context context, AttributeSet attrs) {
        super(context, attrs);
        init();
    }

    private void init() {
        fillPaint.setStyle(Paint.Style.FILL);
        fillPaint.setColor(0xD8FFB300);

        ringPaint.setStyle(Paint.Style.STROKE);
        ringPaint.setStrokeWidth(4f);
        ringPaint.setColor(0xFFFFFFFF);

        glowPaint.setStyle(Paint.Style.FILL);
        glowPaint.setColor(0x55FF3B30);

        iconPaint.setStyle(Paint.Style.STROKE);
        iconPaint.setStrokeCap(Paint.Cap.ROUND);
        iconPaint.setStrokeJoin(Paint.Join.ROUND);
        iconPaint.setStrokeWidth(5f);
        iconPaint.setColor(0xFF10161F);

        iconFillPaint.setStyle(Paint.Style.FILL);
        iconFillPaint.setColor(0xFF10161F);
    }

    public void setListener(Listener listener) {
        this.listener = listener;
    }

    public void setTapToggleMode(boolean tapToggle) {
        this.tapToggleMode = tapToggle;
        if (!tapToggle && toggleState && activePointerId == -1) {
            toggleState = false;
            pressed = false;
            invalidate();
            if (listener != null) listener.onFireChanged(false, false);
        }
    }

    public void setReleaseToFireMode(boolean releaseMode) {
        if (this.releaseToFireMode == releaseMode) return;
        this.releaseToFireMode = releaseMode;
        invalidate();
    }

    public void reset() {
        activePointerId = -1;
        pressed = false;
        toggleState = false;
        invalidate();
        if (listener != null) {
            listener.onScopeHoldChanged(false);
            listener.onFireChanged(false, false);
        }
    }

    @Override
    protected void onSizeChanged(int w, int h, int oldw, int oldh) {
        cx = w * 0.5f;
        cy = h * 0.5f;
        radius = Math.min(w, h) * 0.39f;
        iconPaint.setStrokeWidth(Math.max(4f, radius * 0.11f));
        ringPaint.setStrokeWidth(Math.max(3f, radius * 0.08f));
    }

    @Override
    protected void onDraw(Canvas canvas) {
        boolean activeVisual = pressed || (tapToggleMode && toggleState && !releaseToFireMode);

        if (activeVisual) {
            glowPaint.setColor(releaseToFireMode ? 0x6600D4FF : 0x66FF3B30);
            canvas.drawCircle(cx, cy, radius * 1.18f, glowPaint);
            fillPaint.setColor(releaseToFireMode ? 0xEE00B8E6 : 0xEEFF4B36);
            ringPaint.setColor(0xFFFFFFFF);
        } else {
            fillPaint.setColor(releaseToFireMode ? 0xE6FF9100 : 0xE6FFB300);
            ringPaint.setColor(0xDDFFFFFF);
        }

        // Outer soft halo
        glowPaint.setColor(0x33000000);
        canvas.drawCircle(cx, cy, radius * 1.06f, glowPaint);

        // Main circular button body (fixed position — no joystick drift!)
        float drawR = activeVisual ? radius * 0.94f : radius;
        canvas.drawCircle(cx, cy, drawR, fillPaint);
        canvas.drawCircle(cx, cy, drawR, ringPaint);

        int ink = activeVisual ? 0xFFFFFFFF : 0xFF10161F;
        iconPaint.setColor(ink);
        iconFillPaint.setColor(ink);

        if (releaseToFireMode) {
            // Sniper scope crosshair icon
            float sr = drawR * 0.44f;
            float tick = drawR * 0.62f;
            canvas.drawCircle(cx, cy, sr, iconPaint);
            canvas.drawLine(cx - tick, cy, cx - sr * 0.35f, cy, iconPaint);
            canvas.drawLine(cx + sr * 0.35f, cy, cx + tick, cy, iconPaint);
            canvas.drawLine(cx, cy - tick, cx, cy - sr * 0.35f, iconPaint);
            canvas.drawLine(cx, cy + sr * 0.35f, cx, cy + tick, iconPaint);
            canvas.drawCircle(cx, cy, drawR * 0.08f, iconFillPaint);
        } else {
            // Bold angled bullet / fire burst icon
            float s = drawR * 0.48f;
            bulletPath.reset();
            bulletPath.moveTo(cx - s * 0.32f, cy + s * 0.72f);
            bulletPath.lineTo(cx + s * 0.32f, cy + s * 0.72f);
            bulletPath.lineTo(cx + s * 0.32f, cy - s * 0.15f);
            bulletPath.quadTo(cx + s * 0.25f, cy - s * 0.75f, cx, cy - s * 0.92f);
            bulletPath.quadTo(cx - s * 0.25f, cy - s * 0.75f, cx - s * 0.32f, cy - s * 0.15f);
            bulletPath.close();
            canvas.drawPath(bulletPath, iconFillPaint);

            // Outer reticle arc ticks around bullet
            float tr = drawR * 0.68f;
            canvas.drawLine(cx - tr, cy + s * 0.05f, cx - s * 0.56f, cy + s * 0.05f, iconPaint);
            canvas.drawLine(cx + s * 0.56f, cy + s * 0.05f, cx + tr, cy + s * 0.05f, iconPaint);
        }
    }

    @Override
    public boolean onTouchEvent(MotionEvent event) {
        int action = event.getActionMasked();
        int idx = event.getActionIndex();
        switch (action) {
            case MotionEvent.ACTION_DOWN:
            case MotionEvent.ACTION_POINTER_DOWN: {
                if (activePointerId == -1) {
                    activePointerId = event.getPointerId(idx);
                    lastX = event.getX(idx);
                    lastY = event.getY(idx);
                    pressed = true;
                    invalidate();
                    if (listener != null) {
                        if (releaseToFireMode) {
                            // Sniper release-to-fire: hold opens big scope without firing yet
                            listener.onScopeHoldChanged(true);
                        } else if (tapToggleMode) {
                            toggleState = !toggleState;
                            listener.onFireChanged(toggleState, toggleState);
                        } else {
                            listener.onFireChanged(true, true);
                        }
                    }
                    return true;
                }
                break;
            }
            case MotionEvent.ACTION_MOVE: {
                if (activePointerId != -1) {
                    int pIdx = event.findPointerIndex(activePointerId);
                    if (pIdx >= 0) {
                        float tx = event.getX(pIdx);
                        float ty = event.getY(pIdx);
                        float dx = tx - lastX;
                        float dy = ty - lastY;
                        lastX = tx;
                        lastY = ty;
                        if (listener != null) {
                            // Pure click-and-swipe aiming (no rim drift / joystick spring)
                            listener.onAimDelta(dx * 0.25f, dy * 0.21f);
                        }
                    }
                    return true;
                }
                break;
            }
            case MotionEvent.ACTION_UP:
            case MotionEvent.ACTION_POINTER_UP:
            case MotionEvent.ACTION_CANCEL: {
                if (action == MotionEvent.ACTION_CANCEL
                        || action == MotionEvent.ACTION_UP
                        || event.getPointerId(idx) == activePointerId) {
                    boolean wasCancelled = (action == MotionEvent.ACTION_CANCEL);
                    activePointerId = -1;
                    pressed = false;
                    invalidate();
                    if (listener != null) {
                        if (releaseToFireMode) {
                            if (!wasCancelled) {
                                // Hands off -> fire the 1-hit sniper shot!
                                listener.onReleaseShot();
                            }
                            listener.onScopeHoldChanged(false);
                        } else if (!tapToggleMode) {
                            listener.onFireChanged(false, false);
                        }
                    }
                    return true;
                }
                break;
            }
        }
        return true;
    }
}
