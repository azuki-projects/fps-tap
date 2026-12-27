package com.tap.fps.ui;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.util.AttributeSet;
import android.view.View;
import com.tap.fps.game.GameHudSnapshot;
import java.util.List;

public class HudOverlayView extends View {
    private final Paint linePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint textPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint fillPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF arcRect = new RectF();
    private final Path scopeMaskPath = new Path();

    private GameHudSnapshot snapshot;
    private List<GameHudSnapshot.ScreenMarker> screenMarkers;
    private boolean showHitIndicators = true;
    private boolean showPerfStats = false;

    public HudOverlayView(Context context) { super(context); init(); }
    public HudOverlayView(Context context, AttributeSet attrs) { super(context, attrs); init(); }

    private void init() {
        linePaint.setStrokeCap(Paint.Cap.ROUND);
        textPaint.setFakeBoldText(true);
    }

    public void updateSnapshot(GameHudSnapshot snap, boolean hitInd, boolean showPerf) {
        this.snapshot = snap;
        this.showHitIndicators = hitInd;
        this.showPerfStats = showPerf;
        postInvalidateOnAnimation();
    }

    public void setScreenMarkers(List<GameHudSnapshot.ScreenMarker> markers) {
        this.screenMarkers = markers;
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        if (snapshot == null) return;
        float w = getWidth();
        float h = getHeight();
        float cx = w * 0.5f;
        float cy = h * 0.5f;
        float dp = getResources().getDisplayMetrics().density;

        // 1. Floating projected objective markers
        if (screenMarkers != null) {
            for (GameHudSnapshot.ScreenMarker m : screenMarkers) {
                float sx = Math.max(40f * dp, Math.min(w - 40f * dp, m.screenX));
                float sy = Math.max(54f * dp, Math.min(h - 90f * dp, m.screenY));
                fillPaint.setColor(m.color);
                fillPaint.setAlpha(210);
                canvas.drawCircle(sx, sy, 12f * dp, fillPaint);
                linePaint.setStyle(Paint.Style.STROKE);
                linePaint.setColor(0xFFFFFFFF);
                linePaint.setStrokeWidth(1.5f * dp);
                canvas.drawCircle(sx, sy, 12f * dp, linePaint);

                textPaint.setTextAlign(Paint.Align.CENTER);
                textPaint.setColor(0xFF0B0F14);
                textPaint.setTextSize(10f * dp);
                canvas.drawText(m.label, sx, sy + 3.5f * dp, textPaint);

                textPaint.setColor(0xFFFFFFFF);
                textPaint.setTextSize(9f * dp);
                canvas.drawText(Math.round(m.distMeters) + "m", sx, sy + 24f * dp, textPaint);
            }
        }

        // 2. Big Sniper Scope Overlay OR Dynamic Hip/ADS Crosshair
        if (snapshot.alive && !snapshot.matchEnded) {
            if (snapshot.sniperScoped) {
                float scopeR = Math.min(w, h) * 0.44f;

                // Matte black outer mask around the huge circular lens
                scopeMaskPath.reset();
                scopeMaskPath.setFillType(Path.FillType.EVEN_ODD);
                scopeMaskPath.addRect(0f, 0f, w, h, Path.Direction.CW);
                scopeMaskPath.addCircle(cx, cy, scopeR, Path.Direction.CW);
                fillPaint.setColor(0xF504060A);
                canvas.drawPath(scopeMaskPath, fillPaint);

                // Subtle lens tint vignette rim
                linePaint.setStyle(Paint.Style.STROKE);
                linePaint.setStrokeWidth(16f * dp);
                linePaint.setColor(0x55000000);
                canvas.drawCircle(cx, cy, scopeR - 8f * dp, linePaint);

                // Fine precision black reticle + range stadia
                linePaint.setStrokeWidth(1.8f * dp);
                linePaint.setColor(0xDD0A0E14);
                canvas.drawLine(cx - scopeR, cy, cx + scopeR, cy, linePaint);
                canvas.drawLine(cx, cy - scopeR, cx, cy + scopeR, linePaint);

                // Thick outer tactical stadia bars
                linePaint.setStrokeWidth(4.5f * dp);
                float innerBar = scopeR * 0.56f;
                canvas.drawLine(cx - scopeR, cy, cx - innerBar, cy, linePaint);
                canvas.drawLine(cx + innerBar, cy, cx + scopeR, cy, linePaint);
                canvas.drawLine(cx, cy + innerBar, cx, cy + scopeR, linePaint);

                // Mil-dot range ticks
                linePaint.setStrokeWidth(1.6f * dp);
                for (int i = 1; i <= 4; i++) {
                    float off = scopeR * (0.11f * i);
                    float tick = (i % 2 == 0) ? 7f * dp : 4f * dp;
                    canvas.drawLine(cx - tick, cy + off, cx + tick, cy + off, linePaint);
                    canvas.drawLine(cx - off, cy - tick * 0.6f, cx - off, cy + tick * 0.6f, linePaint);
                    canvas.drawLine(cx + off, cy - tick * 0.6f, cx + off, cy + tick * 0.6f, linePaint);
                }

                // Illuminated center aim dot (red when auto-aim locked!)
                fillPaint.setColor(snapshot.aimAssistLocked ? 0xFFFF1E42 : 0xFFFFB300);
                canvas.drawCircle(cx, cy, snapshot.aimAssistLocked ? 4.2f * dp : 3.0f * dp, fillPaint);
                if (snapshot.aimAssistLocked) {
                    linePaint.setStrokeWidth(1.6f * dp);
                    linePaint.setColor(0xCCFF3B5C);
                    canvas.drawCircle(cx, cy, 11f * dp, linePaint);
                }

                // Metallic outer bezel ring
                linePaint.setStrokeWidth(4f * dp);
                linePaint.setColor(0xCC243040);
                canvas.drawCircle(cx, cy, scopeR, linePaint);
                linePaint.setStrokeWidth(1.2f * dp);
                linePaint.setColor(0x6600D4FF);
                canvas.drawCircle(cx, cy, scopeR + 2.5f * dp, linePaint);

                // Magnification badge inside bottom of scope
                textPaint.setTextAlign(Paint.Align.CENTER);
                textPaint.setTextSize(11f * dp);
                textPaint.setColor(0xCC00D4FF);
                canvas.drawText("8x  •  RELEASE TO FIRE", cx, cy + scopeR - 22f * dp, textPaint);
            } else {
                float gap = snapshot.crosshairSpreadPx * dp * 0.65f;
                float len = 8f * dp;
                linePaint.setStyle(Paint.Style.STROKE);
                linePaint.setStrokeWidth(snapshot.aimAssistLocked ? 2.4f * dp : 2f * dp);
                int chCol = snapshot.aimAssistLocked
                        ? 0xFFFF5252
                        : (snapshot.aiming ? 0xEE00D4FF : 0xEEFFFFFF);
                linePaint.setColor(chCol);
                canvas.drawLine(cx - gap - len, cy, cx - gap, cy, linePaint);
                canvas.drawLine(cx + gap, cy, cx + gap + len, cy, linePaint);
                canvas.drawLine(cx, cy - gap - len, cx, cy - gap, linePaint);
                canvas.drawLine(cx, cy + gap, cx, cy + gap + len, linePaint);
                if (snapshot.aimAssistLocked) {
                    linePaint.setStrokeWidth(1.4f * dp);
                    linePaint.setColor(0x99FF5252);
                    canvas.drawCircle(cx, cy, gap + 3f * dp, linePaint);
                }
                fillPaint.setColor(snapshot.aimAssistLocked ? 0xFFFF2E4C : 0xFFFFB300);
                canvas.drawCircle(cx, cy, 2.4f * dp, fillPaint);
            }
        }

        // 3. Hit Marker
        if (showHitIndicators && snapshot.hitMarkerTimer > 0f) {
            float hm = 14f * dp;
            float hmIn = 5f * dp;
            linePaint.setStrokeWidth(2.6f * dp);
            linePaint.setColor(snapshot.hitMarkerHeadshot ? 0xFFFF3B5C : 0xFFFFFFFF);
            canvas.drawLine(cx - hm, cy - hm, cx - hmIn, cy - hmIn, linePaint);
            canvas.drawLine(cx + hm, cy - hm, cx + hmIn, cy - hmIn, linePaint);
            canvas.drawLine(cx - hm, cy + hm, cx - hmIn, cy + hmIn, linePaint);
            canvas.drawLine(cx + hm, cy + hm, cx + hmIn, cy + hmIn, linePaint);
        }

        // 4. Directional Damage Arc
        if (showHitIndicators && snapshot.damageDirTimer > 0f) {
            float rad = 64f * dp;
            arcRect.set(cx - rad, cy - rad, cx + rad, cy + rad);
            linePaint.setStyle(Paint.Style.STROKE);
            linePaint.setStrokeWidth(6f * dp);
            linePaint.setColor(0xCCFF3B5C);
            float deg = (float) Math.toDegrees(snapshot.damageDirAngleRad) - 90f;
            canvas.drawArc(arcRect, deg - 22f, 44f, false, linePaint);
        }

        // 5. Tactical Rotating Radar Minimap (top-left)
        float radarR = 46f * dp;
        float rcx = 16f * dp + radarR;
        float rcy = 14f * dp + radarR;
        fillPaint.setColor(0xB80E1620);
        canvas.drawCircle(rcx, rcy, radarR, fillPaint);
        linePaint.setStyle(Paint.Style.STROKE);
        linePaint.setStrokeWidth(1.5f * dp);
        linePaint.setColor(0x8800D4FF);
        canvas.drawCircle(rcx, rcy, radarR, linePaint);
        linePaint.setColor(0x33FFFFFF);
        canvas.drawCircle(rcx, rcy, radarR * 0.5f, linePaint);

        double yawRad = Math.toRadians(snapshot.playerYawDeg);
        float cosY = (float) Math.cos(yawRad);
        float sinY = (float) Math.sin(yawRad);
        float worldToRadar = radarR / 44f;

        for (GameHudSnapshot.RadarBlip b : snapshot.radarBlips) {
            // Rotate relative coords so player facing (+Z) points UP on radar
            float rx = -b.relX * cosY + b.relZ * sinY;
            float ry = -(b.relX * sinY + b.relZ * cosY);
            float bx = rx * worldToRadar;
            float by = ry * worldToRadar;
            float dist = (float) Math.sqrt(bx * bx + by * by);
            if (dist > radarR - 5f * dp) {
                bx = (bx / dist) * (radarR - 5f * dp);
                by = (by / dist) * (radarR - 5f * dp);
            }
            fillPaint.setColor(b.color);
            canvas.drawCircle(rcx + bx, rcy + by, (b.isObjective ? 4.5f : 3.2f) * dp, fillPaint);
        }
        fillPaint.setColor(0xFFFFFFFF);
        canvas.drawCircle(rcx, rcy, 3.6f * dp, fillPaint);

        // 6. Kill Feed (top-left below radar)
        textPaint.setTextAlign(Paint.Align.LEFT);
        textPaint.setTextSize(10.5f * dp);
        float ky = rcy + radarR + 18f * dp;
        for (int i = 0; i < Math.min(4, snapshot.killFeed.size()); i++) {
            String line = snapshot.killFeed.get(i);
            fillPaint.setColor(0x990D151F);
            float tw = textPaint.measureText(line) + 14f * dp;
            canvas.drawRoundRect(14f * dp, ky - 11f * dp, 14f * dp + tw, ky + 5f * dp, 4f * dp, 4f * dp, fillPaint);
            textPaint.setColor(0xFFF2F5F8);
            canvas.drawText(line, 21f * dp, ky, textPaint);
            ky += 18f * dp;
        }

        // 7. Match Status Banner
        if (snapshot.statusBanner != null && !snapshot.statusBanner.isEmpty()) {
            textPaint.setTextAlign(Paint.Align.CENTER);
            textPaint.setTextSize(16f * dp);
            float bw = textPaint.measureText(snapshot.statusBanner) + 32f * dp;
            float by = 64f * dp;
            fillPaint.setColor(0xCC111A24);
            canvas.drawRoundRect(cx - bw * 0.5f, by - 16f * dp, cx + bw * 0.5f, by + 10f * dp, 6f * dp, 6f * dp, fillPaint);
            textPaint.setColor(0xFFFFB300);
            canvas.drawText(snapshot.statusBanner, cx, by + 2f * dp, textPaint);
        }

        // 8. Tutorial Prompt Banner
        if (snapshot.tutorialPrompt != null && !snapshot.tutorialPrompt.isEmpty()) {
            textPaint.setTextAlign(Paint.Align.CENTER);
            textPaint.setTextSize(13f * dp);
            float tw = textPaint.measureText(snapshot.tutorialPrompt) + 28f * dp;
            float ty = h - 78f * dp;
            fillPaint.setColor(0xD90E2233);
            canvas.drawRoundRect(cx - tw * 0.5f, ty - 14f * dp, cx + tw * 0.5f, ty + 8f * dp, 6f * dp, 6f * dp, fillPaint);
            textPaint.setColor(0xFF00D4FF);
            canvas.drawText(snapshot.tutorialPrompt, cx, ty + 1f * dp, textPaint);
        }

        // 9. Performance Diagnostics Readout
        if (showPerfStats && snapshot.perfStats != null && !snapshot.perfStats.isEmpty()) {
            textPaint.setTextAlign(Paint.Align.RIGHT);
            textPaint.setTextSize(10f * dp);
            textPaint.setColor(0xCC2ECC71);
            canvas.drawText(snapshot.perfStats, w - 16f * dp, 74f * dp, textPaint);
        }
    }
}
