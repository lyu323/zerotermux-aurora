package com.termux.aurora;

import android.content.Context;
import android.os.Build;

import java.io.BufferedReader;
import java.io.File;
import java.io.InputStreamReader;
import java.nio.charset.Charset;
import java.util.Locale;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

/**
 * 环境体检 + 轻量系统 Shell + 速查数据。
 * 全部是新增代码，不调用、不修改 ZeroTermux 任何原有类。
 *
 * 历史：执行可取消、可设超时、返回耗时；新增脚本片段与系统命令速查表。
 */
public final class AuroraTools {

    public static final String AURORA_VERSION = "1.0.3";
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
        public final boolean cancelled;
        public final long millis;
        Result(String o, int e, boolean t, boolean c, long m) {
            output = o; exit = e; timeout = t; cancelled = c; millis = m;
        }
    }

    /** 兼容旧调用：8 秒超时、不可取消。 */
    public static Result run(String command) {
        return run(command, 8, null, null);
    }

    /**
     * Android 系统 shell（不是 ZeroTermux 的 Linux 用户态）。
     *
     * @param handle    非空时写入进程，供 UI 线程 destroyForcibly() 主动停止
     * @param stopFlag  UI 点「停止」时置 true，用于区分「手动停止」与「超时」
     */
    public static Result run(String command, final int timeoutSec,
                             final AtomicReference<Process> handle,
                             final java.util.concurrent.atomic.AtomicBoolean stopFlag) {
        final long start = System.currentTimeMillis();
        Process p = null;
        StringBuilder sb = new StringBuilder();
        boolean timedOut = false;
        boolean cancelled = false;
        try {
            p = new ProcessBuilder("/system/bin/sh", "-c", command)
                    .redirectErrorStream(true).start();
            if (handle != null) handle.set(p);
            final Process fp = p;
            Thread watchdog = new Thread(new Runnable() {
                @Override public void run() {
                    try {
                        Thread.sleep(timeoutSec * 1000L);
                        fp.destroyForcibly();
                    } catch (InterruptedException ignored) {}
                }
            });
            watchdog.setDaemon(true);
            watchdog.start();
            BufferedReader r = new BufferedReader(new InputStreamReader(
                    p.getInputStream(), Charset.forName("UTF-8")));
            String line;
            int lines = 0;
            while ((line = r.readLine()) != null && lines < 600) {
                sb.append(line).append('\n');
                lines++;
            }
            if (!p.waitFor(timeoutSec + 1L, TimeUnit.SECONDS)) {
                p.destroyForcibly();
                timedOut = true;
            }
            int code;
            try { code = p.exitValue(); }
            catch (IllegalThreadStateException e) { code = -1; timedOut = true; }
            if (stopFlag != null && stopFlag.get()) {
                cancelled = true;
                timedOut = false;
            }
            return new Result(sb.toString().trim(), code, timedOut, cancelled,
                    System.currentTimeMillis() - start);
        } catch (Exception e) {
            boolean wasStop = stopFlag != null && stopFlag.get();
            return new Result("执行失败：" + e.getClass().getSimpleName()
                    + " " + (e.getMessage() == null ? "" : e.getMessage()), -1, false, wasStop,
                    System.currentTimeMillis() - start);
        } finally {
            if (handle != null) handle.set(null);
            if (p != null) p.destroy();
        }
    }

    /** 常用命令，点一下复制并进完整 ZeroTermux（pkg 只能在 Linux 用户态里跑）。 */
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

    /** v1.0.2 新增：图形 Shell 里能真跑的单条命令速查。 */
    public static final String[] SYS_NAMES = {
            "内核信息", "设备型号", "Android 版本", "当前用户",
            "磁盘占用", "内存概要", "网卡地址", "路由表",
            "运行时间", "系统时间", "CPU 信息", "挂载点",
            "DNS 配置", "网络连通", "进程快照",
    };
    public static final String[] SYS_CMDS = {
            "uname -a",
            "getprop ro.product.model; getprop ro.product.brand",
            "getprop ro.build.version.release; getprop ro.build.version.sdk",
            "id",
            "df -h",
            "cat /proc/meminfo | head -8",
            "ip addr 2>/dev/null || ifconfig",
            "ip route 2>/dev/null || route",
            "cat /proc/uptime",
            "date",
            "cat /proc/cpuinfo | head -12",
            "cat /proc/mounts | head -12",
            "getprop net.dns1; getprop net.dns2; cat /etc/resolv.conf 2>/dev/null",
            "ping -c 3 223.5.5.5",
            "ps 2>/dev/null | head -20",
    };

    /** v1.0.2 新增：多命令脚本片段，一键填入终端并运行。 */
    public static final String[] SCRIPT_NAMES = {
            "系统体检", "网络快照", "存储与内存", "进程 TOP", "电池状态", "环境概要",
    };
    public static final String[] SCRIPT_BODIES = {
            "echo '=== 设备 ==='; getprop ro.product.manufacturer; getprop ro.product.model\n"
                    + "echo '=== 系统 ==='; uname -a; getprop ro.build.version.release\n"
                    + "echo '=== ABI ==='; getprop ro.product.cpu.abilist\n"
                    + "echo '=== 时间 ==='; date",
            "echo '=== 地址 ==='; ip addr 2>/dev/null || ifconfig\n"
                    + "echo '=== 路由 ==='; ip route 2>/dev/null || route\n"
                    + "echo '=== DNS ==='; getprop net.dns1; getprop net.dns2",
            "echo '=== 磁盘 ==='; df -h\n"
                    + "echo '=== 内存 ==='; cat /proc/meminfo | head -8\n"
                    + "echo '=== 可用空间 ==='; df -h /data",
            "echo '=== 进程 ==='; ps 2>/dev/null | head -22",
            "echo '=== 电池 ==='; dumpsys battery 2>/dev/null | head -18",
            "echo '=== 用户 ==='; id\n"
                    + "echo '=== 环境变量 ==='; env | head -25\n"
                    + "echo '=== 挂载 ==='; cat /proc/mounts | head -10",
    };
}
