package com.termux.aurora.term;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.DialogInterface;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Typeface;
import android.text.Editable;
import android.text.TextWatcher;
import android.os.Handler;
import android.os.Looper;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.ProgressBar;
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
 *  ③ 可展开的半屏控制面板：显示 / 命令 / 插件 / 脚本 / 工具 / 历史 / 设置 / 表单 / 宏 九栏
 *     （v1.2.0 新增：底部上滑/左滑图形抽屉、命令行点选拼装、内网穿透表单、上游信息卡）
 *  ④ v1.2.0：底部上滑 / 左滑呼出图形快捷菜单，右滑 / 下滑回终端；
 *     菜单内含安装进度图形卡（把 pkg 输出解析成进度条），命令拼装器与输出速览。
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
    private static final String KEY_FAB = "fab_on";
    private static final String KEY_FONT = "font_sp";
    private static final String KEY_TAB = "last_tab";
    private static final String KEY_CONFIRM = "confirm_run";
    private static final String KEY_PANEL_H = "panel_h";     // 0=50% 1=66% 2=85%
    private static final String KEY_FAB_X = "fab_x";
    private static final String KEY_FAB_Y = "fab_y";
    private static final String KEY_GESTURE = "gesture_on";        // v1.2.0 全局手势总开关
    private static final String KEY_GESTURE_SENS = "gesture_sens"; // 0=灵敏 1=标准 2=迟钝
    private static final String TAG_DRAWER = "aurora_bottom_drawer";
    private static final String TAG_DRAWER_MASK = "aurora_drawer_mask";
    private static final java.util.WeakHashMap<View, Boolean> GESTURE_INSTALLED =
            new java.util.WeakHashMap<View, Boolean>();
    private static final java.util.WeakHashMap<Activity, Runnable> PROGRESS_LOOPS =
            new java.util.WeakHashMap<Activity, Runnable>();

    private static final String[] TABS = {
            "显示", "命令", "插件", "脚本", "工具", "历史", "设置", "表单", "宏",
    };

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
            addBottomDrawer(a, content);
            installGestures(a);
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

    /** v1.0.7：Activity 本身没有 findViewWithTag()，必须经 content View 查。 */
    private static View findTagged(Activity a, Object tag) {
        ViewGroup c = (ViewGroup) a.findViewById(android.R.id.content);
        return c == null ? null : c.findViewWithTag(tag);
    }

    // ---------------------------------------------------------------- ① 顶部状态条
    private static void addHud(final Activity a, final ViewGroup content) {
        SharedPreferences p = a.getSharedPreferences(PREF, Context.MODE_PRIVATE);
        // v1.0.9：默认不显示。图117 里那条青色圆角状态条挤掉了终端第一行，
        // 改成默认隐藏、更薄、贴边；「工具」「设置」栏随时可再打开。
        if (!p.getBoolean(KEY_HUD, false)) return;

        final LinearLayout hud = new LinearLayout(a);
        hud.setTag(TAG_HUD);
        hud.setOrientation(LinearLayout.HORIZONTAL);
        hud.setGravity(Gravity.CENTER_VERTICAL);
        hud.setBackgroundDrawable(AuroraUi.glass(0xE00A1424, AuroraUi.MINT,
                AuroraUi.dp(a, 2), 0));
        // 作为布局子项**挤开**终端，不再浮在文字上；v1.0.9 压到 2dp 贴边细条
        hud.setPadding(AuroraUi.dp(a, 10), AuroraUi.dp(a, 2),
                AuroraUi.dp(a, 6), AuroraUi.dp(a, 2));

        final TextView info = AuroraUi.mono(a, "", 8, AuroraUi.MINT);
        info.setSingleLine(true);
        hud.addView(info, new LinearLayout.LayoutParams(0,
                LinearLayout.LayoutParams.WRAP_CONTENT, 1f));

        TextView gear = AuroraUi.chip(a, "⚙");
        gear.setTextColor(AuroraUi.MINT);
        gear.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f);
        gear.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { toggle(a); }
        });
        hud.addView(gear);

        TextView x = AuroraUi.chip(a, "×");
        x.setTextColor(AuroraUi.SUB);
        x.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f);
        x.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                hud.setVisibility(View.GONE);
                a.getSharedPreferences(PREF, Context.MODE_PRIVATE)
                        .edit().putBoolean(KEY_HUD, false).apply();
                toast(a, "状态条已隐藏，「工具」栏可重新打开");
            }
        });
        hud.addView(x);

        // 关键：插进 activity_termux_content 的第 0 项，终端 RelativeLayout 被自然下移，
        // 不再出现图116 那种「状态条盖住 ~ $ 命令行」的叠字。
        boolean inserted = false;
        try {
            View host = a.findViewById(R.id.activity_termux_content);
            if (host instanceof LinearLayout) {
                ((LinearLayout) host).addView(hud, 0,
                        new LinearLayout.LayoutParams(
                                LinearLayout.LayoutParams.MATCH_PARENT,
                                LinearLayout.LayoutParams.WRAP_CONTENT));
                inserted = true;
            }
        } catch (Throwable ignored) {}
        if (!inserted) {
            // 兜底：极少数机型找不到宿主时仍用 overlay，但压低高度并半透明
            hud.setAlpha(0.75f);
            FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(
                    FrameLayout.LayoutParams.MATCH_PARENT,
                    FrameLayout.LayoutParams.WRAP_CONTENT, Gravity.TOP);
            lp.topMargin = AuroraUi.dp(a, 2);
            content.addView(hud, lp);
        }

        final Handler h = new Handler(Looper.getMainLooper());
        final Runnable tick = new Runnable() {
            @Override public void run() {
                if (a.isFinishing() || a.isDestroyed()
                        || hud.getVisibility() != View.VISIBLE) return;
                String ses = "—";
                try {
                    TerminalView tv = terminalView(a);
                    if (tv != null && tv.getCurrentSession() != null)
                        ses = "pid " + tv.getCurrentSession().getPid();
                } catch (Throwable ignored) {}
                info.setText("● " + ses + " · aarch64 · "
                        + new SimpleDateFormat("HH:mm", Locale.CHINA).format(new Date()));
                h.postDelayed(this, 15000);
            }
        };
        tick.run();
    }

    private static void showHudAgain(Activity a) {
        a.getSharedPreferences(PREF, Context.MODE_PRIVATE)
                .edit().putBoolean(KEY_HUD, true).apply();
        View hud = findTagged(a, TAG_HUD);
        if (hud != null) { hud.setVisibility(View.VISIBLE); toast(a, "状态条已开启"); }
        else toast(a, "状态条已开启，重进终端生效");
    }

    private static void toggleHud(Activity a) {
        SharedPreferences p = a.getSharedPreferences(PREF, Context.MODE_PRIVATE);
        boolean on = !p.getBoolean(KEY_HUD, false);
        p.edit().putBoolean(KEY_HUD, on).apply();
        View hud = findTagged(a, TAG_HUD);
        if (hud != null) hud.setVisibility(on ? View.VISIBLE : View.GONE);
        toast(a, on ? "状态条已开启" : "状态条已隐藏");
    }

    // ---------------------------------------------------------------- ② 悬浮球 + ③ 面板
    private static void addFab(final Activity a, ViewGroup content) {
        TextView fab = AuroraUi.chip(a, "⚙");
        fab.setTag(TAG_FAB);
        fab.setTextColor(AuroraUi.MINT);
        fab.setTextSize(TypedValue.COMPLEX_UNIT_SP, 17f);
        fab.setAlpha(0.60f);
        fab.setGravity(Gravity.CENTER);
        AuroraUi.press(fab);
        final SharedPreferences pref = a.getSharedPreferences(PREF, Context.MODE_PRIVATE);
        if (!pref.getBoolean(KEY_FAB, true)) fab.setVisibility(View.GONE);
        fab.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { toggle(a); }
        });
        // v1.0.8：长按改为「拖动位置」，隐藏/恢复交给「工具」「设置」栏的开关，
        // 避免长按事件与拖动互相抢。位置写进 SharedPreferences，重进终端仍记住。
        final FrameLayout.LayoutParams flp = new FrameLayout.LayoutParams(
                AuroraUi.dp(a, 38), AuroraUi.dp(a, 38),
                Gravity.BOTTOM | Gravity.RIGHT);
        int sx = pref.getInt(KEY_FAB_X, -1);
        int sy = pref.getInt(KEY_FAB_Y, -1);
        flp.rightMargin = sx >= 0 ? sx : AuroraUi.dp(a, 12);
        flp.bottomMargin = sy >= 0 ? sy : AuroraUi.dp(a, 96);
        fab.setOnTouchListener(new View.OnTouchListener() {
            private int downX, downY, downR, downB;
            private boolean dragging;

            @Override public boolean onTouch(View v, MotionEvent e) {
                switch (e.getActionMasked()) {
                    case MotionEvent.ACTION_DOWN:
                        downX = (int) e.getRawX();
                        downY = (int) e.getRawY();
                        downR = flp.rightMargin;
                        downB = flp.bottomMargin;
                        dragging = false;
                        return false;   // 交给 View 处理点击
                    case MotionEvent.ACTION_MOVE:
                        int dx = downX - (int) e.getRawX();
                        int dy = (int) e.getRawY() - downY;
                        if (Math.abs(dx) + Math.abs(dy) > 12) {
                            dragging = true;
                            v.cancelLongPress();
                        }
                        if (dragging) {
                            flp.rightMargin = Math.max(0, downR + dx);
                            flp.bottomMargin = Math.max(0, downB - dy);
                            v.setLayoutParams(flp);
                            return true;
                        }
                        return false;
                    case MotionEvent.ACTION_UP:
                        if (dragging) {
                            pref.edit()
                                    .putInt(KEY_FAB_X, flp.rightMargin)
                                    .putInt(KEY_FAB_Y, flp.bottomMargin)
                                    .apply();
                            toast(a, "悬浮球位置已记住");
                            dragging = false;
                            return true;   // 拖动结束不当成点击
                        }
                        return false;
                    case MotionEvent.ACTION_CANCEL:
                        dragging = false;
                        return false;
                }
                return false;
            }
        });
        content.addView(fab, flp);

        final FrameLayout root = new FrameLayout(a);
        root.setTag(TAG_ROOT);
        root.setVisibility(View.GONE);
        root.setClickable(true);
        // v1.0.8：面板打开时按系统返回键先收面板，不直接退出终端
        root.setFocusableInTouchMode(true);
        root.setOnKeyListener(new View.OnKeyListener() {
            @Override public boolean onKey(View v, int code, KeyEvent e) {
                if (code == KeyEvent.KEYCODE_BACK
                        && e.getAction() == KeyEvent.ACTION_UP
                        && v.getVisibility() == View.VISIBLE) {
                    close(a);
                    return true;
                }
                return false;
            }
        });

        View mask = new View(a);
        mask.setBackgroundColor(0xAA04070E);
        mask.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { close(a); }
        });
        root.addView(mask, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT));

        final LinearLayout panel = new LinearLayout(a);
        panel.setTag("aurora_panel_box");
        panel.setOrientation(LinearLayout.VERTICAL);
        panel.setBackgroundDrawable(AuroraUi.glass(0xF80B1424, AuroraUi.MINT,
                AuroraUi.dp(a, 20), AuroraUi.dp(a, 1)));
        panel.setPadding(AuroraUi.dp(a, 14), AuroraUi.dp(a, 12),
                AuroraUi.dp(a, 14), AuroraUi.dp(a, 12));

        LinearLayout head = AuroraUi.row(a);
        LinearLayout titles = new LinearLayout(a);
        titles.setOrientation(LinearLayout.VERTICAL);
        TextView title = AuroraUi.text(a, "⌨ 终端图形控制台", 16, AuroraUi.TEXT, true);
        title.setTag("aurora_panel_title");
        titles.addView(title);
        TextView sub = AuroraUi.text(a, "极光 v1.1.0 · 当前 显示", 10, AuroraUi.SUB, false);
        sub.setTag("aurora_panel_sub");
        titles.addView(sub);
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

        // v1.0.8：7 栏放一行太挤，套 HorizontalScrollView 横滑；tag 仍可直接找到
        HorizontalScrollView tabScroll = new HorizontalScrollView(a);
        tabScroll.setHorizontalScrollBarEnabled(false);
        tabScroll.setFillViewport(true);
        final LinearLayout tabRow = AuroraUi.row(a);
        tabRow.setTag("aurora_tab_row_holder");
        for (int i = 0; i < TABS.length; i++) {
            final int idx = i;
            TextView t = AuroraUi.chip(a, TABS[i], i == 0);
            t.setGravity(Gravity.CENTER);
            t.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) { switchTab(a, panel, idx); }
            });
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    AuroraUi.dp(a, 62), LinearLayout.LayoutParams.WRAP_CONTENT);
            if (i > 0) lp.leftMargin = AuroraUi.dp(a, 4);
            tabRow.addView(t, lp);
        }
        LinearLayout tabWrap = new LinearLayout(a);
        tabWrap.setOrientation(LinearLayout.VERTICAL);
        tabWrap.addView(tabRow, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT));
        final View indicator = new View(a);
        indicator.setTag("aurora_tab_indicator");
        indicator.setBackgroundColor(AuroraUi.MINT);
        LinearLayout.LayoutParams ilp = new LinearLayout.LayoutParams(
                AuroraUi.dp(a, 62), AuroraUi.dp(a, 2));
        ilp.topMargin = AuroraUi.dp(a, 4);
        tabWrap.addView(indicator, ilp);
        tabScroll.addView(tabWrap, new HorizontalScrollView.LayoutParams(
                HorizontalScrollView.LayoutParams.WRAP_CONTENT,
                HorizontalScrollView.LayoutParams.WRAP_CONTENT));
        panel.addView(tabScroll, AuroraUi.lp(a, 6));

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

        // v1.1.0：底部常驻操作条，不随内容滚动；窄屏也够得着 Ctrl+C
        LinearLayout footer = AuroraUi.row(a);
        footer.setTag("aurora_panel_footer");
        footer.setBackgroundDrawable(AuroraUi.glass(0xF20B1424, AuroraUi.LINE,
                AuroraUi.dp(a, 12), AuroraUi.dp(a, 1)));
        footer.setPadding(AuroraUi.dp(a, 8), AuroraUi.dp(a, 7),
                AuroraUi.dp(a, 8), AuroraUi.dp(a, 7));
        String[] fn = {"⌃C 停止", "🧹 清屏", "📋 复制屏", "💾 存屏", "✕ 收起"};
        for (int i = 0; i < fn.length; i++) {
            final int fi = i;
            TextView t = AuroraUi.chip(a, fn[i]);
            t.setGravity(Gravity.CENTER);
            t.setTextSize(TypedValue.COMPLEX_UNIT_SP, 10f);
            t.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) {
                    switch (fi) {
                        case 0: ctrlC(a); break;
                        case 1: inject(a, "clear"); break;
                        case 2: copyScreen(a); break;
                        case 3: saveScreenLog(a); break;
                        default: close(a); break;
                    }
                }
            });
            footer.addView(t, new LinearLayout.LayoutParams(0,
                    LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        }
        panel.addView(footer, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT));

        FrameLayout.LayoutParams plp = new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                (int) (a.getResources().getDisplayMetrics().heightPixels
                        * panelFraction(pref.getInt(KEY_PANEL_H, 1))),
                Gravity.BOTTOM);
        root.addView(panel, plp);
        content.addView(root, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT));

        int last = a.getSharedPreferences(PREF, Context.MODE_PRIVATE)
                .getInt(KEY_TAB, 0);
        switchTab(a, panel, (last < 0 || last >= TABS.length) ? 0 : last);
    }

    private static void switchTab(final Activity a, final LinearLayout panel, int idx) {
        final int safe = (idx < 0 || idx >= TABS.length) ? 0 : idx;
        a.getSharedPreferences(PREF, Context.MODE_PRIVATE)
                .edit().putInt(KEY_TAB, safe).apply();

        // 标题 + 副标题显示当前栏名、版本与时间，9 栏时不容易迷路
        try {
            TextView title = (TextView) panel.findViewWithTag("aurora_panel_title");
            if (title != null) title.setText("⌨ " + TABS[safe] + " · 极光控制台");
            TextView sub = (TextView) panel.findViewWithTag("aurora_panel_sub");
            if (sub != null) sub.setText("极光 " + AuroraTools.AURORA_VERSION
                    + " · 上游 " + AuroraModules.UPSTREAM_VERSION
                    + " · " + new SimpleDateFormat("HH:mm", Locale.CHINA)
                            .format(new Date()));
            View ind = panel.findViewWithTag("aurora_tab_indicator");
            if (ind != null) {
                ind.animate()
                        .translationX(safe * (AuroraUi.dp(a, 62) + AuroraUi.dp(a, 4)))
                        .setDuration(160).start();
            }
        } catch (Throwable ignored) {}

        LinearLayout tabRow = (LinearLayout) panel.findViewWithTag("aurora_tab_row_holder");
        ViewGroup tr = tabRow != null ? tabRow : findTabRow(panel);
        if (tr != null) {
            for (int i = 0; i < tr.getChildCount() && i < TABS.length; i++) {
                View v = tr.getChildAt(i);
                if (v instanceof TextView) {
                    ((TextView) v).setTextColor(i == safe ? AuroraUi.MINT : AuroraUi.SUB);
                    v.setBackgroundDrawable(i == safe
                            ? AuroraUi.glass(0xFF16342F, AuroraUi.MINT,
                                    AuroraUi.dp(a, 11), AuroraUi.dp(a, 1))
                            : AuroraUi.glass(AuroraUi.CARD_HI, AuroraUi.LINE,
                                    AuroraUi.dp(a, 11), AuroraUi.dp(a, 1)));
                }
            }
            // v1.0.9：8 栏横滑，把选中项滚到可见区域中央
            try {
                if (tr.getParent() instanceof HorizontalScrollView && safe < tr.getChildCount()) {
                    final HorizontalScrollView hsv = (HorizontalScrollView) tr.getParent();
                    final View sel = tr.getChildAt(safe);
                    if (sel != null) hsv.post(new Runnable() {
                        @Override public void run() {
                            int x = sel.getLeft() - (hsv.getWidth() - sel.getWidth()) / 2;
                            hsv.smoothScrollTo(Math.max(0, x), 0);
                        }
                    });
                }
            } catch (Throwable ignored) {}
        }
        LinearLayout body = (LinearLayout) panel.findViewWithTag("aurora_panel_content");
        if (body == null) {
            ScrollView sv = (ScrollView) panel.findViewWithTag("aurora_panel_body");
            body = sv == null ? null : (LinearLayout) sv.findViewWithTag("aurora_panel_content");
        }
        if (body == null) return;
        final LinearLayout target = body;
        target.removeAllViews();
        // v1.0.8：任意一栏渲染异常都只在这一栏显示错误，绝不把崩溃抛回上游终端
        try {
            switch (safe) {
                case 0: fillDisplay(a, target); break;
                case 1: fillCommands(a, target); break;
                case 2: fillPlugins(a, target); break;
                case 3: fillScripts(a, target); break;
                case 4: fillTools(a, target); break;
                case 5: fillHistory(a, target); break;
                case 6: fillSettings(a, target); break;
                case 7: fillForms(a, target); break;
                case 8: fillMacros(a, target); break;
                default: fillDisplay(a, target); break;
            }
        } catch (Throwable t) {
            target.removeAllViews();
            target.addView(AuroraUi.text(a,
                    "这一栏渲染失败（终端不受影响）：" + t.getClass().getSimpleName(),
                    11, AuroraUi.SUB, false));
            TextView retry = AuroraUi.button(a, "↻ 重新加载本栏", true);
            retry.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) { switchTab(a, panel, safe); }
            });
            target.addView(retry);
        }
        // 切栏后回到顶部
        try {
            ScrollView sv = (ScrollView) panel.findViewWithTag("aurora_panel_body");
            if (sv != null) sv.scrollTo(0, 0);
        } catch (Throwable ignored) {}
    }

    private static float panelFraction(int hp) {
        return hp == 0 ? 0.50f : (hp == 2 ? 0.85f : 0.66f);
    }

    private static void applyPanelHeight(Activity a, View panel, int hp) {
        if (panel == null) return;
        try {
            ViewGroup.LayoutParams lp = panel.getLayoutParams();
            lp.height = (int) (a.getResources().getDisplayMetrics().heightPixels
                    * panelFraction(hp));
            panel.setLayoutParams(lp);
        } catch (Throwable ignored) {}
    }

    private static LinearLayout findPanel(Activity a) {
        View root = findRoot(a);
        if (root == null) return null;
        View v = root.findViewWithTag("aurora_panel_box");
        return v instanceof LinearLayout ? (LinearLayout) v : null;
    }

    private static LinearLayout findTabRow(LinearLayout panel) {
        View tagged = panel.findViewWithTag("aurora_tab_row_holder");
        if (tagged instanceof LinearLayout) return (LinearLayout) tagged;
        return null;   // 不再靠 childCount 猜，避免误伤其它行
    }

    // ---------------------------------------------------------------- 显示栏（真·图形化终端）
    private static void fillDisplay(final Activity a, final LinearLayout b) {
        final TerminalView tv = terminalView(a);
        final SharedPreferences pref = a.getSharedPreferences(PREF, Context.MODE_PRIVATE);
        b.addView(section(a, "◈ 实时生效", "拖字号滑块，终端立刻变；重进后仍记住"));

        final int initSp = pref.getInt(KEY_FONT, 14);
        final TextView fv = AuroraUi.mono(a, "字号 " + initSp + "sp（实时）", 11, AuroraUi.MINT);
        b.addView(fv, AuroraUi.lp(a, 4));
        SeekBar font = new SeekBar(a);
        font.setMax(20);
        font.setProgress(Math.max(0, Math.min(20, initSp - 8)));
        font.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(SeekBar s, int p, boolean fromUser) {
                int sp = 8 + p;
                fv.setText("字号 " + sp + "sp（实时）");
                pref.edit().putInt(KEY_FONT, sp).apply();
                applyFontSize(a, tv, sp);
                View d = b.findViewWithTag("aurora_font_demo");
                if (d instanceof TextView)
                    ((TextView) d).setTextSize(TypedValue.COMPLEX_UNIT_SP, sp);
            }
            @Override public void onStartTrackingTouch(SeekBar s) {}
            @Override public void onStopTrackingTouch(SeekBar s) {}
        });
        b.addView(font, AuroraUi.lp(a, 6));
        // v1.1.0：字号实时预览，不用退出面板去终端里看效果
        final TextView demo = AuroraUi.mono(a,
                "$ python --version\nPython 3.14.10\n$ pkg install git\nHit:1 stable InRelease",
                12, AuroraUi.TEXT);
        demo.setPadding(AuroraUi.dp(a, 12), AuroraUi.dp(a, 12),
                AuroraUi.dp(a, 12), AuroraUi.dp(a, 12));
        demo.setBackgroundDrawable(AuroraUi.glass(AuroraUi.TERM_BG, AuroraUi.LINE,
                AuroraUi.dp(a, 12), AuroraUi.dp(a, 1)));
        demo.setTextSize(TypedValue.COMPLEX_UNIT_SP, initSp);
        demo.setTag("aurora_font_demo");
        b.addView(AuroraUi.text(a, "◈ 实时预览（随字号滑块变化）", 10, AuroraUi.SUB, false));
        b.addView(demo, AuroraUi.lp(a, 8));
        // 进面板时把已保存字号重新应用一次（上游重建 TerminalView 后会丢）
        applyFontSize(a, tv, initSp);

        LinearLayout r0 = AuroraUi.row(a);
        TextView minus = AuroraUi.button(a, "A− 缩小", false);
        TextView plus = AuroraUi.button(a, "A＋ 放大", false);
        TextView resetFont = AuroraUi.button(a, "↺ 14sp", false);
        r0.addView(minus, third(a)); r0.addView(plus, third(a)); r0.addView(resetFont, third(a));
        minus.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { nudgeFont(a, tv, fv, -1); }
        });
        plus.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { nudgeFont(a, tv, fv, +1); }
        });
        resetFont.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { setFont(a, tv, fv, 14); }
        });
        b.addView(r0, AuroraUi.lp(a, 6));

        // v1.0.9：图117 字太大导致每行折行，给三档预设一键回到合适字号
        LinearLayout preset = AuroraUi.row(a);
        String[] pn = {"A 小 10", "A 中 14", "A 大 18"};
        final int[] pv = {10, 14, 18};
        for (int i = 0; i < pn.length; i++) {
            final int sp = pv[i];
            TextView t = AuroraUi.chip(a, pn[i]);
            t.setGravity(Gravity.CENTER);
            t.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) { setFont(a, tv, fv, sp); }
            });
            preset.addView(t, third(a));
        }
        b.addView(preset, AuroraUi.lp(a, 10));
        b.addView(AuroraUi.text(a,
                "窄屏建议 10~12sp：字号越大每行越容易折行（图117 那条 sh 命令就是折行，不是被截断）",
                10, AuroraUi.SUB, false));

        b.addView(section(a, "◈ 配色（重进终端生效）", "写 ~/.termux/colors.properties"));
        for (int i = 0; i < AuroraModules.COLOR_NAMES.length; i += 2) {
            LinearLayout line = AuroraUi.row(a);
            for (int k = 0; k < 2 && i + k < AuroraModules.COLOR_NAMES.length; k++) {
                final int idx = i + k;
                TextView chip = AuroraUi.chip(a, AuroraModules.COLOR_NAMES[idx]);
                chip.setGravity(Gravity.CENTER);
                chip.setOnClickListener(new View.OnClickListener() {
                    @Override public void onClick(View v) {
                        // v1.0.7：整段包 try，任何异常只提示，绝不把崩溃抛回上游
                        try {
                            String body = AuroraModules.colorsProps(idx);
                            boolean ok = AuroraModules.writeText(
                                    AuroraModules.colorsFile(a), body);
                            toast(a, ok ? "配色已写入 · 点「重进终端」生效" : "写入失败");
                        } catch (Throwable t) {
                            toast(a, "配色应用失败（已忽略，不影响终端）");
                        }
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
                        try {
                            boolean ok = AuroraModules.writeText(
                                    AuroraModules.propsFile(a), AuroraModules.lookProps(idx));
                            toast(a, ok ? "已写入 · 重进终端生效" : "写入失败");
                        } catch (Throwable t) {
                            toast(a, "外观应用失败（已忽略，不影响终端）");
                        }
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
                "字号用 TerminalView.setTextSize() 实时生效并持久化；边距 / 回滚行 / 光标 / "
                        + "额外键栏由上游启动时读取配置，需重进一次。上游读取逻辑未改。",
                10, AuroraUi.SUB, false));
    }

    private static void applyFontSize(Activity a, TerminalView tv, int sp) {
        if (tv == null) return;
        try {
            tv.setTextSize((int) TypedValue.applyDimension(
                    TypedValue.COMPLEX_UNIT_SP, sp,
                    a.getResources().getDisplayMetrics()));
        } catch (Throwable ignored) {}
    }

    private static void setFont(Activity a, TerminalView tv, TextView label, int sp) {
        int v = Math.max(8, Math.min(28, sp));
        a.getSharedPreferences(PREF, Context.MODE_PRIVATE)
                .edit().putInt(KEY_FONT, v).apply();
        label.setText("字号 " + v + "sp（实时）");
        applyFontSize(a, tv, v);
    }

    private static void nudgeFont(Activity a, TerminalView tv, TextView label, int d) {
        int cur = a.getSharedPreferences(PREF, Context.MODE_PRIVATE)
                .getInt(KEY_FONT, 14);
        setFont(a, tv, label, cur + d);
    }

    // ---------------------------------------------------------------- 命令栏：直接注入会话
    private static void fillCommands(final Activity a, LinearLayout b) {
        b.addView(section(a, "◈ 系统命令速查",
                AuroraTools.SYS_NAMES.length + " 条 · 点一下直接在本终端执行"));

        EditText search = new EditText(a);
        search.setHint("🔎 过滤命令，如 磁盘 / 网络 / cpu");
        search.setTextColor(AuroraUi.TEXT);
        search.setHintTextColor(AuroraUi.SUB);
        search.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f);
        search.setSingleLine(true);
        search.setBackgroundDrawable(AuroraUi.glass(AuroraUi.CARD_HI, AuroraUi.LINE,
                AuroraUi.dp(a, 12), AuroraUi.dp(a, 1)));
        search.setPadding(AuroraUi.dp(a, 12), AuroraUi.dp(a, 9),
                AuroraUi.dp(a, 12), AuroraUi.dp(a, 9));
        b.addView(search, AuroraUi.lp(a, 8));

        final LinearLayout hits = new LinearLayout(a);
        hits.setOrientation(LinearLayout.VERTICAL);
        b.addView(hits);
        renderCommandRows(a, hits, "");
        search.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int x, int y, int z) {}
            @Override public void onTextChanged(CharSequence s, int x, int y, int z) {}
            @Override public void afterTextChanged(Editable e) {
                renderCommandRows(a, hits, e.toString());
            }
        });
    }

    private static void renderCommandRows(final Activity a, LinearLayout box, String q) {
        box.removeAllViews();
        String key = q.trim().toLowerCase(Locale.US);
        int shown = 0;
        for (int g = 0; g < AuroraTools.SYS_GROUPS.length; g++) {
            final int from = AuroraTools.SYS_GROUP_START[g];
            final int to = (g + 1 < AuroraTools.SYS_GROUP_START.length)
                    ? AuroraTools.SYS_GROUP_START[g + 1] : AuroraTools.SYS_NAMES.length;
            boolean groupPrinted = false;
            for (int i = from; i < to && shown < 40; i++) {
                final int idx = i;
                String name = AuroraTools.SYS_NAMES[idx];
                String cmd = AuroraTools.SYS_CMDS[idx];
                if (key.length() > 0
                        && !name.toLowerCase(Locale.US).contains(key)
                        && !cmd.toLowerCase(Locale.US).contains(key)) continue;
                if (!groupPrinted) {
                    box.addView(AuroraUi.text(a, "— " + AuroraTools.SYS_GROUPS[g] + " —",
                            10, AuroraUi.BLUE, true));
                    groupPrinted = true;
                }
                TextView chip = AuroraUi.chip(a, name);
                chip.setGravity(Gravity.CENTER);
                chip.setOnClickListener(new View.OnClickListener() {
                    @Override public void onClick(View v) {
                        inject(a, AuroraTools.SYS_CMDS[idx]);
                    }
                });
                hintLong(a, chip, AuroraTools.SYS_CMDS[idx]);
                box.addView(chip, AuroraUi.lp(a, 6));
                shown++;
            }
        }
        if (shown == 0) {
            box.addView(AuroraUi.text(a, "（没匹配到，试试「网络」「内存」「python」）",
                    11, AuroraUi.SUB, false));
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
                    hintLong(a, chip, AuroraModules.PLUGIN_CMDS[idx]);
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
        b.addView(r, AuroraUi.lp(a, 8));

        // v1.0.9：一键装一整套，不用逐个点
        b.addView(section(a, "◈ 一键组合安装",
                AuroraModules.COMBO_NAMES.length + " 套 · 点一下装一组"));
        for (int i = 0; i < AuroraModules.COMBO_NAMES.length; i += 2) {
            LinearLayout line = AuroraUi.row(a);
            for (int k = 0; k < 2 && i + k < AuroraModules.COMBO_NAMES.length; k++) {
                final int idx = i + k;
                TextView chip = AuroraUi.chip(a, "⚡ " + AuroraModules.COMBO_NAMES[idx]);
                chip.setGravity(Gravity.CENTER);
                chip.setOnClickListener(new View.OnClickListener() {
                    @Override public void onClick(View v) {
                        inject(a, AuroraModules.COMBO_CMDS[idx]);
                    }
                });
                hintLong(a, chip, AuroraModules.COMBO_CMDS[idx]);
                LinearLayout.LayoutParams lp = half(a);
                if (k == 0) lp.rightMargin = AuroraUi.dp(a, 6);
                line.addView(chip, lp);
            }
            b.addView(line, AuroraUi.lp(a, 6));
        }

        // v1.0.9：不敲命令也能看已装包
        b.addView(section(a, "◈ 已装包（图形化）",
                "本地 dpkg-query 读取，不联网、不写外部存储"));
        final TextView installed = AuroraUi.mono(a, "点「🔄 读取已装包」查看", 10, AuroraUi.TEXT);
        installed.setPadding(AuroraUi.dp(a, 12), AuroraUi.dp(a, 12),
                AuroraUi.dp(a, 12), AuroraUi.dp(a, 12));
        installed.setBackgroundDrawable(AuroraUi.glass(AuroraUi.TERM_BG, AuroraUi.LINE,
                AuroraUi.dp(a, 12), AuroraUi.dp(a, 1)));
        TextView loadInstalled = AuroraUi.button(a, "🔄 读取已装包", false);
        loadInstalled.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { showInstalled(a, installed); }
        });
        b.addView(loadInstalled, AuroraUi.lp(a, 6));
        b.addView(installed, AuroraUi.lp(a, 10));

        // v1.1.0：本地 apt 索引搜索，不联网、不下载索引
        b.addView(section(a, "◈ 本地包搜索", "apt-cache 索引 · 不联网"));
        final EditText kw = formInput(a, "关键字，如  node / image / lua");
        final TextView found = AuroraUi.mono(a, "点「🔍 搜索」查看匹配包", 10, AuroraUi.TEXT);
        found.setPadding(AuroraUi.dp(a, 12), AuroraUi.dp(a, 12),
                AuroraUi.dp(a, 12), AuroraUi.dp(a, 12));
        found.setBackgroundDrawable(AuroraUi.glass(AuroraUi.TERM_BG, AuroraUi.LINE,
                AuroraUi.dp(a, 12), AuroraUi.dp(a, 1)));
        TextView go = AuroraUi.button(a, "🔍 搜索", true);
        go.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                searchPkgAsync(a, kw.getText().toString(), found);
            }
        });
        b.addView(kw, AuroraUi.lp(a, 6));
        b.addView(go, AuroraUi.lp(a, 6));
        b.addView(found, AuroraUi.lp(a, 8));
    }

    // ---------------------------------------------------------------- 脚本栏：写 home + 注入
    private static void fillScripts(final Activity a, LinearLayout b) {
        b.addView(section(a, "◈ 脚本库",
                AuroraModules.SCRIPT_NAMES.length + " 段 · 保存到 ~/aurora-scripts/ 并运行"));
        b.addView(AuroraUi.text(a,
                "v1.0.9：文件名已改纯 ASCII（aurora_06_python.sh），窄屏不再折行；"
                        + "「Python 环境」脚本已去掉 pip 自升级（Termux 明令禁止，装 python-pip 即可）。",
                10, AuroraUi.SUB, false));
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
                hintLong(a, chip, AuroraModules.SCRIPT_NAMES[idx]
                        + " → ~/aurora-scripts/aurora_"
                        + String.format(Locale.US, "%02d_%s", idx,
                                AuroraModules.SCRIPT_FILES[
                                        idx < AuroraModules.SCRIPT_FILES.length ? idx : 0])
                        + ".sh");
                LinearLayout.LayoutParams lp = half(a);
                if (k == 0) lp.rightMargin = AuroraUi.dp(a, 6);
                line.addView(chip, lp);
            }
            b.addView(line, AuroraUi.lp(a, 6));
        }

        // v1.1.0：把已经生成的脚本文件也列出来，可运行 / 看内容 / 删除
        final String[] files = AuroraModules.listScripts(a);
        b.addView(section(a, "◈ 已生成脚本文件",
                files.length + " 个 · 点运行，长按看内容或删除"));
        if (files.length == 0) {
            b.addView(AuroraUi.text(a, "（还没生成，点上面的脚本名会自动写入 ~/aurora-scripts/）",
                    11, AuroraUi.SUB, false));
            return;
        }
        for (int i = 0; i < Math.min(files.length, 30); i++) {
            final String fn = files[i];
            TextView chip = AuroraUi.chip(a, "▸ " + fn);
            chip.setGravity(Gravity.CENTER_VERTICAL);
            chip.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) {
                    inject(a, "sh ~/aurora-scripts/" + fn);
                }
            });
            chip.setOnLongClickListener(new View.OnLongClickListener() {
                @Override public boolean onLongClick(View v) {
                    scriptFileMenu(a, fn);
                    return true;
                }
            });
            b.addView(chip, AuroraUi.lp(a, 6));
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

        // v1.0.8：常用按键与符号，一点直接送进当前会话（不带回车）
        b.addView(section(a, "◈ 快捷按键与符号", "直接送入当前会话，不自动回车"));
        String[] syms = {"Tab", "⌃C", "⌃D", "⌃Z", "ESC", "↑", "↓", "|",
                ">", "&&", "$PREFIX", "~", "/", "#"};
        for (int i = 0; i < syms.length; i += 4) {
            LinearLayout line = AuroraUi.row(a);
            for (int k = 0; k < 4 && i + k < syms.length; k++) {
                final String sym = syms[i + k];
                TextView t = AuroraUi.chip(a, sym);
                t.setGravity(Gravity.CENTER);
                t.setOnClickListener(new View.OnClickListener() {
                    @Override public void onClick(View v) { sendSymbol(a, sym); }
                });
                line.addView(t, quarter(a));
            }
            b.addView(line, AuroraUi.lp(a, 6));
        }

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
                    hintLong(a, chip, cmd);
                    LinearLayout.LayoutParams lp = half(a);
                    if (k == 0) lp.rightMargin = AuroraUi.dp(a, 6);
                    line.addView(chip, lp);
                }
                b.addView(line, AuroraUi.lp(a, 6));
            }
        }

        // v1.0.7：针对图116 的两行报错，给真修复入口 + 如实说明
        b.addView(section(a, "◈ 包管理与软件源", "图116 那两行报错在这里修"));
        LinearLayout r3 = AuroraUi.row(a);
        TextView fixDpkg = AuroraUi.button(a, "🔧 修复 dpkg", true);
        TextView showRepo = AuroraUi.button(a, "🪞 看当前源", false);
        TextView changeRepo = AuroraUi.button(a, "🪞 官方换源", false);
        r3.addView(fixDpkg, third(a)); r3.addView(showRepo, third(a));
        r3.addView(changeRepo, third(a));
        fixDpkg.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                // 截图里 E: dpkg was interrupted 的官方修复命令
                inject(a, "dpkg --configure -a");
            }
        });
        showRepo.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                inject(a, "cat $PREFIX/etc/apt/sources.list 2>/dev/null; "
                        + "ls $PREFIX/etc/termux/mirrors 2>/dev/null");
            }
        });
        changeRepo.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                inject(a, "termux-change-repo");
            }
        });
        b.addView(r3, AuroraUi.lp(a, 6));
        LinearLayout r4 = AuroraUi.row(a);
        TextView fixUpdate = AuroraUi.button(a, "↻ 修复后更新", false);
        TextView diag = AuroraUi.button(a, "📋 复制诊断", false);
        TextView toggleFab = AuroraUi.button(a, "◉ 悬浮球", false);
        r4.addView(fixUpdate, third(a)); r4.addView(diag, third(a));
        r4.addView(toggleFab, third(a));
        fixUpdate.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { inject(a, "pkg update -y"); }
        });
        diag.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { exportDiag(a); }
        });
        toggleFab.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                SharedPreferences pp = a.getSharedPreferences(PREF, Context.MODE_PRIVATE);
                boolean on = !pp.getBoolean(KEY_FAB, true);
                pp.edit().putBoolean(KEY_FAB, on).apply();
                View fab = findTagged(a, TAG_FAB);
                if (fab != null) fab.setVisibility(on ? View.VISIBLE : View.GONE);
                toast(a, on ? "悬浮球已显示" : "悬浮球已隐藏");
            }
        });
        b.addView(r4, AuroraUi.lp(a, 8));
        b.addView(AuroraUi.text(a,
                "「No mirror or mirror group selected」是上游 termux-tools 的提示，"
                        + "单写 sources.list 不保证消除；请点「官方换源」跑一次 termux-change-repo。"
                        + "「dpkg was interrupted」是之前 pkg 被中断留下的状态，点「修复 dpkg」即可。"
                        + "这两行都不是本 App 崩溃。",
                10, AuroraUi.SUB, false));

        b.addView(section(a, "◈ 状态条", "顶部那一细条"));
        LinearLayout r5 = AuroraUi.row(a);
        TextView hudOn = AuroraUi.button(a, "▤ 显示状态条", false);
        TextView hudToggle = AuroraUi.button(a, "⇄ 开/关", false);
        r5.addView(hudOn, half(a)); r5.addView(hudToggle, half(a));
        hudOn.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { showHudAgain(a); }
        });
        hudToggle.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { toggleHud(a); }
        });
        b.addView(r5, AuroraUi.lp(a, 10));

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

    // ---------------------------------------------------------------- ⑥ 历史栏（v1.0.8）
    private static void fillHistory(final Activity a, LinearLayout b) {
        final ArrayList<String> lines = AuroraModules.history(a);
        b.addView(section(a, "◈ 最近注入的命令",
                lines.size() + " 条 · 点一下重跑，长按看全文/删除"));

        LinearLayout ops = AuroraUi.row(a);
        TextView refresh = AuroraUi.button(a, "↻ 刷新", false);
        TextView copyAll = AuroraUi.button(a, "📋 复制全部", false);
        TextView clear = AuroraUi.button(a, "🧹 清空", false);
        ops.addView(refresh, third(a)); ops.addView(copyAll, third(a));
        ops.addView(clear, third(a));
        refresh.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { refreshPanel(a, 5); }
        });
        copyAll.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                StringBuilder sb = new StringBuilder();
                for (String x : AuroraModules.history(a))
                    sb.append(AuroraModules.historyTime(x)).append("  ")
                            .append(AuroraModules.historyBody(x)).append('\n');
                if (sb.length() == 0) { toast(a, "历史为空"); return; }
                copy(a, "history", sb.toString());
                toast(a, "已复制全部历史");
            }
        });
        clear.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                AuroraModules.clearHistory(a);
                toast(a, "历史已清空");
                refreshPanel(a, 5);
            }
        });
        b.addView(ops, AuroraUi.lp(a, 8));

        if (lines.isEmpty()) {
            LinearLayout empty = new LinearLayout(a);
            empty.setOrientation(LinearLayout.VERTICAL);
            empty.setGravity(Gravity.CENTER_HORIZONTAL);
            empty.setBackgroundDrawable(AuroraUi.glass(AuroraUi.CARD_HI, AuroraUi.LINE,
                    AuroraUi.dp(a, 14), AuroraUi.dp(a, 1)));
            empty.setPadding(AuroraUi.dp(a, 14), AuroraUi.dp(a, 22),
                    AuroraUi.dp(a, 14), AuroraUi.dp(a, 22));
            TextView big = AuroraUi.text(a, "🕘", 26, AuroraUi.MINT, true);
            big.setGravity(Gravity.CENTER);
            empty.addView(big);
            TextView tip = AuroraUi.text(a,
                    "还没有记录\n去「命令 / 插件 / 脚本 / 表单 / 宏」点任意一条，"
                            + "注入过的命令会自动记在这里\n最多 40 条 · 同命令去重",
                    11, AuroraUi.SUB, false);
            tip.setGravity(Gravity.CENTER);
            empty.addView(tip);
            b.addView(empty, AuroraUi.lp(a, 8));
            return;
        }
        for (int i = 0; i < Math.min(lines.size(), 40); i++) {
            final String ln = lines.get(i);
            final String body = AuroraModules.historyBody(ln);
            TextView chip = AuroraUi.chip(a,
                    AuroraModules.historyTime(ln) + "  " + shortName(body));
            chip.setGravity(Gravity.CENTER_VERTICAL);
            chip.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) { inject(a, body); }
            });
            chip.setOnLongClickListener(new View.OnLongClickListener() {
                @Override public boolean onLongClick(View v) {
                    historyMenu(a, ln, body);
                    return true;
                }
            });
            b.addView(chip, AuroraUi.lp(a, 6));
        }
    }

    private static void historyMenu(final Activity a, final String line, final String body) {
        try {
            new AlertDialog.Builder(a)
                    .setTitle(body)
                    .setItems(new String[]{"▶ 重新执行", "🗑 删除这条", "📋 复制命令"},
                            new DialogInterface.OnClickListener() {
                                @Override public void onClick(DialogInterface d, int which) {
                                    if (which == 0) inject(a, body);
                                    else if (which == 1) {
                                        AuroraModules.removeHistory(a, line);
                                        toast(a, "已删除");
                                        refreshPanel(a, 5);
                                    } else {
                                        copy(a, "cmd", body);
                                        toast(a, "已复制");
                                    }
                                }
                            })
                    .setNegativeButton("关闭", null)
                    .show();
        } catch (Throwable t) { toast(a, body); }
    }

    // ---------------------------------------------------------------- ⑦ 设置栏（v1.0.8）
    private static void fillSettings(final Activity a, LinearLayout b) {
        final SharedPreferences pref = a.getSharedPreferences(PREF, Context.MODE_PRIVATE);

        b.addView(section(a, "◈ 执行安全", "默认直接执行；开了会先弹确认框"));
        final TextView confirm = AuroraUi.button(a, "", false);
        updateConfirmLabel(confirm, pref.getBoolean(KEY_CONFIRM, false));
        confirm.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                boolean on = !pref.getBoolean(KEY_CONFIRM, false);
                pref.edit().putBoolean(KEY_CONFIRM, on).apply();
                updateConfirmLabel(confirm, on);
                toast(a, on ? "二次确认已开启" : "二次确认已关闭");
            }
        });
        b.addView(confirm, AuroraUi.lp(a, 8));

        b.addView(section(a, "◈ 面板高度", "立即生效，重进终端仍记住"));
        LinearLayout hr = AuroraUi.row(a);
        final String[] hn = {"50% 矮", "66% 标准", "85% 高"};
        for (int i = 0; i < hn.length; i++) {
            final int hp = i;
            TextView t = AuroraUi.chip(a, hn[i]);
            t.setGravity(Gravity.CENTER);
            t.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) {
                    pref.edit().putInt(KEY_PANEL_H, hp).apply();
                    applyPanelHeight(a, findPanel(a), hp);
                    toast(a, "面板高度已设为 " + hn[hp]);
                }
            });
            hr.addView(t, third(a));
        }
        b.addView(hr, AuroraUi.lp(a, 8));

        b.addView(section(a, "◈ 悬浮球", "长按可拖动改位置；这里重置或显隐"));
        LinearLayout fr = AuroraUi.row(a);
        TextView resetPos = AuroraUi.button(a, "↺ 重置位置", false);
        TextView toggleFab = AuroraUi.button(a, "◉ 显示/隐藏", false);
        TextView resetFont = AuroraUi.button(a, "A 字号 14", false);
        fr.addView(resetPos, third(a)); fr.addView(toggleFab, third(a));
        fr.addView(resetFont, third(a));
        resetPos.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                pref.edit().remove(KEY_FAB_X).remove(KEY_FAB_Y).apply();
                toast(a, "位置已重置，重进终端生效");
            }
        });
        toggleFab.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                boolean on = !pref.getBoolean(KEY_FAB, true);
                pref.edit().putBoolean(KEY_FAB, on).apply();
                View fab = findTagged(a, TAG_FAB);
                if (fab != null) fab.setVisibility(on ? View.VISIBLE : View.GONE);
                toast(a, on ? "悬浮球已显示" : "悬浮球已隐藏");
            }
        });
        resetFont.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                pref.edit().putInt(KEY_FONT, 14).apply();
                applyFontSize(a, terminalView(a), 14);
                toast(a, "字号已恢复 14sp");
            }
        });
        b.addView(fr, AuroraUi.lp(a, 8));

        b.addView(section(a, "◈ 配置备份 / 恢复",
                "只备份三份配置文件，全在 App 私有目录"));
        LinearLayout br = AuroraUi.row(a);
        TextView doBackup = AuroraUi.button(a, "💾 备份", true);
        TextView doRestore = AuroraUi.button(a, "♻ 恢复", false);
        TextView status = AuroraUi.button(a, "📋 状态", false);
        br.addView(doBackup, third(a)); br.addView(doRestore, third(a));
        br.addView(status, third(a));
        doBackup.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                toast(a, AuroraModules.backupConfig(a)
                        ? "已备份到私有目录" : "备份失败（bootstrap 可能未解压）");
            }
        });
        doRestore.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                toast(a, AuroraModules.restoreConfig(a)
                        ? "已恢复，重进终端生效" : "没有找到备份，先点「备份」");
            }
        });
        status.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                toast(a, AuroraModules.backupSummary(a));
            }
        });
        b.addView(br, AuroraUi.lp(a, 6));
        b.addView(AuroraUi.text(a, AuroraModules.backupSummary(a),
                10, AuroraUi.SUB, false));

        b.addView(section(a, "◈ 本机环境（纯本地读取）", "不联网、不执行 shell、不读隐私"));
        final TextView env = AuroraUi.mono(a, AuroraModules.envInfo(a), 10, AuroraUi.TEXT);
        env.setPadding(AuroraUi.dp(a, 12), AuroraUi.dp(a, 12),
                AuroraUi.dp(a, 12), AuroraUi.dp(a, 12));
        env.setBackgroundDrawable(AuroraUi.glass(AuroraUi.TERM_BG, AuroraUi.LINE,
                AuroraUi.dp(a, 12), AuroraUi.dp(a, 1)));
        b.addView(env, AuroraUi.lp(a, 6));
        TextView envRefresh = AuroraUi.button(a, "↻ 刷新环境信息", false);
        envRefresh.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                env.setText(AuroraModules.envInfo(a));
            }
        });
        b.addView(envRefresh, AuroraUi.lp(a, 8));

        b.addView(section(a, "◈ 重置", "只动极光层偏好，不碰上游任何配置"));
        LinearLayout rr = AuroraUi.row(a);
        TextView resetPrefs = AuroraUi.button(a, "↺ 重置偏好", false);
        TextView clearHist = AuroraUi.button(a, "🧹 清空历史", false);
        TextView gotoDiag = AuroraUi.button(a, "📋 诊断", false);
        rr.addView(resetPrefs, third(a)); rr.addView(clearHist, third(a));
        rr.addView(gotoDiag, third(a));
        resetPrefs.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                pref.edit().clear().apply();
                toast(a, "极光偏好已重置，重进终端生效（历史文件保留）");
            }
        });
        clearHist.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                AuroraModules.clearHistory(a);
                toast(a, "命令历史已清空");
            }
        });
        gotoDiag.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { exportDiag(a); }
        });
        b.addView(rr, AuroraUi.lp(a, 8));

        b.addView(section(a, "◈ 关于本图形层", "版本与来源"));
        b.addView(AuroraUi.text(a,
                "极光 " + AuroraTools.AURORA_VERSION
                        + " · 上游 ZeroTermux " + AuroraModules.UPSTREAM_VERSION
                        + "\n九栏控制台全部挂载在完整终端内；上游 "
                        + "TermuxActivity 仅纯追加 1 行调用，移除后 SHA-256 等于上游基线。",
                11, AuroraUi.SUB, false));

        b.addView(section(a, "◈ 环境变量速查", "纯文本说明，不执行 shell"));
        TextView cheat = AuroraUi.mono(a, AuroraModules.envCheat(), 10, AuroraUi.TEXT);
        cheat.setPadding(AuroraUi.dp(a, 12), AuroraUi.dp(a, 12),
                AuroraUi.dp(a, 12), AuroraUi.dp(a, 12));
        cheat.setBackgroundDrawable(AuroraUi.glass(AuroraUi.TERM_BG, AuroraUi.LINE,
                AuroraUi.dp(a, 12), AuroraUi.dp(a, 1)));
        b.addView(cheat, AuroraUi.lp(a, 6));
        TextView printEnv = AuroraUi.button(a, "▶ printenv 排序查看真实变量", false);
        printEnv.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { inject(a, "printenv | sort"); }
        });
        b.addView(printEnv, AuroraUi.lp(a, 8));

        // ---------- v1.2.0 手势设置 ----------
        b.addView(section(a, "◈ 全局手势", "上滑 / 左滑打开菜单 · 右滑 / 下滑回终端"));
        final SharedPreferences gp = a.getSharedPreferences(PREF, Context.MODE_PRIVATE);
        final TextView gOn = AuroraUi.button(a, "", gp.getBoolean(KEY_GESTURE, true));
        gOn.setText(gp.getBoolean(KEY_GESTURE, true)
                ? "☰ 手势已开启（点此关闭）" : "☰ 手势已关闭（点此开启）");
        gOn.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                boolean on = !gp.getBoolean(KEY_GESTURE, true);
                gp.edit().putBoolean(KEY_GESTURE, on).apply();
                toast(a, on ? "手势已开启" : "手势已关闭，终端触摸完全不受影响");
                refreshPanel(a, 6);
            }
        });
        b.addView(gOn, AuroraUi.lp(a, 6));
        LinearLayout sens = AuroraUi.row(a);
        final String[] sn = {"灵敏 70", "标准 95", "迟钝 130"};
        final int[] sv = {70, 95, 130};
        int cur = gp.getInt(KEY_GESTURE_SENS, 1);
        for (int i = 0; i < sn.length; i++) {
            final int si = i;
            TextView t = AuroraUi.chip(a, sn[i], si == cur);
            t.setGravity(Gravity.CENTER);
            t.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) {
                    gp.edit().putInt(KEY_GESTURE_SENS, si).apply();
                    toast(a, "手势阈值 → " + sn[si] + "dp");
                    refreshPanel(a, 6);
                }
            });
            sens.addView(t, third(a));
        }
        b.addView(sens, AuroraUi.lp(a, 6));
        b.addView(AuroraUi.text(a,
                "手势挂在窗口装饰层上观察触摸，永远不消费事件：终端选字、滚动、长按、"
                        + "上游双击菜单都不受影响。面板展开时横滑会避开面板区域。",
                10, AuroraUi.SUB, false));
    }

    private static void updateConfirmLabel(TextView t, boolean on) {
        t.setText(on ? "✓ 二次确认：已开启（点一下关闭）"
                : "○ 二次确认：已关闭（点一下开启）");
    }

    private static void refreshPanel(Activity a, int tab) {
        LinearLayout panel = findPanel(a);
        if (panel != null) switchTab(a, panel, tab);
    }

    // ---------------------------------------------------------------- 通用小交互
    /** 长按 chip 显示完整命令，避免名字被截断后不知道会执行什么。 */
    private static void hintLong(final Activity a, View v, final String full) {
        v.setOnLongClickListener(new View.OnLongClickListener() {
            @Override public boolean onLongClick(View x) {
                toast(a, full);
                return true;
            }
        });
    }

    private static void sendSymbol(Activity a, String s) {
        if ("⌃C".equals(s)) { ctrlC(a); return; }
        if ("Tab".equals(s)) { raw(a, "\t"); return; }
        if ("⌃D".equals(s)) { raw(a, String.valueOf((char) 4)); return; }
        if ("⌃Z".equals(s)) { raw(a, String.valueOf((char) 26)); return; }
        if ("ESC".equals(s)) { raw(a, String.valueOf((char) 27)); return; }
        if ("↑".equals(s)) { raw(a, String.valueOf((char) 27) + "[A"); return; }
        if ("↓".equals(s)) { raw(a, String.valueOf((char) 27) + "[B"); return; }
        raw(a, s);
        toast(a, "已送入 " + s);
    }

    // ---------------------------------------------------------------- ⑧ 表单栏（v1.0.9：命令行图形化）
    /** 把「包名 / URL / 端口 / 路径」等参数变成一条完整命令，不用手打命令行。 */
    private interface FormBuilder {
        String build(String arg);
    }

    private static EditText formInput(Activity a, String hint) {
        EditText e = new EditText(a);
        e.setHint(hint);
        e.setTextColor(AuroraUi.TEXT);
        e.setHintTextColor(AuroraUi.SUB);
        e.setTypeface(Typeface.MONOSPACE);
        e.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f);
        e.setSingleLine(true);
        e.setBackgroundDrawable(AuroraUi.glass(AuroraUi.CARD_HI, AuroraUi.LINE,
                AuroraUi.dp(a, 12), AuroraUi.dp(a, 1)));
        e.setPadding(AuroraUi.dp(a, 12), AuroraUi.dp(a, 9),
                AuroraUi.dp(a, 12), AuroraUi.dp(a, 9));
        return e;
    }

    private static TextView formPreview(Activity a) {
        TextView t = AuroraUi.mono(a, "（填参数后这里显示将执行的命令）", 10, AuroraUi.MINT);
        t.setPadding(AuroraUi.dp(a, 12), AuroraUi.dp(a, 10),
                AuroraUi.dp(a, 12), AuroraUi.dp(a, 10));
        t.setBackgroundDrawable(AuroraUi.glass(AuroraUi.TERM_BG, AuroraUi.LINE,
                AuroraUi.dp(a, 12), AuroraUi.dp(a, 1)));
        return t;
    }

    /** 参数一律用单引号包好：含 & | ; $() 也不会被 shell 拆开或注入。 */
    private static String quoteArg(String raw) {
        String v = (raw == null ? "" : raw)
                .replace('\n', ' ').replace('\r', ' ').trim();
        if (v.length() > 200) v = v.substring(0, 200);
        return "'" + v.replace("'", "'\\''") + "'";
    }

    private static String sanitizePort(String raw) {
        String v = (raw == null ? "" : raw).trim();
        if (v.length() == 0) return "8080";
        if (!v.matches("[0-9]{1,5}")) return "";
        try {
            int p = Integer.parseInt(v);
            if (p < 1 || p > 65535) return "";
        } catch (Throwable t) { return ""; }
        return v;
    }

    private static void updateForm(TextView pv, EditText in, FormBuilder fb) {
        String cmd;
        try { cmd = fb.build(in.getText().toString()); }
        catch (Throwable t) { cmd = ""; }
        pv.setText(cmd == null || cmd.length() == 0
                ? "（先填参数，这里会显示将执行的命令）" : cmd);
    }

    private static void bindForm(final EditText in, final TextView pv, final FormBuilder fb) {
        in.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int x, int y, int z) {}
            @Override public void onTextChanged(CharSequence s, int x, int y, int z) {}
            @Override public void afterTextChanged(Editable e) { updateForm(pv, in, fb); }
        });
    }

    private static void runForm(Activity a, TextView pv) {
        String cmd = pv.getText().toString();
        if (cmd.length() == 0 || cmd.startsWith("（")) {
            toast(a, "请先填参数");
            return;
        }
        inject(a, cmd);
    }

    /** 一组操作 chip：点击切换状态并刷新预览。 */
    private static void opChips(final Activity a, LinearLayout box, final String[] names,
                                final int[] state, final EditText in,
                                final TextView pv, final FormBuilder fb) {
        for (int i = 0; i < names.length; i += 4) {
            LinearLayout line = AuroraUi.row(a);
            for (int k = 0; k < 4 && i + k < names.length; k++) {
                final int idx = i + k;
                TextView t = AuroraUi.chip(a, names[idx]);
                t.setGravity(Gravity.CENTER);
                t.setOnClickListener(new View.OnClickListener() {
                    @Override public void onClick(View v) {
                        state[0] = idx;
                        updateForm(pv, in, fb);
                        toast(a, "操作 → " + names[idx]);
                    }
                });
                line.addView(t, quarter(a));
            }
            box.addView(line, AuroraUi.lp(a, 6));
        }
    }

    private static String formPkg(int op, String arg) {
        switch (op) {
            case 4: return "pkg update -y";
            case 5: return "pkg upgrade -y";
            case 6: return "apt clean";
            default: break;
        }
        if (arg == null || arg.trim().length() == 0) return "";
        String q = quoteArg(arg);
        switch (op) {
            case 0: return "pkg install -y " + q;
            case 1: return "pkg uninstall " + q;
            case 2: return "pkg search " + q;
            case 3: return "pkg show " + q;
            default: return "pkg install -y " + q;
        }
    }

    private static String formPath(int op, String arg) {
        if (arg == null || arg.trim().length() == 0) return "";
        String q = quoteArg(arg);
        switch (op) {
            case 0: return "cd " + q;
            case 1: return "ls -la " + q;
            case 2: return "mkdir -p " + q;
            case 3: return "cat " + q;
            case 4: return "du -sh " + q;
            default: return "ls -la " + q;
        }
    }

    private static String formService(int op, String port) {
        String p = sanitizePort(port);
        if (p.length() == 0) return "";
        switch (op) {
            case 0: return "python -m http.server " + p + " --bind 0.0.0.0";
            case 1: return "php -S 0.0.0.0:" + p;
            case 2: return "busybox httpd -f -p " + p;
            default: return "python -m http.server " + p + " --bind 0.0.0.0";
        }
    }

    private static void fillForms(final Activity a, LinearLayout b) {
        b.addView(section(a, "◈ 图形化命令", "填参数 → 看预览 → 点执行，不用手打命令行"));
        b.addView(AuroraUi.text(a,
                "参数统一用单引号包好，含 & | ; 也不会被 shell 拆开；"
                        + "所有命令仍走 inject()（可二次确认 + 自动记历史）。"
                        + "预览里看到什么就执行什么，不猜、不拼黑盒命令。",
                10, AuroraUi.SUB, false));

        // ① 包管理
        b.addView(section(a, "① 包管理 pkg", "选操作 + 填包名"));
        final int[] pkgOp = {0};
        final String[] pkgOps = {"安装", "卸载", "搜索", "查看", "更新索引", "升级全部", "清理缓存"};
        final EditText pkgIn = formInput(a, "包名，如  git / python-numpy");
        final TextView pkgPv = formPreview(a);
        final FormBuilder pkgFb = new FormBuilder() {
            @Override public String build(String arg) { return formPkg(pkgOp[0], arg); }
        };
        opChips(a, b, pkgOps, pkgOp, pkgIn, pkgPv, pkgFb);
        b.addView(pkgIn, AuroraUi.lp(a, 6));
        b.addView(pkgPv, AuroraUi.lp(a, 6));
        bindForm(pkgIn, pkgPv, pkgFb);
        TextView pkgRun = AuroraUi.button(a, "▶ 执行预览命令", true);
        pkgRun.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { runForm(a, pkgPv); }
        });
        b.addView(pkgRun, AuroraUi.lp(a, 10));

        // ② Python 包
        b.addView(section(a, "② Python 包 pip", "装库，不碰 pip 自己"));
        final EditText pipIn = formInput(a, "库名，如  requests / flask");
        final TextView pipPv = formPreview(a);
        final FormBuilder pipFb = new FormBuilder() {
            @Override public String build(String arg) {
                if (arg == null || arg.trim().length() == 0) return "";
                return "python -m pip install " + quoteArg(arg);
            }
        };
        b.addView(pipIn, AuroraUi.lp(a, 6));
        b.addView(pipPv, AuroraUi.lp(a, 6));
        bindForm(pipIn, pipPv, pipFb);
        LinearLayout pipRow = AuroraUi.row(a);
        TextView pipRun = AuroraUi.button(a, "▶ 安装", true);
        TextView pipList = AuroraUi.button(a, "📋 已装库", false);
        TextView pipVer = AuroraUi.button(a, "ℹ 版本", false);
        pipRow.addView(pipRun, third(a)); pipRow.addView(pipList, third(a));
        pipRow.addView(pipVer, third(a));
        pipRun.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { runForm(a, pipPv); }
        });
        pipList.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { inject(a, "python -m pip list"); }
        });
        pipVer.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { inject(a, "python -m pip --version && python --version"); }
        });
        b.addView(pipRow, AuroraUi.lp(a, 6));
        b.addView(AuroraUi.text(a,
                "图117 的 ERROR: Installing pip is forbidden 就是自升级 pip 触发的；"
                        + "Termux 的 pip 由 python-pip 包提供，只装库、别升级 pip 自己。",
                10, AuroraUi.SUB, false));

        // ③ Git
        b.addView(section(a, "③ Git 仓库", "填 URL 直接 clone"));
        final EditText gitIn = formInput(a, "仓库 URL");
        final TextView gitPv = formPreview(a);
        final FormBuilder gitFb = new FormBuilder() {
            @Override public String build(String arg) {
                if (arg == null || arg.trim().length() == 0) return "";
                return "git clone " + quoteArg(arg);
            }
        };
        b.addView(gitIn, AuroraUi.lp(a, 6));
        b.addView(gitPv, AuroraUi.lp(a, 6));
        bindForm(gitIn, gitPv, gitFb);
        LinearLayout gitRow = AuroraUi.row(a);
        TextView gitRun = AuroraUi.button(a, "▶ clone", true);
        TextView gitStatus = AuroraUi.button(a, "status", false);
        TextView gitPull = AuroraUi.button(a, "pull", false);
        gitRow.addView(gitRun, third(a)); gitRow.addView(gitStatus, third(a));
        gitRow.addView(gitPull, third(a));
        gitRun.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { runForm(a, gitPv); }
        });
        gitStatus.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { inject(a, "git status"); }
        });
        gitPull.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { inject(a, "git pull"); }
        });
        b.addView(gitRow, AuroraUi.lp(a, 10));

        // ④ 起服务
        b.addView(section(a, "④ 一键起服务", "填端口，Ctrl+C 停止"));
        final int[] svcOp = {0};
        final String[] svcOps = {"Python", "PHP", "BusyBox"};
        final EditText svcIn = formInput(a, "端口，留空默认 8080");
        final TextView svcPv = formPreview(a);
        final FormBuilder svcFb = new FormBuilder() {
            @Override public String build(String arg) { return formService(svcOp[0], arg); }
        };
        opChips(a, b, svcOps, svcOp, svcIn, svcPv, svcFb);
        b.addView(svcIn, AuroraUi.lp(a, 6));
        b.addView(svcPv, AuroraUi.lp(a, 6));
        bindForm(svcIn, svcPv, svcFb);
        LinearLayout svcRow = AuroraUi.row(a);
        TextView svcRun = AuroraUi.button(a, "▶ 启动", true);
        TextView svcStop = AuroraUi.button(a, "⌃C 停止", false);
        TextView svcAddr = AuroraUi.button(a, "🌐 看地址", false);
        svcRow.addView(svcRun, third(a)); svcRow.addView(svcStop, third(a));
        svcRow.addView(svcAddr, third(a));
        svcRun.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { runForm(a, svcPv); }
        });
        svcStop.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { ctrlC(a); }
        });
        svcAddr.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { inject(a, "ip addr | grep inet"); }
        });
        b.addView(svcRow, AuroraUi.lp(a, 10));

        // ⑤ 路径
        b.addView(section(a, "⑤ 路径操作", "填路径，选动作"));
        final int[] pathOp = {0};
        final String[] pathOps = {"cd 进入", "ls 列出", "mkdir 创建", "cat 查看", "du 占用"};
        final EditText pathIn = formInput(a, "路径，如  ~/projects");
        final TextView pathPv = formPreview(a);
        final FormBuilder pathFb = new FormBuilder() {
            @Override public String build(String arg) { return formPath(pathOp[0], arg); }
        };
        opChips(a, b, pathOps, pathOp, pathIn, pathPv, pathFb);
        b.addView(pathIn, AuroraUi.lp(a, 6));
        b.addView(pathPv, AuroraUi.lp(a, 6));
        bindForm(pathIn, pathPv, pathFb);
        TextView pathRun = AuroraUi.button(a, "▶ 执行预览命令", true);
        pathRun.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { runForm(a, pathPv); }
        });
        b.addView(pathRun, AuroraUi.lp(a, 10));

        // ⑥ 自定义模板
        b.addView(section(a, "⑥ 自定义模板", "{ARG} 会被参数替换"));
        final EditText tplIn = formInput(a, "模板，如  pkg show {ARG}");
        final EditText argIn = formInput(a, "参数，如  python");
        final TextView tplPv = formPreview(a);
        final FormBuilder tplFb = new FormBuilder() {
            @Override public String build(String tpl) {
                if (tpl == null || tpl.trim().length() == 0) return "";
                String v = tpl.replace('\n', ' ').replace('\r', ' ').trim();
                if (v.length() > 300) v = v.substring(0, 300);
                if (v.contains("{ARG}")) {
                    String arg = argIn.getText().toString();
                    if (arg.trim().length() == 0) return "";
                    return v.replace("{ARG}", quoteArg(arg));
                }
                return v;
            }
        };
        b.addView(tplIn, AuroraUi.lp(a, 6));
        b.addView(argIn, AuroraUi.lp(a, 6));
        b.addView(tplPv, AuroraUi.lp(a, 6));
        bindForm(tplIn, tplPv, tplFb);
        bindForm(argIn, tplPv, tplFb);
        TextView tplRun = AuroraUi.button(a, "▶ 执行预览命令", true);
        tplRun.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { runForm(a, tplPv); }
        });
        b.addView(tplRun, AuroraUi.lp(a, 8));
        b.addView(AuroraUi.text(a,
                "模板不含 {ARG} 时按原样执行；参数仍用单引号包好。模板只在你点执行时才进终端。",
                10, AuroraUi.SUB, false));

        // ---------- v1.2.0 ⑦ 命令拼装器：开关代替手打参数 ----------
        b.addView(section(a, "⑦ 命令拼装器", "点开关拼命令，不用记参数"));
        final EditText cbIn = formInput(a, "包名，如  nodejs");
        final int[] cbMode = {0};                 // 0=安装 1=卸载 2=搜索 3=查看
        final boolean[] sw = {true, false, false, false}; // -y / 不装推荐 / 先更新 / 只看不执行
        final TextView cbPv = formPreview(a);
        final FormBuilder cbFb = new FormBuilder() {
            @Override public String build(String arg) {
                if (arg == null || arg.trim().length() == 0) return "";
                String q = quoteArg(arg);
                StringBuilder c = new StringBuilder();
                if (sw[2]) c.append("pkg update -y && ");
                switch (cbMode[0]) {
                    case 1: c.append("pkg uninstall ").append(q); break;
                    case 2: c.append("pkg search ").append(q); break;
                    case 3: c.append("pkg show ").append(q); break;
                    default: c.append("pkg install ");
                        if (sw[0]) c.append("-y ");
                        if (sw[1]) c.append("--no-install-recommends ");
                        c.append(q);
                }
                return c.toString();
            }
        };
        final String[] modeNames = {"安装", "卸载", "搜索", "查看"};
        opChips(a, b, modeNames, cbMode, cbIn, cbPv, cbFb);
        final String[] swNames = {"-y 自动确认", "不装推荐包", "先更新索引", "仅预览"};
        LinearLayout swRow = AuroraUi.row(a);
        for (int i = 0; i < swNames.length; i += 2) {
            LinearLayout col = new LinearLayout(a);
            col.setOrientation(LinearLayout.VERTICAL);
            for (int k = 0; k < 2 && i + k < swNames.length; k++) {
                final int si = i + k;
                final TextView t = AuroraUi.chip(a, (sw[si] ? "☑ " : "☐ ") + swNames[si]);
                t.setGravity(Gravity.CENTER_VERTICAL);
                t.setOnClickListener(new View.OnClickListener() {
                    @Override public void onClick(View v) {
                        sw[si] = !sw[si];
                        t.setText((sw[si] ? "☑ " : "☐ ") + swNames[si]);
                        updateForm(cbPv, cbIn, cbFb);
                    }
                });
                col.addView(t, AuroraUi.lp(a, 3));
            }
            swRow.addView(col, half(a));
        }
        b.addView(swRow, AuroraUi.lp(a, 6));
        b.addView(cbIn, AuroraUi.lp(a, 6));
        b.addView(cbPv, AuroraUi.lp(a, 6));
        bindForm(cbIn, cbPv, cbFb);
        LinearLayout cbRow = AuroraUi.row(a);
        TextView cbRun = AuroraUi.button(a, "▶ 执行", true);
        TextView cbCopy = AuroraUi.button(a, "📋 复制", false);
        cbRow.addView(cbRun, half(a)); cbRow.addView(cbCopy, half(a));
        cbRun.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                if (sw[3]) { toast(a, "仅预览模式：命令未执行"); return; }
                runForm(a, cbPv);
            }
        });
        cbCopy.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                String c = cbPv.getText().toString();
                if (!c.startsWith("（")) { copy(a, "cmd", c); toast(a, "已复制命令"); }
            }
        });
        b.addView(cbRow, AuroraUi.lp(a, 8));

        // ---------- v1.2.0 ⑧ 输出速览：把屏幕文本图形化分类 ----------
        b.addView(section(a, "⑧ 输出速览", "只读当前屏幕，不执行命令"));
        final TextView obOut = AuroraUi.mono(a, "点「🔄 读取输出」查看", 10, AuroraUi.TEXT);
        obOut.setPadding(AuroraUi.dp(a, 12), AuroraUi.dp(a, 12),
                AuroraUi.dp(a, 12), AuroraUi.dp(a, 12));
        obOut.setBackgroundDrawable(AuroraUi.glass(AuroraUi.TERM_BG, AuroraUi.LINE,
                AuroraUi.dp(a, 12), AuroraUi.dp(a, 1)));
        LinearLayout obRow = AuroraUi.row(a);
        TextView obLoad = AuroraUi.button(a, "🔄 读取输出", true);
        TextView obCopy = AuroraUi.button(a, "📋 复制全文", false);
        TextView obLast = AuroraUi.button(a, "↘ 最后一行", false);
        obRow.addView(obLoad, third(a)); obRow.addView(obCopy, third(a));
        obRow.addView(obLast, third(a));
        obLoad.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                String txt = visibleText(a);
                String[] st = AuroraModules.outputStats(txt);
                StringBuilder sb = new StringBuilder();
                if (st[0].length() > 0) sb.append("📦 进度 ").append(st[0]).append("%");
                else sb.append("（无下载进度）");
                sb.append("   ❌ ").append(st[3]).append("  ⚠ ").append(st[4])
                        .append("  ✓ ").append(st[5]).append('\n');
                sb.append(AuroraModules.outputBrief(txt, 12));
                obOut.setText(sb.toString());
            }
        });
        obCopy.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                String txt = visibleText(a);
                if (txt.length() > 0) { copy(a, "screen", txt); toast(a, "已复制屏幕全文"); }
                else toast(a, "屏幕无文本");
            }
        });
        obLast.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                String[] st = AuroraModules.outputStats(visibleText(a));
                if (st[6].length() == 0) { toast(a, "屏幕无文本"); return; }
                copy(a, "last", st[6]);
                toast(a, "已复制最后一行：" + st[6]);
            }
        });
        b.addView(obRow, AuroraUi.lp(a, 6));
        b.addView(obOut, AuroraUi.lp(a, 8));
    }

    // ---------------------------------------------------------------- 图形化读已装包（v1.0.9）
    private static void showInstalled(final Activity a, final TextView out) {
        out.setText("读取中…（本地 dpkg-query，最多 8 秒）");
        new Thread(new Runnable() {
            @Override public void run() {
                final String r = AuroraModules.installedPackages(a);
                a.runOnUiThread(new Runnable() {
                    @Override public void run() {
                        if (a.isFinishing() || a.isDestroyed()) return;
                        if (r == null) {
                            out.setText("未读到：bootstrap 可能还没解压，先进一次完整终端再点。");
                            return;
                        }
                        String[] ls = r.split("\\n");
                        StringBuilder sb = new StringBuilder();
                        sb.append("共 ").append(ls.length).append(" 个已装包（前 60 个）\n");
                        for (int i = 0; i < Math.min(60, ls.length); i++) {
                            if (ls[i].trim().length() > 0)
                                sb.append("  ").append(ls[i].trim()).append('\n');
                        }
                        if (ls.length > 60)
                            sb.append("  … 其余 ").append(ls.length - 60).append(" 个省略\n");
                        out.setText(sb.toString());
                    }
                });
            }
        }).start();
    }

    // ---------------------------------------------------------------- ⑨ 宏栏（v1.1.0：多条命令一键连跑）
    private static void fillMacros(final Activity a, LinearLayout b) {
        final ArrayList<String> lines = AuroraModules.macros(a);
        b.addView(section(a, "◈ 命令宏",
                lines.size() + " 组 · 点一下看步骤再连跑，用 ;; 分隔多条"));

        LinearLayout ops = AuroraUi.row(a);
        TextView add = AuroraUi.button(a, "＋ 新建宏", true);
        TextView reset = AuroraUi.button(a, "↺ 恢复内置", false);
        TextView refresh = AuroraUi.button(a, "↻ 刷新", false);
        ops.addView(add, third(a)); ops.addView(reset, third(a));
        ops.addView(refresh, third(a));
        add.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { newMacroDialog(a); }
        });
        reset.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                AuroraModules.resetMacros(a);
                toast(a, "已恢复 4 组内置宏");
                refreshPanel(a, 8);
            }
        });
        refresh.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { refreshPanel(a, 8); }
        });
        b.addView(ops, AuroraUi.lp(a, 8));

        if (lines.isEmpty()) {
            b.addView(AuroraUi.text(a, "（还没有宏，点「＋ 新建宏」）", 11, AuroraUi.SUB, false));
            return;
        }
        for (int i = 0; i < Math.min(lines.size(), 24); i++) {
            final String ln = lines.get(i);
            final String name = AuroraModules.macroName(ln);
            final int steps = AuroraModules.macroSteps(ln).length;
            TextView chip = AuroraUi.chip(a, "⚡ " + name + "  ·  " + steps + " 步");
            chip.setGravity(Gravity.CENTER_VERTICAL);
            chip.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) { runMacro(a, ln); }
            });
            chip.setOnLongClickListener(new View.OnLongClickListener() {
                @Override public boolean onLongClick(View v) {
                    macroMenu(a, ln);
                    return true;
                }
            });
            b.addView(chip, AuroraUi.lp(a, 6));
        }
        b.addView(AuroraUi.text(a,
                "宏保存在 App 私有 home/aurora-data/macros.txt；同名再建会覆盖。"
                        + "连跑前会列出全部步骤让你确认，不会偷偷执行。",
                10, AuroraUi.SUB, false));
    }

    private static void runMacro(final Activity a, final String line) {
        final String[] steps = AuroraModules.macroSteps(line);
        StringBuilder sb = new StringBuilder("将按顺序执行 " + steps.length + " 条：\n");
        for (int i = 0; i < steps.length; i++) {
            String st = steps[i] == null ? "" : steps[i].trim();
            if (st.length() > 0) sb.append("  ").append(i + 1).append(". ").append(st).append('\n');
        }
        try {
            new AlertDialog.Builder(a)
                    .setTitle("⚡ " + AuroraModules.macroName(line))
                    .setMessage(sb.toString())
                    .setPositiveButton("▶ 连跑", new DialogInterface.OnClickListener() {
                        @Override public void onClick(DialogInterface d, int w) {
                            for (String st : steps) {
                                if (st != null && st.trim().length() > 0)
                                    inject(a, st.trim());
                            }
                        }
                    })
                    .setNegativeButton("取消", null)
                    .show();
        } catch (Throwable t) { toast(a, sb.toString()); }
    }

    private static void macroMenu(final Activity a, final String line) {
        try {
            new AlertDialog.Builder(a)
                    .setTitle(AuroraModules.macroName(line))
                    .setItems(new String[]{"▶ 连跑", "👁 查看步骤", "📋 复制命令串", "🗑 删除这组"},
                            new DialogInterface.OnClickListener() {
                                @Override public void onClick(DialogInterface d, int which) {
                                    if (which == 0) runMacro(a, line);
                                    else if (which == 1) toast(a, AuroraModules.macroBody(line));
                                    else if (which == 2) {
                                        copy(a, "macro", AuroraModules.macroBody(line));
                                        toast(a, "已复制");
                                    } else {
                                        AuroraModules.removeMacro(a, line);
                                        toast(a, "已删除");
                                        refreshPanel(a, 8);
                                    }
                                }
                            })
                    .setNegativeButton("关闭", null)
                    .show();
        } catch (Throwable t) { toast(a, AuroraModules.macroBody(line)); }
    }

    private static void newMacroDialog(final Activity a) {
        try {
            LinearLayout box = new LinearLayout(a);
            box.setOrientation(LinearLayout.VERTICAL);
            int pad = AuroraUi.dp(a, 16);
            box.setPadding(pad, AuroraUi.dp(a, 8), pad, 0);
            final EditText name = formInput(a, "宏名称，如  启动博客");
            final EditText body = formInput(a, "命令串，多条用 ;; 分隔");
            box.addView(name, AuroraUi.lp(a, 8));
            box.addView(body, AuroraUi.lp(a, 4));
            TextView tip = AuroraUi.text(a,
                    "例：mkdir -p ~/web && cd ~/web;;python -m http.server 8080",
                    10, AuroraUi.SUB, false);
            box.addView(tip);
            new AlertDialog.Builder(a)
                    .setTitle("＋ 新建宏")
                    .setView(box)
                    .setPositiveButton("💾 保存", new DialogInterface.OnClickListener() {
                        @Override public void onClick(DialogInterface d, int w) {
                            boolean ok = AuroraModules.addMacro(a,
                                    name.getText().toString(), body.getText().toString());
                            toast(a, ok ? "已保存" : "名称/命令为空或过长，未保存");
                            if (ok) refreshPanel(a, 8);
                        }
                    })
                    .setNegativeButton("取消", null)
                    .show();
        } catch (Throwable t) { toast(a, "弹窗不可用，可用「表单 → 自定义模板」代替"); }
    }

    // ---------------------------------------------------------------- 屏幕日志（v1.1.0）
    private static void saveScreenLog(Activity a) {
        TerminalView tv = terminalView(a);
        String s = null;
        try { if (tv != null) s = tv.getVisibleTerminalText(); }
        catch (Throwable ignored) {}
        if (s == null || s.length() == 0) { toast(a, "屏幕无文本"); return; }
        String name = AuroraModules.saveScreenLog(a, s);
        if (name == null) {
            toast(a, "保存失败（bootstrap 可能未解压）");
        } else {
            copy(a, "screen", s);
            toast(a, "已存 ~/aurora-logs/" + name + " 并复制");
        }
    }

    // ---------------------------------------------------------------- 本地包搜索 / 脚本文件（v1.1.0）
    private static void searchPkgAsync(final Activity a, final String kw, final TextView out) {
        out.setText("搜索中…（本地 apt 索引，最多 8 秒）");
        new Thread(new Runnable() {
            @Override public void run() {
                final String r = AuroraModules.searchPackages(a, kw);
                a.runOnUiThread(new Runnable() {
                    @Override public void run() {
                        if (a.isFinishing() || a.isDestroyed()) return;
                        if (r == null) {
                            out.setText("读不到 apt-cache：先进一次完整终端让 bootstrap 解压。");
                        } else if (r.length() == 0) {
                            out.setText("没找到匹配包，换个关键字试试。");
                        } else {
                            out.setText(r);
                        }
                    }
                });
            }
        }).start();
    }

    private static void scriptFileMenu(final Activity a, final String name) {
        try {
            final String text = AuroraModules.readScript(a, name);
            new AlertDialog.Builder(a)
                    .setTitle(name)
                    .setItems(new String[]{"▶ 运行", "👁 看内容", "📋 复制内容", "🗑 删除文件"},
                            new DialogInterface.OnClickListener() {
                                @Override public void onClick(DialogInterface d, int which) {
                                    if (which == 0) {
                                        inject(a, "sh ~/aurora-scripts/" + name);
                                    } else if (which == 1) {
                                        toast(a, text == null ? "(空)" : text);
                                    } else if (which == 2) {
                                        if (text != null) copy(a, "script", text);
                                        toast(a, "已复制");
                                    } else {
                                        toast(a, AuroraModules.deleteScript(a, name)
                                                ? "已删除" : "删除失败");
                                        refreshPanel(a, 3);
                                    }
                                }
                            })
                    .setNegativeButton("关闭", null)
                    .show();
        } catch (Throwable t) { toast(a, name); }
    }

    // ---------------------------------------------------------------- ⑤ v1.2.0 底部图形抽屉 + 全局手势
    private static String visibleText(Activity a) {
        TerminalView tv = terminalView(a);
        String s = null;
        try { if (tv != null) s = tv.getVisibleTerminalText(); }
        catch (Throwable ignored) {}
        return s == null ? "" : s;
    }

    private static int gestureThreshold(Activity a) {
        int v = a.getSharedPreferences(PREF, Context.MODE_PRIVATE)
                .getInt(KEY_GESTURE_SENS, 1);
        return v == 0 ? 70 : (v == 2 ? 130 : 95);
    }

    /**
     * 挂在窗口装饰层的触摸观察器：**永远返回 false**，不消费任何事件，
     * 所以终端选字 / 滚动 / 长按 / 上游双击菜单一个都不受影响。
     * 只观察「底部上滑」「左滑」「右滑」「抽屉下滑」。
     */
    private static void installGestures(final Activity a) {
        try {
            final View decor = a.getWindow().getDecorView();
            if (GESTURE_INSTALLED.containsKey(decor)) return;
            GESTURE_INSTALLED.put(decor, Boolean.TRUE);
            final SharedPreferences pref = a.getSharedPreferences(PREF, Context.MODE_PRIVATE);
            final float[] st = new float[2];
            final boolean[] fired = {false};
            decor.setOnTouchListener(new View.OnTouchListener() {
                @Override public boolean onTouch(View v, MotionEvent e) {
                    try {
                        if (!pref.getBoolean(KEY_GESTURE, true)) return false;
                        switch (e.getActionMasked()) {
                            case MotionEvent.ACTION_DOWN:
                                st[0] = e.getRawX();
                                st[1] = e.getRawY();
                                fired[0] = false;
                                break;
                            case MotionEvent.ACTION_MOVE:
                                if (fired[0]) break;
                                float dx = e.getRawX() - st[0];
                                float dy = e.getRawY() - st[1];
                                int th = gestureThreshold(a);
                                boolean horiz = Math.abs(dx) > th
                                        && Math.abs(dx) > Math.abs(dy) * 1.6f;
                                // 只有起点真的落在展开的面板矩形内才让位给面板横滑切 Tab
                                View root = findRoot(a);
                                if (root != null && root.getVisibility() == View.VISIBLE) {
                                    View box = root.findViewWithTag("aurora_panel_box");
                                    if (box != null) {
                                        int[] loc = new int[2];
                                        try { box.getLocationOnScreen(loc); }
                                        catch (Throwable ignored) {}
                                        if (st[1] > loc[1]) break;
                                    }
                                }
                                boolean fromBottom = st[1] > decor.getHeight() * 0.76f;
                                if (horiz && dx < 0) {
                                    fired[0] = true; openDrawer(a);        // 左滑 → 图1 菜单
                                } else if (horiz && dx > 0) {
                                    fired[0] = true; backToTerminal(a);    // 右滑 → 图2 终端
                                } else if (fromBottom && dy < -th) {
                                    fired[0] = true; openDrawer(a);        // 底部上滑
                                } else if (dy > th && isDrawerOpen(a)) {
                                    fired[0] = true; closeDrawer(a);       // 下滑收起
                                }
                                break;
                            case MotionEvent.ACTION_UP:
                            case MotionEvent.ACTION_CANCEL:
                                fired[0] = false;
                                break;
                            default: break;
                        }
                    } catch (Throwable ignored) {}
                    return false;
                }
            });
        } catch (Throwable ignored) {}
    }

    private static boolean isDrawerOpen(Activity a) {
        View d = findTagged(a, TAG_DRAWER);
        return d != null && d.getVisibility() == View.VISIBLE;
    }

    private static void openDrawer(final Activity a) {
        try {
            close(a);   // 先收半屏控制台，避免两层叠着
            View mask = findTagged(a, TAG_DRAWER_MASK);
            final View d = findTagged(a, TAG_DRAWER);
            if (d == null) return;
            if (mask != null) mask.setVisibility(View.VISIBLE);
            d.setVisibility(View.VISIBLE);
            d.setTranslationY(d.getHeight() > 0 ? d.getHeight() : 900f);
            d.animate().translationY(0f).setDuration(210).start();
            startProgressLoop(a);
        } catch (Throwable ignored) {}
    }

    private static void closeDrawer(final Activity a) {
        final View mask = findTagged(a, TAG_DRAWER_MASK);
        final View d = findTagged(a, TAG_DRAWER);
        if (d == null) return;
        d.animate().translationY(d.getHeight() > 0 ? d.getHeight() : 900f)
                .setDuration(170).start();
        d.postDelayed(new Runnable() {
            @Override public void run() {
                if (d.getVisibility() == View.VISIBLE) d.setVisibility(View.GONE);
                if (mask != null) mask.setVisibility(View.GONE);
            }
        }, 180);
    }

    private static void backToTerminal(Activity a) {
        closeDrawer(a);
        close(a);
    }

    private static void startProgressLoop(final Activity a) {
        try {
            final View decor = a.getWindow().getDecorView();
            Runnable old = PROGRESS_LOOPS.get(a);
            if (old != null) decor.removeCallbacks(old);
            Runnable loop = new Runnable() {
                @Override public void run() {
                    if (a.isFinishing() || a.isDestroyed()) return;
                    if (!isDrawerOpen(a)) return;
                    refreshProgress(a);
                    decor.postDelayed(this, 1200);
                }
            };
            PROGRESS_LOOPS.put(a, loop);
            decor.post(loop);
        } catch (Throwable ignored) {}
    }

    /** 把 pkg / apt 的文本输出解析成进度条 + 统计卡，纯读屏、不执行命令。 */
    private static void refreshProgress(Activity a) {
        final TextView card = (TextView) findTagged(a, "aurora_drawer_progress");
        if (card == null) return;
        final ProgressBar bar = (ProgressBar) findTagged(a, "aurora_drawer_bar");
        String[] st = AuroraModules.outputStats(visibleText(a));
        StringBuilder sb = new StringBuilder();
        int pct = -1;
        try { if (st[0].length() > 0) pct = Integer.parseInt(st[0]); }
        catch (Throwable ignored) {}
        if (pct >= 0) {
            sb.append("📦 正在安装 ").append(st[1].length() > 0 ? st[1] : "依赖包");
            if (st[2].length() > 0) sb.append("  ·  ").append(st[2]);
            sb.append('\n').append(pct).append('%');
            if (bar != null) bar.setProgress(Math.max(0, Math.min(100, pct)));
        } else {
            sb.append("（当前输出里没有下载进度）");
            if (bar != null) bar.setProgress(0);
        }
        sb.append("\n❌ ").append(st[3]).append("  ⚠ ").append(st[4])
                .append("  ✓ ").append(st[5]);
        if (st[6].length() > 0) sb.append("\n› ").append(st[6]);
        card.setText(sb.toString());
    }

    private static void launchUpstream(Activity a, String cls, String label) {
        try {
            Intent i = new Intent();
            i.setClassName(a, "com.termux." + cls);   // 固定白名单类名，不做动态加载
            i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            a.startActivity(i);
            closeDrawer(a);
        } catch (Throwable t) {
            toast(a, label + " 未能打开（上游入口仍可用）");
        }
    }

    // ---------------------------------------------------------------- v1.2.0 命令行图形化
    /**
     * 把「手打命令行」变成点选：基础命令 + 过滤管道 + 关键字 → 实时预览 → 执行/复制。
     * 全程本地字符串拼接，不联网、不执行 shell、不读剪贴板。
     */
    private static void addGraphicalCommandSections(final Activity a, LinearLayout body) {
        body.addView(section(a, "◈ 命令行图形化", "全点选，不用手打命令"));
        body.addView(AuroraUi.text(a,
                "选基础命令 → 选过滤方式 → 看预览 → 执行。图里那个「没有找到命令」"
                        + "是上游搜索框，没结果不用管，用这里的按钮就行。",
                10, AuroraUi.SUB, false));

        final String[] bases = {"ps aux", "df -h", "ls -la", "pkg list-installed",
                "printenv", "ip addr", "free -h", "du -sh ~"};
        final String[] pipes = {"不过滤", "grep 关键字", "head -20", "tail -20",
                "sort", "wc -l", "awk 首列"};
        final int[] sel = {0, 0};
        final EditText kw = formInput(a, "grep 关键字（可留空）");
        final TextView preview = formPreview(a);
        final TextView[] baseChips = new TextView[bases.length];
        final TextView[] pipeChips = new TextView[pipes.length];

        final Runnable[] refresh = new Runnable[1];
        refresh[0] = new Runnable() {
            @Override public void run() {
                for (int i = 0; i < baseChips.length; i++) {
                    if (baseChips[i] != null)
                        baseChips[i].setBackgroundDrawable(AuroraUi.glass(
                                i == sel[0] ? 0xFF16342F : AuroraUi.CARD_HI,
                                i == sel[0] ? AuroraUi.MINT : AuroraUi.LINE,
                                AuroraUi.dp(a, 11), AuroraUi.dp(a, 1)));
                }
                for (int i = 0; i < pipeChips.length; i++) {
                    if (pipeChips[i] != null)
                        pipeChips[i].setBackgroundDrawable(AuroraUi.glass(
                                i == sel[1] ? 0xFF16342F : AuroraUi.CARD_HI,
                                i == sel[1] ? AuroraUi.MINT : AuroraUi.LINE,
                                AuroraUi.dp(a, 11), AuroraUi.dp(a, 1)));
                }
                preview.setText(pipelineCommand(bases[sel[0]], sel[1],
                        kw.getText().toString()));
            }
        };

        // 基础命令：4 列 × 2 行，等宽不折行
        for (int row = 0; row < 2; row++) {
            LinearLayout br = AuroraUi.row(a);
            for (int k = 0; k < 4; k++) {
                final int bi = row * 4 + k;
                TextView t = AuroraUi.chip(a, bases[bi], bi == 0);
                t.setGravity(Gravity.CENTER);
                t.setTextSize(TypedValue.COMPLEX_UNIT_SP, 10f);
                t.setSingleLine(true);
                t.setEllipsize(android.text.TextUtils.TruncateAt.END);
                baseChips[bi] = t;
                t.setOnClickListener(new View.OnClickListener() {
                    @Override public void onClick(View v) {
                        sel[0] = bi;
                        refresh[0].run();
                    }
                });
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0,
                        LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
                if (k > 0) lp.leftMargin = AuroraUi.dp(a, 5);
                br.addView(t, lp);
            }
            body.addView(br, AuroraUi.lp(a, 5));
        }

        // 管道：横滑一行
        HorizontalScrollView ps = new HorizontalScrollView(a);
        ps.setHorizontalScrollBarEnabled(false);
        LinearLayout prow = AuroraUi.row(a);
        for (int i = 0; i < pipes.length; i++) {
            final int pi = i;
            TextView t = AuroraUi.chip(a, pipes[i], i == 0);
            t.setTextSize(TypedValue.COMPLEX_UNIT_SP, 10f);
            t.setSingleLine(true);
            pipeChips[i] = t;
            t.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) {
                    sel[1] = pi;
                    refresh[0].run();
                }
            });
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT);
            if (i > 0) lp.leftMargin = AuroraUi.dp(a, 5);
            prow.addView(t, lp);
        }
        ps.addView(prow);
        body.addView(ps, AuroraUi.lp(a, 6));
        body.addView(kw, AuroraUi.lp(a, 6));

        body.addView(AuroraUi.text(a, "◈ 实时预览（看到什么就执行什么）",
                10, AuroraUi.MINT, true));
        body.addView(preview, AuroraUi.lp(a, 6));

        LinearLayout ops = AuroraUi.row(a);
        TextView run = AuroraUi.button(a, "▶ 执行", true);
        TextView cp = AuroraUi.button(a, "📋 复制", false);
        TextView reset = AuroraUi.button(a, "↺ 重置", false);
        run.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                String cmd = pipelineCommand(bases[sel[0]], sel[1],
                        kw.getText().toString());
                closeDrawer(a);
                inject(a, cmd);
            }
        });
        cp.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                copy(a, "pipeline", pipelineCommand(bases[sel[0]], sel[1],
                        kw.getText().toString()));
                toast(a, "已复制命令");
            }
        });
        reset.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                sel[0] = 0; sel[1] = 0; kw.setText("");
                refresh[0].run();
            }
        });
        ops.addView(run, third(a)); ops.addView(cp, third(a));
        ops.addView(reset, third(a));
        body.addView(ops, AuroraUi.lp(a, 8));
        refresh[0].run();

        // ---- 内网穿透图形化（只生成命令文本，不联网、不内置二进制） ----
        body.addView(section(a, "◈ 内网穿透 · 图形化", "填端口 → 选工具 → 复制/注入"));
        final EditText port = formInput(a, "本地端口，默认 8080");
        final TextView tPreview = formPreview(a);
        final String[] tools = {"frpc", "cpolar", "ChmlFrp", "SSH 反向"};
        final int[] tSel = {0};
        final TextView[] tChips = new TextView[tools.length];
        final Runnable[] tRefresh = new Runnable[1];
        tRefresh[0] = new Runnable() {
            @Override public void run() {
                for (int i = 0; i < tChips.length; i++) {
                    if (tChips[i] != null)
                        tChips[i].setBackgroundDrawable(AuroraUi.glass(
                                i == tSel[0] ? 0xFF16342F : AuroraUi.CARD_HI,
                                i == tSel[0] ? AuroraUi.MINT : AuroraUi.LINE,
                                AuroraUi.dp(a, 11), AuroraUi.dp(a, 1)));
                }
                tPreview.setText(tunnelCommand(tools[tSel[0]],
                        port.getText().toString()));
            }
        };
        LinearLayout trow = AuroraUi.row(a);
        for (int i = 0; i < tools.length; i++) {
            final int ti = i;
            TextView t = AuroraUi.chip(a, tools[i], i == 0);
            t.setGravity(Gravity.CENTER);
            t.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f);
            tChips[i] = t;
            t.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) {
                    tSel[0] = ti;
                    tRefresh[0].run();
                }
            });
            trow.addView(t, new LinearLayout.LayoutParams(0,
                    LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        }
        body.addView(trow, AuroraUi.lp(a, 6));
        body.addView(port, AuroraUi.lp(a, 6));
        body.addView(tPreview, AuroraUi.lp(a, 6));
        LinearLayout tops = AuroraUi.row(a);
        TextView trun = AuroraUi.button(a, "▶ 注入终端", true);
        TextView tcp = AuroraUi.button(a, "📋 复制", false);
        trun.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                closeDrawer(a);
                inject(a, tunnelCommand(tools[tSel[0]], port.getText().toString()));
            }
        });
        tcp.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                copy(a, "tunnel", tunnelCommand(tools[tSel[0]],
                        port.getText().toString()));
                toast(a, "已复制命令");
            }
        });
        tops.addView(trun, half(a)); tops.addView(tcp, half(a));
        body.addView(tops, AuroraUi.lp(a, 6));
        body.addView(AuroraUi.text(a,
                "只生成命令文本，不下载客户端、不联网、不替你登录。"
                        + "frpc / ChmlFrp 需要先在官网面板拿配置，cpolar 需自己装客户端，"
                        + "SSH 反向是临时地址会变。",
                10, AuroraUi.SUB, false));
        tRefresh[0].run();

        // ---- 上游信息（只显示 + 复制，不自动打开浏览器） ----
        body.addView(section(a, "◈ 上游与许可", "基于 hanxinhao000/ZeroTermux"));
        body.addView(AuroraUi.text(a,
                "ZeroTermux 是根据 Termux 二次开发的非盈利软件。"
                        + "本包保留上游全部功能与 GPL 声明，极光层只做图形增量。",
                10, AuroraUi.SUB, false));
        LinearLayout urow = AuroraUi.row(a);
        TextView u1 = AuroraUi.button(a, "📋 复制上游仓库", false);
        TextView u2 = AuroraUi.button(a, "📋 复制签名目录", false);
        u1.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                copy(a, "repo", "https://github.com/hanxinhao000/ZeroTermux");
                toast(a, "已复制上游仓库地址");
            }
        });
        u2.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                copy(a, "sign", "https://github.com/hanxinhao000/"
                        + "Termux-app-UpgradedVersion/tree/master/签名文件");
                toast(a, "已复制上游签名文件目录");
            }
        });
        urow.addView(u1, half(a)); urow.addView(u2, half(a));
        body.addView(urow, AuroraUi.lp(a, 8));
    }

    private static String pipelineCommand(String base, int pipe, String kw) {
        StringBuilder sb = new StringBuilder(base);
        switch (pipe) {
            case 1: {
                String k = (kw == null ? "" : kw.trim());
                sb.append(" | grep ").append(quoteArg(k.length() == 0 ? "关键字" : k));
                break;
            }
            case 2: sb.append(" | head -20"); break;
            case 3: sb.append(" | tail -20"); break;
            case 4: sb.append(" | sort"); break;
            case 5: sb.append(" | wc -l"); break;
            case 6: sb.append(" | awk '{print $1}'"); break;
            default: break;
        }
        return sb.toString();
    }

    private static String tunnelCommand(String tool, String rawPort) {
        String p = sanitizePort(rawPort);
        String port = p.length() == 0 ? "8080" : p;
        if ("cpolar".equals(tool)) {
            return "cpolar http " + port;
        } else if ("ChmlFrp".equals(tool)) {
            return "frpc -c ~/chmlfrp.ini    # 先在官网面板导出配置，local_port = " + port;
        } else if ("SSH 反向".equals(tool)) {
            return "ssh -R 80:127.0.0.1:" + port + " nokey@localhost.run";
        }
        return "frpc -c ~/frpc.ini    # ini 里填 server_addr / token / local_port = " + port;
    }

    private static void addBottomDrawer(final Activity a, ViewGroup content) {
        if (content.findViewWithTag(TAG_DRAWER) != null) return;
        int h = a.getResources().getDisplayMetrics().heightPixels;

        View mask = new View(a);
        mask.setTag(TAG_DRAWER_MASK);
        mask.setBackgroundColor(0x8804070E);
        mask.setVisibility(View.GONE);
        mask.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { closeDrawer(a); }
        });
        content.addView(mask, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT));

        final LinearLayout d = new LinearLayout(a);
        d.setTag(TAG_DRAWER);
        d.setOrientation(LinearLayout.VERTICAL);
        d.setVisibility(View.GONE);
        d.setBackgroundDrawable(AuroraUi.glass(0xF6111C2C, AuroraUi.MINT,
                AuroraUi.dp(a, 18), AuroraUi.dp(a, 1)));
        int pad = AuroraUi.dp(a, 14);
        d.setPadding(pad, AuroraUi.dp(a, 8), pad, AuroraUi.dp(a, 16));

        // 把手
        TextView handle = new TextView(a);
        handle.setText("⌃");
        handle.setTextColor(AuroraUi.MINT);
        handle.setTextSize(TypedValue.COMPLEX_UNIT_SP, 17f);
        handle.setGravity(Gravity.CENTER);
        d.addView(handle, AuroraUi.lp(a, 2));

        LinearLayout head = AuroraUi.row(a);
        LinearLayout titles = new LinearLayout(a);
        titles.setOrientation(LinearLayout.VERTICAL);
        titles.addView(AuroraUi.text(a, "☰ 极光快捷菜单", 16, AuroraUi.TEXT, true));
        titles.addView(AuroraUi.text(a,
                "上滑 / 左滑 打开 · 右滑 / 下滑 回终端 · v1.2.0", 10, AuroraUi.SUB, false));
        head.addView(titles, new LinearLayout.LayoutParams(0,
                LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        TextView cx = AuroraUi.chip(a, "✕");
        cx.setTextColor(AuroraUi.MINT);
        cx.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { closeDrawer(a); }
        });
        head.addView(cx);
        d.addView(head, AuroraUi.lp(a, 8));

        // 图形化安装进度卡（图119 那个 50% 下载刷屏 → 一行进度条）
        LinearLayout pc = new LinearLayout(a);
        pc.setOrientation(LinearLayout.VERTICAL);
        pc.setBackgroundDrawable(AuroraUi.glass(AuroraUi.TERM_BG, AuroraUi.LINE,
                AuroraUi.dp(a, 12), AuroraUi.dp(a, 1)));
        pc.setPadding(AuroraUi.dp(a, 12), AuroraUi.dp(a, 10),
                AuroraUi.dp(a, 12), AuroraUi.dp(a, 10));
        TextView pcTitle = AuroraUi.text(a, "📊 安装进度 · 图形化", 11, AuroraUi.MINT, true);
        pc.addView(pcTitle);
        ProgressBar bar = new ProgressBar(a, null, android.R.attr.progressBarStyleHorizontal);
        bar.setTag("aurora_drawer_bar");
        bar.setMax(100);
        bar.setProgress(0);
        pc.addView(bar, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, AuroraUi.dp(a, 8)));
        TextView prog = AuroraUi.mono(a, "点开抽屉自动读取当前屏幕", 10, AuroraUi.TEXT);
        prog.setTag("aurora_drawer_progress");
        pc.addView(prog, AuroraUi.lp(a, 4));
        d.addView(pc, AuroraUi.lp(a, 8));

        ScrollView sv = new ScrollView(a);
        sv.setVerticalScrollBarEnabled(false);
        LinearLayout body = new LinearLayout(a);
        body.setOrientation(LinearLayout.VERTICAL);
        sv.addView(body, new ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT));
        d.addView(sv, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f));

        // 9 宫格：极光控制台九栏
        body.addView(section(a, "◈ 极光控制台", "点一下打开对应栏"));
        final String[] ns = {"显示", "命令", "插件", "脚本", "工具",
                "历史", "设置", "表单", "宏"};
        for (int i = 0; i < ns.length; i += 3) {
            LinearLayout row = AuroraUi.row(a);
            for (int k = 0; k < 3 && i + k < ns.length; k++) {
                final int tab = i + k;
                TextView t = AuroraUi.chip(a, ns[tab]);
                t.setGravity(Gravity.CENTER);
                t.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f);
                t.setPadding(AuroraUi.dp(a, 8), AuroraUi.dp(a, 11),
                        AuroraUi.dp(a, 8), AuroraUi.dp(a, 11));
                t.setOnClickListener(new View.OnClickListener() {
                    @Override public void onClick(View v) {
                        closeDrawer(a);
                        open(a, tab);
                    }
                });
                LinearLayout.LayoutParams lp = third(a);
                if (k > 0) lp.leftMargin = AuroraUi.dp(a, 6);
                row.addView(t, lp);
            }
            body.addView(row, AuroraUi.lp(a, 6));
        }

        // 上游原版功能直达（类名逐字取自上游 Manifest，一个没删）
        body.addView(section(a, "◈ 上游原版功能", "原样可用 · 极光只做入口"));
        final String[] un = {
                "设置", "app.activities.SettingsActivity",
                "ZeroTermux 设置", "zerocore.settings.ZeroTermuxSettingsActivity",
                "菜单设置", "zerocore.settings.MenuSettingsActivity",
                "X11 图形", "zerocore.settings.ZeroTermuxX11Settings",
                "容器 / 发行版", "zerocore.settings.ContainerSettingsMainActivity",
                "更换软件源", "zerocore.settings.MenuUpdateSourceActivity",
                "在线脚本", "zerocore.settings.ZTOnlineServerActivity",
                "关于 ZeroTermux", "zerocore.settings.ZTAboutActivity",
                "首次初始化", "zerocore.guide.TermuxGuideActivity",
        };
        int pairs = un.length / 2;   // un 按 label,cls 交替
        for (int p = 0; p < pairs; p += 3) {
            LinearLayout row = AuroraUi.row(a);
            for (int k = 0; k < 3 && p + k < pairs; k++) {
                final String label = un[(p + k) * 2];
                final String cls = un[(p + k) * 2 + 1];
                TextView t = AuroraUi.chip(a, label);
                t.setGravity(Gravity.CENTER);
                t.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f);
                t.setSingleLine(true);
                t.setEllipsize(android.text.TextUtils.TruncateAt.END);
                t.setOnClickListener(new View.OnClickListener() {
                    @Override public void onClick(View v) { launchUpstream(a, cls, label); }
                });
                LinearLayout.LayoutParams lp = third(a);
                if (k > 0) lp.leftMargin = AuroraUi.dp(a, 6);
                row.addView(t, lp);
            }
            body.addView(row, AuroraUi.lp(a, 6));
        }

        // v1.2.0：命令行图形化 + 内网穿透 + 上游信息（全部点选，不用手打）
        addGraphicalCommandSections(a, body);

        // 快捷操作
        body.addView(section(a, "◈ 快捷操作", "直接作用于当前终端会话"));
        String[] qn = {"⌃C 停止", "🧹 清屏", "📋 复制屏", "💾 存屏"};
        LinearLayout q1 = AuroraUi.row(a);
        for (int i = 0; i < qn.length; i++) {
            final int qi = i;
            TextView t = AuroraUi.chip(a, qn[i]);
            t.setGravity(Gravity.CENTER);
            t.setTextSize(TypedValue.COMPLEX_UNIT_SP, 10f);
            t.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) {
                    switch (qi) {
                        case 0: ctrlC(a); break;
                        case 1: inject(a, "clear"); break;
                        case 2: copyScreen(a); break;
                        default: saveScreenLog(a); break;
                    }
                }
            });
            q1.addView(t, new LinearLayout.LayoutParams(0,
                    LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        }
        body.addView(q1, AuroraUi.lp(a, 6));

        body.addView(AuroraUi.text(a,
                "极光 " + AuroraTools.AURORA_VERSION + " · 上游 "
                        + AuroraModules.UPSTREAM_VERSION
                        + "\n进度卡只读当前屏幕文本，不执行命令、不联网、不上传。",
                10, AuroraUi.SUB, false));

        FrameLayout.LayoutParams flp = new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, (int) (h * 0.72f),
                Gravity.BOTTOM);
        content.addView(d, flp);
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
            LinearLayout titleRow = AuroraUi.row(a);
            titleRow.addView(AuroraUi.text(a, "✦ 极光终端图形面板", 16, AuroraUi.TEXT, true),
                    new LinearLayout.LayoutParams(0,
                            LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
            TextView vTag = AuroraUi.chip(a, "v1.2.0", true);
            vTag.setTextSize(TypedValue.COMPLEX_UNIT_SP, 10f);
            titleRow.addView(vTag);
            card.addView(titleRow);
            card.addView(AuroraUi.text(a,
                    "九栏全在终端里 · 底部上滑 / 左滑打开 · 右滑回终端", 11, AuroraUi.SUB, false));
            View strip = new View(a);
            strip.setBackgroundDrawable(AuroraUi.aurora(AuroraUi.dp(a, 3)));
            card.addView(strip, new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, AuroraUi.dp(a, 2)));
            // v1.2.0：3-3-2 → 3×3 整齐九宫格，补齐「工具」
            final String[] ns = {"显示", "命令", "插件", "脚本", "工具",
                    "历史", "设置", "表单", "宏"};
            final int[] map = {0, 1, 2, 3, 4, 5, 6, 7, 8};
            for (int i = 0; i < ns.length; i += 3) {
                LinearLayout row = AuroraUi.row(a);
                for (int k = 0; k < 3 && i + k < ns.length; k++) {
                    final int pos = i + k;
                    int lastTab = a.getSharedPreferences(PREF, Context.MODE_PRIVATE)
                            .getInt(KEY_TAB, 0);
                    TextView t = AuroraUi.chip(a, ns[pos], pos == lastTab);
                    t.setGravity(Gravity.CENTER);
                    t.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f);
                    t.setPadding(AuroraUi.dp(a, 8), AuroraUi.dp(a, 11),
                            AuroraUi.dp(a, 8), AuroraUi.dp(a, 11));
                    t.setOnClickListener(new View.OnClickListener() {
                        @Override public void onClick(View v) { open(a, map[pos]); }
                    });
                    LinearLayout.LayoutParams lp = third(a);
                    if (k > 0) lp.leftMargin = AuroraUi.dp(a, 6);
                    row.addView(t, lp);
                }
                card.addView(row, AuroraUi.lp(a, 6));
            }
            box.addView(card, 0, AuroraUi.lp(a, 10));
        } catch (Throwable ignored) {
            // 反射失败也不影响上游菜单（原功能全在）
        }
    }

    // ---------------------------------------------------------------- 终端交互原语
    private static TerminalView terminalView(Activity a) {
        try { return (TerminalView) a.findViewById(R.id.terminal_view); }
        catch (Throwable t) { return null; }
    }

    /** 把一条命令真正写进当前终端会话并执行（v1.0.8：可二次确认 + 自动记历史）。 */
    private static void inject(final Activity a, String cmd) {
        if (cmd == null) return;
        final String clean = cmd.replace('\n', ' ').replace('\r', ' ').trim();
        if (clean.length() == 0) { toast(a, "命令为空，已忽略"); return; }
        if (clean.length() > 2048) { toast(a, "命令过长，已忽略"); return; }

        boolean confirm = a.getSharedPreferences(PREF, Context.MODE_PRIVATE)
                .getBoolean(KEY_CONFIRM, false);
        if (confirm) {
            try {
                new AlertDialog.Builder(a)
                        .setTitle("确认执行")
                        .setMessage(clean)
                        .setPositiveButton("▶ 执行", new DialogInterface.OnClickListener() {
                            @Override public void onClick(DialogInterface d, int w) {
                                doInject(a, clean);
                            }
                        })
                        .setNegativeButton("取消", null)
                        .show();
                return;
            } catch (Throwable ignored) {}
        }
        doInject(a, clean);
    }

    private static void doInject(Activity a, String clean) {
        try { AuroraModules.addHistory(a, clean); } catch (Throwable ignored) {}
        TerminalView tv = terminalView(a);
        if (tv != null) {
            try {
                tv.sendTextToTerminal(clean + "\n");
                toast(a, "已执行 → " + shortName(clean));
                return;
            } catch (Throwable ignored) {}
        }
        copy(a, "cmd", clean);
        toast(a, "终端视图暂不可用，已复制：" + clean);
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

    private static void exportDiag(Activity a) {
        StringBuilder d = new StringBuilder();
        d.append("极光 ZeroTermux 诊断\n")
                .append("极光  ").append(AuroraTools.AURORA_VERSION).append('\n')
                .append("上游  ").append(AuroraModules.UPSTREAM_VERSION).append('\n');
        try {
            TerminalView tv = terminalView(a);
            d.append("TerminalView  ").append(tv == null ? "✗" : "✓").append('\n');
            if (tv != null && tv.getCurrentSession() != null)
                d.append("会话 pid  ").append(tv.getCurrentSession().getPid()).append('\n');
            d.append("bootstrap  ")
                    .append(AuroraModules.bootstrapReady(a) ? "✓" : "✗").append('\n')
                    .append("termux.properties  ")
                    .append(AuroraModules.propsFile(a).isFile() ? "✓" : "✗").append('\n')
                    .append("colors.properties  ")
                    .append(AuroraModules.colorsFile(a).isFile() ? "✓" : "✗").append('\n')
                    .append("sources.list  ")
                    .append(AuroraModules.sourcesFile(a).isFile() ? "✓" : "✗").append('\n')
                    .append("屏幕可见行数  ")
                    .append(tv == null ? "—" : String.valueOf(tv.getVisibleTerminalText().length()))
                    .append(" 字符\n");
        } catch (Throwable t) {
            d.append("部分状态读取失败（不影响终端）\n");
        }
        d.append("\n建议修复顺序：\n")
                .append("1) dpkg --configure -a\n")
                .append("2) termux-change-repo 选一个镜像组\n")
                .append("3) pkg update -y && pkg upgrade -y\n");
        copy(a, "diag", d.toString());
        toast(a, "诊断信息已复制，可发给开发者");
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
            if (!(a instanceof TermuxActivity)) {
                toast(a, "当前不是完整终端，手势请用原版双击");
                return;
            }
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
        else {
            root.setVisibility(View.VISIBLE);
            root.requestFocus();
            applyPanelHeight(a, root.findViewWithTag("aurora_panel_box"),
                    a.getSharedPreferences(PREF, Context.MODE_PRIVATE)
                            .getInt(KEY_PANEL_H, 1));
            animatePanel(root);
        }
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
                    .setDuration(160).start();
        }
        // v1.0.7：只用一个延时隐藏，避免动画回调与 postDelayed 竞态
        root.postDelayed(new Runnable() {
            @Override public void run() {
                if (root.getVisibility() == View.VISIBLE) root.setVisibility(View.GONE);
            }
        }, 170);
    }

    // ---------------------------------------------------------------- 小工具
    private static View section(Activity a, String title, String hint) {
        LinearLayout r = AuroraUi.sectionRow(a, title, hint);
        // v1.1.0：分区标题卡片化，深色玻璃底 + 圆角描边，层次比纯文字清楚
        r.setBackgroundDrawable(AuroraUi.glass(AuroraUi.CARD_HI, AuroraUi.LINE,
                AuroraUi.dp(a, 12), AuroraUi.dp(a, 1)));
        int h = AuroraUi.dp(a, 9);
        r.setPadding(AuroraUi.dp(a, 11), h, AuroraUi.dp(a, 11), h);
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
