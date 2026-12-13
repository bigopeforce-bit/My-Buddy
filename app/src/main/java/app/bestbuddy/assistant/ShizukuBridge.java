package app.bestbuddy.assistant;

import android.content.Context;
import android.content.pm.PackageManager;
import android.os.Handler;
import android.os.Looper;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;

/** Optional Shizuku integration: use Shizuku's privileged shell when available (no compile dep). */
final class ShizukuBridge {
    private static final int REQ = 9001;
    private static final AtomicBoolean LISTENER_ADDED = new AtomicBoolean(false);
    private static volatile Boolean grantedCache;

    private ShizukuBridge() {}

    static boolean installed(Context c) {
        try {
            c.getPackageManager().getPackageInfo("moe.shizuku.privileged.api", 0);
            return true;
        } catch (Throwable t) {
            return false;
        }
    }

    private static Class<?> cls() throws Exception {
        return Class.forName("rikka.shizuku.Shizuku");
    }

    static boolean available() {
        try {
            return (boolean) cls().getMethod("pingBinder").invoke(null);
        } catch (Throwable t) {
            return false;
        }
    }

    static boolean granted() {
        try {
            if (!available()) return false;
            return ((int) cls().getMethod("checkSelfPermission").invoke(null)) == PackageManager.PERMISSION_GRANTED;
        } catch (Throwable t) {
            return false;
        }
    }

    /** Call from UI startup to auto-request Shizuku permission when possible. */
    static void requestIfNeeded(Context c) {
        try {
            if (!installed(c) || !available()) return;
            if (granted()) { grantedCache = true; return; }
            try {
                Method should = cls().getMethod("shouldShowRequestPermissionRationale");
                if ((boolean) should.invoke(null)) return;
            } catch (Throwable ignored) {}
            if (LISTENER_ADDED.compareAndSet(false, true)) {
                try {
                    Class<?> listener = Class.forName("rikka.shizuku.Shizuku$OnRequestPermissionResultListener");
                    Object proxy = Proxy.newProxyInstance(listener.getClassLoader(), new Class[]{listener}, (p, m, args) -> {
                        if ("onRequestPermissionResult".equals(m.getName()) && args != null && args.length >= 2) {
                            int requestCode = (int) args[0];
                            int grantResult = (int) args[1];
                            if (requestCode == REQ) grantedCache = grantResult == PackageManager.PERMISSION_GRANTED;
                        }
                        return null;
                    });
                    cls().getMethod("addRequestPermissionResultListener", listener).invoke(null, proxy);
                } catch (Throwable ignored) {}
            }
            new Handler(Looper.getMainLooper()).post(() -> {
                try {
                    if (available() && !granted()) cls().getMethod("requestPermission", int.class).invoke(null, REQ);
                } catch (Throwable ignored) {}
            });
        } catch (Throwable ignored) {}
    }

    static String status(Context c) {
        if (!installed(c)) return "Shizuku not installed";
        if (!available()) return "Shizuku installed but not running";
        return granted() ? "Shizuku ready" : "Shizuku running (permission not granted)";
    }

    /** Run a shell command via Shizuku/rish. Returns null when not available. */
    static String exec(String command, int timeoutSeconds) {
        // Try Shizuku API via reflection (works if Shizuku API is present at runtime)
        try {
            if (granted()) {
                Method m = cls().getMethod("newProcess", String[].class, String[].class, String.class);
                Process p = (Process) m.invoke(null, new String[]{"sh", "-c", command}, null, null);
                StringBuilder out = new StringBuilder();
                Thread t = new Thread(() -> {
                    try (BufferedReader r = new BufferedReader(new InputStreamReader(p.getInputStream()));
                         BufferedReader e = new BufferedReader(new InputStreamReader(p.getErrorStream()))) {
                        String line;
                        while ((line = r.readLine()) != null) {
                            if (out.length() < 20000) out.append(line).append('\n');
                        }
                        while ((line = e.readLine()) != null) {
                            if (out.length() < 20000) out.append(line).append('\n');
                        }
                    } catch (Throwable ignored) {}
                });
                t.start();
                boolean done = p.waitFor(Math.max(1, timeoutSeconds), TimeUnit.SECONDS);
                if (!done) { try { p.destroy(); } catch (Throwable ignored) {} return "ERR timeout\n" + out; }
                t.join(1000);
                return "exit " + p.exitValue() + "\n" + out;
            }
        } catch (Throwable ignored) {}
        // Fallback: rish (Shizuku shell binary) if present
        try {
            Process p = new ProcessBuilder("sh", "-c", "command -v rish >/dev/null 2>&1 && rish -c " + "'" + command.replace("'", "'\"'\"'") + "'")
                    .redirectErrorStream(true).start();
            StringBuilder out = new StringBuilder();
            Thread t = new Thread(() -> {
                try (BufferedReader r = new BufferedReader(new InputStreamReader(p.getInputStream()))) {
                    String line; while ((line = r.readLine()) != null) if (out.length() < 20000) out.append(line).append('\n');
                } catch (Throwable ignored) {}
            });
            t.start();
            boolean done = p.waitFor(Math.max(1, timeoutSeconds), TimeUnit.SECONDS);
            if (!done) { try { p.destroy(); } catch (Throwable ignored) {} return null; }
            t.join(1000);
            if (p.exitValue() == 0 || out.length() > 0) return "exit " + p.exitValue() + "\n" + out;
        } catch (Throwable ignored) {}
        return null;
    }
}
