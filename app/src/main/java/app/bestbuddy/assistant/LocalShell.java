package app.bestbuddy.assistant;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.util.concurrent.TimeUnit;

/** BestBuddy-owned local command runner (no external Shizuku/Tasker required). */
final class LocalShell {
    private LocalShell() {}

    static String exec(String command, int timeoutSeconds) {
        try {
            Process p = new ProcessBuilder("sh", "-c", command)
                    .redirectErrorStream(true)
                    .start();
            StringBuilder out = new StringBuilder();
            Thread t = new Thread(() -> {
                try (BufferedReader r = new BufferedReader(new InputStreamReader(p.getInputStream()))) {
                    String line;
                    while ((line = r.readLine()) != null) {
                        if (out.length() < 20000) out.append(line).append('\n');
                    }
                } catch (Throwable ignored) {}
            });
            t.start();
            boolean done = p.waitFor(Math.max(1, timeoutSeconds), TimeUnit.SECONDS);
            if (!done) {
                try { p.destroy(); } catch (Throwable ignored) {}
                return "exit -1\n(timeout)\n" + out;
            }
            t.join(1000);
            return "exit " + p.exitValue() + "\n" + out;
        } catch (Throwable t) {
            return "exit -1\n" + t;
        }
    }
}
