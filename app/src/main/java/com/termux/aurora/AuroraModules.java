package com.termux.aurora;

import android.content.Context;
import android.content.SharedPreferences;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStreamReader;
import java.io.BufferedReader;
import java.nio.charset.Charset;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * v1.0.3 模块中心数据层。
 *
 * 全部是新增代码：只往 ZeroTermux 自己的 home/.termux 与 usr/etc/apt 下写标准配置，
 * 不调用、不修改、不删除上游任何类或功能。写的是上游 TermuxPropertyConstants 里
 * 真实存在的键，因此「终端外观 / 配色 / 源」点应用后重进原版终端即生效。
 */
public final class AuroraModules {

    public static final String UPSTREAM_VERSION = "0.118.3.64";
    static final String AURORA_VERSION = "1.0.7";

    private AuroraModules() {}

    // ---------------- 路径 ----------------
    public static File filesDir(Context c) { return c.getFilesDir(); }

    public static File termuxHomeDir(Context c) {
        return new File(filesDir(c), "home/.termux");
    }

    public static File propsFile(Context c) {
        return new File(termuxHomeDir(c), "termux.properties");
    }

    public static File colorsFile(Context c) {
        return new File(termuxHomeDir(c), "colors.properties");
    }

    public static File aptDir(Context c) {
        return new File(filesDir(c), "usr/etc/apt");
    }

    public static File sourcesFile(Context c) {
        return new File(aptDir(c), "sources.list");
    }

    public static File scriptsDir(Context c) {
        return new File(filesDir(c), "home/aurora-scripts");
    }

    public static boolean bootstrapReady(Context c) {
        return new File(filesDir(c), "usr/bin/sh").exists()
                || new File(filesDir(c), "usr/bin/bash").exists();
    }

    // ---------------- 通用读写 ----------------
    public static boolean ensureDir(File d) {
        try { return d.exists() || d.mkdirs(); } catch (Throwable t) { return false; }
    }

    public static boolean writeText(File f, String content) {
        try {
            if (!ensureDir(f.getParentFile())) return false;
            FileOutputStream o = new FileOutputStream(f, false);
            o.write(content.getBytes(Charset.forName("UTF-8")));
            o.flush();
            o.close();
            return true;
        } catch (Throwable t) { return false; }
    }

    public static String readText(File f, int maxBytes) {
        if (f == null || !f.isFile()) return null;
        try {
            FileInputStream in = new FileInputStream(f);
            byte[] buf = new byte[(int) Math.min(f.length(), maxBytes)];
            int n = in.read(buf);
            in.close();
            if (n <= 0) return "";
            return new String(buf, 0, n, Charset.forName("UTF-8"));
        } catch (Throwable t) { return null; }
    }

    public static String summarize(File f) {
        if (f == null || !f.isFile()) return "不存在";
        long n = f.length();
        return n + " B · " + new java.text.SimpleDateFormat("MM-dd HH:mm",
                java.util.Locale.CHINA).format(new java.util.Date(f.lastModified()));
    }

    // ---------------- ① 终端外观预设 ----------------
    // 键名逐字取自上游 TermuxPropertyConstants.java，不编造。
    public static final String[] LOOK_NAMES = {
            "极光（推荐）", "紧凑省空间", "大屏易读", "恢复上游默认",
    };
    public static final String[] LOOK_DESC = {
            "内边距 8/6 · 竖条光标 · 300 行回滚 · 单行精简额外键 · 纯黑底",
            "内边距 2/2 · 隐藏额外键栏 · 工具栏压到 0.8 · 500 行回滚",
            "内边距 12/10 · 两行额外键 · 光标不闪 · 600 行回滚",
            "写入空配置，等同上游全新安装的默认显示",
    };

    private static final String BASE_PROPS =
            "# 极光 ZeroTermux v1.0.7 生成 · 键名来自上游 TermuxPropertyConstants\n"
            + "# 修改后重进「进入完整终端」即可生效，上游功能一个未删\n\n";

    public static String lookProps(int idx) {
        // switch default 已覆盖任意越界 idx，不会抛异常
        String p;
        switch (idx) {
            case 1:
                p = "use-black-ui = true\n"
                        + "terminal-margin-horizontal = 2\n"
                        + "terminal-margin-vertical = 2\n"
                        + "terminal-cursor-style = bar\n"
                        + "terminal-transcript-rows = 500\n"
                        + "terminal-toolbar-height = 0.8\n"
                        + "extra-keys = []\n"
                        + "hide-soft-keyboard-on-startup = false\n"
                        + "bell-character = ignore\n";
                break;
            case 2:
                p = "use-black-ui = true\n"
                        + "terminal-margin-horizontal = 12\n"
                        + "terminal-margin-vertical = 10\n"
                        + "terminal-cursor-style = block\n"
                        + "terminal-cursor-blink-rate = 0\n"
                        + "terminal-transcript-rows = 600\n"
                        + "terminal-toolbar-height = 1.1\n"
                        + "extra-keys = [['ESC','TAB','CTRL','ALT','-','/','UP','DOWN','LEFT','RIGHT'],['INS','END','PGUP','PGDN','HOME','|','&','~','$','BACKSLASH']]\n"
                        + "extra-keys-text-all-caps = false\n"
                        + "hide-soft-keyboard-on-startup = false\n"
                        + "bell-character = ignore\n";
                break;
            case 3:
                p = "# 已恢复上游默认（空配置）\n";
                break;
            default:
                p = "use-black-ui = true\n"
                        + "terminal-margin-horizontal = 8\n"
                        + "terminal-margin-vertical = 6\n"
                        + "terminal-cursor-style = bar\n"
                        + "terminal-cursor-blink-rate = 500\n"
                        + "terminal-transcript-rows = 300\n"
                        + "terminal-toolbar-height = 1.0\n"
                        + "extra-keys = [['ESC','TAB','CTRL','ALT','UP','DOWN','LEFT','RIGHT']]\n"
                        + "extra-keys-style = default\n"
                        + "extra-keys-text-all-caps = false\n"
                        + "hide-soft-keyboard-on-startup = false\n"
                        + "bell-character = ignore\n"
                        + "disable-terminal-session-change-toast = false\n";
        }
        return BASE_PROPS + p;
    }

    // ---------------- ② 配色预设 ----------------
    public static final String[] COLOR_NAMES = {
            "极光薄荷", "纯黑高对比", "护眼暖灰", "深海蓝",
    };

    /** colors.properties：上游按 color0..color15 + background/foreground/cursor 读取。
     *
     * v1.0.7 修复：旧版每套配色只有 17 段，却按 3+16=19 段取，点第 3/4 套时
     * 抛 ArrayIndexOutOfBoundsException(length=17, index=17)。现在每套固定 19 段，
     * 且对 idx / 段数 / hex 合法性全部做防御，任何异常输入都不会再崩。
     */
    public static String colorsProps(int idx) {
        final int safe = (idx < 0 || idx >= COLOR_NAMES.length) ? 0 : idx;
        // 每段 19 个字段：background | foreground | cursor | color0..color15
        String[] palettes = {
                // 极光薄荷
                "040B16|EAF2FF|7CF0D0|1B2A44|7CF0D0|5B8CFF|9D7BFF|EAF2FF|92A6C2|FF8E9B|8CE8B4|FFC98A|7AA8FF|9D7BFF|7CF0D0|FFFFFF|5B8CFF|9D7BFF|7CF0D0",
                // 纯黑高对比
                "000000|FFFFFF|FFFFFF|000000|FF5555|55FF55|FFFF55|5555FF|FF55FF|55FFFF|FFFFFF|888888|FF8E9B|8CE8B4|FFC98A|7AA8FF|55FF55|FFFF55|FF5555",
                // 护眼暖灰
                "1C1A18|E8DFCF|C8B89A|3A352E|C86E6E|8FAE7A|D9B86A|7A94B8|B08AB8|78AFB0|D9CBB3|6B6357|D98C8C|9EC48A|E4C77D|8FA8CC|C86E6E|D9B86A|C8B89A",
                // 深海蓝
                "061426|DCEBFF|59D8FF|102840|2E5C8A|4F8FD8|6AD0E0|9FC4E8|6E90B4|FF7A8A|72D6A0|FFD08A|6AA8FF|B18CFF|59D8FF|FFFFFF|4F8FD8|6AD0E0|59D8FF",
        };
        String v = palettes[safe < palettes.length ? safe : 0];
        String[] a = v.split("\\|", -1);
        // 防御：任何一段少了字段，都用安全默认补齐，绝不越界
        String[] f = new String[19];
        for (int i = 0; i < 19; i++) {
            String c = (i < a.length) ? a[i].trim() : "EAF2FF";
            if (!c.matches("[0-9A-Fa-f]{6}")) c = "EAF2FF";
            f[i] = c;
        }
        StringBuilder s = new StringBuilder();
        s.append("# 极光 ZeroTermux v1.0.7 配色 · ").append(COLOR_NAMES[safe]).append('\n');
        s.append("# 重进完整终端生效；上游配色加载逻辑原样保留\n\n");
        s.append("background = #").append(f[0]).append('\n');
        s.append("foreground = #").append(f[1]).append('\n');
        s.append("cursor     = #").append(f[2]).append('\n');
        for (int i = 0; i < 16; i++) {
            s.append("color").append(i).append(" = #").append(f[3 + i]).append('\n');
        }
        return s.toString();
    }

    // ---------------- ③ 软件源 ----------------
    public static final String[] MIRROR_NAMES = {
            "清华 TUNA", "中科大 USTC", "北京外国语 BFSU", "官方 packages.termux.dev",
    };
    public static final String[] MIRROR_URLS = {
            "https://mirrors.tuna.tsinghua.edu.cn/termux/apt/termux-main",
            "https://mirrors.ustc.edu.cn/termux/apt/termux-main",
            "https://mirrors.bfsu.edu.cn/termux/apt/termux-main",
            "https://packages.termux.dev/apt/termux-main",
    };

    /** 直接写死主源，解决图105「No mirror or mirror group selected」逐条测速刷屏。 */
    public static String sourcesContent(String url) {
        return "# 极光 ZeroTermux v1.0.7 写入 · 固定单一镜像\n"
                + "# 若上游 termux-tools 改用 mirror 机制，可在完整终端跑 termux-change-repo\n"
                + "deb " + url + " stable main\n";
    }

    // ---------------- ④ 插件速装（v1.0.4：16 → 32，按分组） ----------------
    public static final String[] PLUGIN_GROUPS = {
            "基础与仓库", "语言运行时", "服务与网络", "图形与桌面", "效率工具",
    };
    public static final String[] PLUGIN_NAMES = {
            // 基础与仓库
            "Termux:API 桥接", "X11 图形仓库", "Root 仓库", "换源工具", "基础工具集",
            "apt 索引更新", "SSH 服务端", "Git",
            // 语言运行时
            "Python", "Node.js", "Go", "Rust", "Clang / C/C++", "OpenJDK 17", "PHP", "Ruby",
            // 服务与网络
            "Nginx", "MariaDB", "PostgreSQL", "Redis", "FFmpeg", "curl / wget", "OpenSSH 客户端", "frp 客户端",
            // 图形与桌面
            "proot-distro 容器", "X11 基础库", "TigerVNC", "Fluxbox 窗口管理器",
            // 效率工具
            "Vim", "Tmux", "Htop", "ripgrep / fd",
    };
    public static final String[] PLUGIN_CMDS = {
            "pkg install termux-api", "pkg install x11-repo", "pkg install root-repo",
            "pkg install termux-tools", "pkg install coreutils findutils grep sed gawk",
            "pkg update -y && pkg upgrade -y", "pkg install openssh", "pkg install git",
            "pkg install python", "pkg install nodejs", "pkg install golang", "pkg install rust",
            "pkg install clang", "pkg install openjdk-17", "pkg install php", "pkg install ruby",
            "pkg install nginx", "pkg install mariadb", "pkg install postgresql", "pkg install redis",
            "pkg install ffmpeg", "pkg install curl wget", "pkg install openssh", "pkg install frp",
            "pkg install proot-distro", "pkg install x11-repo && pkg install libx11",
            "pkg install tigervnc", "pkg install fluxbox",
            "pkg install vim", "pkg install tmux", "pkg install htop", "pkg install ripgrep fd",
    };
    /** 每组起始下标，用于 UI 分组渲染。 */
    public static final int[] PLUGIN_GROUP_START = {0, 8, 16, 24, 28};

    // ---------------- ⑤ 脚本库（v1.0.4：6 → 10） ----------------
    public static final String[] SCRIPT_NAMES = {
            "换源后更新", "完整环境体检", "SSH 自启", "安装常用工具", "清理缓存",
            "查看网络", "Python 环境", "Node 环境", "启动 Nginx", "备份已装包",
    };
    public static final String[] SCRIPT_BODIES = {
            "#!/data/data/com.termux/files/usr/bin/sh\n"
                    + "echo '== 更新索引 =='\n"
                    + "pkg update -y && pkg upgrade -y\n"
                    + "echo '完成'\n",
            "#!/data/data/com.termux/files/usr/bin/sh\n"
                    + "echo '== 设备 =='; uname -a\n"
                    + "echo '== 用户态 =='; ls -l $PREFIX/bin/sh\n"
                    + "echo '== 源 =='; cat $PREFIX/etc/apt/sources.list 2>/dev/null\n"
                    + "echo '== 磁盘 =='; df -h $PREFIX\n"
                    + "echo '== 已装包 =='; pkg list-installed | head -30\n",
            "#!/data/data/com.termux/files/usr/bin/sh\n"
                    + "echo '== SSH =='\n"
                    + "pkg install -y openssh\n"
                    + "passwd\n"
                    + "sshd\n"
                    + "echo 'sshd 已启动，端口 8022'\n",
            "#!/data/data/com.termux/files/usr/bin/sh\n"
                    + "pkg install -y git python nodejs clang vim tmux htop curl wget\n"
                    + "echo '常用工具装完'\n",
            "#!/data/data/com.termux/files/usr/bin/sh\n"
                    + "apt clean\n"
                    + "rm -rf $PREFIX/var/cache/apt/archives/*\n"
                    + "echo '缓存已清'\n",
            "#!/data/data/com.termux/files/usr/bin/sh\n"
                    + "echo '== 地址 =='; ip addr 2>/dev/null || ifconfig\n"
                    + "echo '== 路由 =='; ip route 2>/dev/null || route\n"
                    + "echo '== 连通 =='; ping -c 3 223.5.5.5\n",
            "#!/data/data/com.termux/files/usr/bin/sh\n"
                    + "pkg install -y python\n"
                    + "python -m ensurepip --upgrade 2>/dev/null || true\n"
                    + "pip install --upgrade pip\n"
                    + "python --version\n",
            "#!/data/data/com.termux/files/usr/bin/sh\n"
                    + "pkg install -y nodejs\n"
                    + "node --version && npm --version\n",
            "#!/data/data/com.termux/files/usr/bin/sh\n"
                    + "pkg install -y nginx\n"
                    + "nginx\n"
                    + "echo 'nginx 已启动 :8080'\n",
            "#!/data/data/com.termux/files/usr/bin/sh\n"
                    + "pkg list-installed > ~/packages-backup.txt\n"
                    + "echo '已备份到 ~/packages-backup.txt'\n"
                    + "wc -l ~/packages-backup.txt\n",
    };

    public static String saveScript(Context c, int idx) {
        // v1.0.7：外部若传越界下标，安全回退到第 0 段，不再抛异常
        int safe = (idx < 0 || idx >= SCRIPT_NAMES.length
                || idx >= SCRIPT_BODIES.length) ? 0 : idx;
        File d = scriptsDir(c);
        if (!ensureDir(d)) return null;
        String name = new String(SCRIPT_NAMES[safe]).replaceAll("[^A-Za-z0-9_\\u4e00-\\u9fa5]", "_");
        File f = new File(d, "aurora_" + name + ".sh");
        if (!writeText(f, SCRIPT_BODIES[safe])) return null;
        try { f.setExecutable(true, false); } catch (Throwable ignored) {}
        return f.getAbsolutePath();
    }

    // ---------------- ⑤b 首次自动美化（v1.0.4） ----------------
    private static final String KEY_AUTO_LOOK = "auto_look_done";

    /** 只在 termux.properties 不存在时写一次推荐外观，绝不覆盖用户自己的配置。 */
    public static boolean ensureDefaultLook(Context c) {
        SharedPreferences p = c.getSharedPreferences(PREF, Context.MODE_PRIVATE);
        if (p.getBoolean(KEY_AUTO_LOOK, false)) return false;
        File f = propsFile(c);
        if (f.isFile()) { p.edit().putBoolean(KEY_AUTO_LOOK, true).apply(); return false; }
        boolean ok = writeText(f, lookProps(0));
        if (ok) p.edit().putBoolean(KEY_AUTO_LOOK, true).apply();
        return ok;
    }

    // ---------------- ⑥ 自定义命令（持久化） ----------------
    private static final String PREF = "aurora_modules";
    private static final String KEY_CMDS = "custom_cmds";
    private static final String SEP = "\u0002";

    public static ArrayList<String> customCommands(Context c) {
        SharedPreferences p = c.getSharedPreferences(PREF, Context.MODE_PRIVATE);
        String raw = p.getString(KEY_CMDS, "");
        ArrayList<String> out = new ArrayList<String>();
        if (raw.length() == 0) {
            out.add("pkg list-installed | head -20");
            out.add("df -h $PREFIX");
            out.add("python --version");
            return out;
        }
        for (String s : raw.split(SEP)) if (s.trim().length() > 0) out.add(s);
        return out;
    }

    public static void saveCustom(Context c, ArrayList<String> list) {
        StringBuilder s = new StringBuilder();
        for (int i = 0; i < list.size(); i++) {
            if (i > 0) s.append(SEP);
            s.append(list.get(i));
        }
        c.getSharedPreferences(PREF, Context.MODE_PRIVATE)
                .edit().putString(KEY_CMDS, s.toString()).apply();
    }

    // ---------------- ⑦ 环境自检 ----------------
    public static final class Check {
        public final String name;
        public final boolean ok;
        public final String detail;
        Check(String n, boolean o, String d) { name = n; ok = o; detail = d; }
    }

    public static ArrayList<Check> inspect(Context c) {
        ArrayList<Check> r = new ArrayList<Check>();
        File usr = new File(filesDir(c), "usr");
        r.add(new Check("Bootstrap 用户态", bootstrapReady(c),
                usr.exists() ? usr.getAbsolutePath() : "未解压，进一次原版终端"));
        r.add(new Check("termux.properties", propsFile(c).isFile(),
                summarize(propsFile(c))));
        r.add(new Check("colors.properties", colorsFile(c).isFile(),
                summarize(colorsFile(c))));
        r.add(new Check("apt 源配置", sourcesFile(c).isFile(),
                sourcesFile(c).isFile()
                        ? "已写入 sources.list（新版 termux-tools 可能仍需 termux-change-repo）"
                        : "未写入 · 选一个镜像即可"));
        r.add(new Check("脚本目录", scriptsDir(c).isDirectory(),
                scriptsDir(c).isDirectory() ? scriptsDir(c).getAbsolutePath() : "尚未生成"));
        File home = new File(filesDir(c), "home");
        r.add(new Check("HOME 目录", home.isDirectory(),
                home.isDirectory() ? home.getAbsolutePath() : "未创建"));
        return r;
    }

    public static String exportConfig(Context c) {
        StringBuilder s = new StringBuilder();
        s.append("极光 ZeroTermux v").append(AURORA_VERSION)
                .append(" · 上游基线 ").append(UPSTREAM_VERSION).append("\n\n");
        s.append("--- termux.properties ---\n");
        String a = readText(propsFile(c), 8192);
        s.append(a == null ? "(无)\n" : a).append('\n');
        s.append("--- colors.properties ---\n");
        String b = readText(colorsFile(c), 8192);
        s.append(b == null ? "(无)\n" : b).append('\n');
        s.append("--- sources.list ---\n");
        String d = readText(sourcesFile(c), 4096);
        s.append(d == null ? "(无)\n" : d);
        return s.toString();
    }
}
