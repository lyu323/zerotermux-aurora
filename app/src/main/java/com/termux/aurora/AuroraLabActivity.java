package com.termux.aurora;

import android.app.Activity;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.io.File;

/**
 * v1.0.5 代码实验室：图形化「写一段代码 → 在完整终端里跑」。
 *
 * 如实边界：不内置 clang / CPython / Node 二进制，只把源码写到 home 目录，
 * 生成对应运行命令并拉起原版 Termux。运行时是否已装，按 $PREFIX/bin 实际探测。
 */
public final class AuroraLabActivity extends Activity {

    private static final String[] LANGS = {"C", "Python", "Node.js", "Shell"};
    private static final String[] EXTS = {"c", "py", "js", "sh"};
    private static final String[] BIN = {"clang", "python", "node", "sh"};
    private static final String[] SAMPLES = {
            "#include <stdio.h>\n"
                    + "int main(void) {\n"
                    + "    printf(\"Hello from clang on Aurora!\\n\");\n"
                    + "    return 0;\n"
                    + "}\n",
            "print('Hello from Python on Aurora!')\n"
                    + "for i in range(3):\n"
                    + "    print('  loop', i)\n",
            "console.log('Hello from Node on Aurora!');\n"
                    + "[1, 2, 3].forEach(n => console.log('  n =', n));\n",
            "#!/data/data/com.termux/files/usr/bin/sh\n"
                    + "echo 'Hello from Shell on Aurora!'\n"
                    + "uname -a\n",
    };

    private int lang = 0;
    private EditText editor;
    private TextView status;
    private final TextView[] langChips = new TextView[LANGS.length];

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
        titles.addView(AuroraUi.text(this, "🧪 代码实验室", 22, AuroraUi.TEXT, true));
        titles.addView(AuroraUi.text(this,
                "写完一点就跑 · 真编译、真执行", 12, AuroraUi.SUB, false));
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

        ScrollView sv = new ScrollView(this);
        sv.setFillViewport(true);
        sv.setVerticalScrollBarEnabled(false);
        LinearLayout body = new LinearLayout(this);
        body.setOrientation(LinearLayout.VERTICAL);

        // 运行时探测
        LinearLayout c0 = AuroraUi.card(this);
        c0.addView(AuroraUi.sectionRow(this, "◈ 本机运行时", "按 $PREFIX/bin 实探"));
        status = AuroraUi.mono(this, detectText(), 11, AuroraUi.TEXT);
        status.setPadding(AuroraUi.dp(this, 12), AuroraUi.dp(this, 12),
                AuroraUi.dp(this, 12), AuroraUi.dp(this, 12));
        status.setBackgroundDrawable(AuroraUi.glass(AuroraUi.TERM_BG, AuroraUi.LINE,
                AuroraUi.dp(this, 12), AuroraUi.dp(this, 1)));
        c0.addView(status, AuroraUi.lp(this, 8));
        LinearLayout r0 = AuroraUi.row(this);
        TextView refresh = AuroraUi.button(this, "↻ 重新探测", false);
        TextView pkgBtn = AuroraUi.button(this, "📋 复制已装包命令", false);
        r0.addView(refresh, cell()); r0.addView(pkgBtn, cell());
        refresh.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                status.setText(detectText()); toast("已刷新");
            }
        });
        pkgBtn.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                copy("pkg", "pkg list-installed | head -40");
                toast("已复制，进完整终端粘贴回车");
            }
        });
        c0.addView(r0);
        body.addView(c0, AuroraUi.lp(this, 14));

        // 语言切换
        LinearLayout c1 = AuroraUi.card(this);
        c1.addView(AuroraUi.sectionRow(this, "◈ 选语言", "示例自动载入"));
        LinearLayout chips = AuroraUi.row(this);
        for (int i = 0; i < LANGS.length; i++) {
            final int idx = i;
            TextView chip = AuroraUi.chip(this, LANGS[i], i == lang);
            chip.setGravity(Gravity.CENTER);
            chip.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) {
                    lang = idx;
                    editor.setText(SAMPLES[idx]);
                    for (int k = 0; k < langChips.length; k++) {
                        langChips[k].setTextColor(k == idx ? AuroraUi.MINT : AuroraUi.SUB);
                        langChips[k].setBackgroundDrawable(k == idx
                                ? AuroraUi.glass(0xFF16342F, AuroraUi.MINT,
                                        AuroraUi.dp(AuroraLabActivity.this, 11),
                                        AuroraUi.dp(AuroraLabActivity.this, 1))
                                : AuroraUi.glass(AuroraUi.CARD_HI, AuroraUi.LINE,
                                        AuroraUi.dp(AuroraLabActivity.this, 11),
                                        AuroraUi.dp(AuroraLabActivity.this, 1)));
                    }
                    toast("已切到 " + LANGS[idx]);
                }
            });
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0,
                    LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
            lp.rightMargin = AuroraUi.dp(this, 4);
            chips.addView(chip, lp);
            langChips[i] = chip;
        }
        c1.addView(chips, AuroraUi.lp(this, 8));
        body.addView(c1, AuroraUi.lp(this, 14));

        // 编辑器
        LinearLayout c2 = AuroraUi.card(this);
        c2.addView(AuroraUi.sectionRow(this, "◈ 源码", "可随便改"));
        editor = new EditText(this);
        editor.setText(SAMPLES[0]);
        editor.setTextColor(AuroraUi.TEXT);
        editor.setHintTextColor(AuroraUi.SUB);
        editor.setTypeface(android.graphics.Typeface.MONOSPACE);
        editor.setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, 12f);
        editor.setGravity(Gravity.TOP);
        editor.setMinLines(9);
        editor.setMaxLines(18);
        editor.setHorizontallyScrolling(true);
        editor.setBackgroundDrawable(AuroraUi.glass(AuroraUi.TERM_BG, AuroraUi.LINE,
                AuroraUi.dp(this, 12), AuroraUi.dp(this, 1)));
        editor.setPadding(AuroraUi.dp(this, 12), AuroraUi.dp(this, 12),
                AuroraUi.dp(this, 12), AuroraUi.dp(this, 12));
        c2.addView(editor, AuroraUi.lp(this, 8));
        LinearLayout r2 = AuroraUi.row(this);
        TextView sample = AuroraUi.button(this, "↺ 重载示例", false);
        TextView wipe = AuroraUi.button(this, "🗑 清空", false);
        r2.addView(sample, cell()); r2.addView(wipe, cell());
        sample.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { editor.setText(SAMPLES[lang]); }
        });
        wipe.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { editor.setText(""); }
        });
        c2.addView(r2);
        body.addView(c2, AuroraUi.lp(this, 14));

        // 运行
        LinearLayout c3 = AuroraUi.card(this);
        c3.addView(AuroraUi.sectionRow(this, "◈ 运行", "写到 ~/aurora-lab/"));
        LinearLayout r3 = AuroraUi.row(this);
        TextView run = AuroraUi.button(this, "▶ 生成并运行", true);
        TextView only = AuroraUi.button(this, "📋 只复制命令", false);
        TextView peek = AuroraUi.button(this, "👁 看脚本", false);
        r3.addView(run, cell()); r3.addView(only, cell()); r3.addView(peek, cell());
        run.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                String cmd = buildAndSave();
                if (cmd == null) { toast("保存失败"); return; }
                copy("run", cmd);
                toast("已写入 " + scriptName() + "\n命令已复制");
                openTermux();
            }
        });
        only.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                String cmd = buildAndSave();
                if (cmd != null) { copy("run", cmd); toast("已复制：" + cmd); }
            }
        });
        peek.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                File f = scriptFile();
                String s = AuroraModules.readText(f, 8192);
                status.setText("--- " + scriptName() + " ---\n"
                        + (s == null ? "（还没生成，点一次「生成并运行」）" : s));
            }
        });
        c3.addView(r3, AuroraUi.lp(this, 8));
        c3.addView(AuroraUi.text(this,
                "C 会先 clang 编译再执行；Python / Node / Shell 直接解释运行。"
                        + "命令在完整 ZeroTermux 里跑，本页只负责写文件和复制命令。",
                11, AuroraUi.SUB, false));
        body.addView(c3, AuroraUi.lp(this, 14));

        // 边界
        LinearLayout c4 = AuroraUi.card(this);
        c4.addView(AuroraUi.sectionRow(this, "如实说明"));
        c4.addView(AuroraUi.text(this,
                "不内置编译器/解释器、不下载二进制、不提权。探测显示 ✗ 时，"
                        + "请在完整终端跑 pkg install clang / python / nodejs（新手引导第 ③ 步有一键命令）。"
                        + "你截图里 clangd 21.1.8 已装好，C 现在就能跑。",
                12, AuroraUi.SUB, false));
        body.addView(c4, AuroraUi.lp(this, 10));

        sv.addView(body, new ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT));
        root.addView(sv, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f));
        setContentView(root);
    }

    private File labDir() { return new File(getFilesDir(), "home/aurora-lab"); }

    private File scriptFile() {
        return new File(labDir(), "main." + EXTS[lang]);
    }

    private String scriptName() { return "main." + EXTS[lang]; }

    private String buildAndSave() {
        String code = editor.getText().toString();
        File f = scriptFile();
        if (!AuroraModules.writeText(f, code)) return null;
        String p = "~/aurora-lab/" + scriptName();
        switch (lang) {
            case 0: return "clang " + p + " -o ~/aurora-lab/main && ~/aurora-lab/main";
            case 1: return "python " + p;
            case 2: return "node " + p;
            default: return "sh " + p;
        }
    }

    private String detectText() {
        File bin = new File(getFilesDir(), "usr/bin");
        StringBuilder s = new StringBuilder();
        for (int i = 0; i < BIN.length; i++) {
            File f = new File(bin, BIN[i]);
            s.append(f.isFile() ? "✓  " : "✗  ")
                    .append(LANGS[i]).append("  ").append(BIN[i]).append('\n');
        }
        s.append("\nbootstrap ").append(AuroraModules.bootstrapReady(this) ? "✓ 已解压" : "✗ 未解压")
                .append("\n目录  ").append(bin.getAbsolutePath());
        return s.toString();
    }

    private LinearLayout.LayoutParams cell() {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0,
                LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        lp.rightMargin = AuroraUi.dp(this, 4);
        return lp;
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
        } catch (Throwable t) { toast("打不开：" + t.getClass().getSimpleName()); }
    }

    private int statusBar() {
        int id = getResources().getIdentifier("status_bar_height", "dimen", "android");
        return id > 0 ? getResources().getDimensionPixelSize(id) : AuroraUi.dp(this, 24);
    }

    private void toast(String s) { Toast.makeText(this, s, Toast.LENGTH_SHORT).show(); }
}
