package com.tap.fps.controls;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.util.AttributeSet;
import android.view.MotionEvent;
import android.view.View;

public class VirtualJoystickView extends View {
    public interface Listener {
        void onMove(float x, float y);
    }

    private final Paint ringPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint fillPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint thumbPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint thumbStroke = new Paint(Paint.ANTI_ALIAS_FLAG);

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
        ringPaint.setStyle(Paint.Style.STROKE);
        ringPaint.setStrokeWidth(4f);
        ringPaint.setColor(0x9900D4FF);

        fillPaint.setStyle(Paint.Style.FILL);
        fillPaint.setColor(0x380B131D);

        thumbPaint.setStyle(Paint.Style.FILL);
        thumbPaint.setColor(0xCCFFB300);

        thumbStroke.setStyle(Paint.Style.STROKE);
        thumbStroke.setStrokeWidth(3f);
        thumbStroke.setColor(0xFFFFFFFF);
    }

    public void setListener(Listener listener) {
        this.listener = listener;
    }

    @Override
    protected void onSizeChanged(int w, int h, int oldw, int oldh) {
        baseX = w * 0.5f;
        baseY = h * 0.5f;
        radius = Math.min(w, h) * 0.36f;
        knobX = baseX;
        knobY = baseY;
    }

    @Override
    protected void onDraw(Canvas canvas) {
        canvas.drawCircle(baseX, baseY, radius, fillPaint);
        canvas.drawCircle(baseX, baseY, radius, ringPaint);
        canvas.drawCircle(baseX, baseY, radius * 0.35f, ringPaint);
        canvas.drawCircle(knobX, knobY, radius * 0.38f, thumbPaint);
        canvas.drawCircle(knobX, knobY, radius * 0.38f, thumbStroke);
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
                    if (idx >= 0) {
                        updateKnob(event.getX(idx), event.getY(idx));
                    }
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
            float ny = -dy / radius; // up is forward (+1)
            if (Math.abs(nx) < 0.08f) nx = 0f;
            if (Math.abs(ny) < 0.08f) ny = 0f;
            listener.onMove(nx, ny);
        }
    }
}
