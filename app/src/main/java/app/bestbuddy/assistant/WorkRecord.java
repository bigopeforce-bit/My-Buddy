package app.bestbuddy.assistant;

import android.content.Context;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.nio.charset.StandardCharsets;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

/** Persistent cross-chat record so new chats remember prior conversation/work. */
final class WorkRecord {
    private static final String NAME = "work_record.txt";
    private static final int MAX_BYTES = 96 * 1024;
    private static final int KEEP_BYTES = 72 * 1024;

    private WorkRecord() {}

    static synchronized void append(Context c, Sessions.Session s, Sessions.Msg m) {
        if (c == null || s == null || m == null) return;
        String text = m.text == null ? "" : m.text.trim();
        if (text.isEmpty() && (m.files == null || m.files.isEmpty())) return;
        if (text.length() > 800) text = text.substring(0, 800) + "…";
        String role = m.kind == Bubble.Kind.USER ? "user" : (m.kind == Bubble.Kind.BUDDY ? "assistant" : "status");
        String who = (m.fromName != null && !m.fromName.isEmpty()) ? m.fromName : role;
        String chat = (s.title == null || s.title.isEmpty()) ? s.id : s.title;
        String ts = new SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US).format(new Date());
        String line = "[" + ts + "] chat=" + oneLine(chat) + " role=" + who + ": " + oneLine(text) + "\n";
        try {
            File f = file(c);
            File p = f.getParentFile();
            if (p != null) p.mkdirs();
            try (FileOutputStream os = new FileOutputStream(f, true)) {
                os.write(line.getBytes(StandardCharsets.UTF_8));
            }
            trim(f);
        } catch (Throwable ignored) {}
    }

    static synchronized String recent(Context c, int maxChars) {
        try {
            File f = file(c);
            if (!f.exists() || f.length() <= 0) return "";
            int len = (int) Math.min(f.length(), MAX_BYTES);
            byte[] b = new byte[len];
            int n;
            try (FileInputStream in = new FileInputStream(f)) {
                // read tail
                long skip = Math.max(0, f.length() - len);
                if (skip > 0) in.skip(skip);
                n = 0;
                while (n < b.length) {
                    int r = in.read(b, n, b.length - n);
                    if (r < 0) break;
                    n += r;
                }
            }
            String s = new String(b, 0, n, StandardCharsets.UTF_8);
            int nl = s.indexOf('\n');
            if (nl >= 0 && nl + 1 < s.length()) s = s.substring(nl + 1); // drop partial first line
            if (s.length() > maxChars) s = s.substring(s.length() - maxChars);
            return s.trim();
        } catch (Throwable ignored) {
            return "";
        }
    }

    static synchronized void clear(Context c) {
        try { //noinspection ResultOfMethodCallIgnored
            file(c).delete();
        } catch (Throwable ignored) {}
    }

    private static void trim(File f) {
        try {
            if (f.length() <= MAX_BYTES) return;
            byte[] b;
            try (FileInputStream in = new FileInputStream(f)) {
                long skip = Math.max(0, f.length() - KEEP_BYTES);
                if (skip > 0) in.skip(skip);
                b = new byte[(int) Math.min(KEEP_BYTES, f.length() - skip)];
                int n = 0;
                while (n < b.length) {
                    int r = in.read(b, n, b.length - n);
                    if (r < 0) break;
                    n += r;
                }
                if (n != b.length) {
                    byte[] c = new byte[n];
                    System.arraycopy(b, 0, c, 0, n);
                    b = c;
                }
            }
            String s = new String(b, StandardCharsets.UTF_8);
            int nl = s.indexOf('\n');
            if (nl >= 0) s = s.substring(nl + 1);
            try (FileOutputStream os = new FileOutputStream(f, false)) {
                os.write(s.getBytes(StandardCharsets.UTF_8));
            }
        } catch (Throwable ignored) {}
    }

    private static String oneLine(String s) {
        return s == null ? "" : s.replace('\n', ' ').replace('\r', ' ').trim();
    }

    private static File file(Context c) {
        return new File(c.getFilesDir(), NAME);
    }
}
