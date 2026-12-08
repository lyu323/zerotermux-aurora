package com.termux.aurora;

import android.app.Activity;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.io.File;

/**
 * v1.0.5 新手引导（纯代码布局，零 XML 资源，不占主底栏 Tab）。
 *
 * 目标：把「双击 / 音量键 / 工具箱 / 文件浏览器」这些黑话讲成人话，
 * 并给出一键可点的替代路径。上游手势一个没删，只是不再是唯一入口。
 */
public final class AuroraGuideActivity extends Activity {

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(AuroraUi.BG);
        root.setPadding(AuroraUi.dp(this, 16), statusBar() + AuroraUi.dp(this, 14),
                AuroraUi.dp(this, 16), AuroraUi.dp(this, 12));

        LinearLayout bar = AuroraUi.row(this);
        LinearLayout titles = new LinearLayout(this);
        titles.setOrientation(LinearLayout.VERTICAL);
        titles.addView(AuroraUi.text(this, "🆕 第一次用？", 22, AuroraUi.TEXT, true));
        titles.addView(AuroraUi.text(this,
                "4 步走完就能跑代码 · 全程不用记命令", 12, AuroraUi.SUB, false));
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
        root.addView(AuroraUi.divider(this));
        root.addView(AuroraUi.space(this, 12));

        ScrollView sv = new ScrollView(this);
        sv.setFillViewport(true);
        sv.setVerticalScrollBarEnabled(false);
        LinearLayout body = new LinearLayout(this);
        body.setOrientation(LinearLayout.VERTICAL);

        // 一键新手配置（最显眼）
        LinearLayout hero = AuroraUi.card(this);
        hero.addView(AuroraUi.sectionRow(this, "⚡ 一键新手配置", "推荐先点这个"));
        hero.addView(AuroraUi.text(this,
                "自动做三件事：写入好看的终端外观 → 固定一个快的软件源 → "
                        + "复制「装常用工具」的命令。已有的自定义配置不会被覆盖。",
                12, AuroraUi.SUB, false));
        hero.addView(AuroraUi.space(this, 10));
        TextView go = AuroraUi.button(this, "⚡ 现在就配置", true);
        go.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { oneKeySetup(); }
        });
        hero.addView(go);
        body.addView(hero, AuroraUi.lp(this, 14));

        // Step 1
        body.addView(step(1, "① 先让终端「活过来」",
                "第一次打开会解压一个小型 Linux 用户态（bootstrap），耐心等到出现 ~ $ 提示符。"
                        + "没出现之前，`pkg` / `python` / `clang` 都用不了。",
                "▶ 进入完整终端", new View.OnClickListener() {
                    @Override public void onClick(View v) { openTermux(); }
                }));

        // Step 2
        body.addView(step(2, "② 换一个快的软件源",
                "默认会「逐条测速」刷一屏（你之前截图里那一长串 Testing available mirrors）。"
                        + "点下面任一个，直接写死单一镜像，之后 pkg update 就快了。",
                null, null));
        LinearLayout mirrors = AuroraUi.card(this);
        for (int i = 0; i < AuroraModules.MIRROR_NAMES.length; i += 2) {
            LinearLayout line = AuroraUi.row(this);
            for (int k = 0; k < 2 && i + k < AuroraModules.MIRROR_NAMES.length; k++) {
                final int idx = i + k;
                TextView chip = AuroraUi.chip(this, AuroraModules.MIRROR_NAMES[idx]);
                chip.setGravity(Gravity.CENTER);
                chip.setOnClickListener(new View.OnClickListener() {
                    @Override public void onClick(View v) { setMirror(idx); }
                });
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0,
                        LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
                if (k == 0) lp.rightMargin = AuroraUi.dp(this, 6);
                LineAdd(line, chip, lp);
            }
            mirrors.addView(line, AuroraUi.lp(this, 6));
        }
        body.addView(mirrors, AuroraUi.lp(this, 14));

        // Step 3
        body.addView(step(3, "③ 装常用工具",
                "clang / python / node 这些不是 App 内置的，是 Termux 里 `pkg install` 装出来的。"
                        + "你截图里 clangd 21.1.8 已经装好了 ✅ 下面这条会把常用的一套补齐。",
                "📋 复制装包命令并进终端", new View.OnClickListener() {
                    @Override public void onClick(View v) {
                        copyAndOpen("pkg install -y git python nodejs clang vim tmux htop curl wget");
                    }
                }));

        // Step 4
        body.addView(step(4, "④ 不用再记手势了",
                "以前要靠「双击 / 音量键 / 双指单击」才能开菜单和工具箱。"
                        + "现在点左上角 ☰ 打开抽屉，所有入口都在里面；原来的手势依然能用，没删。",
                "☰ 回主页打开抽屉", new View.OnClickListener() {
                    @Override public void onClick(View v) { finish(); }
                }));

        // 术语表
        LinearLayout terms = AuroraUi.card(this);
        terms.addView(AuroraUi.sectionRow(this, "📖 黑话对照", "看懂别人在说什么"));
        String[] kv = {
                "bootstrap", "第一次启动解压的迷你 Linux，所有命令都靠它",
                "pkg / apt", "Termux 里装软件的命令，等同手机上的应用商店",
                "$PREFIX", "Termux 的系统目录，相当于电脑的 /usr",
                "~ / $HOME", "你的家目录，脚本和项目放这里",
                "额外键栏", "屏幕底部那排 ESC / CTRL / ALT，可在「图形化外观」里调",
                "工具箱", "上游的快捷功能面板，现在也能从极光抽屉进",
                "X11 / VNC", "在手机上跑带窗口的 Linux 图形程序",
                "proot-distro", "在 Termux 里再跑一个完整 Linux 发行版",
                "clangd", "C/C++ 的语言服务，你截图里已装好 21.1.8",
        };
        for (int i = 0; i < kv.length; i += 2) {
            LinearLayout line = AuroraUi.row(this);
            TextView k = AuroraUi.mono(this, kv[i], 12, AuroraUi.MINT);
            k.setLayoutParams(new LinearLayout.LayoutParams(0,
                    LinearLayout.LayoutParams.WRAP_CONTENT, 0.42f));
            line.addView(k);
            TextView v = AuroraUi.text(this, kv[i + 1], 11, AuroraUi.SUB, false);
            v.setLayoutParams(new LinearLayout.LayoutParams(0,
                    LinearLayout.LayoutParams.WRAP_CONTENT, 0.58f));
            line.addView(v);
            terms.addView(line, AuroraUi.lp(this, 7));
        }
        body.addView(terms, AuroraUi.lp(this, 10));

        // 如实边界
        LinearLayout note = AuroraUi.card(this);
        note.addView(AuroraUi.sectionRow(this, "如实说明"));
        note.addView(AuroraUi.text(this,
                "本 App 不内置 CPython / Clang / Node 的二进制，也不联网下载它们。"
                        + "它们来自 Termux 官方软件源，装一次就一直在，重装 App 前请先备份 "
                        + "~/ 目录。极光层只是把入口和配置图形化，不接管、不修改用户态。",
                12, AuroraUi.SUB, false));
        body.addView(note, AuroraUi.lp(this, 10));

        sv.addView(body, new ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT));
        root.addView(sv, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f));
        setContentView(root);
    }

    private static void LineAdd(LinearLayout row, View v, LinearLayout.LayoutParams lp) {
        row.addView(v, lp);
    }

    private LinearLayout step(int n, String title, String bodyText,
                              String btn, View.OnClickListener l) {
        LinearLayout c = AuroraUi.card(this);
        TextView t = AuroraUi.text(this, title, 15, AuroraUi.TEXT, true);
        c.addView(t);
        c.addView(AuroraUi.space(this, 8));
        c.addView(AuroraUi.text(this, bodyText, 12, AuroraUi.SUB, false));
        if (btn != null && l != null) {
            c.addView(AuroraUi.space(this, 10));
            TextView b = AuroraUi.button(this, btn, n == 1);
            b.setOnClickListener(l);
            c.addView(b);
        }
        c.setLayoutParams(AuroraUi.lp(this, 14));
        return c;
    }

    private void oneKeySetup() {
        boolean look = AuroraModules.ensureDefaultLook(this);
        boolean src = AuroraModules.writeText(
                AuroraModules.sourcesFile(this),
                AuroraModules.sourcesContent(AuroraModules.MIRROR_URLS[0]));
        copy("setup", "pkg update -y && pkg install -y git python nodejs clang vim tmux htop curl wget");
        toast("外观 " + (look ? "已写入" : "已有配置，保持不动")
                + " · 源 " + (src ? "已写 sources.list" : "未写入，需先解压 bootstrap")
                + "\n装包命令已复制，进终端粘贴回车");
    }

    private void setMirror(int idx) {
        boolean ok = AuroraModules.writeText(
                AuroraModules.sourcesFile(this),
                AuroraModules.sourcesContent(AuroraModules.MIRROR_URLS[idx]));
        if (ok) {
            copy("repo", "pkg update -y && pkg upgrade -y");
            toast("已写入 " + AuroraModules.MIRROR_NAMES[idx]
                    + "\n若仍提示 no mirror group，跑 termux-change-repo");
        } else {
            copy("repo", "termux-change-repo");
            toast("还没解压 bootstrap，写不进去\n已复制 termux-change-repo");
        }
    }

    private void copyAndOpen(String cmd) {
        copy("cmd", cmd);
        toast("已复制：" + cmd + "\n粘贴回车即可运行");
        openTermux();
    }

    private void copy(String label, String s) {
        android.content.ClipboardManager cm =
                (android.content.ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
        if (cm != null) cm.setPrimaryClip(
                android.content.ClipData.newPlainText(label, s));
    }

    private void openTermux() {
        try {
            Intent i = new Intent();
            i.setComponent(new ComponentName(getPackageName(),
                    getPackageName() + ".app.TermuxActivity"));
            i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            startActivity(i);
        } catch (Throwable t) {
            toast("打不开完整终端：" + t.getClass().getSimpleName());
        }
    }

    private int statusBar() {
        int id = getResources().getIdentifier("status_bar_height", "dimen", "android");
        return id > 0 ? getResources().getDimensionPixelSize(id) : AuroraUi.dp(this, 24);
    }

    private void toast(String s) {
        Toast.makeText(this, s, Toast.LENGTH_SHORT).show();
    }
}
