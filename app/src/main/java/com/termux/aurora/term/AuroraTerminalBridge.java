package com.termux.aurora.term;

import android.app.Activity;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Typeface;
import android.os.Handler;
import android.os.Looper;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.TextView;
import android.widget.Toast;

import com.termux.R;
import com.termux.app.TermuxActivity;
import com.termux.aurora.AuroraModules;
import com.termux.aurora.AuroraTools;
import com.termux.aurora.AuroraUi;
import com.termux.terminal.TerminalSession;
import com.termux.view.TerminalView;

import java.lang.reflect.Field;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.Locale;

/**
 * v1.0.6：把图形化真正装进「完整终端」里，而不是另开一个首页。
 *
 * 由 TermuxActivity.onCreate 末尾纯追加一行 attach(this) 触发；上游 Java 逻辑
 * 一字未删（可用「移除追加行后 hash 等于上游基线」数学验证）。
 *
 * 终端内新增四件东西：
 *  ① 顶部图形状态条（会话 / 架构 / 时钟 / ⚙ 入口）
 *  ② 右下常驻悬浮球
 *  ③ 可展开的半屏控制面板：显示 / 命令 / 插件 / 脚本 / 工具 五栏
 *  ④ 上游左侧抽屉里追加一张「极光插件模块」卡片（图114 那个菜单里）
 *
 * 关键：命令/插件/脚本点击后，通过 TerminalView.sendTextToTerminal() 直接写入
 * 当前会话执行，不是复制、不是跳到别的界面。
 */
public final class AuroraTerminalBridge {

    private static final String TAG_FAB = "aurora_term_fab";
    private static final String TAG_ROOT = "aurora_term_root";
    private static final String TAG_HUD = "aurora_term_hud";
    private static final String TAG_MENU_CARD = "aurora_menu_card";
    private static final String PREF = "aurora_terminal";
    private static final String KEY_HUD = "hud_on";

    private static final String[] TABS = {"显示", "命令", "插件", "脚本", "工具"};

    private AuroraTerminalBridge() {}

    // ---------------------------------------------------------------- 入口
    public static void attach(final Activity a) {
        try {
            ViewGroup content = (ViewGroup) a.findViewById(android.R.id.content);
            if (content == null) return;
            if (content.findViewWithTag(TAG_FAB) != null) return;   // 避免重复挂载

            addHud(a, content);
            addFab(a, content);
            addMenuCard(a);
        } catch (Throwable t) {
            // 图形层任何异常都不能影响上游终端启动
            try { Toast.makeText(a, "极光图形层未挂载（终端功能不受影响）",
                    Toast.LENGTH_SHORT).show(); } catch (Throwable ignored) {}
        }
    }

    /** 供上游抽屉卡片直接打开到某一栏。 */
    public static void open(Activity a, final int tab) {
        View root = findRoot(a);
        if (root == null) return;
        root.setVisibility(View.VISIBLE);
        LinearLayout box = (LinearLayout) root.findViewWithTag("aurora_panel_box");
        if (box != null) switchTab(a, box, tab);
        animatePanel(root);
    }

    private static View findRoot(Activity a) {
        ViewGroup c = (ViewGroup) a.findViewById(android.R.id.content);
        return c == null ? null : c.findViewWithTag(TAG_ROOT);
    }

    // ---------------------------------------------------------------- ① 顶部状态条
    private static void addHud(final Activity a, final ViewGroup content) {
        SharedPreferences p = a.getSharedPreferences(PREF, Context.MODE_PRIVATE);
        if (!p.getBoolean(KEY_HUD, true)) return;

        final LinearLayout hud = new LinearLayout(a);
        hud.setTag(TAG_HUD);
        hud.setOrientation(LinearLayout.HORIZONTAL);
        hud.setGravity(Gravity.CENTER_VERTICAL);
        hud.setBackgroundDrawable(AuroraUi.glass(0xE60A1424, AuroraUi.MINT,
                AuroraUi.dp(a, 12), AuroraUi.dp(a, 1)));
        hud.setPadding(AuroraUi.dp(a, 12), AuroraUi.dp(a, 6),
                AuroraUi.dp(a, 8), AuroraUi.dp(a, 6));

        final TextView info = AuroraUi.mono(a, "", 10, AuroraUi.MINT);
        info.setSingleLine(true);
        hud.addView(info, new LinearLayout.LayoutParams(0,
                LinearLayout.LayoutParams.WRAP_CONTENT, 1f));

        TextView gear = AuroraUi.chip(a, "⚙ 面板");
        gear.setTextColor(AuroraUi.MINT);
        gear.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { toggle(a); }
        });
        hud.addView(gear);

        TextView x = AuroraUi.chip(a, "×");
        x.setTextColor(AuroraUi.SUB);
        x.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                hud.setVisibility(View.GONE);
                a.getSharedPreferences(PREF, Context.MODE_PRIVATE)
                        .edit().putBoolean(KEY_HUD, false).apply();
                View tip = a.findViewById(R.id.double_tishi);
                if (tip != null) tip.setVisibility(View.VISIBLE);
                toast(a, "状态条已隐藏，可在「工具」栏重新打开");
            }
        });
        hud.addView(x);

        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.WRAP_CONTENT, Gravity.TOP);
        lp.topMargin = AuroraUi.dp(a, 4);
        lp.leftMargin = AuroraUi.dp(a, 8);
        lp.rightMargin = AuroraUi.dp(a, 8);
        content.addView(hud, lp);

        // 与上游提示条避免叠字
        View tip = a.findViewById(R.id.double_tishi);
        if (tip != null) tip.setVisibility(View.GONE);

        final Handler h = new Handler(Looper.getMainLooper());
        final Runnable tick = new Runnable() {
            @Override public void run() {
                if (hud.getVisibility() != View.VISIBLE) return;
                String ses = "—";
                try {
                    TerminalView tv = terminalView(a);
                    if (tv != null) {
                        TerminalSession s = tv.getCurrentSession();
                        if (s != null) ses = "pid " + s.getPid();
                    }
                } catch (Throwable ignored) {}
                info.setText("● " + ses + "  ·  aarch64  ·  "
                        + new SimpleDateFormat("HH:mm", Locale.CHINA).format(new Date()));
                h.postDelayed(this, 15000);
            }
        };
        tick.run();
    }

    private static void showHudAgain(Activity a) {
        a.getSharedPreferences(PREF, Context.MODE_PRIVATE)
                .edit().putBoolean(KEY_HUD, true).apply();
        toast(a, "状态条已开启，重进终端生效");
    }

    // ---------------------------------------------------------------- ② 悬浮球 + ③ 面板
    private static void addFab(final Activity a, ViewGroup content) {
        TextView fab = AuroraUi.chip(a, "⚙");
        fab.setTag(TAG_FAB);
        fab.setTextColor(AuroraUi.MINT);
        fab.setTextSize(TypedValue.COMPLEX_UNIT_SP, 17f);
        fab.setAlpha(0.88f);
        fab.setGravity(Gravity.CENTER);
        AuroraUi.press(fab);
        fab.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { toggle(a); }
        });
        FrameLayout.LayoutParams flp = new FrameLayout.LayoutParams(
                AuroraUi.dp(a, 44), AuroraUi.dp(a, 44),
                Gravity.BOTTOM | Gravity.RIGHT);
        flp.rightMargin = AuroraUi.dp(a, 12);
        flp.bottomMargin = AuroraUi.dp(a, 96);   // 避开额外键栏与导航条
        content.addView(fab, flp);

        FrameLayout root = new FrameLayout(a);
        root.setTag(TAG_ROOT);
        root.setVisibility(View.GONE);
        root.setClickable(true);

        View mask = new View(a);
        mask.setBackgroundColor(0xAA04070E);
        mask.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { close(a); }
        });
        root.addView(mask, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT));

        LinearLayout panel = new LinearLayout(a);
        panel.setTag("aurora_panel_box");
        panel.setOrientation(LinearLayout.VERTICAL);
        panel.setBackgroundDrawable(AuroraUi.glass(0xF80B1424, AuroraUi.MINT,
                AuroraUi.dp(a, 20), AuroraUi.dp(a, 1)));
        panel.setPadding(AuroraUi.dp(a, 14), AuroraUi.dp(a, 12),
                AuroraUi.dp(a, 14), AuroraUi.dp(a, 12));

        LinearLayout head = AuroraUi.row(a);
        LinearLayout titles = new LinearLayout(a);
        titles.setOrientation(LinearLayout.VERTICAL);
        titles.addView(AuroraUi.text(a, "⌨ 终端图形控制台", 16, AuroraUi.TEXT, true));
        titles.addView(AuroraUi.text(a,
                "命令直接注入当前会话 · 不是另一个界面", 10, AuroraUi.SUB, false));
        head.addView(titles, new LinearLayout.LayoutParams(0,
                LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        TextView close = AuroraUi.chip(a, "✕");
        close.setTextColor(AuroraUi.MINT);
        close.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { close(a); }
        });
        head.addView(close);
        panel.addView(head);
        panel.addView(AuroraUi.space(a, 8));

        final LinearLayout tabRow = AuroraUi.row(a);
        final TextView[] tabViews = new TextView[TABS.length];
        for (int i = 0; i < TABS.length; i++) {
            final int idx = i;
            TextView t = AuroraUi.chip(a, TABS[i], i == 0);
            t.setGravity(Gravity.CENTER);
            t.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) { switchTab(a, panel, idx); }
            });
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0,
                    LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
            if (i > 0) lp.leftMargin = AuroraUi.dp(a, 4);
            tabRow.addView(t, lp);
            tabViews[i] = t;
        }
        panel.addView(tabRow, AuroraUi.lp(a, 8));

        final ScrollView bodyScroll = new ScrollView(a);
        bodyScroll.setTag("aurora_panel_body");
        bodyScroll.setFillViewport(true);
        bodyScroll.setVerticalScrollBarEnabled(false);
        LinearLayout body = new LinearLayout(a);
        body.setTag("aurora_panel_content");
        body.setOrientation(LinearLayout.VERTICAL);
        bodyScroll.addView(body, new ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT));
        panel.addView(bodyScroll, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f));

        FrameLayout.LayoutParams plp = new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                (int) (a.getResources().getDisplayMetrics().heightPixels * 0.66f),
                Gravity.BOTTOM);
        root.addView(panel, plp);
        content.addView(root, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT));

        switchTab(a, panel, 0);
    }

    private static void switchTab(Activity a, LinearLayout panel, int idx) {
        LinearLayout tabRow = (LinearLayout) panel.findViewWithTag("aurora_tab_row_holder");
        ViewGroup tr = tabRow != null ? tabRow : findTabRow(panel);
        if (tr != null) {
            for (int i = 0; i < tr.getChildCount() && i < TABS.length; i++) {
                View v = tr.getChildAt(i);
                if (v instanceof TextView) {
                    ((TextView) v).setTextColor(i == idx ? AuroraUi.MINT : AuroraUi.SUB);
                    v.setBackgroundDrawable(i == idx
                            ? AuroraUi.glass(0xFF16342F, AuroraUi.MINT,
                                    AuroraUi.dp(a, 11), AuroraUi.dp(a, 1))
                            : AuroraUi.glass(AuroraUi.CARD_HI, AuroraUi.LINE,
                                    AuroraUi.dp(a, 11), AuroraUi.dp(a, 1)));
                }
            }
        }
        LinearLayout body = (LinearLayout) panel.findViewWithTag("aurora_panel_content");
        if (body == null) {
            ScrollView sv = (ScrollView) panel.findViewWithTag("aurora_panel_body");
            body = sv == null ? null : (LinearLayout) sv.findViewWithTag("aurora_panel_content");
        }
        if (body == null) return;
        body.removeAllViews();
        switch (idx) {
            case 0: fillDisplay(a, body); break;
            case 1: fillCommands(a, body); break;
            case 2: fillPlugins(a, body); break;
            case 3: fillScripts(a, body); break;
            default: fillTools(a, body); break;
        }
    }

    private static LinearLayout findTabRow(LinearLayout panel) {
        for (int i = 0; i < panel.getChildCount(); i++) {
            View v = panel.getChildAt(i);
            if (v instanceof LinearLayout && v != panel.findViewWithTag("aurora_panel_body")) {
                if (((LinearLayout) v).getChildCount() == TABS.length) return (LinearLayout) v;
            }
        }
        return null;
    }

    // ---------------------------------------------------------------- 显示栏（真·图形化终端）
    private static void fillDisplay(final Activity a, LinearLayout b) {
        final TerminalView tv = terminalView(a);
        b.addView(section(a, "◈ 实时生效", "拖字号滑块，终端立刻变"));

        final TextView fv = AuroraUi.mono(a, "字号 14sp", 11, AuroraUi.MINT);
        b.addView(fv, AuroraUi.lp(a, 4));
        SeekBar font = new SeekBar(a);
        font.setMax(20);
        font.setProgress(6);   // 8 + 6 = 14sp
        font.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(SeekBar s, int p, boolean fromUser) {
                int sp = 8 + p;
                fv.setText("字号 " + sp + "sp（实时）");
                if (tv != null) {
                    try {
                        tv.setTextSize((int) TypedValue.applyDimension(
                                TypedValue.COMPLEX_UNIT_SP, sp,
                                a.getResources().getDisplayMetrics()));
                    } catch (Throwable ignored) {}
                }
            }
            @Override public void onStartTrackingTouch(SeekBar s) {}
            @Override public void onStopTrackingTouch(SeekBar s) {}
        });
        b.addView(font, AuroraUi.lp(a, 10));

        b.addView(section(a, "◈ 配色（重进终端生效）", "写 ~/.termux/colors.properties"));
        for (int i = 0; i < AuroraModules.COLOR_NAMES.length; i += 2) {
            LinearLayout line = AuroraUi.row(a);
            for (int k = 0; k < 2 && i + k < AuroraModules.COLOR_NAMES.length; k++) {
                final int idx = i + k;
                TextView chip = AuroraUi.chip(a, AuroraModules.COLOR_NAMES[idx]);
                chip.setGravity(Gravity.CENTER);
                chip.setOnClickListener(new View.OnClickListener() {
                    @Override public void onClick(View v) {
                        boolean ok = AuroraModules.writeText(
                                AuroraModules.colorsFile(a),
                                AuroraModules.colorsProps(idx));
                        toast(a, ok ? "配色已写入 · 点「重进终端」生效" : "写入失败");
                    }
                });
                LinearLayout.LayoutParams lp = half(a);
                if (k == 0) lp.rightMargin = AuroraUi.dp(a, 6);
                line.addView(chip, lp);
            }
            b.addView(line, AuroraUi.lp(a, 6));
        }

        b.addView(section(a, "◈ 外观预设", "写 ~/.termux/termux.properties"));
        for (int i = 0; i < AuroraModules.LOOK_NAMES.length; i += 2) {
            LinearLayout line = AuroraUi.row(a);
            for (int k = 0; k < 2 && i + k < AuroraModules.LOOK_NAMES.length; k++) {
                final int idx = i + k;
                TextView chip = AuroraUi.chip(a, AuroraModules.LOOK_NAMES[idx]);
                chip.setGravity(Gravity.CENTER);
                chip.setOnClickListener(new View.OnClickListener() {
                    @Override public void onClick(View v) {
                        boolean ok = AuroraModules.writeText(
                                AuroraModules.propsFile(a), AuroraModules.lookProps(idx));
                        toast(a, ok ? "已写入 · 重进终端生效" : "写入失败");
                    }
                });
                LinearLayout.LayoutParams lp = half(a);
                if (k == 0) lp.rightMargin = AuroraUi.dp(a, 6);
                line.addView(chip, lp);
            }
            b.addView(line, AuroraUi.lp(a, 6));
        }

        LinearLayout ops = AuroraUi.row(a);
        TextView restart = AuroraUi.button(a, "↻ 重进终端", true);
        TextView def = AuroraUi.button(a, "恢复默认", false);
        TextView bars = AuroraUi.button(a, "⌨ 额外键两行", false);
        ops.addView(restart, third(a)); ops.addView(def, third(a)); ops.addView(bars, third(a));
        restart.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { restartTerminal(a); }
        });
        def.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                AuroraModules.writeText(AuroraModules.propsFile(a),
                        AuroraModules.lookProps(3));
                AuroraModules.writeText(AuroraModules.colorsFile(a),
                        AuroraModules.colorsProps(0));
                toast(a, "已恢复上游默认，重进生效");
            }
        });
        bars.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                AuroraModules.writeText(AuroraModules.propsFile(a),
                        AuroraModules.lookProps(2));
                toast(a, "已写两行额外键，重进生效");
            }
        });
        b.addView(ops, AuroraUi.lp(a, 8));
        b.addView(AuroraUi.text(a,
                "字号用 TerminalView.setTextSize() 实时生效；边距 / 回滚行 / 光标 / "
                        + "额外键栏由上游启动时读取配置，需重进一次。上游读取逻辑未改。",
                10, AuroraUi.SUB, false));
    }

    // ---------------------------------------------------------------- 命令栏：直接注入会话
    private static void fillCommands(final Activity a, LinearLayout b) {
        b.addView(section(a, "◈ 系统命令速查",
                AuroraTools.SYS_NAMES.length + " 条 · 点一下直接在本终端执行"));
        for (int g = 0; g < AuroraTools.SYS_GROUPS.length; g++) {
            int from = AuroraTools.SYS_GROUP_START[g];
            int to = (g + 1 < AuroraTools.SYS_GROUP_START.length)
                    ? AuroraTools.SYS_GROUP_START[g + 1] : AuroraTools.SYS_NAMES.length;
            b.addView(AuroraUi.text(a, "— " + AuroraTools.SYS_GROUPS[g] + " —",
                    10, AuroraUi.BLUE, true));
            for (int i = from; i < to; i += 2) {
                LinearLayout line = AuroraUi.row(a);
                for (int k = 0; k < 2 && i + k < to; k++) {
                    final int idx = i + k;
                    TextView chip = AuroraUi.chip(a, AuroraTools.SYS_NAMES[idx]);
                    chip.setGravity(Gravity.CENTER);
                    chip.setOnClickListener(new View.OnClickListener() {
                        @Override public void onClick(View v) {
                            inject(a, AuroraTools.SYS_CMDS[idx]);
                        }
                    });
                    LinearLayout.LayoutParams lp = half(a);
                    if (k == 0) lp.rightMargin = AuroraUi.dp(a, 6);
                    line.addView(chip, lp);
                }
                b.addView(line, AuroraUi.lp(a, 6));
            }
        }
    }

    // ---------------------------------------------------------------- 插件栏：终端里装
    private static void fillPlugins(final Activity a, LinearLayout b) {
        b.addView(section(a, "◈ 插件 / 运行时速装",
                AuroraModules.PLUGIN_NAMES.length + " 项 · 直接在本终端跑 pkg"));
        for (int g = 0; g < AuroraModules.PLUGIN_GROUPS.length; g++) {
            int from = AuroraModules.PLUGIN_GROUP_START[g];
            int to = (g + 1 < AuroraModules.PLUGIN_GROUP_START.length)
                    ? AuroraModules.PLUGIN_GROUP_START[g + 1] : AuroraModules.PLUGIN_NAMES.length;
            b.addView(AuroraUi.text(a, "— " + AuroraModules.PLUGIN_GROUPS[g] + " —",
                    10, AuroraUi.BLUE, true));
            for (int i = from; i < to; i += 2) {
                LinearLayout line = AuroraUi.row(a);
                for (int k = 0; k < 2 && i + k < to; k++) {
                    final int idx = i + k;
                    TextView chip = AuroraUi.chip(a, AuroraModules.PLUGIN_NAMES[idx]);
                    chip.setGravity(Gravity.CENTER);
                    chip.setOnClickListener(new View.OnClickListener() {
                        @Override public void onClick(View v) {
                            inject(a, AuroraModules.PLUGIN_CMDS[idx]);
                        }
                    });
                    LinearLayout.LayoutParams lp = half(a);
                    if (k == 0) lp.rightMargin = AuroraUi.dp(a, 6);
                    line.addView(chip, lp);
                }
                b.addView(line, AuroraUi.lp(a, 6));
            }
        }
        b.addView(AuroraUi.space(a, 6));
        LinearLayout r = AuroraUi.row(a);
        TextView up = AuroraUi.button(a, "↻ pkg update", true);
        TextView list = AuroraUi.button(a, "📋 已装包", false);
        TextView clean = AuroraUi.button(a, "🧹 apt clean", false);
        r.addView(up, third(a)); r.addView(list, third(a)); r.addView(clean, third(a));
        up.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { inject(a, "pkg update -y && pkg upgrade -y"); }
        });
        list.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { inject(a, "pkg list-installed | head -40"); }
        });
        clean.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { inject(a, "apt clean"); }
        });
        b.addView(r);
    }

    // ---------------------------------------------------------------- 脚本栏：写 home + 注入
    private static void fillScripts(final Activity a, LinearLayout b) {
        b.addView(section(a, "◈ 脚本库",
                AuroraModules.SCRIPT_NAMES.length + " 段 · 保存到 ~/aurora-scripts/ 并运行"));
        for (int i = 0; i < AuroraModules.SCRIPT_NAMES.length; i += 2) {
            LinearLayout line = AuroraUi.row(a);
            for (int k = 0; k < 2 && i + k < AuroraModules.SCRIPT_NAMES.length; k++) {
                final int idx = i + k;
                TextView chip = AuroraUi.chip(a, AuroraModules.SCRIPT_NAMES[idx]);
                chip.setGravity(Gravity.CENTER);
                chip.setOnClickListener(new View.OnClickListener() {
                    @Override public void onClick(View v) {
                        String path = AuroraModules.saveScript(a, idx);
                        if (path == null) { toast(a, "保存失败"); return; }
                        String rel = path.substring(path.indexOf("home/") + 5);
                        inject(a, "sh ~/" + rel);
                    }
                });
                LinearLayout.LayoutParams lp = half(a);
                if (k == 0) lp.rightMargin = AuroraUi.dp(a, 6);
                line.addView(chip, lp);
            }
            b.addView(line, AuroraUi.lp(a, 6));
        }
    }

    // ---------------------------------------------------------------- 工具栏：终端操作 + 上游入口
    private static void fillTools(final Activity a, LinearLayout b) {
        b.addView(section(a, "◈ 终端操作", "直接作用于当前会话"));
        LinearLayout r0 = AuroraUi.row(a);
        String[] n0 = {"⌃C 中断", "清屏", "复制屏幕", "回车"};
        View.OnClickListener[] l0 = {
            new View.OnClickListener() { @Override public void onClick(View v) { ctrlC(a); } },
            new View.OnClickListener() { @Override public void onClick(View v) { inject(a, "clear"); } },
            new View.OnClickListener() { @Override public void onClick(View v) { copyScreen(a); } },
            new View.OnClickListener() { @Override public void onClick(View v) { raw(a, "\n"); } },
        };
        for (int i = 0; i < n0.length; i++) {
            TextView t = AuroraUi.chip(a, n0[i]);
            t.setGravity(Gravity.CENTER);
            t.setOnClickListener(l0[i]);
            r0.addView(t, quarter(a));
        }
        b.addView(r0, AuroraUi.lp(a, 8));

        b.addView(section(a, "◈ 原双击功能 · 终端里点", "手势一个没删"));
        LinearLayout r1 = AuroraUi.row(a);
        String[] n1 = {"左抽屉菜单", "右侧菜单", "工具箱/键盘", "新会话"};
        View.OnClickListener[] l1 = {
            new View.OnClickListener() { @Override public void onClick(View v) { doubleClickAt(a, 0); } },
            new View.OnClickListener() { @Override public void onClick(View v) {
                doubleClickAt(a, a.getResources().getDisplayMetrics().widthPixels - 1);
            } },
            new View.OnClickListener() { @Override public void onClick(View v) {
                doubleClickAt(a, a.getResources().getDisplayMetrics().widthPixels / 2);
            } },
            new View.OnClickListener() { @Override public void onClick(View v) {
                toast(a, "完整终端里用音量上键或菜单 → 新建会话");
            } },
        };
        for (int i = 0; i < n1.length; i++) {
            TextView t = AuroraUi.chip(a, n1[i]);
            t.setGravity(Gravity.CENTER);
            t.setOnClickListener(l1[i]);
            r1.addView(t, quarter(a));
        }
        b.addView(r1, AuroraUi.lp(a, 8));

        b.addView(section(a, "◈ 自定义命令", "重启后仍在"));
        final EditText input = new EditText(a);
        input.setHint("输入命令，例如  df -h $PREFIX");
        input.setTextColor(AuroraUi.TEXT);
        input.setHintTextColor(AuroraUi.SUB);
        input.setTypeface(Typeface.MONOSPACE);
        input.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f);
        input.setBackgroundDrawable(AuroraUi.glass(AuroraUi.CARD_HI, AuroraUi.LINE,
                AuroraUi.dp(a, 12), AuroraUi.dp(a, 1)));
        input.setPadding(AuroraUi.dp(a, 12), AuroraUi.dp(a, 10),
                AuroraUi.dp(a, 12), AuroraUi.dp(a, 10));
        b.addView(input, AuroraUi.lp(a, 8));
        LinearLayout r2 = AuroraUi.row(a);
        TextView run = AuroraUi.button(a, "▶ 注入执行", true);
        TextView save = AuroraUi.button(a, "★ 收藏", false);
        TextView hud = AuroraUi.button(a, "▤ 状态条", false);
        r2.addView(run, third(a)); r2.addView(save, third(a)); r2.addView(hud, third(a));
        run.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                String s = input.getText().toString().trim();
                if (s.length() > 0) inject(a, s);
            }
        });
        save.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                String s = input.getText().toString().trim();
                if (s.length() == 0) return;
                ArrayList<String> l = AuroraModules.customCommands(a);
                l.remove(s); l.add(0, s);
                AuroraModules.saveCustom(a, l);
                toast(a, "已收藏");
            }
        });
        hud.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { showHudAgain(a); }
        });
        b.addView(r2, AuroraUi.lp(a, 8));

        ArrayList<String> saved = AuroraModules.customCommands(a);
        if (!saved.isEmpty()) {
            b.addView(AuroraUi.text(a, "★ 已收藏（点一下执行）", 10, AuroraUi.BLUE, true));
            for (int i = 0; i < Math.min(saved.size(), 10); i += 2) {
                LinearLayout line = AuroraUi.row(a);
                for (int k = 0; k < 2 && i + k < Math.min(saved.size(), 10); k++) {
                    final String cmd = saved.get(i + k);
                    TextView chip = AuroraUi.chip(a, shortName(cmd));
                    chip.setGravity(Gravity.CENTER);
                    chip.setOnClickListener(new View.OnClickListener() {
                        @Override public void onClick(View v) { inject(a, cmd); }
                    });
                    LinearLayout.LayoutParams lp = half(a);
                    if (k == 0) lp.rightMargin = AuroraUi.dp(a, 6);
                    line.addView(chip, lp);
                }
                b.addView(line, AuroraUi.lp(a, 6));
            }
        }

        b.addView(section(a, "◈ 终端状态", "实时读取上游对象"));
        TerminalView tv = terminalView(a);
        StringBuilder st = new StringBuilder();
        try {
            st.append("TerminalView  ").append(tv == null ? "✗" : "✓").append('\n');
            if (tv != null && tv.getCurrentSession() != null) {
                st.append("当前会话 pid  ").append(tv.getCurrentSession().getPid()).append('\n');
            }
            st.append("bootstrap  ")
                    .append(AuroraModules.bootstrapReady(a) ? "✓ 已解压" : "✗ 未解压").append('\n');
            st.append("配置文件  ")
                    .append(AuroraModules.propsFile(a).isFile() ? "✓" : "✗")
                    .append(" termux.properties\n")
                    .append("上游版本  ").append(AuroraModules.UPSTREAM_VERSION).append('\n')
                    .append("极光版本  ").append(AuroraTools.AURORA_VERSION);
        } catch (Throwable t) {
            st.append("读取失败（不影响终端）");
        }
        TextView mono = AuroraUi.mono(a, st.toString(), 10, AuroraUi.TEXT);
        mono.setPadding(AuroraUi.dp(a, 12), AuroraUi.dp(a, 12),
                AuroraUi.dp(a, 12), AuroraUi.dp(a, 12));
        mono.setBackgroundDrawable(AuroraUi.glass(AuroraUi.TERM_BG, AuroraUi.LINE,
                AuroraUi.dp(a, 12), AuroraUi.dp(a, 1)));
        b.addView(mono);
    }

    // ---------------------------------------------------------------- ④ 上游抽屉里追加卡片
    private static void addMenuCard(final Activity a) {
        try {
            Field f = TermuxActivity.class.getDeclaredField("mLayoutMenuAll");
            f.setAccessible(true);
            Object o = f.get(a);
            if (!(o instanceof View)) return;
            View menu = (View) o;
            ScrollView sv = (ScrollView) menu.findViewById(R.id.scrollView_main);
            if (sv == null) return;
            LinearLayout box = (LinearLayout) sv.getChildAt(0);
            if (box == null || box.findViewWithTag(TAG_MENU_CARD) != null) return;

            LinearLayout card = new LinearLayout(a);
            card.setTag(TAG_MENU_CARD);
            card.setOrientation(LinearLayout.VERTICAL);
            card.setBackgroundDrawable(AuroraUi.glass(0xFF14243A, AuroraUi.MINT,
                    AuroraUi.dp(a, 14), AuroraUi.dp(a, 1)));
            card.setPadding(AuroraUi.dp(a, 14), AuroraUi.dp(a, 12),
                    AuroraUi.dp(a, 14), AuroraUi.dp(a, 12));
            card.addView(AuroraUi.text(a, "✦ 极光终端图形面板", 15, AuroraUi.TEXT, true));
            card.addView(AuroraUi.text(a, "显示 / 命令 / 插件 / 脚本，全在终端里",
                    11, AuroraUi.SUB, false));
            LinearLayout row = AuroraUi.row(a);
            String[] ns = {"显示", "命令", "插件", "脚本"};
            for (int i = 0; i < ns.length; i++) {
                final int idx = i;
                TextView t = AuroraUi.chip(a, ns[i]);
                t.setGravity(Gravity.CENTER);
                t.setOnClickListener(new View.OnClickListener() {
                    @Override public void onClick(View v) {
                        open(a, idx == 0 ? 0 : idx == 1 ? 1 : idx == 2 ? 2 : 3);
                    }
                });
                row.addView(t, quarter(a));
            }
            card.addView(row);
            box.addView(card, Math.min(1, box.getChildCount()),
                    AuroraUi.lp(a, 10));
        } catch (Throwable ignored) {
            // 反射失败也不影响上游菜单（原功能全在）
        }
    }

    // ---------------------------------------------------------------- 终端交互原语
    private static TerminalView terminalView(Activity a) {
        try { return (TerminalView) a.findViewById(R.id.terminal_view); }
        catch (Throwable t) { return null; }
    }

    /** 把一条命令真正写进当前终端会话并执行。 */
    private static void inject(Activity a, String cmd) {
        TerminalView tv = terminalView(a);
        if (tv != null) {
            try {
                tv.sendTextToTerminal(cmd + "\n");
                toast(a, "已执行 → " + shortName(cmd));
                return;
            } catch (Throwable ignored) {}
        }
        copy(a, "cmd", cmd);
        toast(a, "终端视图暂不可用，已复制：" + cmd);
    }

    private static void raw(Activity a, String s) {
        TerminalView tv = terminalView(a);
        if (tv == null) return;
        try { tv.sendTextToTerminal(s); } catch (Throwable ignored) {}
    }

    private static void ctrlC(Activity a) {
        TerminalView tv = terminalView(a);
        try {
            if (tv != null && tv.getCurrentSession() != null) {
                tv.getCurrentSession().write(new byte[]{3}, 0, 1);
                toast(a, "已发送 Ctrl+C");
            }
        } catch (Throwable t) { toast(a, "发送失败"); }
    }

    private static void copyScreen(Activity a) {
        TerminalView tv = terminalView(a);
        String s = null;
        try { if (tv != null) s = tv.getVisibleTerminalText(); } catch (Throwable ignored) {}
        if (s == null || s.length() == 0) { toast(a, "屏幕无文本"); return; }
        copy(a, "screen", s);
        toast(a, "已复制当前屏幕文本");
    }

    private static void doubleClickAt(Activity a, float x) {
        try {
            ((TermuxActivity) a).doubleClicke(x);
            close(a);
        } catch (Throwable t) { toast(a, "上游菜单调用失败，手势仍可用"); }
    }

    private static void restartTerminal(Activity a) {
        try {
            Intent i = new Intent(a, a.getClass());
            i.addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_NEW_TASK);
            a.startActivity(i);
            a.finish();
        } catch (Throwable t) { toast(a, "请手动退出重进一次终端"); }
    }

    // ---------------------------------------------------------------- 面板开合
    private static void toggle(Activity a) {
        View root = findRoot(a);
        if (root == null) return;
        if (root.getVisibility() == View.VISIBLE) close(a);
        else { root.setVisibility(View.VISIBLE); animatePanel(root); }
    }

    private static void animatePanel(View root) {
        View panel = root.findViewWithTag("aurora_panel_box");
        if (panel == null) return;
        panel.setTranslationY(panel.getHeight() > 0 ? panel.getHeight() : 600f);
        panel.animate().translationY(0f).setDuration(200).start();
    }

    private static void close(final Activity a) {
        final View root = findRoot(a);
        if (root == null) return;
        View panel = root.findViewWithTag("aurora_panel_box");
        if (panel != null) {
            panel.animate().translationY(panel.getHeight() > 0 ? panel.getHeight() : 600f)
                    .setDuration(160).withEndAction(new Runnable() {
                        @Override public void run() {
                            // root 由外层引用在下面统一隐藏
                        }
                    }).start();
        }
        root.postDelayed(new Runnable() {
            @Override public void run() { root.setVisibility(View.GONE); }
        }, 170);
    }

    // ---------------------------------------------------------------- 小工具
    private static View section(Activity a, String title, String hint) {
        LinearLayout r = AuroraUi.sectionRow(a, title, hint);
        r.setPadding(0, AuroraUi.dp(a, 8), 0, AuroraUi.dp(a, 4));
        return r;
    }

    private static LinearLayout.LayoutParams half(Activity a) {
        return new LinearLayout.LayoutParams(0,
                LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
    }

    private static LinearLayout.LayoutParams third(Activity a) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0,
                LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        lp.rightMargin = AuroraUi.dp(a, 4);
        return lp;
    }

    private static LinearLayout.LayoutParams quarter(Activity a) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0,
                LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        lp.rightMargin = AuroraUi.dp(a, 3);
        return lp;
    }

    private static String shortName(String cmd) {
        String s = cmd.replace('\n', ' ').trim();
        return s.length() > 26 ? s.substring(0, 26) + "…" : s;
    }

    private static void copy(Activity a, String label, String s) {
        try {
            ClipboardManager cm = (ClipboardManager) a.getSystemService(Context.CLIPBOARD_SERVICE);
            if (cm != null) cm.setPrimaryClip(ClipData.newPlainText(label, s));
        } catch (Throwable ignored) {}
    }

    private static void toast(Activity a, String s) {
        try { Toast.makeText(a, s, Toast.LENGTH_SHORT).show(); }
        catch (Throwable ignored) {}
    }
}
