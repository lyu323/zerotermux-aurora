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
    static final String AURORA_VERSION = "1.2.0";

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
            "基础与仓库", "语言运行时", "更多语言", "服务与网络",
            "网络诊断", "图形与桌面", "效率工具", "文档与效率",
    };
        public static final String[] PLUGIN_NAMES = {
            // 0 基础与仓库
            "Termux:API 桥接", "X11 图形仓库", "Root 仓库", "换源工具",
            "基础工具集", "apt 索引更新", "BusyBox",
            // 7 语言运行时
            "Python", "Python 包管理", "NumPy", "Node.js", "Node.js LTS",
            "Go", "Rust", "Clang / C/C++", "OpenJDK 17", "Lua",
            // 17 更多语言
            "PHP", "Ruby", "Perl", "Kotlin", "Dart", "Make / CMake", "编译工具链",
            // 24 服务与网络
            "Nginx", "MariaDB", "PostgreSQL", "Redis", "SSH 服务端", "SQLite", "frp 客户端",
            // 31 网络诊断
            "curl / wget", "Nmap", "DNS 工具", "netcat", "Socat", "inetutils", "IP 路由工具",
            // 38 图形与桌面
            "proot-distro 容器", "X11 基础库", "TigerVNC", "Fluxbox",
            "Termux:X11", "FFmpeg", "ImageMagick",
            // 45 效率工具
            "Vim", "Neovim", "Tmux", "Htop", "ripgrep / fd", "jq / fzf", "tree / bat",
            // 52 文档与效率
            "ncdu", "less / man", "zip / unzip / tar", "strace / file",
    };
        public static final String[] PLUGIN_CMDS = {
            // 0
            "pkg install termux-api", "pkg install x11-repo", "pkg install root-repo",
            "pkg install termux-tools", "pkg install coreutils findutils grep sed gawk",
            "pkg update -y && pkg upgrade -y", "pkg install busybox",
            // 7
            "pkg install python", "pkg install python-pip", "pkg install python-numpy",
            "pkg install nodejs", "pkg install nodejs-lts", "pkg install golang",
            "pkg install rust", "pkg install clang", "pkg install openjdk-17",
            "pkg install lua",
            // 17
            "pkg install php", "pkg install ruby", "pkg install perl",
            "pkg install kotlin", "pkg install dart", "pkg install make cmake ninja",
            "pkg install binutils",
            // 24
            "pkg install nginx", "pkg install mariadb", "pkg install postgresql",
            "pkg install redis", "pkg install openssh", "pkg install sqlite",
            "pkg install frp",
            // 31
            "pkg install curl wget", "pkg install nmap", "pkg install dnsutils",
            "pkg install netcat-openbsd", "pkg install socat", "pkg install inetutils",
            "pkg install iproute2",
            // 38
            "pkg install proot-distro", "pkg install x11-repo && pkg install libx11",
            "pkg install tigervnc", "pkg install fluxbox", "pkg install termux-x11-nightly",
            "pkg install ffmpeg", "pkg install imagemagick",
            // 45
            "pkg install vim", "pkg install neovim", "pkg install tmux", "pkg install htop",
            "pkg install ripgrep fd", "pkg install jq fzf", "pkg install tree bat",
            // 52
            "pkg install ncdu", "pkg install less man", "pkg install zip unzip tar",
            "pkg install strace file",
    };
    /** 每组起始下标，用于 UI 分组渲染。 */
    public static final int[] PLUGIN_GROUP_START = {0, 7, 17, 24, 31, 38, 45, 52};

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
                    + "echo '== Python 环境（v1.0.9 修复）=='\n"
                    + "pkg install -y python python-pip\n"
                    + "python --version\n"
                    + "python -m pip --version\n"
                    + "echo 'Termux 的 pip 由 python-pip 包提供，禁止自升级；"
                    + "不要再跑 pip install --upgrade pip'\n",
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

    /** v1.0.9：纯 ASCII 文件名，避免中文在窄屏折行看起来像命令被截断（图117）。 */
    public static final String[] SCRIPT_FILES = {
            "update", "env", "ssh", "devtools", "clean",
            "network", "python", "node", "nginx", "packages",
    };

    public static String saveScript(Context c, int idx) {
        // v1.0.7：外部若传越界下标，安全回退到第 0 段，不再抛异常
        int safe = (idx < 0 || idx >= SCRIPT_NAMES.length
                || idx >= SCRIPT_BODIES.length) ? 0 : idx;
        File d = scriptsDir(c);
        if (!ensureDir(d)) return null;
        int fi = safe < SCRIPT_FILES.length ? safe : 0;
        String name = String.format(java.util.Locale.US, "%02d_%s", fi, SCRIPT_FILES[fi]);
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

    // ---------------- ④b v1.0.9：组合安装 + 图形化读已装包 ----------------
    public static final String[] COMBO_NAMES = {
            "基础开发", "Web 后端", "数据科学", "网络工具",
    };
    public static final String[] COMBO_CMDS = {
            "pkg install -y git python nodejs clang vim tmux curl wget",
            "pkg install -y python nodejs nginx redis sqlite git",
            "pkg install -y python python-pip python-numpy jq",
            "pkg install -y curl wget nmap dnsutils netcat-openbsd iproute2",
    };

    /**
     * v1.0.9：不敲命令也能看已装包。用系统 sh 调用户态 dpkg-query，
     * 结果只是本地文本，不联网、不读隐私、不写外部存储。
     * 返回 null 表示 bootstrap 未解压或读取失败。
     */
    public static String installedPackages(Context c) {
        File q = new File(filesDir(c), "usr/bin/dpkg-query");
        if (!q.isFile()) return null;
        try {
            String cmd = q.getAbsolutePath()
                    + " -W -f='${binary:Package}\\n' 2>/dev/null | sort";
            AuroraTools.Result r = AuroraTools.run(cmd, 8, null, null);
            if (r == null || r.output == null || r.output.trim().length() == 0)
                return null;
            return r.output;
        } catch (Throwable t) {
            return null;
        }
    }

    // ---------------- ④c v1.1.0：宏 / 脚本文件 / 屏幕日志 / 本地包搜索 ----------------

    /** 内置宏：一条 = 多条命令，用 ;; 分隔，按顺序逐条注入终端。 */
    public static final String[] MACRO_NAMES = {
            "Python 项目起步", "Node 项目起步", "Git 提交一波", "服务体检",
    };
    public static final String[] MACRO_BODIES = {
            "mkdir -p ~/py && cd ~/py;;python --version;;python -m pip --version;;ls -la",
            "mkdir -p ~/js && cd ~/js;;node --version;;npm --version;;ls -la",
            "git status;;git add -A;;git commit -m 'aurora update';;git status",
            "uptime;;df -h $PREFIX;;free -h 2>/dev/null || cat /proc/meminfo | head -5;;ip addr | grep inet",
    };

    public static File macroFile(Context c) {
        return new File(auroraDir(c), "macros.txt");
    }

    /** 返回 "名称\t命令串" 行列表；文件不存在时给 4 个内置宏。 */
    public static ArrayList<String> macros(Context c) {
        ArrayList<String> out = new ArrayList<String>();
        String raw = readText(macroFile(c), 65536);
        if (raw == null) {
            for (int i = 0; i < MACRO_NAMES.length && i < MACRO_BODIES.length; i++)
                out.add(MACRO_NAMES[i] + "\t" + MACRO_BODIES[i]);
            return out;
        }
        for (String line : raw.split("\n")) {
            if (line.indexOf('\t') > 0) out.add(line.trim());
        }
        return out;
    }

    public static String macroName(String line) {
        int i = line.indexOf('\t');
        return i >= 0 ? line.substring(0, i) : line;
    }

    public static String macroBody(String line) {
        int i = line.indexOf('\t');
        return i >= 0 ? line.substring(i + 1) : "";
    }

    public static String[] macroSteps(String line) {
        return macroBody(line).split(";;");
    }

    public static boolean addMacro(Context c, String name, String body) {
        if (name == null || body == null) return false;
        String n = name.replace('\t', ' ').replace('\n', ' ').replace('\r', ' ').trim();
        String v = body.replace('\t', ' ').replace('\n', ' ').replace('\r', ' ').trim();
        if (n.length() == 0 || n.length() > 40 || v.length() == 0 || v.length() > 1024)
            return false;
        ArrayList<String> l = macros(c);
        boolean replaced = false;
        for (int i = 0; i < l.size(); i++) {
            if (macroName(l.get(i)).equals(n)) {
                l.set(i, n + "\t" + v);
                replaced = true;
                break;
            }
        }
        if (!replaced) l.add(0, n + "\t" + v);
        while (l.size() > 24) l.remove(l.size() - 1);
        return writeMacros(c, l);
    }

    public static boolean removeMacro(Context c, String line) {
        ArrayList<String> l = macros(c);
        ArrayList<String> out = new ArrayList<String>();
        for (String x : l) if (!x.equals(line)) out.add(x);
        return writeMacros(c, out);
    }

    public static boolean resetMacros(Context c) {
        return writeText(macroFile(c), "");
    }

    private static boolean writeMacros(Context c, ArrayList<String> l) {
        StringBuilder sb = new StringBuilder();
        for (String x : l) sb.append(x).append('\n');
        return writeText(macroFile(c), sb.toString());
    }

    /** 列出 ~/aurora-scripts/ 里的 .sh 文件（升序），不读外部存储。 */
    public static String[] listScripts(Context c) {
        File d = scriptsDir(c);
        File[] fs = d.listFiles();
        if (fs == null) return new String[0];
        ArrayList<String> names = new ArrayList<String>();
        for (File f : fs) {
            if (f.isFile() && f.getName().endsWith(".sh")) names.add(f.getName());
        }
        java.util.Collections.sort(names);
        return names.toArray(new String[0]);
    }

    public static String readScript(Context c, String name) {
        if (name == null || name.indexOf('/') >= 0 || name.indexOf("..") >= 0
                || !name.endsWith(".sh")) return null;
        return readText(new File(scriptsDir(c), name), 16384);
    }

    public static boolean deleteScript(Context c, String name) {
        if (name == null || name.indexOf('/') >= 0 || name.indexOf("..") >= 0
                || !name.endsWith(".sh")) return false;
        try { return new File(scriptsDir(c), name).delete(); }
        catch (Throwable t) { return false; }
    }

    public static File logsDir(Context c) {
        return new File(filesDir(c), "home/aurora-logs");
    }

    /** 把当前屏幕文本存到私有目录，返回文件名；不读剪贴板、不写外部存储。 */
    public static String saveScreenLog(Context c, String text) {
        if (text == null || text.length() == 0) return null;
        if (!ensureDir(logsDir(c))) return null;
        if (text.length() > 262144) text = text.substring(0, 262144);
        String stamp = new java.text.SimpleDateFormat("yyyyMMdd-HHmmss",
                java.util.Locale.CHINA).format(new java.util.Date());
        String name = "screen-" + stamp + ".txt";
        if (!writeText(new File(logsDir(c), name), text)) return null;
        return name;
    }

    /** v1.1.0：本地 apt 索引搜索，不联网；keyword 用单引号转义。 */
    public static String searchPackages(Context c, String keyword) {
        File bin = new File(filesDir(c), "usr/bin/apt-cache");
        if (!bin.isFile()) return null;
        String kw = (keyword == null ? "" : keyword)
                .replace('\n', ' ').replace('\r', ' ').trim();
        if (kw.length() == 0 || kw.length() > 60) return "";
        String q = "'" + kw.replace("'", "'\\''") + "'";
        String cmd = bin.getAbsolutePath() + " search " + q
                + " 2>/dev/null | head -40";
        try {
            AuroraTools.Result r = AuroraTools.run(cmd, 8, null, null);
            if (r == null || r.output == null) return null;
            return r.output.trim();
        } catch (Throwable t) {
            return null;
        }
    }

    /** 常见环境变量的图形化说明（不执行 shell，纯文本）。 */
    public static String envCheat() {
        return "$PREFIX     Termux 系统目录，等价于电脑的 /usr\n"
                + "$HOME       你的家目录，脚本和项目放这里\n"
                + "$PATH       可执行命令的查找路径\n"
                + "$TMPDIR     临时目录，通常是 $PREFIX/tmp\n"
                + "~ / $HOME  同一个地方；cd ~ 直接回家\n"
                + "~/..        上一级；/ 是 Android 根，不是 Termux 根\n"
                + "pkg         Termux 的 apt 封装，装软件用它\n"
                + "proot-distro  在手机里跑完整 Linux 发行版\n";
    }

    // ---------------- ④d v1.2.0：把终端输出解析成图形化数据 ----------------
    /**
     * 纯字符串解析（不执行 shell、不联网），供底部抽屉的进度卡与输出速览使用。
     * 返回 {百分比, 包名, 大小, 错误数, 警告数, 完成数, 最后一行摘要}。
     */
    public static String[] outputStats(String text) {
        String[] r = {"", "", "", "0", "0", "0", ""};
        if (text == null || text.length() == 0) return r;
        String t = text.length() > 60000 ? text.substring(text.length() - 60000) : text;
        String[] ls = t.split("\n");
        int start = Math.max(0, ls.length - 90);
        StringBuilder tail = new StringBuilder();
        for (int i = start; i < ls.length; i++) tail.append(ls[i]).append('\n');
        String s = tail.toString();

        int pct = -1;
        java.util.regex.Matcher m = java.util.regex.Pattern
                .compile("(\\d{1,3})%\\s*\\[").matcher(s);
        while (m.find()) {
            try { pct = Integer.parseInt(m.group(1)); } catch (Throwable ignored) {}
        }
        if (pct < 0) {
            java.util.regex.Matcher m0 = java.util.regex.Pattern
                    .compile("(?m)^\\s*(\\d{1,3})%\\s").matcher(s);
            while (m0.find()) {
                try { pct = Integer.parseInt(m0.group(1)); } catch (Throwable ignored) {}
            }
        }
        String lastPkg = "";
        java.util.regex.Matcher mp = java.util.regex.Pattern
                .compile("(\\d{1,3})%\\s*\\[([A-Za-z0-9_.+-]+)").matcher(s);
        while (mp.find()) lastPkg = mp.group(2);
        if (lastPkg.length() == 0) {
            java.util.regex.Matcher mg = java.util.regex.Pattern
                    .compile("Get:\\d+\\s+\\S+\\s+\\S+\\s+\\S+\\s+([A-Za-z0-9_.+-]+)")
                    .matcher(s);
            while (mg.find()) lastPkg = mg.group(1);
        }
        String lastSize = "";
        java.util.regex.Matcher ms = java.util.regex.Pattern
                .compile("([\\d.]+)\\s*(kB|MB|GB)").matcher(s);
        while (ms.find()) lastSize = ms.group(1) + " " + ms.group(2);

        int err = 0, warn = 0, ok = 0;
        for (String line : ls) {
            String low = line.toLowerCase(java.util.Locale.US);
            if (low.contains("error") || low.contains(" e:") || low.contains("failed")
                    || low.contains("not found") || line.contains("错误")) err++;
            else if (low.contains("warning") || low.contains(" w:")
                    || low.contains("no mirror") || line.contains("警告")) warn++;
            if (low.contains("done") || low.endsWith(" ok")
                    || low.contains("setting up") || line.contains("已安装")) ok++;
        }
        r[0] = pct >= 0 ? String.valueOf(pct) : "";
        r[1] = lastPkg;
        r[2] = lastSize;
        r[3] = String.valueOf(err);
        r[4] = String.valueOf(warn);
        r[5] = String.valueOf(ok);
        String last = "";
        for (int i = ls.length - 1; i >= 0; i--) {
            if (ls[i].trim().length() > 0) { last = ls[i].trim(); break; }
        }
        r[6] = last.length() > 70 ? last.substring(0, 70) + "…" : last;
        return r;
    }

    /** 输出速览：最后 N 行，错误/警告行前加标记，纯文本不执行命令。 */
    public static String outputBrief(String text, int maxLines) {
        if (text == null || text.length() == 0) return "（当前屏幕无文本）";
        String[] ls = text.split("\n");
        int start = Math.max(0, ls.length - maxLines);
        StringBuilder sb = new StringBuilder();
        for (int i = start; i < ls.length; i++) {
            String line = ls[i];
            String low = line.toLowerCase(java.util.Locale.US);
            String mark = "  ";
            if (low.contains("error") || low.contains(" e:") || low.contains("failed")) mark = "❌";
            else if (low.contains("warning") || low.contains(" w:")) mark = "⚠ ";
            sb.append(mark).append(line.length() > 96 ? line.substring(0, 96) + "…" : line)
                    .append('\n');
        }
        return sb.toString();
    }

    // ---------------- ⑤ v1.0.8 新增：历史 / 备份 / 环境信息 ----------------

    /** 极光层自己的数据目录，全部在 App 私有 filesDir 下，不申请任何存储权限。 */
    public static File auroraDir(Context c) {
        return new File(filesDir(c), "home/aurora-data");
    }

    public static File historyFile(Context c) {
        return new File(auroraDir(c), "history.txt");
    }

    public static File backupDir(Context c) {
        return new File(auroraDir(c), "backup");
    }

    /** 每行格式：HH:mm\t命令。用制表符分隔，命令里的换行/制表符会被规范化。 */
    public static ArrayList<String> history(Context c) {
        ArrayList<String> l = new ArrayList<String>();
        String raw = readText(historyFile(c), 65536);
        if (raw == null) return l;
        for (String line : raw.split("\n")) {
            if (line.trim().length() > 0) l.add(line.trim());
        }
        return l;
    }

    public static String historyBody(String line) {
        int i = line.indexOf('\t');
        return i >= 0 ? line.substring(i + 1) : line;
    }

    public static String historyTime(String line) {
        int i = line.indexOf('\t');
        return i >= 0 ? line.substring(0, i) : "";
    }

    public static void addHistory(Context c, String cmd) {
        if (cmd == null) return;
        String clean = cmd.replace('\n', ' ').replace('\r', ' ')
                .replace('\t', ' ').trim();
        if (clean.length() == 0 || clean.length() > 512) return;
        ArrayList<String> l = history(c);
        ArrayList<String> out = new ArrayList<String>();
        for (String x : l) {
            if (!historyBody(x).equals(clean)) out.add(x);   // 同命令去重
        }
        out.add(0, new java.text.SimpleDateFormat("HH:mm",
                java.util.Locale.CHINA).format(new java.util.Date())
                + "\t" + clean);
        while (out.size() > 40) out.remove(out.size() - 1);
        StringBuilder sb = new StringBuilder();
        for (String x : out) sb.append(x).append('\n');
        writeText(historyFile(c), sb.toString());
    }

    public static void removeHistory(Context c, String line) {
        ArrayList<String> l = history(c);
        ArrayList<String> out = new ArrayList<String>();
        for (String x : l) if (!x.equals(line)) out.add(x);
        StringBuilder sb = new StringBuilder();
        for (String x : out) sb.append(x).append('\n');
        writeText(historyFile(c), sb.toString());
    }

    public static void clearHistory(Context c) {
        writeText(historyFile(c), "");
    }

    /** 备份三份配置到私有目录；不读剪贴板、不写外部存储。 */
    public static boolean backupConfig(Context c) {
        if (!ensureDir(backupDir(c))) return false;
        boolean ok = true;
        ok &= copyFile(propsFile(c), new File(backupDir(c), "termux.properties"));
        ok &= copyFile(colorsFile(c), new File(backupDir(c), "colors.properties"));
        ok &= copyFile(sourcesFile(c), new File(backupDir(c), "sources.list"));
        return ok;
    }

    public static boolean restoreConfig(Context c) {
        File d = backupDir(c);
        String p = readText(new File(d, "termux.properties"), 65536);
        String col = readText(new File(d, "colors.properties"), 65536);
        String src = readText(new File(d, "sources.list"), 65536);
        if (p == null && col == null && src == null) return false;
        boolean ok = true;
        if (p != null) ok &= writeText(propsFile(c), p);
        if (col != null) ok &= writeText(colorsFile(c), col);
        if (src != null) ok &= writeText(sourcesFile(c), src);
        return ok;
    }

    public static boolean hasBackup(Context c) {
        return new File(backupDir(c), "termux.properties").isFile()
                || new File(backupDir(c), "colors.properties").isFile();
    }

    public static String backupSummary(Context c) {
        if (!hasBackup(c)) return "尚未备份";
        return "已备份 · " + summarize(new File(backupDir(c), "termux.properties"))
                + " · " + backupDir(c).getAbsolutePath();
    }

    private static boolean copyFile(File from, File to) {
        String v = readText(from, 65536);
        return writeText(to, v == null ? "" : v);
    }

    /** 纯 Java 读 /proc 与 StatFs，不执行 shell、不联网、不读隐私数据。 */
    public static String envInfo(Context c) {
        StringBuilder s = new StringBuilder();
        try {
            BufferedReader r = new BufferedReader(new InputStreamReader(
                    new FileInputStream("/proc/meminfo"), Charset.forName("UTF-8")), 2048);
            long total = 0, avail = 0;
            String line;
            while ((line = r.readLine()) != null) {
                if (line.startsWith("MemTotal:")) total = parseKb(line);
                else if (line.startsWith("MemAvailable:")) avail = parseKb(line);
            }
            r.close();
            s.append("内存       ").append(avail / 1024).append(" / ")
                    .append(total / 1024).append(" MB 可用\n");
        } catch (Throwable t) {
            s.append("内存       读取失败（不影响终端）\n");
        }
        try {
            android.os.StatFs st = new android.os.StatFs(filesDir(c).getAbsolutePath());
            long free = st.getAvailableBlocksLong() * st.getBlockSizeLong();
            long all = st.getBlockCountLong() * st.getBlockSizeLong();
            s.append("私有存储   ").append(humanB(free)).append(" / ")
                    .append(humanB(all)).append(" 可用\n");
        } catch (Throwable t) {
            s.append("私有存储   读取失败\n");
        }
        try {
            s.append("CPU 核数   ").append(Runtime.getRuntime().availableProcessors()).append('\n')
                    .append("堆上限     ").append(humanB(Runtime.getRuntime().maxMemory())).append('\n')
                    .append("Bootstrap  ").append(bootstrapReady(c) ? "✓ 已解压" : "✗ 未解压").append('\n')
                    .append("配置       ")
                    .append(propsFile(c).isFile() ? "✓" : "✗").append(" termux.properties  ")
                    .append(colorsFile(c).isFile() ? "✓" : "✗").append(" colors.properties\n")
                    .append("脚本目录   ")
                    .append(scriptsDir(c).isDirectory() ? "✓" : "✗").append('\n')
                    .append("上游基线   ").append(UPSTREAM_VERSION).append('\n')
                    .append("极光版本   ").append(AURORA_VERSION).append('\n');
        } catch (Throwable t) {
            s.append("部分状态读取失败\n");
        }
        return s.toString();
    }

    private static long parseKb(String line) {
        try {
            String[] p = line.trim().split("\\s+");
            return Long.parseLong(p[1]);
        } catch (Throwable t) { return 0L; }
    }

    private static String humanB(long b) {
        if (b <= 0) return "0 B";
        if (b < 1024) return b + " B";
        if (b < 1024L * 1024) return (b / 1024) + " KB";
        if (b < 1024L * 1024 * 1024) return (b / 1024 / 1024) + " MB";
        return (b / 1024 / 1024 / 1024) + " GB";
    }
}
