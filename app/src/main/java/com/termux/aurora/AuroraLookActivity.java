package com.termux.aurora;

import android.app.Activity;
import android.content.Context;
import android.graphics.Typeface;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.TextView;
import android.widget.Toast;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * v1.0.5 图形化终端显示控制。
 *
 * 用滑块 + 实时预览替代手改 termux.properties；写入的键名逐字取自上游
 * TermuxPropertyConstants.java。预览只是模拟 TextView，不启动、不修改上游终端。
 */
public final class AuroraLookActivity extends Activity {

    private static final int[] CURSOR_BLINK = {0, 250, 500, 1000};
    private static final String[] CURSOR_STYLE = {"bar", "block", "underline"};

    private int hPad = 8, vPad = 6, rows = 300, toolbar = 100, blinkIdx = 2;
    private int cursorIdx = 0, extraRows = 1, colorIdx = 0;
    private boolean blackUi = true;
    private TextView preview;
    private TextView[] valueViews = new TextView[5];

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        setTitle("");
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(AuroraUi.BG);
        root.setPadding(AuroraUi.dp(this, 16), statusBar() + AuroraUi.dp(this, 14),
                AuroraUi.dp(this, 16), AuroraUi.dp(this, 12));

        LinearLayout bar = AuroraUi.row(this);
        LinearLayout titles = new LinearLayout(this);
        titles.setOrientation(LinearLayout.VERTICAL);
        titles.addView(AuroraUi.text(this, "🎨 图形化终端外观", 22, AuroraUi.TEXT, true));
        titles.addView(AuroraUi.text(this,
                "拖滑块实时看效果 · 点应用写入上游配置", 12, AuroraUi.SUB, false));
        bar.addView(titles, new LinearLayout.LayoutParams(0,
                LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        TextView close = AuroraUi.chip(this, "✕ 返回");
        close.setTextColor(AuroraUi.MINT);
        close.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { finish(); }
        });
        bar.addView(close);
        root.addView(bar);
        root.addView(AuroraUi.space(this, 10));

        // 实时预览
        LinearLayout pv = AuroraUi.card(this);
        pv.addView(AuroraUi.sectionRow(this, "◈ 实时预览", "不是真终端，只是配色示意"));
        preview = AuroraUi.mono(this, previewText(), 11, AuroraUi.TEXT);
        preview.setTypeface(Typeface.MONOSPACE);
        preview.setHorizontallyScrolling(true);
        preview.setLineSpacing(AuroraUi.dp(this, 2), 1f);
        pv.addView(preview, AuroraUi.lp(this, 10));
        root.addView(pv, AuroraUi.lp(this, 12));

        ScrollView sv = new ScrollView(this);
        sv.setFillViewport(true);
        sv.setVerticalScrollBarEnabled(false);
        LinearLayout body = new LinearLayout(this);
        body.setOrientation(LinearLayout.VERTICAL);

        // 配色
        LinearLayout c0 = AuroraUi.card(this);
        c0.addView(AuroraUi.sectionRow(this, "◈ 配色", "4 套"));
        for (int i = 0; i < AuroraModules.COLOR_NAMES.length; i += 2) {
            LinearLayout line = AuroraUi.row(this);
            for (int k = 0; k < 2 && i + k < AuroraModules.COLOR_NAMES.length; k++) {
                final int idx = i + k;
                TextView chip = AuroraUi.chip(this, AuroraModules.COLOR_NAMES[idx], idx == colorIdx);
                chip.setGravity(Gravity.CENTER);
                chip.setOnClickListener(new View.OnClickListener() {
                    @Override public void onClick(View v) {
                        colorIdx = idx; renderPreview();
                    }
                });
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0,
                        LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
                if (k == 0) lp.rightMargin = AuroraUi.dp(this, 6);
                line.addView(chip, lp);
            }
            c0.addView(line, AuroraUi.lp(this, 6));
        }
        body.addView(c0, AuroraUi.lp(this, 14));

        // 滑块组
        LinearLayout c1 = AuroraUi.card(this);
        c1.addView(AuroraUi.sectionRow(this, "◈ 布局滑块", "拖动即更新预览"));
        valueViews[0] = slider(c1, "水平内边距", 24, hPad, 0);
        valueViews[1] = slider(c1, "垂直内边距", 20, vPad, 1);
        valueViews[2] = slider(c1, "回滚行数", 1000, rows, 2);
        valueViews[3] = slider(c1, "工具栏高度", 140, toolbar, 3);
        valueViews[4] = slider(c1, "光标闪烁率", 3, blinkIdx, 4);
        body.addView(c1, AuroraUi.lp(this, 14));

        // 离散选项
        LinearLayout c2 = AuroraUi.card(this);
        c2.addView(AuroraUi.sectionRow(this, "◈ 光标与额外键", "点一下切换"));
        LinearLayout r0 = AuroraUi.row(this);
        r0.addView(option("光标：竖条", 0), cell());
        r0.addView(option("光标：方块", 1), cell());
        r0.addView(option("光标：下划线", 2), cell());
        c2.addView(r0, AuroraUi.lp(this, 8));
        LinearLayout r1 = AuroraUi.row(this);
        r1.addView(option("额外键：隐藏", 10), cell());
        r1.addView(option("额外键：1 行", 11), cell());
        r1.addView(option("额外键：2 行", 12), cell());
        c2.addView(r1, AuroraUi.lp(this, 8));
        LinearLayout r2 = AuroraUi.row(this);
        r2.addView(option("纯黑底：开", 20), cell());
        r2.addView(option("纯黑底：关", 21), cell());
        r2.addView(option("铃声：忽略", 22), cell());
        c2.addView(r2);
        body.addView(c2, AuroraUi.lp(this, 14));

        // 操作
        LinearLayout c3 = AuroraUi.card(this);
        c3.addView(AuroraUi.sectionRow(this, "◈ 应用到完整终端",
                "写 ~/.termux/ 下两个文件"));
        LinearLayout r3 = AuroraUi.row(this);
        TextView apply = AuroraUi.button(this, "✓ 应用", true);
        TextView reset = AuroraUi.button(this, "↺ 恢复默认", false);
        TextView term = AuroraUi.button(this, "▶ 进终端看", false);
        r3.addView(apply, cell()); r3.addView(reset, cell()); r3.addView(term, cell());
        apply.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { applyLook(); }
        });
        reset.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { resetLook(); }
        });
        term.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { openTermux(); }
        });
        c3.addView(r3, AuroraUi.lp(this, 8));
        c3.addView(AuroraUi.text(this,
                "说明：Termux 启动时才读这两个文件，应用后请「进终端看」重进一次。"
                        + "这里只写配置，不替换上游任何类。",
                11, AuroraUi.SUB, false));
        body.addView(c3, AuroraUi.lp(this, 10));

        sv.addView(body, new ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT));
        root.addView(sv, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f));
        setContentView(root);
        renderPreview();
    }

    private TextView slider(LinearLayout parent, final String label,
                            final int max, int progress, final int which) {
        // max 是 SeekBar 上限，progress 是当前值，which 标识写入哪个字段
        LinearLayout line = AuroraUi.row(this);
        TextView name = AuroraUi.text(this, label, 12, AuroraUi.TEXT, false);
        name.setLayoutParams(new LinearLayout.LayoutParams(0,
                LinearLayout.LayoutParams.WRAP_CONTENT, 0.38f));
        line.addView(name);
        final TextView val = AuroraUi.mono(this, fmt(which, progress), 11, AuroraUi.MINT);
        val.setGravity(Gravity.RIGHT);
        val.setLayoutParams(new LinearLayout.LayoutParams(0,
                LinearLayout.LayoutParams.WRAP_CONTENT, 0.22f));
        line.addView(val);
        parent.addView(line, AuroraUi.lp(this, 4));

        SeekBar s = new SeekBar(this);
        s.setMax(max);
        s.setProgress(progress);
        s.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(SeekBar sb, int p, boolean fromUser) {
                switch (which) {
                    case 0: hPad = p; break;
                    case 1: vPad = p; break;
                    case 2: rows = Math.max(100, (p / 50) * 50); break;
                    case 3: toolbar = Math.max(60, p); break;
                    case 4: blinkIdx = Math.min(3, p); break;
                }
                val.setText(fmt(which, p));
                renderPreview();
            }
            @Override public void onStartTrackingTouch(SeekBar sb) {}
            @Override public void onStopTrackingTouch(SeekBar sb) {}
        });
        parent.addView(s, AuroraUi.lp(this, 10));
        return val;
    }

    private String fmt(int which, int p) {
        switch (which) {
            case 2: return (Math.max(100, (p / 50) * 50)) + " 行";
            case 3: return (p / 100f) + "×";
            case 4: return CURSOR_BLINK[Math.min(3, p)] == 0
                    ? "不闪" : CURSOR_BLINK[Math.min(3, p)] + "ms";
            default: return p + " dp";
        }
    }

    private TextView option(String label, final int code) {
        TextView t = AuroraUi.chip(this, label);
        t.setGravity(Gravity.CENTER);
        AuroraUi.press(t);
        t.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                if (code < 3) cursorIdx = code;
                else if (code < 20) extraRows = code - 10;
                else if (code == 20) blackUi = true;
                else if (code == 21) blackUi = false;
                toast(label + " ✓");
                renderPreview();
            }
        });
        return t;
    }

    private LinearLayout.LayoutParams cell() {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0,
                LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        lp.rightMargin = AuroraUi.dp(this, 4);
        return lp;
    }

    private String previewText() {
        return "~ $ pkg install clang\n"
                + "Hit:1 https://mirrors.tuna.tsinghua.edu.cn stable main\n"
                + "Setting up clang (21.1.8-3) ...\n"
                + "[ZeroTermux Editor] clangd install done\n"
                + "clangd version 21.1.8  ·  aarch64-linux-android24\n"
                + "~ $ ▌";
    }

    private void renderPreview() {
        if (preview == null) return;
        String props = AuroraModules.colorsProps(colorIdx);
        int bg = parseColor(props, "background", 0xFF040B16);
        int fg = parseColor(props, "foreground", 0xFFEAF2FF);
        int mint = parseColor(props, "color3", 0xFF7CF0D0);
        preview.setBackgroundColor(bg);
        preview.setTextColor(fg);
        preview.setPadding(AuroraUi.dp(this, hPad), AuroraUi.dp(this, vPad),
                AuroraUi.dp(this, hPad), AuroraUi.dp(this, vPad));
        preview.setBackgroundDrawable(AuroraUi.glass(bg, mint,
                AuroraUi.dp(this, 10), AuroraUi.dp(this, 1)));
        preview.setText(previewText());
        preview.setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP,
                10f + (toolbar - 100) / 100f);
    }

    private static int parseColor(String props, String key, int fallback) {
        Matcher m = Pattern.compile(key + "\\s*=\\s*#([0-9A-Fa-f]{6})").matcher(props);
        if (!m.find()) return fallback;
        try { return 0xFF000000 | Integer.parseInt(m.group(1), 16); }
        catch (Throwable t) { return fallback; }
    }

    private String currentProps() {
        StringBuilder s = new StringBuilder();
        s.append("# 极光图形化外观 v1.0.5 生成 · 键名来自上游 TermuxPropertyConstants\n\n");
        s.append("use-black-ui = ").append(blackUi).append('\n');
        s.append("terminal-margin-horizontal = ").append(hPad).append('\n');
        s.append("terminal-margin-vertical = ").append(vPad).append('\n');
        s.append("terminal-cursor-style = ").append(CURSOR_STYLE[cursorIdx]).append('\n');
        s.append("terminal-cursor-blink-rate = ")
                .append(CURSOR_BLINK[blinkIdx]).append('\n');
        s.append("terminal-transcript-rows = ").append(rows).append('\n');
        s.append("terminal-toolbar-height = ")
                .append(String.format(java.util.Locale.US, "%.2f", toolbar / 100f)).append('\n');
        s.append("extra-keys = ").append(extraKeys(extraRows)).append('\n');
        s.append("extra-keys-text-all-caps = false\n");
        s.append("hide-soft-keyboard-on-startup = false\n");
        s.append("bell-character = ignore\n");
        return s.toString();
    }

    private static String extraKeys(int n) {
        if (n == 0) return "[]";
        String one = "['ESC','TAB','CTRL','ALT','UP','DOWN','LEFT','RIGHT']";
        String two = "['INS','END','PGUP','PGDN','HOME','|','&','~','$','BACKSLASH']";
        return n == 1 ? "[" + one + "]" : "[" + one + "," + two + "]";
    }

    private void applyLook() {
        boolean a = AuroraModules.writeText(
                AuroraModules.propsFile(this), currentProps());
        boolean b = AuroraModules.writeText(
                AuroraModules.colorsFile(this), AuroraModules.colorsProps(colorIdx));
        toast(a && b ? "已写入两个配置文件\n进完整终端重进一次即生效"
                     : "写入失败：bootstrap 可能还没解压");
    }

    private void resetLook() {
        boolean a = AuroraModules.writeText(
                AuroraModules.propsFile(this), AuroraModules.lookProps(3));
        boolean b = AuroraModules.writeText(
                AuroraModules.colorsFile(this), AuroraModules.colorsProps(0));
        hPad = 8; vPad = 6; rows = 300; toolbar = 100; blinkIdx = 2;
        cursorIdx = 0; extraRows = 1; colorIdx = 0; blackUi = true;
        renderPreview();
        toast(a && b ? "已恢复上游默认" : "写入失败");
    }

    private void openTermux() {
        try {
            android.content.Intent i = new android.content.Intent();
            i.setComponent(new android.content.ComponentName(getPackageName(),
                    getPackageName() + ".app.TermuxActivity"));
            i.addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK);
            startActivity(i);
        } catch (Throwable t) { toast("打不开：" + t.getClass().getSimpleName()); }
    }

    private int statusBar() {
        int id = getResources().getIdentifier("status_bar_height", "dimen", "android");
        return id > 0 ? getResources().getDimensionPixelSize(id) : AuroraUi.dp(this, 24);
    }

    private void toast(String s) { Toast.makeText(this, s, Toast.LENGTH_SHORT).show(); }
}
