package com.tap.fps.ui;

import android.content.Context;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.SeekBar;
import android.widget.TextView;
import com.example.R;
import com.tap.fps.save.GameSettings;
import java.util.HashMap;
import java.util.Map;

/**
 * Interactive drag-and-resize HUD button customizer overlay.
 * Lets players drag every control freely across the screen, resize individual
 * buttons, tune opacity, reset to defaults, and save directly into GameSettings.
 */
public class HudLayoutEditorOverlay {
    public interface Callbacks {
        void onLayoutSaved();
        void onClosed();
    }

    private static class HandleDef {
        final String key;
        final String label;
        final int sizeDp;
        final int iconRes;
        final boolean leftAnchor;
        final int marginStartOrEndDp;
        final int marginBottomDp;
        final boolean fromTop;
        final int marginTopDp;

        HandleDef(String key, String label, int sizeDp, int iconRes,
                  boolean leftAnchor, int marginStartOrEndDp, int marginBottomDp,
                  boolean fromTop, int marginTopDp) {
            this.key = key;
            this.label = label;
            this.sizeDp = sizeDp;
            this.iconRes = iconRes;
            this.leftAnchor = leftAnchor;
            this.marginStartOrEndDp = marginStartOrEndDp;
            this.marginBottomDp = marginBottomDp;
            this.fromTop = fromTop;
            this.marginTopDp = marginTopDp;
        }
    }

    private final Context ctx;
    private final FrameLayout container;
    private final GameSettings settings;
    private final Callbacks callbacks;

    private final Map<String, View> handleViews = new HashMap<>();
    private final Map<String, float[]> workingOffsets = new HashMap<>();
    private String selectedKey = "fire";
    private TextView txtSelected;
    private SeekBar sizeSeek;
    private TextView txtSizeVal;
    private SeekBar opacitySeek;
    private TextView txtOpacityVal;
    private float workingOpacity;

    private static final HandleDef[] HANDLES = {
            new HandleDef("move", "MOVE STICK", 140, 0, true, 24, 24, false, 0),
            new HandleDef("fire", "FIRE / SWIPE", 112, 0, false, 20, 32, false, 0),
            new HandleDef("aim", "AIM / ADS", 58, R.drawable.ic_hud_aim, false, 152, 106, false, 0),
            new HandleDef("reload", "RELOAD", 56, R.drawable.ic_hud_reload, false, 154, 28, false, 0),
            new HandleDef("jump", "JUMP", 54, R.drawable.ic_hud_jump, false, 22, 177, false, 0),
            new HandleDef("sprint", "SPRINT", 50, R.drawable.ic_hud_sprint, false, 92, 175, false, 0),
            new HandleDef("crouch", "CROUCH", 50, R.drawable.ic_hud_crouch, false, 234, 28, false, 0),
            new HandleDef("switch", "SWITCH", 48, R.drawable.ic_hud_switch, false, 236, 92, false, 0),
            new HandleDef("equip", "TACTICAL", 52, R.drawable.ic_hud_tac, false, 234, 157, false, 0)
    };

    public HudLayoutEditorOverlay(Context ctx, FrameLayout container, GameSettings settings, Callbacks callbacks) {
        this.ctx = ctx;
        this.container = container;
        this.settings = settings;
        this.callbacks = callbacks;
        this.workingOpacity = settings.buttonOpacity;
        for (HandleDef h : HANDLES) {
            workingOffsets.put(h.key, settings.getControlLayout(h.key));
        }
    }

    public void show() {
        container.removeAllViews();
        float dp = ctx.getResources().getDisplayMetrics().density;

        FrameLayout root = new FrameLayout(ctx);
        root.setBackgroundColor(0x99080C12);
        root.setClipChildren(false);
        root.setClipToPadding(false);

        // Build draggable handles matching real HUD positions
        for (HandleDef def : HANDLES) {
            View hv = createHandle(def, dp);
            handleViews.put(def.key, hv);
            FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(
                    Math.round(def.sizeDp * dp), Math.round(def.sizeDp * dp));
            boolean anchorLeft = settings.leftHanded ? !def.leftAnchor : def.leftAnchor;
            lp.gravity = Gravity.BOTTOM | (anchorLeft ? Gravity.START : Gravity.END);
            if (anchorLeft) lp.leftMargin = Math.round(def.marginStartOrEndDp * dp);
            else lp.rightMargin = Math.round(def.marginStartOrEndDp * dp);
            lp.bottomMargin = Math.round(def.marginBottomDp * dp);

            float[] state = workingOffsets.get(def.key);
            if (state != null) {
                hv.setTranslationX(state[0] * dp);
                hv.setTranslationY(state[1] * dp);
                hv.setScaleX(state[2]);
                hv.setScaleY(state[2]);
            }
            hv.setAlpha(workingOpacity);
            root.addView(hv, lp);
        }

        // Compact floating editor toolbar along top edge
        LinearLayout bar = new LinearLayout(ctx);
        bar.setOrientation(LinearLayout.VERTICAL);
        bar.setBackgroundResource(R.drawable.bg_panel);
        bar.setPadding(MenuUiHelper.dp(ctx, 12), MenuUiHelper.dp(ctx, 8), MenuUiHelper.dp(ctx, 12), MenuUiHelper.dp(ctx, 8));

        LinearLayout topRow = new LinearLayout(ctx);
        topRow.setOrientation(LinearLayout.HORIZONTAL);
        topRow.setGravity(Gravity.CENTER_VERTICAL);

        txtSelected = MenuUiHelper.label(ctx, "DRAG ANY BUTTON  •  Selected: FIRE", R.color.accent_amber, 12, true);
        topRow.addView(txtSelected, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        Button btnReset = MenuUiHelper.secondaryButton(ctx, "RESET", () -> {
            for (HandleDef h : HANDLES) {
                workingOffsets.put(h.key, new float[]{0f, 0f, 1f});
                View v = handleViews.get(h.key);
                if (v != null) {
                    v.setTranslationX(0f);
                    v.setTranslationY(0f);
                    v.setScaleX(1f);
                    v.setScaleY(1f);
                }
            }
            workingOpacity = 0.88f;
            updateHandleAlphas();
            refreshSelectionUi();
        });
        LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, MenuUiHelper.dp(ctx, 48));
        rlp.rightMargin = MenuUiHelper.dp(ctx, 6);
        topRow.addView(btnReset, rlp);

        Button btnSave = MenuUiHelper.primaryButton(ctx, "SAVE & DONE", () -> {
            for (Map.Entry<String, float[]> e : workingOffsets.entrySet()) {
                float[] st = e.getValue();
                settings.setControlLayout(e.getKey(), st[0], st[1], st[2]);
            }
            settings.buttonOpacity = workingOpacity;
            callbacks.onLayoutSaved();
            callbacks.onClosed();
        });
        topRow.addView(btnSave, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, MenuUiHelper.dp(ctx, 48)));
        bar.addView(topRow);

        // Size & Opacity sliders row
        LinearLayout sliderRow = new LinearLayout(ctx);
        sliderRow.setOrientation(LinearLayout.HORIZONTAL);
        sliderRow.setGravity(Gravity.CENTER_VERTICAL);
        sliderRow.setPadding(0, MenuUiHelper.dp(ctx, 4), 0, 0);

        sliderRow.addView(MenuUiHelper.label(ctx, "SIZE", R.color.accent_cyan, 11, true));
        sizeSeek = new SeekBar(ctx);
        sizeSeek.setMax(100); // maps 60..160%
        sliderRow.addView(sizeSeek, new LinearLayout.LayoutParams(0, MenuUiHelper.dp(ctx, 36), 1f));
        txtSizeVal = MenuUiHelper.label(ctx, "100%", R.color.text_primary, 11, true);
        txtSizeVal.setPadding(MenuUiHelper.dp(ctx, 4), 0, MenuUiHelper.dp(ctx, 14), 0);
        sliderRow.addView(txtSizeVal);

        sliderRow.addView(MenuUiHelper.label(ctx, "OPACITY", R.color.accent_cyan, 11, true));
        opacitySeek = new SeekBar(ctx);
        opacitySeek.setMax(65); // maps 35..100%
        opacitySeek.setProgress(Math.max(0, Math.min(65, Math.round(workingOpacity * 100f) - 35)));
        sliderRow.addView(opacitySeek, new LinearLayout.LayoutParams(0, MenuUiHelper.dp(ctx, 36), 1f));
        txtOpacityVal = MenuUiHelper.label(ctx, Math.round(workingOpacity * 100f) + "%", R.color.text_primary, 11, true);
        txtOpacityVal.setPadding(MenuUiHelper.dp(ctx, 4), 0, 0, 0);
        sliderRow.addView(txtOpacityVal);
        bar.addView(sliderRow);

        sizeSeek.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(SeekBar sb, int progress, boolean fromUser) {
                if (!fromUser) return;
                float scale = (60 + progress) / 100f;
                float[] st = workingOffsets.get(selectedKey);
                if (st != null) {
                    st[2] = scale;
                    View v = handleViews.get(selectedKey);
                    if (v != null) {
                        v.setScaleX(scale);
                        v.setScaleY(scale);
                    }
                }
                txtSizeVal.setText((60 + progress) + "%");
            }
            @Override public void onStartTrackingTouch(SeekBar sb) {}
            @Override public void onStopTrackingTouch(SeekBar sb) {}
        });

        opacitySeek.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(SeekBar sb, int progress, boolean fromUser) {
                if (!fromUser) return;
                workingOpacity = (35 + progress) / 100f;
                txtOpacityVal.setText((35 + progress) + "%");
                updateHandleAlphas();
            }
            @Override public void onStartTrackingTouch(SeekBar sb) {}
            @Override public void onStopTrackingTouch(SeekBar sb) {}
        });

        FrameLayout.LayoutParams blp = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.TOP | Gravity.CENTER_HORIZONTAL);
        blp.leftMargin = MenuUiHelper.dp(ctx, 16);
        blp.rightMargin = MenuUiHelper.dp(ctx, 16);
        blp.topMargin = MenuUiHelper.dp(ctx, 8);
        root.addView(bar, blp);

        container.addView(root, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        refreshSelectionUi();
    }

    private View createHandle(HandleDef def, float dp) {
        FrameLayout box = new FrameLayout(ctx);
        if (def.iconRes != 0) {
            ImageView iv = new ImageView(ctx);
            iv.setImageResource(def.iconRes);
            iv.setScaleType(ImageView.ScaleType.CENTER_INSIDE);
            int pad = Math.round(11 * dp);
            iv.setPadding(pad, pad, pad, pad);
            box.addView(iv, new FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        } else {
            TextView tv = MenuUiHelper.label(ctx, def.key.equals("fire") ? "FIRE" : "MOVE",
                    R.color.text_primary, 12, true);
            tv.setGravity(Gravity.CENTER);
            box.addView(tv, new FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        }
        applyHandleStyle(box, def.key.equals(selectedKey));

        box.setOnTouchListener(new View.OnTouchListener() {
            private float startRawX, startRawY;
            private float startTx, startTy;

            @Override public boolean onTouch(View v, MotionEvent e) {
                int act = e.getActionMasked();
                if (act == MotionEvent.ACTION_DOWN) {
                    selectedKey = def.key;
                    refreshSelectionUi();
                    startRawX = e.getRawX();
                    startRawY = e.getRawY();
                    startTx = v.getTranslationX();
                    startTy = v.getTranslationY();
                    return true;
                } else if (act == MotionEvent.ACTION_MOVE) {
                    float dx = e.getRawX() - startRawX;
                    float dy = e.getRawY() - startRawY;
                    float newTx = startTx + dx;
                    float newTy = startTy + dy;
                    v.setTranslationX(newTx);
                    v.setTranslationY(newTy);
                    float[] st = workingOffsets.get(def.key);
                    if (st != null) {
                        st[0] = newTx / dp;
                        st[1] = newTy / dp;
                    }
                    return true;
                }
                return true;
            }
        });
        return box;
    }

    private void applyHandleStyle(View v, boolean selected) {
        GradientDrawable bg = new GradientDrawable();
        bg.setShape(GradientDrawable.OVAL);
        bg.setColor(selected ? 0x6600D4FF : 0x55223040);
        bg.setStroke(MenuUiHelper.dp(ctx, selected ? 3 : 2),
                selected ? Color.parseColor("#FFFFB300") : Color.parseColor("#FF00D4FF"));
        v.setBackground(bg);
    }

    private void updateHandleAlphas() {
        for (View v : handleViews.values()) {
            v.setAlpha(workingOpacity);
        }
    }

    private void refreshSelectionUi() {
        String label = selectedKey.toUpperCase();
        for (HandleDef h : HANDLES) {
            View v = handleViews.get(h.key);
            if (v != null) applyHandleStyle(v, h.key.equals(selectedKey));
            if (h.key.equals(selectedKey)) label = h.label;
        }
        float[] st = workingOffsets.get(selectedKey);
        int pct = st != null ? Math.round(st[2] * 100f) : 100;
        if (txtSelected != null) {
            txtSelected.setText("DRAG TO MOVE  •  " + label);
        }
        if (sizeSeek != null) {
            sizeSeek.setProgress(Math.max(0, Math.min(100, pct - 60)));
        }
        if (txtSizeVal != null) {
            txtSizeVal.setText(pct + "%");
        }
        if (opacitySeek != null) {
            opacitySeek.setProgress(Math.max(0, Math.min(65, Math.round(workingOpacity * 100f) - 35)));
        }
        if (txtOpacityVal != null) {
            txtOpacityVal.setText(Math.round(workingOpacity * 100f) + "%");
        }
    }
}
