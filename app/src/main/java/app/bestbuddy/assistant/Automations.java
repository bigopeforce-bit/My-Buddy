package app.bestbuddy.assistant;

import android.app.AlarmManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.util.Log;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

/** BestBuddy-owned local automations (no external Tasker required). */
final class Automations {
    private static final String TAG = "BestBuddyAuto";
    static final String ACTION_FIRE = "app.bestbuddy.assistant.AUTOMATION_FIRE";
    static final String EXTRA_ID = "id";

    static final class Item {
        String id = "";
        String name = "";
        boolean enabled = true;
        String trigger = "boot"; // boot | manual | time | notification | app_opened
        String triggerValue = ""; // time: HH:mm, notification/app_opened: package or text filter
        String action = "shell"; // shell | tasker | open_app | open_url | notify | chat_prompt
        String value = "";
    }

    private Automations() {}

    static File file(Context c) {
        return new File(c.getFilesDir(), "automations.json");
    }

    static synchronized List<Item> list(Context c) {
        ArrayList<Item> out = new ArrayList<>();
        try {
            File f = file(c);
            if (!f.exists()) return out;
            byte[] b = new byte[(int) f.length()];
            try (FileInputStream in = new FileInputStream(f)) { in.read(b); }
            JSONArray a = new JSONArray(new String(b, StandardCharsets.UTF_8));
            for (int i = 0; i < a.length(); i++) {
                JSONObject o = a.optJSONObject(i);
                if (o == null) continue;
                Item it = new Item();
                it.id = o.optString("id", "");
                it.name = o.optString("name", "");
                it.enabled = o.optBoolean("enabled", true);
                it.trigger = o.optString("trigger", "boot");
                it.triggerValue = o.optString("triggerValue", o.optString("match", ""));
                it.action = o.optString("action", "shell");
                it.value = o.optString("value", "");
                if (it.id.isEmpty()) it.id = UUID.randomUUID().toString();
                out.add(it);
            }
        } catch (Throwable ignored) {}
        return out;
    }

    static synchronized void save(Context c, List<Item> items) {
        try {
            JSONArray a = new JSONArray();
            for (Item it : items) {
                JSONObject o = new JSONObject();
                o.put("id", it.id);
                o.put("name", it.name);
                o.put("enabled", it.enabled);
                o.put("trigger", it.trigger);
                o.put("triggerValue", it.triggerValue);
                o.put("action", it.action);
                o.put("value", it.value);
                a.put(o);
            }
            File f = file(c);
            File tmp = new File(f.getParentFile(), f.getName() + ".tmp");
            try (FileOutputStream os = new FileOutputStream(tmp)) {
                os.write(a.toString(2).getBytes(StandardCharsets.UTF_8));
            }
            //noinspection ResultOfMethodCallIgnored
            tmp.renameTo(f);
        } catch (Throwable ignored) {}
    }

    static synchronized Item find(Context c, String id) {
        for (Item it : list(c)) if (id != null && id.equals(it.id)) return it;
        return null;
    }

    static synchronized void upsert(Context c, Item item) {
        List<Item> items = list(c);
        boolean found = false;
        for (int i = 0; i < items.size(); i++) {
            if (items.get(i).id.equals(item.id)) { items.set(i, item); found = true; break; }
        }
        if (!found) items.add(item);
        save(c, items);
        scheduleAll(c);
    }

    static synchronized void delete(Context c, String id) {
        List<Item> items = list(c);
        for (int i = items.size() - 1; i >= 0; i--) if (items.get(i).id.equals(id)) items.remove(i);
        save(c, items);
        scheduleAll(c);
    }

    static void runBoot(Context c) {
        for (Item it : list(c)) {
            if (!it.enabled || !"boot".equals(it.trigger)) continue;
            run(c, it);
        }
        scheduleAll(c);
    }

    static void runMatchingAppOpened(Context c, String pkg) {
        if (pkg == null) return;
        String p = pkg.toLowerCase(Locale.ROOT);
        for (Item it : list(c)) {
            if (!it.enabled || !"app_opened".equals(it.trigger)) continue;
            String m = it.triggerValue == null ? "" : it.triggerValue.trim().toLowerCase(Locale.ROOT);
            if (m.isEmpty() || p.contains(m)) run(c, it);
        }
    }

    static void runMatchingNotification(Context c, String pkg, String text) {
        String p = pkg == null ? "" : pkg.toLowerCase(Locale.ROOT);
        String t = text == null ? "" : text.toLowerCase(Locale.ROOT);
        for (Item it : list(c)) {
            if (!it.enabled || !"notification".equals(it.trigger)) continue;
            String m = it.triggerValue == null ? "" : it.triggerValue.trim().toLowerCase(Locale.ROOT);
            if (m.isEmpty() || p.contains(m) || t.contains(m)) run(c, it);
        }
    }

    static void scheduleAll(Context c) {
        AlarmManager am = c.getSystemService(AlarmManager.class);
        List<Item> items = list(c);
        for (int i = 0; i < items.size(); i++) {
            Item it = items.get(i);
            PendingIntent pi = alarm(c, it.id, i);
            if (!it.enabled || !"time".equals(it.trigger)) { am.cancel(pi); continue; }
            long at = nextTimeMillis(it.triggerValue);
            if (at <= 0) { am.cancel(pi); continue; }
            try {
                am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi);
            } catch (Throwable t) {
                try { am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi); } catch (Throwable ignored) {}
            }
        }
    }

    static PendingIntent alarm(Context c, String id, int req) {
        Intent i = new Intent(c, AutomationReceiver.class);
        i.setAction(ACTION_FIRE);
        i.putExtra(EXTRA_ID, id);
        int code = (id == null ? req : id.hashCode());
        return PendingIntent.getBroadcast(c, 10000 + Math.abs(code), i,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
    }

    static long nextTimeMillis(String hhmm) {
        try {
            String[] p = (hhmm == null ? "" : hhmm.trim()).split(":");
            if (p.length != 2) return 0;
            int h = Integer.parseInt(p[0].trim());
            int m = Integer.parseInt(p[1].trim());
            Calendar cal = Calendar.getInstance();
            cal.set(Calendar.SECOND, 0);
            cal.set(Calendar.MILLISECOND, 0);
            cal.set(Calendar.HOUR_OF_DAY, h);
            cal.set(Calendar.MINUTE, m);
            if (cal.getTimeInMillis() <= System.currentTimeMillis()) cal.add(Calendar.DAY_OF_YEAR, 1);
            return cal.getTimeInMillis();
        } catch (Throwable t) {
            return 0;
        }
    }

    static String run(Context c, Item it) {
        try {
            switch (it.action) {
                case "shell":
                    return LocalShell.exec(it.value, 120);
                case "tasker":
                    String err = TaskerBridge.runTask(c, it.value);
                    return err == null ? "ok" : "err: " + err;
                case "open_app": {
                    Intent launch = c.getPackageManager().getLaunchIntentForPackage(it.value == null ? "" : it.value.trim());
                    if (launch == null) return "err: app not found";
                    launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                    c.startActivity(launch);
                    return "ok";
                }
                case "open_url": {
                    String u = it.value == null ? "" : it.value.trim();
                    if (u.isEmpty()) return "err: url missing";
                    Intent i = new Intent(Intent.ACTION_VIEW, Uri.parse(u));
                    i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                    c.startActivity(i);
                    return "ok";
                }
                case "notify": {
                    String msg = it.value == null || it.value.trim().isEmpty() ? (it.name == null ? "Automation" : it.name) : it.value.trim();
                    new android.os.Handler(android.os.Looper.getMainLooper()).post(() ->
                            ChatHub.get(c).add(ChatHub.get(c).sessions.lastUsed(), Bubble.Kind.STEP, "[Automation] " + msg));
                    return "ok";
                }
                case "chat_prompt": {
                    String prompt = it.value == null ? "" : it.value.trim();
                    new android.os.Handler(android.os.Looper.getMainLooper()).post(() -> {
                        Sessions.Session s = ChatHub.get(c).sessions.lastUsed();
                        if (s != null) ChatHub.get(c).send(s, prompt);
                    });
                    return "ok";
                }
                default:
                    return "err: unknown action";
            }
        } catch (Throwable t) {
            Log.w(TAG, "automation failed", t);
            return "err: " + t;
        }
    }
}
