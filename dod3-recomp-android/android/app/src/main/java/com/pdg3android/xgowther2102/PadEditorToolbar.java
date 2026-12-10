package com.pdg3android.xgowther2102;

import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.Typeface;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.RelativeLayout;
import android.widget.SeekBar;
import android.widget.TextView;

/**
 * Shared floating move/resize toolbar bound to a VirtualPadView in edit mode.
 * Used by both PadLayoutEditorActivity and Dod3Activity's live in-game editor.
 */
final class PadEditorToolbar {

    interface Host {
        void onEditorFinished(boolean saved);
    }

    private final VirtualPadView mPadView;
    private final LinearLayout mBar;
    private final TextView mSelLabel;
    private final TextView mSizeLabel;
    private final SeekBar mSizeSeek;
    private final boolean mRelativeParent;
    private boolean mDockBottom = false;
    private boolean mUpdatingSeek = false;

    PadEditorToolbar(Context ctx, VirtualPadView padView, String subtitle, boolean relativeParent, Host host) {
        mPadView = padView;
        mRelativeParent = relativeParent;
        float d = ctx.getResources().getDisplayMetrics().density;
        ConsoleTheme.Palette pal = ConsoleTheme.currentPalette(ctx);

        mBar = new LinearLayout(ctx);
        mBar.setOrientation(LinearLayout.VERTICAL);
        mBar.setPadding(Math.round(12 * d), Math.round(8 * d), Math.round(12 * d), Math.round(8 * d));
        mBar.setBackground(ConsoleTheme.topAccentRect(
                0xF20A0A0E, pal.accentBright, pal.border, Math.round(3 * d), Math.max(1, Math.round(d))));
        mBar.setClickable(true);

        LinearLayout topRow = new LinearLayout(ctx);
        topRow.setOrientation(LinearLayout.HORIZONTAL);
        topRow.setGravity(Gravity.CENTER_VERTICAL);

        LinearLayout titleCol = new LinearLayout(ctx);
        titleCol.setOrientation(LinearLayout.VERTICAL);

        mSelLabel = new TextView(ctx);
        mSelLabel.setTextColor(pal.ivory);
        mSelLabel.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f);
        mSelLabel.setTypeface(Typeface.SERIF, Typeface.BOLD);
        mSelLabel.setSingleLine(true);
        mSelLabel.setEllipsize(android.text.TextUtils.TruncateAt.END);
        titleCol.addView(mSelLabel);

        if (subtitle != null && !subtitle.isEmpty()) {
            TextView sub = new TextView(ctx);
            sub.setText(subtitle);
            sub.setTextColor(pal.muted);
            sub.setTextSize(TypedValue.COMPLEX_UNIT_SP, 10f);
            sub.setSingleLine(true);
            sub.setEllipsize(android.text.TextUtils.TruncateAt.END);
            titleCol.addView(sub);
        }

        LinearLayout.LayoutParams titleLp = new LinearLayout.LayoutParams(
                0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        titleLp.rightMargin = Math.round(8 * d);
        topRow.addView(titleCol, titleLp);

        topRow.addView(makeChip(ctx, "⇅", 0xCC1C1C24, pal.text, pal.border, false, pal, v -> {
            UiSfxPlayer.play(ctx, UiSfxPlayer.Sfx.MOVE);
            mDockBottom = !mDockBottom;
            applyDockLayoutParams();
        }));
        topRow.addView(makeChip(ctx, ctx.getString(R.string.pad_edit_reset), 0xCC222026, pal.text, pal.border, false, pal, v -> {
            UiSfxPlayer.play(ctx, UiSfxPlayer.Sfx.BACK);
            mPadView.resetCustomLayout();
            syncSelection(mPadView.getSelectedLabel(), mPadView.getSelectedScale());
        }));
        topRow.addView(makeChip(ctx, ctx.getString(R.string.pad_edit_cancel), 0xCC1C1C24, pal.text, pal.border, false, pal, v -> {
            UiSfxPlayer.play(ctx, UiSfxPlayer.Sfx.BACK);
            host.onEditorFinished(false);
        }));
        topRow.addView(makeChip(ctx, ctx.getString(R.string.pad_edit_save), pal.ivory, pal.ink, 0x33000000, true, pal, v -> {
            UiSfxPlayer.play(ctx, UiSfxPlayer.Sfx.CONFIRM);
            host.onEditorFinished(true);
        }));
        mBar.addView(topRow);

        LinearLayout sizeRow = new LinearLayout(ctx);
        sizeRow.setOrientation(LinearLayout.HORIZONTAL);
        sizeRow.setGravity(Gravity.CENTER_VERTICAL);
        sizeRow.setPadding(0, Math.round(5 * d), 0, 0);

        mSizeLabel = new TextView(ctx);
        mSizeLabel.setTextColor(pal.text);
        mSizeLabel.setTextSize(TypedValue.COMPLEX_UNIT_SP, 10.5f);
        mSizeLabel.setTypeface(Typeface.MONOSPACE, Typeface.BOLD);
        sizeRow.addView(mSizeLabel, new LinearLayout.LayoutParams(
                Math.round(98 * d), LinearLayout.LayoutParams.WRAP_CONTENT));

        mSizeSeek = new SeekBar(ctx);
        mSizeSeek.setSplitTrack(false);
        mSizeSeek.setProgressTintList(ColorStateList.valueOf(pal.accentBright));
        mSizeSeek.setProgressBackgroundTintList(ColorStateList.valueOf(0x33FFFFFF));
        mSizeSeek.setThumbTintList(ColorStateList.valueOf(pal.ivory));
        int steps = Math.round((VirtualPadView.MAX_SCALE - VirtualPadView.MIN_SCALE) * 100f);
        mSizeSeek.setMax(steps);
        mSizeSeek.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(SeekBar sb, int progress, boolean fromUser) {
                float sc = VirtualPadView.MIN_SCALE + (progress / 100f);
                mSizeLabel.setText(ctx.getString(R.string.pad_edit_size, Math.round(sc * 100f)));
                if (fromUser && !mUpdatingSeek) {
                    mPadView.setSelectedScale(sc);
                }
            }
            @Override public void onStartTrackingTouch(SeekBar sb) {}
            @Override public void onStopTrackingTouch(SeekBar sb) {}
        });
        sizeRow.addView(mSizeSeek, new LinearLayout.LayoutParams(
                0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        mBar.addView(sizeRow);

        applyDockLayoutParams();
        bindSelection();
    }

    View getView() {
        return mBar;
    }

    void bindSelection() {
        mPadView.setOnSelectionListener((key, label, scale) -> syncSelection(label, scale));
        syncSelection(mPadView.getSelectedLabel(), mPadView.getSelectedScale());
    }

    private void syncSelection(String label, float scale) {
        Context ctx = mBar.getContext();
        mSelLabel.setText(ctx.getString(R.string.pad_edit_selected, label));
        mSizeLabel.setText(ctx.getString(R.string.pad_edit_size, Math.round(scale * 100f)));
        mUpdatingSeek = true;
        int prog = Math.round((scale - VirtualPadView.MIN_SCALE) * 100f);
        mSizeSeek.setProgress(Math.max(0, Math.min(mSizeSeek.getMax(), prog)));
        mUpdatingSeek = false;
    }

    private void applyDockLayoutParams() {
        float d = mBar.getResources().getDisplayMetrics().density;
        int widthPx = Math.round(500 * d);
        int marginPx = Math.round(7 * d);
        ViewGroup.LayoutParams lp;
        if (mRelativeParent) {
            RelativeLayout.LayoutParams rlp = new RelativeLayout.LayoutParams(
                    widthPx, RelativeLayout.LayoutParams.WRAP_CONTENT);
            rlp.addRule(RelativeLayout.CENTER_HORIZONTAL);
            if (mDockBottom) {
                rlp.addRule(RelativeLayout.ALIGN_PARENT_BOTTOM);
                rlp.bottomMargin = marginPx;
            } else {
                rlp.addRule(RelativeLayout.ALIGN_PARENT_TOP);
                rlp.topMargin = marginPx;
            }
            lp = rlp;
        } else {
            FrameLayout.LayoutParams flp = new FrameLayout.LayoutParams(
                    widthPx, FrameLayout.LayoutParams.WRAP_CONTENT);
            flp.gravity = Gravity.CENTER_HORIZONTAL | (mDockBottom ? Gravity.BOTTOM : Gravity.TOP);
            if (mDockBottom) flp.bottomMargin = marginPx;
            else flp.topMargin = marginPx;
            lp = flp;
        }
        mBar.setLayoutParams(lp);
    }

    private static TextView makeChip(Context ctx, String label, int fillColor, int textColor,
                                     int strokeColor, boolean topAccent, ConsoleTheme.Palette pal,
                                     View.OnClickListener click) {
        float d = ctx.getResources().getDisplayMetrics().density;
        TextView btn = new TextView(ctx);
        btn.setText(label);
        btn.setTextColor(textColor);
        btn.setTextSize(TypedValue.COMPLEX_UNIT_SP, 10.5f);
        btn.setTypeface(Typeface.SERIF, Typeface.BOLD);
        btn.setPadding(Math.round(10 * d), Math.round(5 * d), Math.round(10 * d), Math.round(5 * d));
        btn.setBackground(topAccent
                ? ConsoleTheme.rippleTopAccentRect(fillColor, pal.accentBright, strokeColor, Math.round(2 * d), Math.max(1, Math.round(d)))
                : ConsoleTheme.rippleSharp(fillColor, strokeColor, Math.max(1, Math.round(d)), 0));
        btn.setOnClickListener(click);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        lp.leftMargin = Math.round(5 * d);
        btn.setLayoutParams(lp);
        return btn;
    }
}
