package com.tap.fps.controls;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapShader;
import android.graphics.Canvas;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.RadialGradient;
import android.graphics.RectF;
import android.graphics.Shader;
import android.util.AttributeSet;
import android.view.MotionEvent;
import android.view.View;

/**
 * Virtual movement joystick with procedural carbon-weave base texture,
 * metallic compass ticks, and diamond-knurled thumb cap.
 */
public class VirtualJoystickView extends View {
    public interface Listener {
        void onMove(float x, float y);
    }

    private final Paint shadowPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint ringPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint tickPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint fillPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint patternPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint thumbPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint thumbSpecPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint thumbStroke = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF specOval = new RectF();
    private final Matrix knobMatrix = new Matrix();

    private Shader baseGrad;
    private Shader thumbIdleGrad;
    private Shader thumbActiveGrad;
    private BitmapShader carbonShader;

    private Listener listener;
    private float baseX, baseY, radius;
    private float knobX, knobY;
    private boolean dragging = false;
    private int activePointerId = -1;

    public VirtualJoystickView(Context context) {
        super(context);
        init();
    }

    public VirtualJoystickView(Context context, AttributeSet attrs) {
        super(context, attrs);
        init();
    }

    private void init() {
        shadowPaint.setStyle(Paint.Style.FILL);
        shadowPaint.setColor(0x55000000);

        ringPaint.setStyle(Paint.Style.STROKE);
        ringPaint.setStrokeWidth(3.5f);
        ringPaint.setColor(0xCC00D4FF);

        tickPaint.setStyle(Paint.Style.STROKE);
        tickPaint.setStrokeCap(Paint.Cap.ROUND);
        tickPaint.setStrokeWidth(3f);
        tickPaint.setColor(0x9980E8FF);

        fillPaint.setStyle(Paint.Style.FILL);
        thumbPaint.setStyle(Paint.Style.FILL);

        thumbSpecPaint.setStyle(Paint.Style.FILL);
        thumbSpecPaint.setColor(0x55FFFFFF);

        thumbStroke.setStyle(Paint.Style.STROKE);
        thumbStroke.setStrokeWidth(3f);
        thumbStroke.setColor(0xFFFFFFFF);

        // Procedural 2x2 twill carbon-fiber weave for base pad
        Bitmap tile = Bitmap.createBitmap(12, 12, Bitmap.Config.ARGB_8888);
        for (int y = 0; y < 12; y++) {
            for (int x = 0; x < 12; x++) {
                int tx = (x / 3) + (y / 3);
                int ty = y / 3;
                boolean light = ((tx + (ty & 1)) & 1) == 0;
                tile.setPixel(x, y, light ? 0x1AFFFFFF : 0x22000000);
            }
        }
        carbonShader = new BitmapShader(tile, Shader.TileMode.REPEAT, Shader.TileMode.REPEAT);
        patternPaint.setShader(carbonShader);
    }

    public void setListener(Listener listener) {
        this.listener = listener;
    }

    @Override
    protected void onSizeChanged(int w, int h, int oldw, int oldh) {
        baseX = w * 0.5f;
        baseY = h * 0.5f;
        radius = Math.min(w, h) * 0.37f;
        knobX = baseX;
        knobY = baseY;

        float r = Math.max(8f, radius);
        baseGrad = new RadialGradient(baseX, baseY, r * 1.15f,
                new int[]{0x661C2E40, 0x880D1621, 0xAA060B12},
                new float[]{0f, 0.72f, 1f}, Shader.TileMode.CLAMP);

        float tr = r * 0.38f;
        thumbIdleGrad = new RadialGradient(-tr * 0.25f, -tr * 0.30f, tr * 1.3f,
                new int[]{0xEEFFE082, 0xEEFFB300, 0xEEB86200},
                new float[]{0f, 0.55f, 1f}, Shader.TileMode.CLAMP);
        thumbActiveGrad = new RadialGradient(-tr * 0.25f, -tr * 0.30f, tr * 1.3f,
                new int[]{0xFFFFFFFF, 0xFF00D4FF, 0xFF006B8F},
                new float[]{0f, 0.55f, 1f}, Shader.TileMode.CLAMP);
    }

    @Override
    protected void onDraw(Canvas canvas) {
        // Textured carbon-fiber circular pad
        fillPaint.setShader(baseGrad);
        canvas.drawCircle(baseX, baseY, radius * 1.04f, shadowPaint);
        canvas.drawCircle(baseX, baseY, radius, fillPaint);
        canvas.drawCircle(baseX, baseY, radius * 0.96f, patternPaint);

        // Bevel rim + inner guide ring
        ringPaint.setColor(dragging ? 0xEE00E5FF : 0xAA00D4FF);
        canvas.drawCircle(baseX, baseY, radius, ringPaint);
        ringPaint.setColor(0x5580E8FF);
        canvas.drawCircle(baseX, baseY, radius * 0.42f, ringPaint);

        // N/E/S/W directional notches
        for (int i = 0; i < 8; i++) {
            double ang = Math.toRadians(i * 45.0);
            float inR = radius * (i % 2 == 0 ? 0.78f : 0.88f);
            float outR = radius * 0.98f;
            float ca = (float) Math.cos(ang), sa = (float) Math.sin(ang);
            canvas.drawLine(baseX + ca * inR, baseY + sa * inR, baseX + ca * outR, baseY + sa * outR, tickPaint);
        }

        // Knurled metallic thumb cap
        float tr = radius * 0.38f;
        canvas.drawCircle(knobX, knobY + tr * 0.14f, tr * 1.08f, shadowPaint);
        canvas.save();
        canvas.translate(knobX, knobY);
        knobMatrix.setTranslate(0f, 0f);
        thumbPaint.setShader(dragging ? thumbActiveGrad : thumbIdleGrad);
        canvas.drawCircle(0f, 0f, tr, thumbPaint);
        canvas.drawCircle(0f, 0f, tr * 0.94f, patternPaint);
        specOval.set(-tr * 0.60f, -tr * 0.76f, tr * 0.60f, -tr * 0.08f);
        canvas.drawOval(specOval, thumbSpecPaint);
        thumbStroke.setColor(dragging ? 0xFFFFFFFF : 0xEEFFF3C4);
        canvas.drawCircle(0f, 0f, tr, thumbStroke);
        canvas.restore();
    }

    @Override
    public boolean onTouchEvent(MotionEvent event) {
        int action = event.getActionMasked();
        switch (action) {
            case MotionEvent.ACTION_DOWN:
            case MotionEvent.ACTION_POINTER_DOWN: {
                if (!dragging) {
                    int idx = event.getActionIndex();
                    activePointerId = event.getPointerId(idx);
                    dragging = true;
                    updateKnob(event.getX(idx), event.getY(idx));
                    return true;
                }
                break;
            }
            case MotionEvent.ACTION_MOVE: {
                if (dragging) {
                    int idx = event.findPointerIndex(activePointerId);
                    if (idx >= 0) updateKnob(event.getX(idx), event.getY(idx));
                    return true;
                }
                break;
            }
            case MotionEvent.ACTION_UP:
            case MotionEvent.ACTION_POINTER_UP:
            case MotionEvent.ACTION_CANCEL: {
                int idx = event.getActionIndex();
                if (action == MotionEvent.ACTION_CANCEL || event.getPointerId(idx) == activePointerId) {
                    dragging = false;
                    activePointerId = -1;
                    knobX = baseX;
                    knobY = baseY;
                    invalidate();
                    if (listener != null) listener.onMove(0f, 0f);
                    return true;
                }
                break;
            }
        }
        return super.onTouchEvent(event);
    }

    private void updateKnob(float tx, float ty) {
        float dx = tx - baseX;
        float dy = ty - baseY;
        float dist = (float) Math.sqrt(dx * dx + dy * dy);
        if (dist > radius && radius > 0f) {
            dx = (dx / dist) * radius;
            dy = (dy / dist) * radius;
        }
        knobX = baseX + dx;
        knobY = baseY + dy;
        invalidate();
        if (listener != null && radius > 0f) {
            float nx = dx / radius;
            float ny = -dy / radius;
            if (Math.abs(nx) < 0.08f) nx = 0f;
            if (Math.abs(ny) < 0.08f) ny = 0f;
            listener.onMove(nx, ny);
        }
    }
}
