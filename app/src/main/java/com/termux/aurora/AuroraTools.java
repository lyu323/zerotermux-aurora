package com.termux.aurora;

import android.content.Context;
import android.os.Build;

import java.io.BufferedReader;
import java.io.File;
import java.io.InputStreamReader;
import java.nio.charset.Charset;
import java.util.Locale;
import java.util.concurrent.TimeUnit;

/** 环境体检 + 轻量系统 Shell。全部是新增代码，不调用、不修改 ZeroTermux 任何原有类。 */
public final class AuroraTools {

    public static final String PREFIX = "/data/data/com.termux/files/usr";

    private AuroraTools() {}

    public static final class Env {
        public final String device;
        public final String android;
        public final String abis;
        public final boolean bootstrapReady;
        public final String filesDir;
        public final long freeBytes;
        Env(String d, String a, String ab, boolean b, String f, long free) {
            device = d; android = a; abis = ab; bootstrapReady = b;
            filesDir = f; freeBytes = free;
        }
    }

    public static Env inspect(Context c) {
        StringBuilder ab = new StringBuilder();
        String[] list = Build.SUPPORTED_ABIS;
        if (list != null) {
            for (int i = 0; i < list.length; i++) {
                if (i > 0) ab.append(" / ");
                ab.append(list[i]);
            }
        }
        boolean ready = new File(PREFIX + "/bin/sh").exists()
                || new File(PREFIX + "/bin/bash").exists();
        File f = c.getFilesDir();
        long free = 0;
        try { free = f.getUsableSpace(); } catch (Throwable ignored) {}
        return new Env(
                Build.MANUFACTURER + " " + Build.MODEL,
                "Android " + Build.VERSION.RELEASE + " (API " + Build.VERSION.SDK_INT + ")",
                ab.length() == 0 ? "未知" : ab.toString(),
                ready,
                f.getAbsolutePath(),
                free);
    }

    public static String human(long b) {
        if (b <= 0) return "未知";
        if (b >= 1073741824L) return String.format(Locale.CHINA, "%.2f GB", b / 1073741824.0);
        if (b >= 1048576L) return String.format(Locale.CHINA, "%.1f MB", b / 1048576.0);
        return b / 1024 + " KB";
    }

    public static final class Result {
        public final String output;
        public final int exit;
        public final boolean timeout;
        Result(String o, int e, boolean t) { output = o; exit = e; timeout = t; }
    }

    /** Android 系统 shell，不是 ZeroTermux 的 Linux 用户态。 */
    public static Result run(String command) {
        Process p = null;
        StringBuilder sb = new StringBuilder();
        boolean timedOut = false;
        try {
            p = new ProcessBuilder("/system/bin/sh", "-c", command)
                    .redirectErrorStream(true).start();
            final Process fp = p;
            Thread watchdog = new Thread(new Runnable() {
                @Override public void run() {
                    try { Thread.sleep(8000); fp.destroyForcibly(); }
                    catch (InterruptedException ignored) {}
                }
            });
            watchdog.setDaemon(true);
            watchdog.start();
            BufferedReader r = new BufferedReader(new InputStreamReader(
                    p.getInputStream(), Charset.forName("UTF-8")));
            String line;
            int lines = 0;
            while ((line = r.readLine()) != null && lines < 400) {
                sb.append(line).append('\n');
                lines++;
            }
            if (!p.waitFor(9, TimeUnit.SECONDS)) {
                p.destroyForcibly();
                timedOut = true;
            }
            return new Result(sb.toString().trim(), p.exitValue(), timedOut);
        } catch (Exception e) {
            return new Result("执行失败：" + e.getClass().getSimpleName()
                    + " " + (e.getMessage() == null ? "" : e.getMessage()), -1, false);
        } finally {
            if (p != null) p.destroy();
        }
    }

    /** 常用命令，点一下复制并进完整 ZeroTermux。 */
    public static final String[] COMMANDS = {
            "pkg update",
            "pkg install python",
            "pkg install nodejs",
            "pkg install golang",
            "pkg install git",
            "pkg install clang",
            "termux-setup-storage",
            "python --version",
            "uname -a",
            "df -h",
    };

    /** 运行时扩展包，按语言列。 */
    public static final String[] RUNTIMES = {
            "Python   ·  pkg install python",
            "Node.js  ·  pkg install nodejs",
            "Go       ·  pkg install golang",
            "Rust     ·  pkg install rust",
            "Java     ·  pkg install openjdk-17",
            "Clang    ·  pkg install clang",
            "Git      ·  pkg install git",
            "PHP      ·  pkg install php",
    };
}
