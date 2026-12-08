package com.termux.aurora;

import android.content.Context;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;

/**
 * 极光图形层视觉组件：深色玻璃卡片 + 薄荷描边 + 8pt 网格。
 * 纯 Java，不引用上游任何类、不新增 XML 布局。
 * v1.0.2：等宽终端输出、按压反馈、带副标题的分区行。
 */
public final class AuroraUi {

    public static final int BG       = 0xFF070D18;
    public static final int CARD    = 0xFF121C2E;
    public static final int CARD_HI = 0xFF1A2A42;
    public static final int TERM_BG = 0xFF040B16;
    public static final int LINE    = 0x334EFFD8;
    public static final int MINT    = 0xFF7CF0D0;
    public static final int MINT_DIM= 0xFF3E8E79;
    public static final int BLUE    = 0xFF7AA8FF;
    public static final int TEXT    = 0xFFEAF2FF;
    public static final int SUB     = 0xFF92A6C2;
    public static final int WARN    = 0xFFFFC98A;
    public static final int OK      = 0xFF8CE8B4;
    public static final int ERR     = 0xFFFF8E9B;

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

    /** v1.0.2：等宽字体，用于命令输出与代码块。 */
    public static TextView mono(Context c, String s, float sp, int color) {
        TextView t = text(c, s, sp, color, false);
        t.setTypeface(Typeface.MONOSPACE);
        t.setLineSpacing(dp(c, 2), 1.0f);
        return t;
    }

    /** v1.0.2：横向行容器。 */
    public static LinearLayout row(Context c) {
        LinearLayout l = new LinearLayout(c);
        l.setOrientation(LinearLayout.HORIZONTAL);
        l.setGravity(Gravity.CENTER_VERTICAL);
        return l;
    }

    /** v1.0.2：细分隔线。 */
    public static View divider(Context c) {
        View v = new View(c);
        v.setBackgroundColor(0x223A4E6B);
        v.setLayoutParams(new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, Math.max(1, dp(c, 1))));
        return v;
    }

    public static LinearLayout sectionRow(Context c, String s) {
        return sectionRow(c, s, null);
    }

    /** v1.0.2：分区标题右侧可带一句浅色提示。 */
    public static LinearLayout sectionRow(Context c, String s, String hint) {
        LinearLayout wrap = row(c);
        wrap.setPadding(0, dp(c, 8), 0, dp(c, 6));
        View bar = new View(c);
        bar.setBackgroundDrawable(aurora(dp(c, 3)));
        wrap.addView(bar, new LinearLayout.LayoutParams(dp(c, 3), dp(c, 15)));
        TextView t = text(c, s, 13, MINT, true);
        t.setPadding(dp(c, 9), 0, 0, 0);
        wrap.addView(t, new LinearLayout.LayoutParams(0,
                LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        if (hint != null && hint.length() > 0) {
            TextView h = text(c, hint, 11, SUB, false);
            wrap.addView(h);
        }
        return wrap;
    }

    public static LinearLayout card(Context c) {
        LinearLayout l = new LinearLayout(c);
        l.setOrientation(LinearLayout.VERTICAL);
        l.setPadding(dp(c, 16), dp(c, 14), dp(c, 16), dp(c, 14));
        l.setBackgroundDrawable(glass(CARD, LINE, dp(c, 18), dp(c, 1)));
        return l;
    }

    /** v1.0.2：终端输出框（近黑底 + 薄荷细边）。 */
    public static TextView terminalBox(Context c, String initial) {
        TextView t = mono(c, initial, 11, MINT);
        t.setPadding(dp(c, 12), dp(c, 12), dp(c, 12), dp(c, 12));
        t.setBackgroundDrawable(glass(TERM_BG, LINE, dp(c, 12), dp(c, 1)));
        t.setMinHeight(dp(c, 260));
        t.setTextIsSelectable(true);
        return t;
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
        press(b);
        return b;
    }

    public static TextView chip(Context c, String s) {
        return chip(c, s, false);
    }

    /** v1.0.2：选中态 chip 用薄荷描边 + 深色填充。 */
    public static TextView chip(Context c, String s, boolean active) {
        TextView t = text(c, s, 12, active ? MINT : SUB, active);
        t.setPadding(dp(c, 11), dp(c, 7), dp(c, 11), dp(c, 7));
        t.setBackgroundDrawable(active
                ? glass(0xFF16342F, MINT, dp(c, 11), dp(c, 1))
                : glass(CARD_HI, LINE, dp(c, 11), dp(c, 1)));
        t.setClickable(true);
        press(t);
        return t;
    }

    /** v1.0.2：轻量按压反馈，不引入 selector XML。
     *  DOWN 必须返回 false 才能让 click 触发，因此不依赖 UP 回调，改用短延时复位。 */
    public static void press(final View v) {
        v.setOnTouchListener(new View.OnTouchListener() {
            @Override public boolean onTouch(View view, MotionEvent e) {
                if (e.getAction() == MotionEvent.ACTION_DOWN) {
                    v.setAlpha(0.65f);
                    v.postDelayed(new Runnable() {
                        @Override public void run() { v.setAlpha(1f); }
                    }, 140);
                }
                return false;   // 不消费，click 照常触发
            }
        });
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
