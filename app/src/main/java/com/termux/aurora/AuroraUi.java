package com.termux.aurora;

import android.content.Context;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;

/** 极光图形层视觉组件：深色玻璃卡片 + 薄荷描边 + 8pt 网格。纯 Java，不引用上游任何类。 */
public final class AuroraUi {

    public static final int BG      = 0xFF070D18;
    public static final int CARD    = 0xFF121C2E;
    public static final int CARD_HI = 0xFF1A2A42;
    public static final int LINE    = 0x334EFFD8;
    public static final int MINT    = 0xFF7CF0D0;
    public static final int BLUE    = 0xFF7AA8FF;
    public static final int TEXT    = 0xFFEAF2FF;
    public static final int SUB     = 0xFF92A6C2;
    public static final int WARN    = 0xFFFFC98A;

    private AuroraUi() {}

    public static int dp(Context c, float v) {
        return (int) TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v,
                c.getResources().getDisplayMetrics());
    }

    public static GradientDrawable glass(int fill, int stroke, float radiusPx, int strokePx) {
        GradientDrawable g = new GradientDrawable(
                GradientDrawable.Orientation.TL_BR, new int[]{fill, fill});
        g.setCornerRadius(radiusPx);
        g.setStroke(strokePx, stroke);
        return g;
    }

    public static GradientDrawable aurora(float radiusPx) {
        GradientDrawable g = new GradientDrawable(
                GradientDrawable.Orientation.LEFT_RIGHT,
                new int[]{0xFF5B8CFF, 0xFF7CF0D0, 0xFF9D7BFF});
        g.setCornerRadius(radiusPx);
        return g;
    }

    public static TextView text(Context c, String s, float sp, int color, boolean bold) {
        TextView t = new TextView(c);
        t.setText(s);
        t.setTextSize(TypedValue.COMPLEX_UNIT_SP, sp);
        t.setTag(Float.valueOf(sp));          // 供字号切换用
        t.setTextColor(color);
        t.setTypeface(bold ? Typeface.DEFAULT_BOLD : Typeface.DEFAULT);
        t.setLineSpacing(dp(c, 3), 1.0f);
        return t;
    }

    public static LinearLayout sectionRow(Context c, String s) {
        LinearLayout wrap = new LinearLayout(c);
        wrap.setOrientation(LinearLayout.HORIZONTAL);
        wrap.setGravity(Gravity.CENTER_VERTICAL);
        wrap.setPadding(0, dp(c, 8), 0, dp(c, 6));
        View bar = new View(c);
        bar.setBackgroundDrawable(aurora(dp(c, 3)));
        wrap.addView(bar, new LinearLayout.LayoutParams(dp(c, 3), dp(c, 15)));
        TextView t = text(c, s, 13, MINT, true);
        t.setPadding(dp(c, 9), 0, 0, 0);
        wrap.addView(t);
        return wrap;
    }

    public static LinearLayout card(Context c) {
        LinearLayout l = new LinearLayout(c);
        l.setOrientation(LinearLayout.VERTICAL);
        l.setPadding(dp(c, 16), dp(c, 14), dp(c, 16), dp(c, 14));
        l.setBackgroundDrawable(glass(CARD, LINE, dp(c, 18), dp(c, 1)));
        return l;
    }

    public static TextView button(Context c, String s, boolean primary) {
        TextView b = text(c, s, 14, primary ? 0xFF06121F : TEXT, true);
        b.setGravity(Gravity.CENTER);
        b.setPadding(dp(c, 14), dp(c, 11), dp(c, 14), dp(c, 11));
        b.setBackgroundDrawable(primary
                ? aurora(dp(c, 13))
                : glass(CARD_HI, LINE, dp(c, 13), dp(c, 1)));
        b.setClickable(true);
        b.setFocusable(true);
        return b;
    }

    public static TextView chip(Context c, String s) {
        TextView t = text(c, s, 12, SUB, false);
        t.setPadding(dp(c, 11), dp(c, 7), dp(c, 11), dp(c, 7));
        t.setBackgroundDrawable(glass(CARD_HI, LINE, dp(c, 11), dp(c, 1)));
        return t;
    }

    public static View space(Context c, int h) {
        View v = new View(c);
        v.setLayoutParams(new LinearLayout.LayoutParams(1, dp(c, h)));
        return v;
    }

    public static LinearLayout.LayoutParams lp(Context c, int bottomDp) {
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT);
        p.bottomMargin = dp(c, bottomDp);
        return p;
    }
}
