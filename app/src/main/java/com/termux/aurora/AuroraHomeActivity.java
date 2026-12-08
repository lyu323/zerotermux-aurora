package com.termux.aurora;

import android.app.Activity;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.database.Cursor;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.graphics.Typeface;
import android.os.Looper;
import android.provider.OpenableColumns;
import android.text.Editable;
import android.text.SpannableString;
import android.text.TextWatcher;
import android.text.style.ForegroundColorSpan;
import android.text.style.StyleSpan;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.Locale;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;

/**
 * 极光图形主页 —— ZeroTermux 的「增量叠加层」。
 *
 * 这个类和同包下其它两个类都是**新增文件**，不引用、不修改上游任何原有类。
 * 上游的全部界面（引导页、终端、备份恢复、容器切换、源切换、Linux 发行版…）
 * 一个都没动，点「进入完整终端」仍进完整 ZeroTermux。
 *
 * 设计：顶部 AppBar + 中部 4 页（切 visibility，不重建 View）+ 悬浮胶囊玻璃底栏。
 * 底栏只响应点按切页：没有长按、没有水滴透镜、没有拖拽吸附。
 *
 * 历史：终端页重构（等宽输出 / 命令回显 / 可停止 / 超时档位 / 历史持久化），
 * 新增脚本片段、系统命令速查、一键体检、文件元信息与复制、偏好记忆。
 */
public class AuroraHomeActivity extends Activity {

    private static final int REQ_FILE = 7103;
    private static final String PREF = "aurora_pref";
    private static final String[] TABS = {"⌂ 总览", "❯ 终端", "✚ 插件", "✦ 扩展", "ⓘ 关于"};
    private static final float[] FONT_SCALES = {1.0f, 1.15f, 1.3f};
    private static final int[] TIMEOUTS = {8, 15, 30};
    private static final int HISTORY_MAX = 20;
    private static final String HIST_SEP = "\u0001";

    private final Handler ui = new Handler(Looper.getMainLooper());
    private LinearLayout root;
    private LinearLayout[] pages = new LinearLayout[5];
    private TextView[] tabs = new TextView[5];
    private TextView envText;
    private TextView fileText;
    private TextView outText;
    private TextView termStatus;
    private TextView histText;
    private TextView checkText;
    private TextView customListText;
    private EditText termInput;
    private EditText customInput;
    private ScrollView termScroll;
    private TextView runBtn;
    private TextView[] timeoutChips = new TextView[3];
    private final StringBuilder termBuf = new StringBuilder();
    private final ArrayList<String> history = new ArrayList<String>();
    private final AtomicReference<Process> runningProc = new AtomicReference<Process>();
    private final AtomicBoolean stopFlag = new AtomicBoolean(false);
    private volatile boolean running = false;
    private volatile String lastFileText = "";
    private SharedPreferences pref;
    private int fontIdx = 0;
    private int timeoutIdx = 0;
    private int histCursor = -1;
    private int current = 0;

    // v1.0.5 图形抽屉
    private FrameLayout drawerOverlay;
    private LinearLayout drawerPanel;
    private LinearLayout drawerResults;
    private EditText drawerSearch;
    private boolean drawerOpen = false;

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        pref = getSharedPreferences(PREF, MODE_PRIVATE);
        fontIdx = clamp(pref.getInt("font", 0), FONT_SCALES.length);
        timeoutIdx = clamp(pref.getInt("timeout", 0), TIMEOUTS.length);
        loadHistory();
        // v1.0.4：只在用户还没有 termux.properties 时写一次推荐外观，绝不覆盖自定义配置
        AuroraModules.ensureDefaultLook(this);

        root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(AuroraUi.BG);
        root.setPadding(AuroraUi.dp(this, 16), statusBarHeight() + AuroraUi.dp(this, 14),
                AuroraUi.dp(this, 16), AuroraUi.dp(this, 12));

        root.addView(appBar());
        root.addView(AuroraUi.space(this, 10));
        root.addView(AuroraUi.divider(this));
        root.addView(AuroraUi.space(this, 12));

        FrameLayout stage = new FrameLayout(this);
        for (int i = 0; i < 5; i++) {
            LinearLayout p = new LinearLayout(this);
            p.setOrientation(LinearLayout.VERTICAL);
            ScrollView sv = new ScrollView(this);
            sv.setFillViewport(true);
            sv.setVerticalScrollBarEnabled(false);
            sv.addView(p, new ViewGroup.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT));
            stage.addView(sv, new FrameLayout.LayoutParams(
                    FrameLayout.LayoutParams.MATCH_PARENT,
                    FrameLayout.LayoutParams.MATCH_PARENT));
            pages[i] = p;
            sv.setVisibility(i == 0 ? View.VISIBLE : View.GONE);
        }
        root.addView(stage, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f));
        root.addView(AuroraUi.space(this, 10));
        root.addView(dock());

        buildOverview();
        buildTerminal();
        buildModules();
        buildExtend();
        buildAbout();

        FrameLayout outer = new FrameLayout(this);
        outer.addView(root, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT));
        drawerOverlay = buildDrawer();
        outer.addView(drawerOverlay, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT));
        setContentView(outer);
        select(0);
        if (fontIdx != 0) applyFontScale(root, FONT_SCALES[fontIdx]);
    }

    @Override public void onBackPressed() {
        if (drawerOpen) { closeDrawer(); return; }
        super.onBackPressed();
    }

    private static int clamp(int v, int len) { return v < 0 || v >= len ? 0 : v; }

    @Override protected void onDestroy() {
        // 静默收尾，不弹 toast、不依赖 UI 状态
        stopFlag.set(true);
        Process p = runningProc.get();
        if (p != null) { try { p.destroyForcibly(); } catch (Throwable ignored) {} }
        super.onDestroy();
    }

    private int statusBarHeight() {
        int id = getResources().getIdentifier("status_bar_height", "dimen", "android");
        return id > 0 ? getResources().getDimensionPixelSize(id) : AuroraUi.dp(this, 24);
    }

    // ---------------- 偏好 / 历史 ----------------
    private void loadHistory() {
        String raw = pref.getString("history", "");
        if (raw.length() == 0) return;
        String[] parts = raw.split(HIST_SEP);
        for (int i = 0; i < parts.length && history.size() < HISTORY_MAX; i++) {
            if (parts[i].trim().length() > 0) history.add(parts[i]);
        }
    }

    private void savePref() {
        StringBuilder h = new StringBuilder();
        for (int i = 0; i < history.size(); i++) {
            if (i > 0) h.append(HIST_SEP);
            h.append(history.get(i));
        }
        pref.edit().putInt("font", fontIdx).putInt("timeout", timeoutIdx)
                .putString("history", h.toString()).apply();
    }

    private void remember(String cmd) {
        history.remove(cmd);
        history.add(0, cmd);
        while (history.size() > HISTORY_MAX) history.remove(history.size() - 1);
        histCursor = -1;
        savePref();
        refreshHistory();
    }

    private void refreshHistory() {
        if (histText == null) return;
        if (history.isEmpty()) { histText.setText("（还没有记录）"); return; }
        StringBuilder s = new StringBuilder();
        for (int i = 0; i < Math.min(history.size(), 8); i++) {
            String one = history.get(i).replace('\n', ' ');
            if (one.length() > 46) one = one.substring(0, 46) + "…";
            s.append(i + 1).append(". ").append(one).append('\n');
        }
        histText.setText(s.toString().trim());
    }

    // ---------------- 顶部 ----------------
    private View appBar() {
        LinearLayout bar = AuroraUi.row(this);
        LinearLayout titles = new LinearLayout(this);
        titles.setOrientation(LinearLayout.VERTICAL);
        titles.addView(AuroraUi.text(this, "极光 ZeroTermux", 23, AuroraUi.TEXT, true));
        TextView sub = AuroraUi.text(this,
                "v" + AuroraTools.AURORA_VERSION + " · ☰ 抽屉 · 图形化", 12, AuroraUi.SUB, false);
        sub.setPadding(0, AuroraUi.dp(this, 3), 0, 0);
        titles.addView(sub);
        bar.addView(titles, new LinearLayout.LayoutParams(0,
                LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        TextView menu = AuroraUi.chip(this, "☰");
        menu.setTextColor(AuroraUi.MINT);
        menu.setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, 17f);
        AuroraUi.press(menu);
        menu.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { toggleDrawer(); }
        });
        bar.addView(menu);
        TextView font = AuroraUi.chip(this, "Aa");
        font.setTextColor(AuroraUi.MINT);
        font.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                fontIdx = (fontIdx + 1) % FONT_SCALES.length;
                applyFontScale(root, FONT_SCALES[fontIdx]);
                savePref();
                toast("字号 " + (int) (FONT_SCALES[fontIdx] * 100) + "%（已记住）");
            }
        });
        bar.addView(font);
        return bar;
    }

    // ---------------- v1.0.5 图形抽屉 ----------------
    private int drawerWidth;

    private FrameLayout buildDrawer() {
        FrameLayout ov = new FrameLayout(this);
        ov.setVisibility(View.GONE);

        View mask = new View(this);
        mask.setBackgroundColor(0x9904070E);
        mask.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { closeDrawer(); }
        });
        ov.addView(mask, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT));

        drawerWidth = (int) (getResources().getDisplayMetrics().widthPixels * 0.84f);
        drawerPanel = new LinearLayout(this);
        drawerPanel.setOrientation(LinearLayout.VERTICAL);
        drawerPanel.setBackgroundDrawable(AuroraUi.glass(0xF60B1424, AuroraUi.MINT,
                AuroraUi.dp(this, 20), AuroraUi.dp(this, 1)));
        drawerPanel.setPadding(AuroraUi.dp(this, 16), statusBarHeight() + AuroraUi.dp(this, 14),
                AuroraUi.dp(this, 14), AuroraUi.dp(this, 14));

        LinearLayout head = AuroraUi.row(this);
        LinearLayout ht = new LinearLayout(this);
        ht.setOrientation(LinearLayout.VERTICAL);
        ht.addView(AuroraUi.text(this, "☰ 全部功能", 20, AuroraUi.TEXT, true));
        ht.addView(AuroraUi.text(this,
                "不用记双击 / 音量键，这里点一下就到", 11, AuroraUi.SUB, false));
        head.addView(ht, new LinearLayout.LayoutParams(0,
                LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        TextView x = AuroraUi.chip(this, "✕");
        x.setTextColor(AuroraUi.MINT);
        x.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { closeDrawer(); }
        });
        head.addView(x);
        drawerPanel.addView(head);
        drawerPanel.addView(AuroraUi.space(this, 10));
        drawerPanel.addView(AuroraUi.divider(this));
        drawerPanel.addView(AuroraUi.space(this, 10));

        ScrollView sv = new ScrollView(this);
        sv.setFillViewport(true);
        sv.setVerticalScrollBarEnabled(false);
        LinearLayout body = new LinearLayout(this);
        body.setOrientation(LinearLayout.VERTICAL);
        buildDrawerContent(body);
        sv.addView(body, new ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT));
        drawerPanel.addView(sv, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f));

        ov.addView(drawerPanel, new FrameLayout.LayoutParams(drawerWidth,
                FrameLayout.LayoutParams.MATCH_PARENT, Gravity.LEFT));
        return ov;
    }

    private void buildDrawerContent(LinearLayout b) {
        // ① 新手 / 图形化
        group(b, "🆕 新手与图形化");
        b.addView(item("🆕 第一次用？4 步引导", "换源 / 装工具 / 看懂黑话", new View.OnClickListener() {
            @Override public void onClick(View v) { act(AuroraGuideActivity.class); }
        }));
        b.addView(item("🎨 图形化终端外观", "滑块 + 实时预览，不用手改配置", new View.OnClickListener() {
            @Override public void onClick(View v) { act(AuroraLookActivity.class); }
        }));
        b.addView(item("🧪 代码实验室", "C / Python / Node / Shell 写完就跑", new View.OnClickListener() {
            @Override public void onClick(View v) { act(AuroraLabActivity.class); }
        }));

        // ② 原双击功能 → 图形化替代（重点需求 5）
        group(b, "✋ 原双击功能 · 现已图形化");
        b.addView(item("⌨ 快捷命令栏", "以前双击命令窗口 → 现在点这里进终端页", new View.OnClickListener() {
            @Override public void onClick(View v) { gotoPage(1); }
        }));
        b.addView(item("🧰 工具箱（模块中心）", "以前双指单击 → 现在点这里进插件页", new View.OnClickListener() {
            @Override public void onClick(View v) { gotoPage(2); }
        }));
        b.addView(item("📁 文件浏览器", "以前右侧菜单 → 现在用 SAF 文件速览", new View.OnClickListener() {
            @Override public void onClick(View v) { gotoPage(3); }
        }));
        b.addView(item("▤ 会话 / 菜单栏", "仍在完整终端，音量键与右侧菜单照旧", new View.OnClickListener() {
            @Override public void onClick(View v) {
                closeDrawer(); openOriginal();
                toast("完整终端里：右侧菜单 / 音量键仍可开会话栏，功能没删");
            }
        }));
        b.addView(AuroraUi.text(this,
                "上游的双击 / 音量键 / 双指 / 右侧菜单手势一个没删，"
                        + "只是不再是唯一入口。提示条也已改成抽屉优先。",
                11, AuroraUi.SUB, false));

        // ③ 命令搜索
        group(b, "🔎 命令搜索");
        drawerSearch = new EditText(this);
        drawerSearch.setHint("输关键字，如 磁盘 / 网络 / python");
        drawerSearch.setTextColor(AuroraUi.TEXT);
        drawerSearch.setHintTextColor(AuroraUi.SUB);
        drawerSearch.setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, 12f);
        drawerSearch.setBackgroundDrawable(AuroraUi.glass(AuroraUi.CARD_HI, AuroraUi.LINE,
                AuroraUi.dp(this, 12), AuroraUi.dp(this, 1)));
        drawerSearch.setPadding(AuroraUi.dp(this, 12), AuroraUi.dp(this, 10),
                AuroraUi.dp(this, 12), AuroraUi.dp(this, 10));
        b.addView(drawerSearch, AuroraUi.lp(this, 8));
        drawerResults = new LinearLayout(this);
        drawerResults.setOrientation(LinearLayout.VERTICAL);
        b.addView(drawerResults);
        drawerSearch.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int a, int c, int d) {}
            @Override public void onTextChanged(CharSequence s, int a, int c, int d) {}
            @Override public void afterTextChanged(Editable e) { filterCommands(e.toString()); }
        });
        filterCommands("");

        // ④ 主页面直达
        group(b, "📄 主页面");
        String[] main = {"⌂ 总览", "❯ 终端", "✚ 插件", "✦ 扩展", "ⓘ 关于"};
        for (int i = 0; i < main.length; i++) {
            final int idx = i;
            b.addView(item(main[i], "切到第 " + (i + 1) + " 页", new View.OnClickListener() {
                @Override public void onClick(View v) { gotoPage(idx); }
            }));
        }

        // ⑤ 上游功能直达（类名逐字取自上游 Manifest）
        group(b, "⚙ 上游原版功能（一个没删）");
        String[] un = {
                "设置", "app.activities.SettingsActivity",
                "ZeroTermux 设置", "zerocore.settings.ZeroTermuxSettingsActivity",
                "菜单设置", "zerocore.settings.MenuSettingsActivity",
                "X11 图形设置", "zerocore.settings.ZeroTermuxX11Settings",
                "容器 / Linux 发行版", "zerocore.settings.ContainerSettingsMainActivity",
                "更换软件源", "zerocore.settings.MenuUpdateSourceActivity",
                "在线脚本", "zerocore.settings.ZTOnlineServerActivity",
                "关于 ZeroTermux", "zerocore.settings.ZTAboutActivity",
                "首次初始化 / 引导页", "zerocore.guide.TermuxGuideActivity",
        };
        for (int i = 0; i < un.length; i += 2) {
            final String label = un[i];
            final String cls = un[i + 1];
            b.addView(item(label, cls.substring(cls.lastIndexOf('.') + 1),
                    new View.OnClickListener() {
                        @Override public void onClick(View v) { launchUpstream(cls, label); }
                    }));
        }

        // ⑥ 底部说明
        b.addView(AuroraUi.space(this, 8));
        b.addView(AuroraUi.divider(this));
        b.addView(AuroraUi.space(this, 8));
        b.addView(AuroraUi.text(this,
                "极光层只做图形化入口与配置写入；终端、备份恢复、容器、X11、"
                        + "源切换等全部来自上游 ZeroTermux，原样可用。",
                11, AuroraUi.SUB, false));
    }

    private void group(LinearLayout b, String title) {
        TextView t = AuroraUi.text(this, title, 12, AuroraUi.BLUE, true);
        t.setPadding(0, AuroraUi.dp(this, 12), 0, AuroraUi.dp(this, 6));
        b.addView(t);
    }

    private View item(String title, String sub, View.OnClickListener l) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.VERTICAL);
        row.setBackgroundDrawable(AuroraUi.glass(AuroraUi.CARD_HI, AuroraUi.LINE,
                AuroraUi.dp(this, 12), AuroraUi.dp(this, 1)));
        int p = AuroraUi.dp(this, 12);
        row.setPadding(p, AuroraUi.dp(this, 9), p, AuroraUi.dp(this, 9));
        row.addView(AuroraUi.text(this, title, 13, AuroraUi.TEXT, true));
        if (sub != null && sub.length() > 0) {
            TextView s = AuroraUi.text(this, sub, 10, AuroraUi.SUB, false);
            s.setPadding(0, AuroraUi.dp(this, 3), 0, 0);
            row.addView(s);
        }
        AuroraUi.press(row);
        row.setOnClickListener(l);
        LinearLayout.LayoutParams lp = AuroraUi.lp(this, 6);
        row.setLayoutParams(lp);
        return row;
    }

    private void filterCommands(String q) {
        if (drawerResults == null) return;
        drawerResults.removeAllViews();
        String key = q.trim().toLowerCase(Locale.US);
        int shown = 0;
        for (int i = 0; i < AuroraTools.SYS_NAMES.length && shown < 8; i++) {
            String name = AuroraTools.SYS_NAMES[i];
            String cmd = AuroraTools.SYS_CMDS[i];
            if (key.length() > 0 && !name.toLowerCase(Locale.US).contains(key)
                    && !cmd.toLowerCase(Locale.US).contains(key)) continue;
            final int idx = i;
            TextView chip = AuroraUi.chip(this, name);
            chip.setTextColor(AuroraUi.MINT);
            chip.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) {
                    closeDrawer();
                    prefillAndRun(AuroraTools.SYS_CMDS[idx]);
                }
            });
            drawerResults.addView(chip, AuroraUi.lp(this, 5));
            shown++;
        }
        if (shown == 0) {
            drawerResults.addView(AuroraUi.text(this, "（没匹配到，试试「网络」或「python」）",
                    11, AuroraUi.SUB, false));
        }
    }

    private void gotoPage(int i) {
        closeDrawer();
        select(i);
    }

    private void act(Class<?> cls) {
        closeDrawer();
        try { startActivity(new Intent(this, cls)); }
        catch (Throwable t) { toast("打不开：" + t.getClass().getSimpleName()); }
    }

    private void launchUpstream(String cls, String label) {
        closeDrawer();
        try {
            Intent i = new Intent();
            i.setComponent(new ComponentName(getPackageName(), getPackageName() + "." + cls));
            i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            startActivity(i);
        } catch (Throwable t) {
            toast(label + " 打不开，可进完整终端从菜单进入（功能没删）");
        }
    }

    private void toggleDrawer() {
        if (drawerOpen) closeDrawer(); else openDrawer();
    }

    private void openDrawer() {
        drawerOpen = true;
        drawerOverlay.setVisibility(View.VISIBLE);
        drawerPanel.setTranslationX(-drawerWidth);
        drawerPanel.animate().translationX(0f).setDuration(220).start();
    }

    private void closeDrawer() {
        if (!drawerOpen) return;
        drawerOpen = false;
        drawerPanel.animate().translationX(-drawerWidth).setDuration(180)
                .withEndAction(new Runnable() {
                    @Override public void run() {
                        if (!drawerOpen) drawerOverlay.setVisibility(View.GONE);
                    }
                }).start();
    }

    private void applyFontScale(View v, float scale) {
        if (v instanceof TextView) {
            TextView t = (TextView) v;
            Object tag = t.getTag();
            if (tag instanceof Float) {
                t.setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP,
                        ((Float) tag).floatValue() * scale);
            }
        }
        if (v instanceof ViewGroup) {
            ViewGroup g = (ViewGroup) v;
            for (int i = 0; i < g.getChildCount(); i++) applyFontScale(g.getChildAt(i), scale);
        }
    }

    private void toast(String s) {
        Toast.makeText(this, s, Toast.LENGTH_SHORT).show();
    }

    // ---------------- 底部玻璃 Dock ----------------
    private View dock() {
        LinearLayout d = AuroraUi.row(this);
        d.setPadding(AuroraUi.dp(this, 8), AuroraUi.dp(this, 8),
                AuroraUi.dp(this, 8), AuroraUi.dp(this, 8));
        d.setBackgroundDrawable(AuroraUi.glass(0xE6101A2B, AuroraUi.LINE,
                AuroraUi.dp(this, 26), AuroraUi.dp(this, 1)));
        for (int i = 0; i < 5; i++) {
            final int idx = i;
            TextView t = AuroraUi.text(this, TABS[i], 12, AuroraUi.SUB, true);
            t.setGravity(Gravity.CENTER);
            t.setPadding(AuroraUi.dp(this, 4), AuroraUi.dp(this, 10),
                    AuroraUi.dp(this, 4), AuroraUi.dp(this, 10));
            AuroraUi.press(t);
            t.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) { select(idx); }
            });
            d.addView(t, new LinearLayout.LayoutParams(0,
                    LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
            tabs[i] = t;
        }
        LinearLayout outer = new LinearLayout(this);
        outer.setPadding(AuroraUi.dp(this, 2), 0, AuroraUi.dp(this, 2), AuroraUi.dp(this, 2));
        outer.addView(d, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT));
        return outer;
    }

    private void select(int i) {
        current = i;
        for (int k = 0; k < 5; k++) {
            ((View) pages[k].getParent()).setVisibility(k == i ? View.VISIBLE : View.GONE);
            tabs[k].setTextColor(k == i ? AuroraUi.MINT : AuroraUi.SUB);
            tabs[k].setTypeface(k == i ? android.graphics.Typeface.DEFAULT_BOLD
                    : android.graphics.Typeface.DEFAULT);
            tabs[k].setBackgroundDrawable(k == i
                    ? AuroraUi.glass(0x332A3B55, AuroraUi.MINT,
                            AuroraUi.dp(this, 16), AuroraUi.dp(this, 1))
                    : null);
        }
    }

    /** 小号按钮：用于一行 4 个操作，避免窄屏挤压换行。 */
    private TextView smallBtn(String s, boolean primary) {
        TextView b = AuroraUi.button(this, s, primary);
        b.setTag(Float.valueOf(12f));
        b.setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, 12f);
        b.setPadding(AuroraUi.dp(this, 5), AuroraUi.dp(this, 11),
                AuroraUi.dp(this, 5), AuroraUi.dp(this, 11));
        return b;
    }

    private LinearLayout.LayoutParams cell() {
        return new LinearLayout.LayoutParams(0,
                LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
    }

    // ---------------- 页 1：总览 ----------------
    private void buildOverview() {
        LinearLayout p = pages[0];
        final AuroraTools.Env e = AuroraTools.inspect(this);

        // v1.0.5：新手第一眼就能看到入口
        LinearLayout hero = AuroraUi.card(this);
        hero.addView(AuroraUi.sectionRow(this, "🆕 第一次用？", "点这里 4 步上手"));
        hero.addView(AuroraUi.text(this,
                "不用记双击 / 音量键。点左上角 ☰ 打开抽屉，所有功能都有图形入口；"
                        + "下面这张卡带你换源、装工具、看懂黑话。",
                12, AuroraUi.SUB, false));
        hero.addView(AuroraUi.space(this, 10));
        TextView guideBtn = AuroraUi.button(this, "🆕 打开新手引导", true);
        guideBtn.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { act(AuroraGuideActivity.class); }
        });
        hero.addView(guideBtn);
        p.addView(hero, AuroraUi.lp(this, 14));

        // v1.0.6：明确告诉用户「图形化在完整终端里」，不再另开界面
        LinearLayout termCard = AuroraUi.card(this);
        termCard.addView(AuroraUi.sectionRow(this, "⌨ 终端里的图形面板", "本版重点"));
        termCard.addView(AuroraUi.text(this,
                "这一版没有再给你加新界面。九栏控制台（显示 / 命令 / 插件 / 脚本 / 工具 / 历史 / "
                        + "设置 / 表单 / 宏）全部搬进「完整终端」：\n"
                        + "· 顶部状态条 + 右下角 ⚙ 悬浮球打开半屏控制台\n"
                        + "· 命令点一下直接注入当前会话执行，不是复制\n"
                        + "· 图114 那个上游抽屉里也多了一张「极光终端图形面板」卡片（9 个直达入口）",
                12, AuroraUi.SUB, false));
        termCard.addView(AuroraUi.space(this, 10));
        TextView goTerm = AuroraUi.button(this, "▶ 进入完整终端（图形面板在里面）", true);
        goTerm.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { openOriginal(); }
        });
        termCard.addView(goTerm);
        p.addView(termCard, AuroraUi.lp(this, 14));

        LinearLayout c = AuroraUi.card(this);
        c.addView(AuroraUi.sectionRow(this, "当前状态", "v" + AuroraTools.AURORA_VERSION));
        envText = AuroraUi.text(this, envLines(e), 12, AuroraUi.TEXT, false);
        c.addView(envText);
        c.addView(AuroraUi.space(this, 10));
        TextView refresh = AuroraUi.button(this, "↻ 重新体检", false);
        refresh.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                envText.setText(envLines(AuroraTools.inspect(AuroraHomeActivity.this)));
                toast("已刷新");
            }
        });
        c.addView(refresh);
        p.addView(c, AuroraUi.lp(this, 14));

        LinearLayout c0 = AuroraUi.card(this);
        c0.addView(AuroraUi.sectionRow(this, "名称 · 图标 · 版本已统一", "已修复"));
        c0.addView(AuroraUi.text(this,
                "之前「桌面叫极光终端、应用信息里却叫 ZeroTermux 版本 0.118.3.64」，"
                        + "是因为系统应用详情页读 <application> 的 label/icon 与 build.gradle 的 versionName，"
                        + "而桌面读启动 Activity 自己的 label/icon——两处本来就分开配。\n\n"
                        + "本版把三者统一：名称「极光终端」、薄荷图标、版本 "
                        + AuroraTools.AURORA_VERSION + "；上游基线 "
                        + AuroraModules.UPSTREAM_VERSION + " 在关于页如实保留。",
                12, AuroraUi.SUB, false));
        p.addView(c0, AuroraUi.lp(this, 14));

        LinearLayout c2 = AuroraUi.card(this);
        c2.addView(AuroraUi.sectionRow(this, "完整 ZeroTermux", "上游原样"));
        c2.addView(AuroraUi.text(this,
                "上游功能一行没动：终端、备份恢复、容器切换、源切换、Linux 发行版、X11 都在。",
                13, AuroraUi.SUB, false));
        c2.addView(AuroraUi.space(this, 12));
        TextView open = AuroraUi.button(this, "▶  进入完整终端", true);
        open.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { openOriginal(); }
        });
        c2.addView(open);
        c2.addView(AuroraUi.space(this, 8));
        TextView guide = AuroraUi.button(this, "⚙  首次初始化 / 引导页", false);
        guide.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { openGuide(); }
        });
        c2.addView(guide);
        p.addView(c2, AuroraUi.lp(this, 14));

        LinearLayout c4 = AuroraUi.card(this);
        c4.addView(AuroraUi.sectionRow(this, "⚡ 一键系统体检", "新增"));
        c4.addView(AuroraUi.text(this,
                "把设备、系统、ABI、时间等命令合成一段脚本，填入终端并立即执行。",
                12, AuroraUi.SUB, false));
        c4.addView(AuroraUi.space(this, 10));
        TextView go = AuroraUi.button(this, "▶  运行体检脚本", true);
        go.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { prefillAndRun(AuroraTools.SCRIPT_BODIES[0]); }
        });
        c4.addView(go);
        p.addView(c4, AuroraUi.lp(this, 14));

        LinearLayout c3 = AuroraUi.card(this);
        c3.addView(AuroraUi.sectionRow(this, "快捷跳转"));
        String[] labels = {"❯ 系统 Shell", "✚ 模块中心", "✦ 扩展与脚本", "ⓘ 法律与来源"};
        final int[] targets = {1, 2, 3, 4};
        for (int i = 0; i < labels.length; i++) {
            final int t = targets[i];
            TextView btn = AuroraUi.button(this, labels[i], false);
            btn.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) { select(t); }
            });
            c3.addView(btn, AuroraUi.lp(this, 8));
        }
        p.addView(c3, AuroraUi.lp(this, 10));
    }

    private String envLines(AuroraTools.Env e) {
        return "图形层    v" + AuroraTools.AURORA_VERSION + "\n"
                + "设备      " + e.device + "\n"
                + "系统      " + e.android + "\n"
                + "ABI        " + e.abis + "\n"
                + "PREFIX    " + AuroraTools.PREFIX + "\n"
                + "用户态    " + (e.bootstrapReady
                ? "✅ 已解压（可跑 pkg / python / node）"
                : "⏳ 还没解压，进一次原版终端即可") + "\n"
                + "私有目录  " + e.filesDir + "\n"
                + "可用空间  " + AuroraTools.human(e.freeBytes);
    }

    private void openOriginal() {
        try {
            Intent i = new Intent();
            i.setComponent(new ComponentName(getPackageName(),
                    "com.termux.app.TermuxActivity"));
            i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            startActivity(i);
        } catch (Exception a) {
            openGuide();
        }
    }

    /** 上游默认启动路径：引导页负责首次 bootstrap 解压与初始化。 */
    private void openGuide() {
        try {
            Intent i = new Intent();
            i.setComponent(new ComponentName(getPackageName(),
                    "com.termux.zerocore.guide.TermuxGuideActivity"));
            i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            startActivity(i);
        } catch (Exception b) {
            toast("入口没找到，请长按桌面图标查看快捷方式");
        }
    }

    // ---------------- 页 2：终端 ----------------
    private void buildTerminal() {
        LinearLayout p = pages[1];
        LinearLayout c = AuroraUi.card(this);
        c.addView(AuroraUi.sectionRow(this, "❯ 系统 Shell", "/system/bin/sh"));
        c.addView(AuroraUi.text(this,
                "真执行、真输出。不是 ZeroTermux 的 Linux 用户态，没有 pkg / python。",
                12, AuroraUi.SUB, false));
        c.addView(AuroraUi.space(this, 10));
        c.addView(AuroraUi.divider(this));
        c.addView(AuroraUi.space(this, 10));

        // v1.0.4：横滑快捷命令栏，一点即跑
        HorizontalScrollView quick = new HorizontalScrollView(this);
        quick.setHorizontalScrollBarEnabled(false);
        LinearLayout quickRow = AuroraUi.row(this);
        final String[] QN = {"内核", "磁盘", "用户", "网卡", "进程", "时间", "内存", "CPU", "连通", "属性"};
        final String[] QC = {
                "uname -a", "df -h", "id", "ip addr 2>/dev/null || ifconfig",
                "ps 2>/dev/null | head -20", "date",
                "cat /proc/meminfo | head -8", "cat /proc/cpuinfo | head -12",
                "ping -c 3 223.5.5.5", "getprop | head -25",
        };
        for (int i = 0; i < QN.length; i++) {
            final int idx = i;
            TextView chip = AuroraUi.chip(this, QN[i], false);
            chip.setTextColor(AuroraUi.MINT);
            chip.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) { prefillAndRun(QC[idx]); }
            });
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT);
            lp.rightMargin = AuroraUi.dp(this, 6);
            quickRow.addView(chip, lp);
        }
        quick.addView(quickRow, new ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT));
        c.addView(quick, AuroraUi.lp(this, 12));

        // 运行环境 + 超时档位
        LinearLayout meta = AuroraUi.row(this);
        meta.addView(AuroraUi.text(this, "超时", 11, AuroraUi.SUB, false));
        for (int i = 0; i < TIMEOUTS.length; i++) {
            final int idx = i;
            TextView chip = AuroraUi.chip(this, TIMEOUTS[i] + "s", i == timeoutIdx);
            chip.setPadding(AuroraUi.dp(this, 9), AuroraUi.dp(this, 6),
                    AuroraUi.dp(this, 9), AuroraUi.dp(this, 6));
            chip.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) {
                    timeoutIdx = idx;
                    for (int k = 0; k < timeoutChips.length; k++) {
                        timeoutChips[k].setTextColor(k == idx ? AuroraUi.MINT : AuroraUi.SUB);
                        timeoutChips[k].setBackgroundDrawable(k == idx
                                ? AuroraUi.glass(0xFF16342F, AuroraUi.MINT,
                                        AuroraUi.dp(AuroraHomeActivity.this, 11),
                                        AuroraUi.dp(AuroraHomeActivity.this, 1))
                                : AuroraUi.glass(AuroraUi.CARD_HI, AuroraUi.LINE,
                                        AuroraUi.dp(AuroraHomeActivity.this, 11),
                                        AuroraUi.dp(AuroraHomeActivity.this, 1)));
                    }
                    savePref();
                    toast("超时 " + TIMEOUTS[idx] + " 秒");
                }
            });
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT);
            lp.leftMargin = AuroraUi.dp(this, 6);
            meta.addView(chip, lp);
            timeoutChips[i] = chip;
        }
        c.addView(meta, AuroraUi.lp(this, 10));

        // 输入行：提示符 + 输入框
        LinearLayout inputRow = AuroraUi.row(this);
        TextView prompt = AuroraUi.mono(this, "$", 15, AuroraUi.MINT);
        prompt.setPadding(0, 0, AuroraUi.dp(this, 8), 0);
        inputRow.addView(prompt);
        termInput = new EditText(this);
        termInput.setHint("输入命令，例如  uname -a");
        termInput.setTextColor(AuroraUi.TEXT);
        termInput.setHintTextColor(AuroraUi.SUB);
        termInput.setTypeface(android.graphics.Typeface.MONOSPACE);
        termInput.setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, 13f);
        termInput.setTag(Float.valueOf(13f));
        termInput.setBackgroundDrawable(AuroraUi.glass(AuroraUi.CARD_HI, AuroraUi.LINE,
                AuroraUi.dp(this, 12), AuroraUi.dp(this, 1)));
        termInput.setPadding(AuroraUi.dp(this, 12), AuroraUi.dp(this, 10),
                AuroraUi.dp(this, 12), AuroraUi.dp(this, 10));
        termInput.setMinLines(1);
        termInput.setMaxLines(5);
        termInput.setGravity(Gravity.TOP);
        termInput.setText("uname -a; echo ---; getprop ro.product.model");
        inputRow.addView(termInput, new LinearLayout.LayoutParams(0,
                LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        c.addView(inputRow, AuroraUi.lp(this, 8));

        // 历史导航行
        LinearLayout nav = AuroraUi.row(this);
        nav.addView(smallBtn("◀ 上一条", false), cell());
        nav.addView(smallBtn("下一条 ▶", false), cell());
        nav.addView(smallBtn("⌫ 清空输入", false), cell());
        TextView[] navBtns = new TextView[3];
        for (int i = 0; i < 3; i++) navBtns[i] = (TextView) nav.getChildAt(i);
        navBtns[0].setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { stepHistory(-1); }
        });
        navBtns[1].setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { stepHistory(1); }
        });
        navBtns[2].setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { termInput.setText(""); }
        });
        c.addView(nav, AuroraUi.lp(this, 10));

        // 主操作行
        LinearLayout btns = AuroraUi.row(this);
        runBtn = smallBtn("▶ 运行", true);
        TextView stop = smallBtn("■ 停止", false);
        TextView copy = smallBtn("⧉ 复制", false);
        TextView clear = smallBtn("🗑 清空", false);
        btns.addView(runBtn, cell());
        btns.addView(stop, cell());
        btns.addView(copy, cell());
        btns.addView(clear, cell());
        runBtn.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                execute(termInput.getText().toString());
            }
        });
        stop.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { stopRunning(); }
        });
        copy.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { copyText("out", outText.getText().toString()); }
        });
        clear.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                termBuf.setLength(0);
                outText.setText("（已清空）");
                termStatus.setText("○ 就绪");
            }
        });
        c.addView(btns, AuroraUi.lp(this, 10));

        termStatus = AuroraUi.text(this, "○ 就绪 · 超时 " + TIMEOUTS[timeoutIdx] + "s",
                11, AuroraUi.SUB, false);
        c.addView(termStatus, AuroraUi.lp(this, 8));

        outText = AuroraUi.terminalBox(this, "输出会显示在这里\n");
        termScroll = new ScrollView(this);
        termScroll.setFillViewport(true);
        termScroll.setVerticalScrollBarEnabled(false);
        termScroll.addView(outText, new ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT));
        c.addView(termScroll);
        p.addView(c, AuroraUi.lp(this, 14));

        // v1.0.4：系统命令速查 30 条，按 5 组渲染
        LinearLayout c2 = AuroraUi.card(this);
        c2.addView(AuroraUi.sectionRow(this, "📋 系统命令速查",
                AuroraTools.SYS_NAMES.length + " 条 · 点一下直接跑"));
        for (int g = 0; g < AuroraTools.SYS_GROUPS.length; g++) {
            int from = AuroraTools.SYS_GROUP_START[g];
            int to = (g + 1 < AuroraTools.SYS_GROUP_START.length)
                    ? AuroraTools.SYS_GROUP_START[g + 1] : AuroraTools.SYS_NAMES.length;
            TextView gt = AuroraUi.text(this, "— " + AuroraTools.SYS_GROUPS[g] + " —",
                    11, AuroraUi.BLUE, true);
            gt.setPadding(0, AuroraUi.dp(this, 6), 0, AuroraUi.dp(this, 4));
            c2.addView(gt);
            for (int i = from; i < to; i += 2) {
                LinearLayout line = AuroraUi.row(this);
                for (int k = 0; k < 2 && i + k < to; k++) {
                    final int idx = i + k;
                    TextView chip = AuroraUi.chip(this, AuroraTools.SYS_NAMES[idx]);
                    chip.setGravity(Gravity.CENTER);
                    chip.setOnClickListener(new View.OnClickListener() {
                        @Override public void onClick(View v) {
                            prefillAndRun(AuroraTools.SYS_CMDS[idx]);
                        }
                    });
                    LinearLayout.LayoutParams lp = cell();
                    if (k == 0) lp.rightMargin = AuroraUi.dp(this, 6);
                    line.addView(chip, lp);
                }
                c2.addView(line, AuroraUi.lp(this, 6));
            }
        }
        p.addView(c2, AuroraUi.lp(this, 14));

        // v1.0.4：输出与命令的更多操作
        LinearLayout c2b = AuroraUi.card(this);
        c2b.addView(AuroraUi.sectionRow(this, "✦ 输出与命令", "更多功能"));
        LinearLayout r2 = AuroraUi.row(this);
        TextView save = smallBtn("💾 保存输出", false);
        TextView shareOut = smallBtn("↗ 分享输出", false);
        TextView fav = smallBtn("★ 收藏命令", false);
        r2.addView(save, cell()); r2.addView(shareOut, cell()); r2.addView(fav, cell());
        save.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { saveOutput(); }
        });
        shareOut.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { shareOutput(); }
        });
        fav.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                String s = termInput.getText().toString().trim();
                if (s.length() == 0) { toast("输入框为空"); return; }
                ArrayList<String> l = AuroraModules.customCommands(AuroraHomeActivity.this);
                l.remove(s); l.add(0, s);
                AuroraModules.saveCustom(AuroraHomeActivity.this, l);
                refreshCustom(); toast("已收藏到「插件 → 自定义命令」");
            }
        });
        c2b.addView(r2, AuroraUi.lp(this, 8));
        LinearLayout r3 = AuroraUi.row(this);
        TextView batch = smallBtn("▤ 批量填前 3 条历史", false);
       TextView loadFav = smallBtn("★ 载入收藏第 1 条", false);
        TextView openTerm = smallBtn("▶ 进完整终端", true);
        r3.addView(batch, cell()); r3.addView(loadFav, cell()); r3.addView(openTerm, cell());
        batch.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                if (history.isEmpty()) { toast("暂无历史"); return; }
                StringBuilder sb = new StringBuilder();
                for (int i = 0; i < Math.min(3, history.size()); i++) {
                    if (i > 0) sb.append('\n');
                    sb.append(history.get(i));
                }
                termInput.setText(sb.toString());
                toast("已填入 3 条，点 ▶ 运行会依次执行");
            }
        });
        loadFav.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                ArrayList<String> l = AuroraModules.customCommands(AuroraHomeActivity.this);
                if (l.isEmpty()) { toast("暂无收藏"); return; }
                termInput.setText(l.get(0));
                toast("已载入，点 ▶ 运行");
            }
        });
        openTerm.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { openOriginal(); }
        });
        c2b.addView(r3);
        p.addView(c2b, AuroraUi.lp(this, 14));

        // pkg 命令：复制到完整终端
        LinearLayout c3 = AuroraUi.card(this);
        c3.addView(AuroraUi.sectionRow(this, "📦 复制到完整终端", "pkg 只能在 Linux 用户态"));
        for (final String s : AuroraTools.COMMANDS) {
            TextView chip = AuroraUi.chip(this, s);
            chip.setTextColor(AuroraUi.TEXT);
            chip.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) { copyAndOpen(s); }
            });
            c3.addView(chip, AuroraUi.lp(this, 6));
        }
        p.addView(c3, AuroraUi.lp(this, 14));

        // 最近命令
        LinearLayout c4 = AuroraUi.card(this);
        c4.addView(AuroraUi.sectionRow(this, "🕘 最近命令", "重启后仍在"));
        histText = AuroraUi.mono(this, "（还没有记录）", 11, AuroraUi.SUB);
        c4.addView(histText);
        c4.addView(AuroraUi.space(this, 10));
        LinearLayout hrow = AuroraUi.row(this);
        TextView first = smallBtn("↥ 载入第 1 条", false);
        TextView wipe = smallBtn("清空历史", false);
        hrow.addView(first, cell());
        hrow.addView(wipe, cell());
        first.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                if (history.isEmpty()) { toast("暂无历史"); return; }
                termInput.setText(history.get(0));
                toast("已载入，点 ▶ 运行");
            }
        });
        wipe.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                history.clear(); histCursor = -1; savePref(); refreshHistory();
                toast("历史已清空");
            }
        });
        c4.addView(hrow);
        p.addView(c4, AuroraUi.lp(this, 10));
        refreshHistory();
    }

    /** 上一条 / 下一条：-1 往新，1 往旧（列表 0 是最新）。 */
    private void stepHistory(int dir) {
        if (history.isEmpty()) { toast("暂无历史"); return; }
        histCursor = histCursor + dir;
        if (histCursor < 0) histCursor = 0;
        if (histCursor >= history.size()) histCursor = history.size() - 1;
        termInput.setText(history.get(histCursor));
        termInput.setSelection(termInput.getText().length());
    }

    private void prefillAndRun(String cmd) {
        termInput.setText(cmd);
        select(1);
        execute(cmd);
    }

    private void execute(String raw) {
        if (running) { toast("已有命令在执行，可点「■ 停止」"); return; }
        final String cmd = raw == null ? "" : raw.trim();
        if (cmd.length() == 0) { toast("命令为空"); return; }
        remember(cmd);
        running = true;
        stopFlag.set(false);
        runBtn.setText("● 运行中");
        runBtn.setEnabled(false);
        termStatus.setText("● 执行中 · 超时 " + TIMEOUTS[timeoutIdx] + "s");
        appendTerm("$ " + cmd.replace("\n", "\n  ") + "\n");
        final int limit = TIMEOUTS[timeoutIdx];
        new Thread(new Runnable() {
            @Override public void run() {
                final AuroraTools.Result r = AuroraTools.run(cmd, limit, runningProc, stopFlag);
                ui.post(new Runnable() {
                    @Override public void run() {
                        String body = (r.output == null || r.output.length() == 0)
                                ? "(无输出)" : r.output;
                        appendTerm(body + "\n");
                        String tail;
                        if (r.cancelled) tail = "■ 已手动停止";
                        else if (r.timeout) tail = "⚠ 超时强杀";
                        else if (r.exit == 0) tail = "✓ 完成";
                        else tail = "✗ 退出码 " + r.exit;
                        appendTerm("--------------------\n" + tail
                                + " · 耗时 " + r.millis + " ms · 超时 " + limit + "s\n\n");
                        termStatus.setText(tail + " · " + r.millis + " ms");
                        termStatus.setTextColor(r.cancelled || r.timeout
                                ? AuroraUi.WARN
                                : (r.exit == 0 ? AuroraUi.OK : AuroraUi.ERR));
                        running = false;
                        runBtn.setText("▶ 运行");
                        runBtn.setEnabled(true);
                    }
                });
            }
        }).start();
    }

    private void appendTerm(String s) {
        termBuf.append(s);
        if (termBuf.length() > 16000) termBuf.delete(0, termBuf.length() - 12000);
        outText.setText(colorize(termBuf.toString()));
        if (termScroll != null) {
            termScroll.post(new Runnable() {
                @Override public void run() { termScroll.fullScroll(View.FOCUS_DOWN); }
            });
        }
    }

    /** v1.0.4：逐行着色，像真终端一样把命令 / 错误 / 成功 / 元数据分开。 */
    private SpannableString colorize(String s) {
        SpannableString sp = new SpannableString(s);
        int start = 0;
        for (String line : s.split("\n", -1)) {
            int end = start + line.length();
            if (end > s.length()) end = s.length();
            int color = AuroraUi.TEXT;
            boolean bold = false;
            String low = line.toLowerCase(Locale.US);
            if (line.startsWith("$ ") || line.startsWith("  ")) {
                color = AuroraUi.MINT; bold = true;
            } else if (line.startsWith("---")) {
                color = AuroraUi.SUB;
            } else if (line.startsWith("✓") || line.startsWith("■") || line.startsWith("⚠")
                    || line.startsWith("✗")) {
                color = line.startsWith("✓") ? AuroraUi.OK
                        : (line.startsWith("✗") ? AuroraUi.ERR : AuroraUi.WARN);
                bold = true;
            } else if (low.contains("error") || low.contains("fail")
                    || low.contains("not found") || low.contains("denied")
                    || low.contains("no such") || low.contains("cannot")) {
                color = AuroraUi.ERR;
            } else if (low.contains(" ok") || low.contains("done") || low.contains("hit:")
                    || low.contains("success") || low.contains("已启动")) {
                color = AuroraUi.OK;
            } else if (line.startsWith("#") || line.startsWith("== ")
                    || line.startsWith("---")) {
                color = AuroraUi.BLUE; bold = true;
            }
            if (start < end) {
                sp.setSpan(new ForegroundColorSpan(color), start, end, 0);
                if (bold) sp.setSpan(new StyleSpan(Typeface.BOLD), start, end, 0);
            }
            start = end + 1;
        }
        return sp;
    }

    private void saveOutput() {
        String body = termBuf.toString();
        if (body.length() == 0) { toast("输出为空"); return; }
        try {
            File d = new File(getFilesDir(), "aurora-logs");
            if (!d.exists() && !d.mkdirs()) { toast("建目录失败"); return; }
            String name = "term-" + new SimpleDateFormat("yyyyMMdd-HHmmss", Locale.CHINA)
                    .format(new Date()) + ".txt";
            File f = new File(d, name);
            FileOutputStream o = new FileOutputStream(f, false);
            o.write(body.getBytes("UTF-8"));
            o.flush(); o.close();
            copyText("log-path", f.getAbsolutePath());
            toast("已保存 " + f.getAbsolutePath() + "\n路径已复制");
        } catch (Exception e) {
            toast("保存失败：" + e.getClass().getSimpleName());
        }
    }

    private void shareOutput() {
        String body = termBuf.toString();
        if (body.length() == 0) { toast("输出为空"); return; }
        Intent i = new Intent(Intent.ACTION_SEND);
        i.setType("text/plain");
        i.putExtra(Intent.EXTRA_TEXT, body);
        try { startActivity(Intent.createChooser(i, "分享终端输出")); }
        catch (Exception e) { toast("没有可分享的应用"); }
    }

    private void stopRunning() {
        if (!running) { toast("当前没有在跑的命令"); return; }
        stopFlag.set(true);
        Process p = runningProc.get();
        if (p != null) {
            try { p.destroyForcibly(); } catch (Throwable ignored) {}
        }
        termStatus.setText("■ 已请求停止…");
    }

    private void copyText(String label, String s) {
        ClipboardManager cm = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
        if (cm != null) {
            cm.setPrimaryClip(ClipData.newPlainText(label, s));
            toast("已复制");
        }
    }

    private void copyAndOpen(String cmd) {
        copyText("cmd", cmd);
        toast("已复制：" + cmd + "\n粘贴回车即可运行");
        openOriginal();
    }

    // ---------------- 页 3：模块中心（模块中心） ----------------
    private void buildModules() {
        LinearLayout p = pages[2];

        // 0) 环境自检
        LinearLayout c0 = AuroraUi.card(this);
        c0.addView(AuroraUi.sectionRow(this, "◈ 环境自检", "点按钮刷新"));
        checkText = AuroraUi.mono(this, renderChecks(), 11, AuroraUi.TEXT);
        checkText.setPadding(AuroraUi.dp(this, 12), AuroraUi.dp(this, 12),
                AuroraUi.dp(this, 12), AuroraUi.dp(this, 12));
        checkText.setBackgroundDrawable(AuroraUi.glass(AuroraUi.TERM_BG, AuroraUi.LINE,
                AuroraUi.dp(this, 12), AuroraUi.dp(this, 1)));
        c0.addView(checkText);
        c0.addView(AuroraUi.space(this, 10));
        LinearLayout r0 = AuroraUi.row(this);
        TextView re = smallBtn("↻ 刷新", false);
        TextView ex = smallBtn("⧉ 导出配置", false);
        TextView src = smallBtn("👁 看当前源", false);
        r0.addView(re, cell()); r0.addView(ex, cell()); r0.addView(src, cell());
        re.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                checkText.setText(renderChecks()); toast("已刷新");
            }
        });
        ex.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                copyText("aurora-config", AuroraModules.exportConfig(AuroraHomeActivity.this));
            }
        });
        src.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                String s = AuroraModules.readText(
                        AuroraModules.sourcesFile(AuroraHomeActivity.this), 4096);
                checkText.setText(s == null
                        ? "（sources.list 不存在，先选一个镜像写入）"
                        : "--- sources.list ---\n" + s);
            }
        });
        c0.addView(r0);
        p.addView(c0, AuroraUi.lp(this, 14));

        // 1) 终端外观
        LinearLayout c1 = AuroraUi.card(this);
        c1.addView(AuroraUi.sectionRow(this, "◈ 终端外观", "写 termux.properties"));
        c1.addView(AuroraUi.text(this,
                "键名全部取自上游 TermuxPropertyConstants，点应用后重进「进入完整终端」生效。"
                        + "图105 那排占屏的额外键栏与半透明水印都在这里收敛。",
                12, AuroraUi.SUB, false));
        c1.addView(AuroraUi.space(this, 10));
        for (int i = 0; i < AuroraModules.LOOK_NAMES.length; i++) {
            final int idx = i;
            LinearLayout line = AuroraUi.row(this);
            TextView chip = AuroraUi.chip(this, AuroraModules.LOOK_NAMES[i], i == 0);
            chip.setGravity(Gravity.CENTER);
            chip.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) {
                    boolean ok = AuroraModules.writeText(
                            AuroraModules.propsFile(AuroraHomeActivity.this),
                            AuroraModules.lookProps(idx));
                    toast(ok ? "已写入 • " + AuroraModules.LOOK_NAMES[idx]
                                    + "\n重进原版终端生效"
                            : "写入失败（私有目录不可写？）");
                    checkText.setText(renderChecks());
                }
            });
            line.addView(chip, cell());
            TextView desc = AuroraUi.text(this, AuroraModules.LOOK_DESC[i], 11, AuroraUi.SUB, false);
            desc.setPadding(AuroraUi.dp(this, 8), 0, 0, 0);
            line.addView(desc, new LinearLayout.LayoutParams(0,
                    LinearLayout.LayoutParams.WRAP_CONTENT, 2.2f));
            c1.addView(line, AuroraUi.lp(this, 6));
        }
        p.addView(c1, AuroraUi.lp(this, 14));

        // 2) 配色
        LinearLayout c2 = AuroraUi.card(this);
        c2.addView(AuroraUi.sectionRow(this, "◈ 终端配色", "写 colors.properties"));
        c2.addView(AuroraUi.text(this,
                "16 色 + 背景/前景/光标，上游配色加载逻辑原样保留，不替换任何类。",
                12, AuroraUi.SUB, false));
        c2.addView(AuroraUi.space(this, 10));
        for (int i = 0; i < AuroraModules.COLOR_NAMES.length; i += 2) {
            LinearLayout line = AuroraUi.row(this);
            for (int k = 0; k < 2 && i + k < AuroraModules.COLOR_NAMES.length; k++) {
                final int idx = i + k;
                TextView chip = AuroraUi.chip(this, AuroraModules.COLOR_NAMES[idx]);
                chip.setGravity(Gravity.CENTER);
                chip.setOnClickListener(new View.OnClickListener() {
                    @Override public void onClick(View v) {
                        boolean ok = AuroraModules.writeText(
                                AuroraModules.colorsFile(AuroraHomeActivity.this),
                                AuroraModules.colorsProps(idx));
                        toast(ok ? "配色已写入 • " + AuroraModules.COLOR_NAMES[idx]
                                        + "\n重进原版终端生效"
                                : "写入失败");
                        checkText.setText(renderChecks());
                    }
                });
                LinearLayout.LayoutParams lp = cell();
                if (k == 0) lp.rightMargin = AuroraUi.dp(this, 6);
                line.addView(chip, lp);
            }
            c2.addView(line, AuroraUi.lp(this, 6));
        }
        p.addView(c2, AuroraUi.lp(this, 14));

        // 3) 软件源：解决图105 的 No mirror selected 逐条测速
        LinearLayout c3 = AuroraUi.card(this);
        c3.addView(AuroraUi.sectionRow(this, "◈ 软件源", "写 sources.list"));
        c3.addView(AuroraUi.text(this,
                "pkg 逐条测速刷屏是 apt 没选中主镜像。这里写死单一地址；"
                        + "但新版 termux-tools 用 mirror group 机制，单写 sources.list "
                        + "不一定能消除「No mirror or mirror group selected」，"
                        + "若仍提示请进完整终端跑一次 termux-change-repo。",
                12, AuroraUi.SUB, false));
        c3.addView(AuroraUi.space(this, 10));
        for (int i = 0; i < AuroraModules.MIRROR_NAMES.length; i += 2) {
            LinearLayout line = AuroraUi.row(this);
            for (int k = 0; k < 2 && i + k < AuroraModules.MIRROR_NAMES.length; k++) {
                final int idx = i + k;
                TextView chip = AuroraUi.chip(this, AuroraModules.MIRROR_NAMES[idx]);
                chip.setGravity(Gravity.CENTER);
                chip.setOnClickListener(new View.OnClickListener() {
                    @Override public void onClick(View v) {
                        boolean ok = AuroraModules.writeText(
                                AuroraModules.sourcesFile(AuroraHomeActivity.this),
                                AuroraModules.sourcesContent(AuroraModules.MIRROR_URLS[idx]));
                        if (!ok) {
                            toast("写不进 sources.list：bootstrap 可能还没解压，"
                                    + "先点「首次初始化」，或在原版终端跑 termux-change-repo");
                            copyText("repo", "termux-change-repo");
                        } else {
                            toast("已写入 " + AuroraModules.MIRROR_NAMES[idx]
                                    + "\n若仍提示 no mirror group，跑 termux-change-repo");
                            copyText("repo", "pkg update -y && pkg upgrade -y");
                        }
                        checkText.setText(renderChecks());
                    }
                });
                LinearLayout.LayoutParams lp = cell();
                if (k == 0) lp.rightMargin = AuroraUi.dp(this, 6);
                line.addView(chip, lp);
            }
            c3.addView(line, AuroraUi.lp(this, 6));
        }
        p.addView(c3, AuroraUi.lp(this, 14));

        // 4) 插件速装
        LinearLayout c4 = AuroraUi.card(this);
        c4.addView(AuroraUi.sectionRow(this, "◈ 插件与运行时速装",
                AuroraModules.PLUGIN_NAMES.length + " 项 · " + AuroraModules.PLUGIN_GROUPS.length + " 组"));
        for (int g = 0; g < AuroraModules.PLUGIN_GROUPS.length; g++) {
            int from = AuroraModules.PLUGIN_GROUP_START[g];
            int to = (g + 1 < AuroraModules.PLUGIN_GROUP_START.length)
                    ? AuroraModules.PLUGIN_GROUP_START[g + 1] : AuroraModules.PLUGIN_NAMES.length;
            TextView gt = AuroraUi.text(this, "— " + AuroraModules.PLUGIN_GROUPS[g] + " —",
                    11, AuroraUi.BLUE, true);
            gt.setPadding(0, AuroraUi.dp(this, 6), 0, AuroraUi.dp(this, 4));
            c4.addView(gt);
            for (int i = from; i < to; i += 2) {
                LinearLayout line = AuroraUi.row(this);
                for (int k = 0; k < 2 && i + k < to; k++) {
                    final int idx = i + k;
                    TextView chip = AuroraUi.chip(this, AuroraModules.PLUGIN_NAMES[idx]);
                    chip.setGravity(Gravity.CENTER);
                    chip.setOnClickListener(new View.OnClickListener() {
                        @Override public void onClick(View v) {
                            copyAndOpen(AuroraModules.PLUGIN_CMDS[idx]);
                        }
                    });
                    LinearLayout.LayoutParams lp = cell();
                    if (k == 0) lp.rightMargin = AuroraUi.dp(this, 6);
                    line.addView(chip, lp);
                }
                c4.addView(line, AuroraUi.lp(this, 6));
            }
        }
        p.addView(c4, AuroraUi.lp(this, 14));

        // 5) 脚本库
        LinearLayout c5 = AuroraUi.card(this);
        c5.addView(AuroraUi.sectionRow(this, "◈ 脚本库", "保存到 home 并复制运行命令"));
        for (int i = 0; i < AuroraModules.SCRIPT_NAMES.length; i += 2) {
            LinearLayout line = AuroraUi.row(this);
            for (int k = 0; k < 2 && i + k < AuroraModules.SCRIPT_NAMES.length; k++) {
                final int idx = i + k;
                TextView chip = AuroraUi.chip(this, AuroraModules.SCRIPT_NAMES[idx]);
                chip.setGravity(Gravity.CENTER);
                chip.setOnClickListener(new View.OnClickListener() {
                    @Override public void onClick(View v) {
                        String path = AuroraModules.saveScript(AuroraHomeActivity.this, idx);
                        if (path == null) { toast("保存失败"); return; }
                        copyText("script", "sh ~/" + path.substring(path.indexOf("home/") + 5));
                        toast("已存 " + path + "\n命令已复制，粘贴回车即可跑");
                        checkText.setText(renderChecks());
                    }
                });
                LinearLayout.LayoutParams lp = cell();
                if (k == 0) lp.rightMargin = AuroraUi.dp(this, 6);
                line.addView(chip, lp);
            }
            c5.addView(line, AuroraUi.lp(this, 6));
        }
        p.addView(c5, AuroraUi.lp(this, 14));

        // 6) 自定义命令
        LinearLayout c6 = AuroraUi.card(this);
        c6.addView(AuroraUi.sectionRow(this, "◈ 自定义命令", "重启后仍在"));
        customInput = new EditText(this);
        customInput.setHint("例如  pkg list-installed | head -20");
        customInput.setTextColor(AuroraUi.TEXT);
        customInput.setHintTextColor(AuroraUi.SUB);
        customInput.setTypeface(android.graphics.Typeface.MONOSPACE);
        customInput.setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, 12f);
        customInput.setTag(Float.valueOf(12f));
        customInput.setBackgroundDrawable(AuroraUi.glass(AuroraUi.CARD_HI, AuroraUi.LINE,
                AuroraUi.dp(this, 12), AuroraUi.dp(this, 1)));
        customInput.setPadding(AuroraUi.dp(this, 12), AuroraUi.dp(this, 10),
                AuroraUi.dp(this, 12), AuroraUi.dp(this, 10));
        c6.addView(customInput, AuroraUi.lp(this, 8));
        LinearLayout r6 = AuroraUi.row(this);
        TextView add = smallBtn("＋ 添加", true);
        TextView wipe = smallBtn("清空全部", false);
        TextView orig = smallBtn("进原版", false);
        r6.addView(add, cell()); r6.addView(wipe, cell()); r6.addView(orig, cell());
        add.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                String s = customInput.getText().toString().trim();
                if (s.length() == 0) { toast("命令为空"); return; }
                ArrayList<String> l = AuroraModules.customCommands(AuroraHomeActivity.this);
                l.remove(s); l.add(0, s);
                AuroraModules.saveCustom(AuroraHomeActivity.this, l);
                customInput.setText("");
                refreshCustom(); toast("已添加");
            }
        });
        wipe.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                AuroraModules.saveCustom(AuroraHomeActivity.this,
                        new ArrayList<String>());
                refreshCustom(); toast("已清空");
            }
        });
        orig.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { openOriginal(); }
        });
        c6.addView(r6, AuroraUi.lp(this, 10));
        customListText = AuroraUi.mono(this, "", 11, AuroraUi.SUB);
        c6.addView(customListText);
        p.addView(c6, AuroraUi.lp(this, 14));
        refreshCustom();

        // 7) 原版终端显示说明
        LinearLayout c7 = AuroraUi.card(this);
        c7.addView(AuroraUi.sectionRow(this, "◈ 原版终端显示已优化", "不删上游功能"));
        c7.addView(AuroraUi.text(this,
                "图105 中间那坨半透明中文水印，是上游 activity_termux.xml 里 id=double_tishi 的"
                        + "提示 TextView（alpha=0.1 / 16sp / 粗体 / 无背景），叠在命令行上很难看清。\n\n"
                        + "本版只改它的视觉：加深色圆角卡片底、alpha 提到 0.55、字号 11sp、去粗体、"
                        + "加内边距。文字、id、显示逻辑一字未动，双击/工具箱/文件浏览器等上游功能全保留。",
                12, AuroraUi.SUB, false));
        p.addView(c7, AuroraUi.lp(this, 10));
    }

    private String renderChecks() {
        StringBuilder s = new StringBuilder();
        java.util.ArrayList<AuroraModules.Check> l = AuroraModules.inspect(this);
        for (int i = 0; i < l.size(); i++) {
            AuroraModules.Check c = l.get(i);
            s.append(c.ok ? "✓  " : "✗  ").append(c.name).append('\n')
                    .append("    ").append(c.detail).append('\n');
        }
        s.append("\n输出目录  ").append(AuroraModules.filesDir(this).getAbsolutePath());
        return s.toString();
    }

    private void refreshCustom() {
        if (customListText == null) return;
        final java.util.ArrayList<String> l = AuroraModules.customCommands(this);
        if (l.isEmpty()) { customListText.setText("（空，加一条试试）"); return; }
        StringBuilder s = new StringBuilder();
        for (int i = 0; i < l.size(); i++) s.append(i + 1).append(". ").append(l.get(i)).append('\n');
        customListText.setText(s.toString().trim());
        customListText.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                if (l.isEmpty()) return;
                prefillAndRun(l.get(0));
                toast("已把第 1 条送进终端执行");
            }
        });
    }

    // ---------------- 页 4：扩展 ----------------
    private void buildExtend() {
        LinearLayout p = pages[3];

        // 脚本片段
        LinearLayout cs = AuroraUi.card(this);
        cs.addView(AuroraUi.sectionRow(this, "✦ 脚本片段", "填入终端并立即执行"));
        cs.addView(AuroraUi.text(this,
                "多命令合成一段，走系统 Shell 真跑；点一下自动切到终端页。",
                12, AuroraUi.SUB, false));
        cs.addView(AuroraUi.space(this, 10));
        for (int i = 0; i < AuroraTools.SCRIPT_NAMES.length; i += 2) {
            LinearLayout line = AuroraUi.row(this);
            for (int k = 0; k < 2 && i + k < AuroraTools.SCRIPT_NAMES.length; k++) {
                final int idx = i + k;
                TextView chip = AuroraUi.chip(this, AuroraTools.SCRIPT_NAMES[idx]);
                chip.setGravity(Gravity.CENTER);
                chip.setOnClickListener(new View.OnClickListener() {
                    @Override public void onClick(View v) {
                        prefillAndRun(AuroraTools.SCRIPT_BODIES[idx]);
                    }
                });
                LinearLayout.LayoutParams lp = cell();
                if (k == 0) lp.rightMargin = AuroraUi.dp(this, 6);
                line.addView(chip, lp);
            }
            cs.addView(line, AuroraUi.lp(this, 6));
        }
        p.addView(cs, AuroraUi.lp(this, 14));

        LinearLayout c = AuroraUi.card(this);
        c.addView(AuroraUi.sectionRow(this, "常用运行时", "在完整终端里装"));
        c.addView(AuroraUi.text(this,
                "ZeroTermux 自带源切换与容器，这里只提供命令速查；点一下复制并进原版。",
                12, AuroraUi.SUB, false));
        c.addView(AuroraUi.space(this, 8));
        for (final String s : AuroraTools.RUNTIMES) {
            TextView chip = AuroraUi.chip(this, s);
            chip.setTextColor(AuroraUi.TEXT);
            chip.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) {
                    copyAndOpen(s.substring(s.indexOf("pkg install")));
                }
            });
            c.addView(chip, AuroraUi.lp(this, 6));
        }
        p.addView(c, AuroraUi.lp(this, 14));

        LinearLayout c2 = AuroraUi.card(this);
        c2.addView(AuroraUi.sectionRow(this, "📂 文件速览", "零权限 · SAF"));
        c2.addView(AuroraUi.text(this,
                "调系统文件选择器，只读你选中的那一个文件，显示名称、大小、行数与前 20 行。",
                12, AuroraUi.SUB, false));
        c2.addView(AuroraUi.space(this, 10));
        LinearLayout frow = AuroraUi.row(this);
        TextView pick = AuroraUi.button(this, "选择文件查看", true);
        TextView copyFile = AuroraUi.button(this, "⧉ 复制内容", false);
        frow.addView(pick, cell());
        frow.addView(copyFile, cell());
        pick.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT);
                i.addCategory(Intent.CATEGORY_OPENABLE);
                i.setType("*/*");
                try { startActivityForResult(i, REQ_FILE); }
                catch (Exception e) { toast("打不开文件选择器"); }
            }
        });
        copyFile.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                if (lastFileText.length() == 0) { toast("还没选文件"); return; }
                copyText("file", lastFileText);
            }
        });
        c2.addView(frow, AuroraUi.lp(this, 10));
        fileText = AuroraUi.mono(this, "还没选文件", 11, AuroraUi.MINT);
        fileText.setPadding(AuroraUi.dp(this, 12), AuroraUi.dp(this, 12),
                AuroraUi.dp(this, 12), AuroraUi.dp(this, 12));
        fileText.setBackgroundDrawable(AuroraUi.glass(AuroraUi.TERM_BG, AuroraUi.LINE,
                AuroraUi.dp(this, 12), AuroraUi.dp(this, 1)));
        c2.addView(fileText);
        p.addView(c2, AuroraUi.lp(this, 14));

        LinearLayout c3 = AuroraUi.card(this);
        c3.addView(AuroraUi.sectionRow(this, "边界（如实说）"));
        c3.addView(AuroraUi.text(this,
                "· 图形页的系统 Shell 与原版 Linux 用户态是两个环境\n"
                        + "· 本版沿用上游包名 com.termux 与上游 phone.jks 签名\n"
                        + "· 与官方 Termux 同包名不同证书：装前需卸载官方版\n"
                        + "· 与上游 ZeroTermux 分发版同证书：可直接覆盖升级\n"
                        + "· Docker / systemd 这类重服务在 Android 上仍跑不了",
                12, AuroraUi.WARN, false));
        p.addView(c3, AuroraUi.lp(this, 10));
    }

    @Override protected void onActivityResult(int req, int res, Intent data) {
        super.onActivityResult(req, res, data);
        if (req != REQ_FILE || res != RESULT_OK || data == null || data.getData() == null) return;
        Uri u = data.getData();
        String name = "未知文件";
        long size = -1;
        Cursor cur = null;
        try {
            cur = getContentResolver().query(u, null, null, null, null);
            if (cur != null && cur.moveToFirst()) {
                int ni = cur.getColumnIndex(OpenableColumns.DISPLAY_NAME);
                int si = cur.getColumnIndex(OpenableColumns.SIZE);
                if (ni >= 0) name = cur.getString(ni);
                if (si >= 0 && !cur.isNull(si)) size = cur.getLong(si);
            }
        } catch (Exception ignored) {
        } finally {
            if (cur != null) try { cur.close(); } catch (Exception ignored) {}
        }

        StringBuilder sb = new StringBuilder();
        sb.append("名称  ").append(name).append('\n');
        sb.append("大小  ").append(size >= 0 ? AuroraTools.human(size) : "（系统未提供）").append('\n');
        sb.append("URI   ").append(u.toString()).append("\n\n");
        int shown = 0, total = 0, bytes = 0;
        try {
            InputStream in = getContentResolver().openInputStream(u);
            if (in == null) throw new IllegalStateException("空流");
            BufferedReader r = new BufferedReader(new InputStreamReader(in, "UTF-8"));
            String line;
            while ((line = r.readLine()) != null && total < 2000) {
                total++;
                if (shown < 20 && bytes < 8192) {
                    sb.append(line).append('\n');
                    bytes += line.length();
                    shown++;
                }
            }
            r.close();
            sb.append("\n总行数  ").append(total).append(total >= 2000 ? "+（已达上限）" : "").append('\n');
            if (shown == 0) sb.append("（二进制文件或空文件，不预览内容）");
        } catch (Exception e) {
            sb.append("读取失败：").append(e.getClass().getSimpleName());
        }
        lastFileText = sb.toString();
        fileText.setText(lastFileText.trim());
    }

    // ---------------- 页 5：关于 ----------------
    private void buildAbout() {
        LinearLayout p = pages[4];
        LinearLayout c = AuroraUi.card(this);
        c.addView(AuroraUi.sectionRow(this, "法律声明（GPLv3）"));
        c.addView(AuroraUi.text(this,
                "极光 ZeroTermux · 图形增量层 v" + AuroraTools.AURORA_VERSION + "\n"
                        + "基于 hanxinhao000/ZeroTermux（GPL-3.0-only）的修改版本，修改日期 2026-12-08。\n"
                        + "本作品整体同样以 GPL-3.0-only 授权，完整源码见本仓库。\n\n"
                        + "上游例外：terminal-emulator / terminal-view 为 Apache-2.0；\n"
                        + "libcore/ojluni 为 GPLv2+Classpath；libsuperuser 为 Apache-2.0。\n"
                        + "上游 LICENSE.md 与全部子模块许可证逐字保留。",
                12, AuroraUi.TEXT, false));
        p.addView(c, AuroraUi.lp(this, 14));

        LinearLayout c2 = AuroraUi.card(this);
        c2.addView(AuroraUi.sectionRow(this, "上游改动范围", "受控白名单"));
        c2.addView(AuroraUi.text(this,
                "解除「不改上游」限制后，所有改动都落在 scripts/allowed_upstream_patches.txt "
                        + "白名单里，且只动元数据与视觉，任何类、方法、资源引用、功能入口都没删：\n\n"
                        + "① build.gradle：versionCode 128 / versionName 1.2.0\n"
                        + "② 5 个 values*/strings.xml：app_name + 终端图形面板提示文案\n"
                        + "③ AndroidManifest：application 的 icon / roundIcon\n"
                        + "④ activity_termux.xml：仅 double_tishi 提示 View 的位置与视觉\n"
                        + "⑤ layout_menu_all.xml / 额外键栏 XML：卡片与背景配色\n"
                        + "⑥ 新增 drawable/zt_hint_bg.xml（提示卡片底）\n"
                        + "⑦ 引导页 LAUNCHER→DEFAULT、追加极光首页与 3 个图形 Activity\n       ⑧ TermuxActivity.onCreate 末尾纯追加 1 行（移除后 hash = 上游基线）\n\n"
                        + "其余上游文件逐字未改，verify_upstream.py 逐项校验原始与允许后 hash。\n"
                        + "上游基线版本 " + AuroraModules.UPSTREAM_VERSION + " 如实保留。",
                12, AuroraUi.SUB, false));
        p.addView(c2, AuroraUi.lp(this, 14));

        LinearLayout c4 = AuroraUi.card(this);
        c4.addView(AuroraUi.sectionRow(this, "v1.2.0 更新记录", "本版"));
        c4.addView(AuroraUi.text(this,
                "· 新增「命令行图形化」：8 个基础命令 + 7 种管道全点选，"
                        + "实时预览、单引号转义，▶执行 / 📋复制 / ↺重置，不用手打命令行\n"
                        + "· 新增「内网穿透 · 图形化」：填端口选 frpc / cpolar / ChmlFrp / SSH 反向，"
                        + "只生成命令文本，不联网不下载客户端\n"
                        + "· 新增「上游与许可」卡：ZeroTermux 非盈利声明、仓库与签名目录一键复制\n"
                        + "· 图118 菜单卡片加版本 chip、渐变条、上次打开栏高亮\n"
                        + "· 新增底部图形抽屉：屏幕底部上滑 / 左滑打开，右滑 / 下滑回终端；"
                        + "手势只观察不消费事件，终端选字滚动上游双击全不受影响\n"
                        + "· 抽屉内含 9 宫格极光入口、9 个上游原版功能直达、快捷操作，"
                        + "以及「📊 安装进度」图形卡（把 pkg 的 50% 刷屏解析成进度条 + 错误/警告统计）\n"
                        + "· 图118 抽屉卡片 3-3-2 → 3×3 九宫格，字更大、间距匀\n"
                        + "· 图119 那块盖住输出的「没有找到命令」：改成窄条 + 点一下收起浮层，"
                        + "上游提示功能保留，仅 1 处受控改动\n"
                        + "· 表单栏加「⑦ 命令拼装器」（开关拼 pkg 参数）与「⑧ 输出速览」"
                        + "（错误/警告分类 + 复制全文/最后一行）\n"
                        + "· 设置栏加手势总开关与三档灵敏度\n"
                        + "· 上游 2054 个文件逐字未改，12 处受控改动全在白名单；"
                        + "TermuxActivity 仍仅纯追加 1 行",
                12, AuroraUi.SUB, false));
        p.addView(c4, AuroraUi.lp(this, 14));

        LinearLayout c3 = AuroraUi.card(this);
        c3.addView(AuroraUi.sectionRow(this, "上游与来源"));
        c3.addView(AuroraUi.text(this,
                "https://github.com/hanxinhao000/ZeroTermux\n"
                        + "https://github.com/termux/termux-app",
                12, AuroraUi.BLUE, false));
        c3.addView(AuroraUi.space(this, 10));
        TextView share = AuroraUi.button(this, "↗ 分享环境信息", false);
        share.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                Intent i = new Intent(Intent.ACTION_SEND);
                i.setType("text/plain");
                i.putExtra(Intent.EXTRA_TEXT,
                        "极光 ZeroTermux v" + AuroraTools.AURORA_VERSION + "\n"
                                + envLines(AuroraTools.inspect(AuroraHomeActivity.this)));
                try { startActivity(Intent.createChooser(i, "分享")); }
                catch (Exception e) { toast("没有可分享的应用"); }
            }
        });
        c3.addView(share);
        p.addView(c3, AuroraUi.lp(this, 10));
    }
}
