package com.termux.aurora;

import android.app.Activity;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.util.ArrayList;

/**
 * 极光图形主页 —— ZeroTermux 的「增量叠加层」。
 *
 * 这个类和同包下其它两个类都是**新增文件**，不引用、不修改上游任何原有类。
 * 上游的全部界面（引导页、终端、备份恢复、容器切换、源切换、Linux 发行版…）
 * 一个都没动，点「打开原版」仍进完整 ZeroTermux。
 *
 * 设计：顶部 AppBar + 中部 4 页（切 visibility，不重建 View）+ 悬浮胶囊玻璃底栏。
 * 底栏只响应点按切页：没有长按、没有水滴透镜、没有拖拽吸附。
 */
public class AuroraHomeActivity extends Activity {

    private static final int REQ_FILE = 7103;
    private static final String[] TABS = {"总览", "命令", "扩展", "关于"};
    private static final float[] FONT_SCALES = {1.0f, 1.15f, 1.3f};

    private final Handler ui = new Handler(Looper.getMainLooper());
    private LinearLayout root;
    private LinearLayout[] pages = new LinearLayout[4];
    private TextView[] tabs = new TextView[4];
    private TextView envText;
    private TextView fileText;
    private final ArrayList<String> history = new ArrayList<String>();
    private int fontIdx = 0;
    private int current = 0;

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(AuroraUi.BG);
        root.setPadding(AuroraUi.dp(this, 16), statusBarHeight() + AuroraUi.dp(this, 14),
                AuroraUi.dp(this, 16), AuroraUi.dp(this, 12));

        root.addView(appBar());
        root.addView(AuroraUi.space(this, 14));

        FrameLayout stage = new FrameLayout(this);
        for (int i = 0; i < 4; i++) {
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
        buildShell();
        buildExtend();
        buildAbout();
        setContentView(root);
        select(0);
    }

    private int statusBarHeight() {
        int id = getResources().getIdentifier("status_bar_height", "dimen", "android");
        return id > 0 ? getResources().getDimensionPixelSize(id) : AuroraUi.dp(this, 24);
    }

    // ---------------- 顶部 ----------------
    private View appBar() {
        LinearLayout bar = new LinearLayout(this);
        bar.setOrientation(LinearLayout.HORIZONTAL);
        bar.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout titles = new LinearLayout(this);
        titles.setOrientation(LinearLayout.VERTICAL);
        titles.addView(AuroraUi.text(this, "极光 ZeroTermux", 23, AuroraUi.TEXT, true));
        TextView sub = AuroraUi.text(this,
                "v1.0.1 · 单桌面入口 · 上游功能原样保留", 12, AuroraUi.SUB, false);
        sub.setPadding(0, AuroraUi.dp(this, 3), 0, 0);
        titles.addView(sub);
        bar.addView(titles, new LinearLayout.LayoutParams(0,
                LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        TextView font = AuroraUi.chip(this, "Aa");
        font.setTextColor(AuroraUi.MINT);
        font.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                fontIdx = (fontIdx + 1) % FONT_SCALES.length;
                applyFontScale(root, FONT_SCALES[fontIdx]);
                Toast.makeText(AuroraHomeActivity.this,
                        "字号 " + (int) (FONT_SCALES[fontIdx] * 100) + "%",
                        Toast.LENGTH_SHORT).show();
            }
        });
        bar.addView(font);
        return bar;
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

    // ---------------- 底部玻璃 Dock ----------------
    private View dock() {
        LinearLayout d = new LinearLayout(this);
        d.setOrientation(LinearLayout.HORIZONTAL);
        d.setGravity(Gravity.CENTER_VERTICAL);
        d.setPadding(AuroraUi.dp(this, 8), AuroraUi.dp(this, 8),
                AuroraUi.dp(this, 8), AuroraUi.dp(this, 8));
        d.setBackgroundDrawable(AuroraUi.glass(0xE6101A2B, AuroraUi.LINE,
                AuroraUi.dp(this, 26), AuroraUi.dp(this, 1)));
        for (int i = 0; i < 4; i++) {
            final int idx = i;
            TextView t = AuroraUi.text(this, TABS[i], 13, AuroraUi.SUB, true);
            t.setGravity(Gravity.CENTER);
            t.setPadding(AuroraUi.dp(this, 6), AuroraUi.dp(this, 10),
                    AuroraUi.dp(this, 6), AuroraUi.dp(this, 10));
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
        for (int k = 0; k < 4; k++) {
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

    // ---------------- 页 1：总览 ----------------
    private void buildOverview() {
        LinearLayout p = pages[0];
        final AuroraTools.Env e = AuroraTools.inspect(this);

        LinearLayout c = AuroraUi.card(this);
        c.addView(AuroraUi.sectionRow(this, "当前状态"));
        envText = AuroraUi.text(this, envLines(e), 12, AuroraUi.TEXT, false);
        c.addView(envText);
        c.addView(AuroraUi.space(this, 10));
        TextView refresh = AuroraUi.button(this, "↻ 重新体检", false);
        refresh.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                envText.setText(envLines(AuroraTools.inspect(AuroraHomeActivity.this)));
                Toast.makeText(AuroraHomeActivity.this, "已刷新", Toast.LENGTH_SHORT).show();
            }
        });
        c.addView(refresh);
        p.addView(c, AuroraUi.lp(this, 14));

        LinearLayout c0 = AuroraUi.card(this);
        c0.addView(AuroraUi.sectionRow(this, "单桌面入口"));
        c0.addView(AuroraUi.text(this,
                "v1.0.1 起桌面只保留「极光终端」一个图标。上游引导页不再单独出现在桌面，"
                        + "但仍可从下方按钮进入，功能一个没删。",
                12, AuroraUi.SUB, false));
        p.addView(c0, AuroraUi.lp(this, 14));

        LinearLayout c2 = AuroraUi.card(this);
        c2.addView(AuroraUi.sectionRow(this, "完整 ZeroTermux"));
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

        LinearLayout c3 = AuroraUi.card(this);
        c3.addView(AuroraUi.sectionRow(this, "快捷跳转"));
        String[] labels = {"⚡ 系统 Shell", "📦 扩展与运行时", "⚖ 法律与来源"};
        final int[] targets = {1, 2, 3};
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
        return "设备    " + e.device + "\n"
                + "系统    " + e.android + "\n"
                + "ABI      " + e.abis + "\n"
                + "PREFIX  " + AuroraTools.PREFIX + "\n"
                + "用户态  " + (e.bootstrapReady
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
            Toast.makeText(this, "入口没找到，请长按桌面图标查看快捷方式",
                    Toast.LENGTH_LONG).show();
        }
    }

    // ---------------- 页 2：命令 ----------------
    private void buildShell() {
        LinearLayout p = pages[1];
        LinearLayout c = AuroraUi.card(this);
        c.addView(AuroraUi.sectionRow(this, "⚡ 系统 Shell（真执行）"));
        c.addView(AuroraUi.text(this,
                "走 /system/bin/sh，不是 ZeroTermux 的 Linux 用户态，没有 pkg / python。",
                12, AuroraUi.SUB, false));
        c.addView(AuroraUi.space(this, 10));
        final EditText input = new EditText(this);
        input.setHint("输入命令，例如  uname -a");
        input.setTextColor(AuroraUi.TEXT);
        input.setHintTextColor(AuroraUi.SUB);
        input.setBackgroundDrawable(AuroraUi.glass(AuroraUi.CARD_HI, AuroraUi.LINE,
                AuroraUi.dp(this, 12), AuroraUi.dp(this, 1)));
        input.setPadding(AuroraUi.dp(this, 12), AuroraUi.dp(this, 10),
                AuroraUi.dp(this, 12), AuroraUi.dp(this, 10));
        input.setText("uname -a; echo ---; getprop ro.product.model");
        input.setTag(Float.valueOf(14f));
        c.addView(input, AuroraUi.lp(this, 10));

        final TextView out = AuroraUi.text(this, "输出会显示在这里", 12, AuroraUi.MINT, false);
        out.setPadding(AuroraUi.dp(this, 12), AuroraUi.dp(this, 12),
                AuroraUi.dp(this, 12), AuroraUi.dp(this, 12));
        out.setBackgroundDrawable(AuroraUi.glass(0xFF08111F, AuroraUi.LINE,
                AuroraUi.dp(this, 12), AuroraUi.dp(this, 1)));
        out.setMinHeight(AuroraUi.dp(this, 180));

        TextView run = AuroraUi.button(this, "▶ 运行", true);
        run.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                final String cmd = input.getText().toString().trim();
                if (cmd.length() == 0) return;
                remember(cmd);
                out.setText("执行中…");
                new Thread(new Runnable() {
                    @Override public void run() {
                        final AuroraTools.Result r = AuroraTools.run(cmd);
                        ui.post(new Runnable() {
                            @Override public void run() {
                                out.setText((r.output == null || r.output.length() == 0
                                        ? "(无输出)" : r.output)
                                        + "\n\n退出码 " + r.exit
                                        + (r.timeout ? " · 已超时强杀" : ""));
                            }
                        });
                    }
                }).start();
            }
        });
        c.addView(run, AuroraUi.lp(this, 10));
        TextView copyOut = AuroraUi.button(this, "⧉  复制输出", false);
        copyOut.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                ClipboardManager cm = (ClipboardManager)
                        getSystemService(Context.CLIPBOARD_SERVICE);
                if (cm != null) {
                    cm.setPrimaryClip(ClipData.newPlainText("out", out.getText().toString()));
                    Toast.makeText(AuroraHomeActivity.this, "输出已复制",
                            Toast.LENGTH_SHORT).show();
                }
            }
        });
        c.addView(copyOut, AuroraUi.lp(this, 10));
        c.addView(out);
        p.addView(c, AuroraUi.lp(this, 14));

        LinearLayout c2 = AuroraUi.card(this);
        c2.addView(AuroraUi.sectionRow(this, "📋 复制到完整终端"));
        c2.addView(AuroraUi.text(this,
                "点一下复制命令并打开原版，长按输入框粘贴回车即可在完整 Linux 环境里跑。",
                12, AuroraUi.SUB, false));
        c2.addView(AuroraUi.space(this, 8));
        for (final String s : AuroraTools.COMMANDS) {
            TextView chip = AuroraUi.chip(this, s);
            chip.setTextColor(AuroraUi.TEXT);
            chip.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) { copyAndOpen(s); }
            });
            c2.addView(chip, AuroraUi.lp(this, 6));
        }
        p.addView(c2, AuroraUi.lp(this, 14));

        LinearLayout c3 = AuroraUi.card(this);
        c3.addView(AuroraUi.sectionRow(this, "🕘 最近命令"));
        c3.addView(AuroraUi.text(this,
                history.isEmpty() ? "（还没有记录）" : joinHistory(),
                12, AuroraUi.SUB, false));
        p.addView(c3, AuroraUi.lp(this, 10));
    }

    private void remember(String cmd) {
        history.remove(cmd);
        history.add(0, cmd);
        while (history.size() > 8) history.remove(history.size() - 1);
    }

    private String joinHistory() {
        StringBuilder s = new StringBuilder();
        for (int i = 0; i < history.size(); i++) s.append(i + 1).append(". ").append(history.get(i)).append('\n');
        return s.toString().trim();
    }

    private void copyAndOpen(String cmd) {
        ClipboardManager cm = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
        if (cm != null) cm.setPrimaryClip(ClipData.newPlainText("cmd", cmd));
        Toast.makeText(this, "已复制：" + cmd + "\n粘贴回车即可运行", Toast.LENGTH_SHORT).show();
        openOriginal();
    }

    // ---------------- 页 3：扩展 ----------------
    private void buildExtend() {
        LinearLayout p = pages[2];
        LinearLayout c = AuroraUi.card(this);
        c.addView(AuroraUi.sectionRow(this, "常用运行时（在完整终端里装）"));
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
        c2.addView(AuroraUi.sectionRow(this, "📂 文件速览（零权限）"));
        c2.addView(AuroraUi.text(this,
                "调系统文件选择器，只读你选中的那一个文件，显示名称、大小与前 20 行文本。",
                12, AuroraUi.SUB, false));
        c2.addView(AuroraUi.space(this, 10));
        TextView pick = AuroraUi.button(this, "选择文件查看", false);
        pick.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT);
                i.addCategory(Intent.CATEGORY_OPENABLE);
                i.setType("*/*");
                try { startActivityForResult(i, REQ_FILE); }
                catch (Exception e) { Toast.makeText(AuroraHomeActivity.this,
                        "打不开文件选择器", Toast.LENGTH_SHORT).show(); }
            }
        });
        c2.addView(pick, AuroraUi.lp(this, 10));
        fileText = AuroraUi.text(this, "还没选文件", 12, AuroraUi.MINT, false);
        fileText.setPadding(AuroraUi.dp(this, 12), AuroraUi.dp(this, 12),
                AuroraUi.dp(this, 12), AuroraUi.dp(this, 12));
        fileText.setBackgroundDrawable(AuroraUi.glass(0xFF08111F, AuroraUi.LINE,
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
        StringBuilder sb = new StringBuilder();
        try {
            InputStream in = getContentResolver().openInputStream(u);
            if (in == null) throw new IllegalStateException("空流");
            BufferedReader r = new BufferedReader(new InputStreamReader(in, "UTF-8"));
            String line;
            int n = 0, bytes = 0;
            sb.append("URI  ").append(u.toString()).append("\n\n");
            while ((line = r.readLine()) != null && n < 20 && bytes < 8192) {
                sb.append(line).append('\n');
                bytes += line.length();
                n++;
            }
            r.close();
            if (n == 0) sb.append("（二进制文件或空文件，不预览内容）");
        } catch (Exception e) {
            sb.append("读取失败：").append(e.getClass().getSimpleName());
        }
        fileText.setText(sb.toString().trim());
    }

    // ---------------- 页 4：关于 ----------------
    private void buildAbout() {
        LinearLayout p = pages[3];
        LinearLayout c = AuroraUi.card(this);
        c.addView(AuroraUi.sectionRow(this, "法律声明（GPLv3）"));
        c.addView(AuroraUi.text(this,
                "极光 ZeroTermux · 图形增量层 v1.0.1\n"
                        + "基于 hanxinhao000/ZeroTermux（GPL-3.0-only）的修改版本，修改日期 2026-12-08。\n"
                        + "本作品整体同样以 GPL-3.0-only 授权，完整源码见本仓库。\n\n"
                        + "上游例外：terminal-emulator / terminal-view 为 Apache-2.0；\n"
                        + "libcore/ojluni 为 GPLv2+Classpath；libsuperuser 为 Apache-2.0。\n"
                        + "上游 LICENSE.md 与全部子模块许可证逐字保留。",
                12, AuroraUi.TEXT, false));
        p.addView(c, AuroraUi.lp(this, 14));

        LinearLayout c2 = AuroraUi.card(this);
        c2.addView(AuroraUi.sectionRow(this, "上游改动范围"));
        c2.addView(AuroraUi.text(this,
                "上游 2065 个文件逐字未动（SHA-256 可核验）。\n"
                        + "AndroidManifest.xml 只做两件事：\n"
                        + "① 引导页的 LAUNCHER category 改为 DEFAULT，桌面只留一个图标；\n"
                        + "② 在 </application> 前追加极光首页声明。\n"
                        + "引导页类名、LEANBACK_LAUNCHER 与快捷方式全部保留。\n\n"
                        + "新增：3 个 Java 类、独立图标、主题资源、文档与 CI 工作流。",
                12, AuroraUi.SUB, false));
        p.addView(c2, AuroraUi.lp(this, 14));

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
                        "极光 ZeroTermux v1.0.1\n" + envLines(AuroraTools.inspect(AuroraHomeActivity.this)));
                try { startActivity(Intent.createChooser(i, "分享")); }
                catch (Exception e) { Toast.makeText(AuroraHomeActivity.this,
                        "没有可分享的应用", Toast.LENGTH_SHORT).show(); }
            }
        });
        c3.addView(share);
        p.addView(c3, AuroraUi.lp(this, 10));
    }
}
