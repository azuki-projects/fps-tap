package com.tap.fps.ui;

import android.content.Context;
import android.graphics.Typeface;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.Switch;
import android.widget.TextView;
import com.example.R;

public final class MenuUiHelper {
    private MenuUiHelper() {}

    public static int dp(Context ctx, int dp) {
        return Math.round(dp * ctx.getResources().getDisplayMetrics().density);
    }

    public static LinearLayout createPanelContainer(Context ctx, String title, Runnable onBack) {
        LinearLayout outer = new LinearLayout(ctx);
        outer.setOrientation(LinearLayout.VERTICAL);
        outer.setBackgroundColor(0xB8090D14);
        outer.setPadding(dp(ctx, 20), dp(ctx, 14), dp(ctx, 20), dp(ctx, 14));

        LinearLayout header = new LinearLayout(ctx);
        header.setOrientation(LinearLayout.HORIZONTAL);
        header.setGravity(Gravity.CENTER_VERTICAL);
        header.setPadding(0, 0, 0, dp(ctx, 10));

        if (onBack != null) {
            Button back = secondaryButton(ctx, "< BACK", onBack);
            LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, dp(ctx, 48));
            blp.rightMargin = dp(ctx, 14);
            header.addView(back, blp);
        }

        TextView tv = new TextView(ctx);
        tv.setText(title);
        tv.setTextColor(ctx.getColor(R.color.accent_amber));
        tv.setTextSize(20);
        tv.setTypeface(null, Typeface.BOLD);
        header.addView(tv);
        outer.addView(header);
        return outer;
    }

    public static ScrollView wrapScroll(Context ctx, View child) {
        ScrollView sv = new ScrollView(ctx);
        sv.addView(child);
        return sv;
    }

    public static Button primaryButton(Context ctx, String text, Runnable onClick) {
        Button b = new Button(ctx);
        b.setText(text);
        b.setAllCaps(true);
        b.setTextColor(0xFF0E151F);
        b.setTextSize(13);
        b.setLetterSpacing(0.05f);
        b.setTypeface(null, Typeface.BOLD);
        b.setBackgroundResource(R.drawable.bg_btn_primary);
        b.setElevation(dp(ctx, 4));
        b.setPadding(dp(ctx, 18), dp(ctx, 8), dp(ctx, 18), dp(ctx, 8));
        b.setMinimumHeight(dp(ctx, 48));
        b.setOnClickListener(v -> { if (onClick != null) onClick.run(); });
        return b;
    }

    public static Button secondaryButton(Context ctx, String text, Runnable onClick) {
        Button b = new Button(ctx);
        b.setText(text);
        b.setAllCaps(true);
        b.setTextColor(ctx.getColor(R.color.text_primary));
        b.setTextSize(12);
        b.setLetterSpacing(0.04f);
        b.setTypeface(null, Typeface.BOLD);
        b.setBackgroundResource(R.drawable.bg_btn_secondary);
        b.setElevation(dp(ctx, 2));
        b.setPadding(dp(ctx, 14), dp(ctx, 8), dp(ctx, 14), dp(ctx, 8));
        b.setMinimumHeight(dp(ctx, 48));
        b.setOnClickListener(v -> { if (onClick != null) onClick.run(); });
        return b;
    }

    public static Button dangerButton(Context ctx, String text, Runnable onClick) {
        Button b = new Button(ctx);
        b.setText(text);
        b.setAllCaps(true);
        b.setTextColor(0xFFFFFFFF);
        b.setTextSize(12);
        b.setLetterSpacing(0.05f);
        b.setTypeface(null, Typeface.BOLD);
        b.setBackgroundResource(R.drawable.bg_btn_danger);
        b.setElevation(dp(ctx, 3));
        b.setPadding(dp(ctx, 14), dp(ctx, 8), dp(ctx, 14), dp(ctx, 8));
        b.setMinimumHeight(dp(ctx, 48));
        b.setOnClickListener(v -> { if (onClick != null) onClick.run(); });
        return b;
    }

    public static TextView label(Context ctx, String text, int colorRes, float sizeSp, boolean bold) {
        TextView tv = new TextView(ctx);
        tv.setText(text);
        tv.setTextColor(ctx.getColor(colorRes));
        tv.setTextSize(sizeSp);
        if (bold) tv.setTypeface(null, Typeface.BOLD);
        return tv;
    }

    public static LinearLayout card(Context ctx, boolean selected, Runnable onClick) {
        LinearLayout ll = new LinearLayout(ctx);
        ll.setOrientation(LinearLayout.VERTICAL);
        ll.setBackgroundResource(selected ? R.drawable.bg_card_selected : R.drawable.bg_card);
        ll.setPadding(dp(ctx, 12), dp(ctx, 10), dp(ctx, 12), dp(ctx, 10));
        if (onClick != null) {
            ll.setClickable(true);
            ll.setFocusable(true);
            ll.setOnClickListener(v -> onClick.run());
        }
        return ll;
    }

    public static void addMarginBottom(Context ctx, View v, int marginDp) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.bottomMargin = dp(ctx, marginDp);
        v.setLayoutParams(lp);
    }

    public static View addSliderRow(Context ctx, String title, int max, int current,
                                    String suffix, SliderChanged cb) {
        return addSliderRow(ctx, title, 0, max, current, suffix, cb);
    }

    public static View addSliderRow(Context ctx, String title, int min, int max, int current,
                                    String suffix, SliderChanged cb) {
        LinearLayout row = new LinearLayout(ctx);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(0, dp(ctx, 4), 0, dp(ctx, 4));

        TextView lbl = label(ctx, title, R.color.text_primary, 13, false);
        lbl.setLayoutParams(new LinearLayout.LayoutParams(dp(ctx, 190), ViewGroup.LayoutParams.WRAP_CONTENT));
        row.addView(lbl);

        int clamped = Math.max(min, Math.min(max, current));
        SeekBar sb = new SeekBar(ctx);
        sb.setMax(Math.max(1, max - min));
        sb.setProgress(clamped - min);
        sb.setLayoutParams(new LinearLayout.LayoutParams(0, dp(ctx, 40), 1f));
        row.addView(sb);

        TextView val = label(ctx, clamped + suffix, R.color.accent_amber, 12, true);
        val.setGravity(Gravity.END);
        val.setLayoutParams(new LinearLayout.LayoutParams(dp(ctx, 64), ViewGroup.LayoutParams.WRAP_CONTENT));
        row.addView(val);

        sb.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(SeekBar seekBar, int progress, boolean fromUser) {
                int v = min + progress;
                val.setText(v + suffix);
                if (fromUser) cb.onChanged(v);
            }
            @Override public void onStartTrackingTouch(SeekBar seekBar) {}
            @Override public void onStopTrackingTouch(SeekBar seekBar) {}
        });
        return row;
    }

    public static View addSwitchRow(Context ctx, String title, boolean checked, SwitchChanged cb) {
        LinearLayout row = new LinearLayout(ctx);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(0, dp(ctx, 4), 0, dp(ctx, 4));
        TextView lbl = label(ctx, title, R.color.text_primary, 13, false);
        lbl.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        row.addView(lbl);
        Switch sw = new Switch(ctx);
        sw.setChecked(checked);
        sw.setMinHeight(dp(ctx, 48));
        sw.setOnCheckedChangeListener((b, isChecked) -> cb.onChanged(isChecked));
        row.addView(sw);
        return row;
    }

    public static ProgressBar statBar(Context ctx, int progress, int tintColor) {
        ProgressBar pb = new ProgressBar(ctx, null, android.R.attr.progressBarStyleHorizontal);
        pb.setMax(100);
        pb.setProgress(Math.max(0, Math.min(100, progress)));
        pb.getProgressDrawable().setTint(tintColor);
        return pb;
    }

    public interface SliderChanged { void onChanged(int value); }
    public interface SwitchChanged { void onChanged(boolean value); }
}
