package com.tap.fps.controls;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapShader;
import android.graphics.Canvas;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RadialGradient;
import android.graphics.RectF;
import android.graphics.Shader;
import android.util.AttributeSet;
import android.view.MotionEvent;
import android.view.View;

/**
 * Click-and-swipe tactical Fire button with procedural metallic bevel & diamond-knurl texture:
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

    private final Paint shadowPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint bezelPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint fillPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint knurlPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint specPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint ringPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint tickPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint glowPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint iconShadowPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint iconPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint iconFillPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path bulletPath = new Path();
    private final RectF specOval = new RectF();

    private Shader idleGrad, fireGrad, scopeIdleGrad, scopeActiveGrad, bezelGrad;
    private BitmapShader knurlShader;
    private final Matrix shaderMatrix = new Matrix();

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
        shadowPaint.setStyle(Paint.Style.FILL);
        shadowPaint.setColor(0x55000000);

        bezelPaint.setStyle(Paint.Style.FILL);
        fillPaint.setStyle(Paint.Style.FILL);
        specPaint.setStyle(Paint.Style.FILL);

        ringPaint.setStyle(Paint.Style.STROKE);
        ringPaint.setColor(0xFFFFFFFF);

        tickPaint.setStyle(Paint.Style.STROKE);
        tickPaint.setStrokeCap(Paint.Cap.ROUND);
        tickPaint.setColor(0x88FFFFFF);

        glowPaint.setStyle(Paint.Style.FILL);

        iconPaint.setStyle(Paint.Style.STROKE);
        iconPaint.setStrokeCap(Paint.Cap.ROUND);
        iconPaint.setStrokeJoin(Paint.Join.ROUND);
        iconFillPaint.setStyle(Paint.Style.FILL);

        iconShadowPaint.setStyle(Paint.Style.FILL);
        iconShadowPaint.setColor(0x55000000);

        // Procedural diamond-knurl micro-texture tile for tactile metallic trigger grip
        Bitmap tile = Bitmap.createBitmap(16, 16, Bitmap.Config.ARGB_8888);
        for (int y = 0; y < 16; y++) {
            for (int x = 0; x < 16; x++) {
                int d1 = (x + y) & 7;
                int d2 = (x - y + 32) & 7;
                if (d1 == 0 || d2 == 0) {
                    tile.setPixel(x, y, 0x26000000);
                } else if (d1 == 1 || d2 == 1) {
                    tile.setPixel(x, y, 0x1AFFFFFF);
                }
            }
        }
        knurlShader = new BitmapShader(tile, Shader.TileMode.REPEAT, Shader.TileMode.REPEAT);
        knurlPaint.setShader(knurlShader);
        knurlPaint.setAlpha(185);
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
        radius = Math.min(w, h) * 0.40f;
        iconPaint.setStrokeWidth(Math.max(4f, radius * 0.11f));
        ringPaint.setStrokeWidth(Math.max(2.5f, radius * 0.065f));
        tickPaint.setStrokeWidth(Math.max(2f, radius * 0.045f));

        float r = Math.max(8f, radius);
        bezelGrad = new RadialGradient(cx - r * 0.25f, cy - r * 0.28f, r * 1.35f,
                new int[]{0xFF6E8BA6, 0xFF1F2D3D, 0xFF0A111A},
                new float[]{0f, 0.55f, 1f}, Shader.TileMode.CLAMP);
        idleGrad = new RadialGradient(cx - r * 0.26f, cy - r * 0.30f, r * 1.25f,
                new int[]{0xFFFFE57F, 0xFFFFA726, 0xFFCC5E00},
                new float[]{0f, 0.55f, 1f}, Shader.TileMode.CLAMP);
        fireGrad = new RadialGradient(cx - r * 0.20f, cy - r * 0.25f, r * 1.2f,
                new int[]{0xFFFF8A65, 0xFFE53935, 0xFF8E0000},
                new float[]{0f, 0.55f, 1f}, Shader.TileMode.CLAMP);
        scopeIdleGrad = new RadialGradient(cx - r * 0.26f, cy - r * 0.30f, r * 1.25f,
                new int[]{0xFFFFD180, 0xFFFF9100, 0xFF9E4400},
                new float[]{0f, 0.55f, 1f}, Shader.TileMode.CLAMP);
        scopeActiveGrad = new RadialGradient(cx - r * 0.22f, cy - r * 0.25f, r * 1.2f,
                new int[]{0xFF80F0FF, 0xFF00B8E6, 0xFF005C7A},
                new float[]{0f, 0.55f, 1f}, Shader.TileMode.CLAMP);

        shaderMatrix.setTranslate(cx, cy);
        knurlShader.setLocalMatrix(shaderMatrix);
    }

    @Override
    protected void onDraw(Canvas canvas) {
        boolean activeVisual = pressed || (tapToggleMode && toggleState && !releaseToFireMode);

        // Ambient drop shadow & energized halo
        if (activeVisual) {
            glowPaint.setColor(releaseToFireMode ? 0x6600D4FF : 0x66FF3B30);
            canvas.drawCircle(cx, cy, radius * 1.18f, glowPaint);
        }
        canvas.drawCircle(cx, cy + radius * 0.07f, radius * 1.07f, shadowPaint);

        // Outer machined metallic bezel ring
        bezelPaint.setShader(bezelGrad);
        canvas.drawCircle(cx, cy, radius * 1.05f, bezelPaint);

        // Engraved radial ticks around bezel
        for (int i = 0; i < 12; i++) {
            double ang = Math.toRadians(i * 30.0);
            float innerT = radius * (i % 3 == 0 ? 0.90f : 0.95f);
            float outerT = radius * 1.03f;
            float ca = (float) Math.cos(ang), sa = (float) Math.sin(ang);
            canvas.drawLine(cx + ca * innerT, cy + sa * innerT, cx + ca * outerT, cy + sa * outerT, tickPaint);
        }

        // Main circular trigger face (fixed position — no joystick drift!)
        float drawR = activeVisual ? radius * 0.86f : radius * 0.91f;
        if (releaseToFireMode) {
            fillPaint.setShader(activeVisual ? scopeActiveGrad : scopeIdleGrad);
        } else {
            fillPaint.setShader(activeVisual ? fireGrad : idleGrad);
        }
        canvas.drawCircle(cx, cy, drawR, fillPaint);

        // Diamond-knurl grip texture overlay
        canvas.drawCircle(cx, cy, drawR * 0.96f, knurlPaint);

        // Glossy top-left glass specular crescent
        specOval.set(cx - drawR * 0.68f, cy - drawR * 0.84f, cx + drawR * 0.68f, cy - drawR * 0.08f);
        specPaint.setColor(activeVisual ? 0x44FFFFFF : 0x5AFFFFFF);
        canvas.drawOval(specOval, specPaint);

        // Crisp bevel rings
        ringPaint.setColor(activeVisual ? 0xFFFFFFFF : 0xEEFFF2C2);
        canvas.drawCircle(cx, cy, drawR, ringPaint);
        ringPaint.setColor(0x44000000);
        canvas.drawCircle(cx, cy, drawR * 0.88f, ringPaint);

        int ink = activeVisual ? 0xFFFFFFFF : 0xFF10161F;
        iconPaint.setColor(ink);
        iconFillPaint.setColor(ink);

        if (releaseToFireMode) {
            float sr = drawR * 0.44f;
            float tick = drawR * 0.62f;
            canvas.drawCircle(cx, cy + 2f, sr, iconShadowPaint);
            canvas.drawCircle(cx, cy, sr, iconPaint);
            canvas.drawLine(cx - tick, cy, cx - sr * 0.35f, cy, iconPaint);
            canvas.drawLine(cx + sr * 0.35f, cy, cx + tick, cy, iconPaint);
            canvas.drawLine(cx, cy - tick, cx, cy - sr * 0.35f, iconPaint);
            canvas.drawLine(cx, cy + sr * 0.35f, cx, cy + tick, iconPaint);
            canvas.drawCircle(cx, cy, drawR * 0.08f, iconFillPaint);
        } else {
            float s = drawR * 0.48f;
            bulletPath.reset();
            bulletPath.moveTo(cx - s * 0.32f, cy + s * 0.72f);
            bulletPath.lineTo(cx + s * 0.32f, cy + s * 0.72f);
            bulletPath.lineTo(cx + s * 0.32f, cy - s * 0.15f);
            bulletPath.quadTo(cx + s * 0.25f, cy - s * 0.75f, cx, cy - s * 0.92f);
            bulletPath.quadTo(cx - s * 0.25f, cy - s * 0.75f, cx - s * 0.32f, cy - s * 0.15f);
            bulletPath.close();

            canvas.save();
            canvas.translate(0f, 2.5f);
            canvas.drawPath(bulletPath, iconShadowPaint);
            canvas.restore();
            canvas.drawPath(bulletPath, iconFillPaint);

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
                            if (!wasCancelled) listener.onReleaseShot();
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
