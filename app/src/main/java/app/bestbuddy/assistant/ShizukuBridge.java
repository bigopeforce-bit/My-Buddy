package app.bestbuddy.assistant;

import android.content.Context;
import android.content.pm.PackageManager;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;

import rikka.shizuku.Shizuku;

/** Optional Shizuku integration: use Shizuku's privileged shell when available. */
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

    static boolean available() {
        try {
            return Shizuku.pingBinder();
        } catch (Throwable t) {
            return false;
        }
    }

    static boolean granted() {
        try {
            if (!available()) return false;
            if (Shizuku.isPreV11()) return false;
            return Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED;
        } catch (Throwable t) {
            return false;
        }
    }

    /** Call from UI startup to auto-request Shizuku permission when possible. */
    static void requestIfNeeded(Context c) {
        try {
            if (!installed(c) || !available()) return;
            if (granted()) { grantedCache = true; return; }
            if (Shizuku.shouldShowRequestPermissionRationale()) return;
            if (LISTENER_ADDED.compareAndSet(false, true)) {
                Shizuku.addRequestPermissionResultListener((requestCode, grantResult) -> {
                    if (requestCode == REQ) grantedCache = grantResult == PackageManager.PERMISSION_GRANTED;
                });
            }
            new Handler(Looper.getMainLooper()).post(() -> {
                try {
                    if (available() && !granted()) Shizuku.requestPermission(REQ);
                } catch (Throwable ignored) {}
            });
        } catch (Throwable ignored) {}
    }

    static String status(Context c) {
        if (!installed(c)) return "Shizuku not installed";
        if (!available()) return "Shizuku installed but not running";
        return granted() ? "Shizuku ready" : "Shizuku running (permission not granted)";
    }

    /** Run a shell command via Shizuku. Returns null when Shizuku can't be used. */
    static String exec(String command, int timeoutSeconds) {
        if (!granted()) return null;
        try {
            Process p = Shizuku.newProcess(new String[]{"sh", "-c", command}, null, null);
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
            if (!done) {
                try { p.destroy(); } catch (Throwable ignored) {}
                return "ERR timeout\n" + out;
            }
            t.join(1000);
            return "exit " + p.exitValue() + "\n" + out;
        } catch (Throwable t) {
            return null;
        }
    }
}
