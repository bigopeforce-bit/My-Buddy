package app.bestbuddy.assistant;

import android.content.Context;
import android.content.Intent;
import android.util.Log;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

/** BestBuddy-owned local automations (no external Tasker required). */
final class Automations {
    private static final String TAG = "BestBuddyAuto";

    static final class Item {
        String id = "";
        String name = "";
        boolean enabled = true;
        String trigger = "boot"; // boot | manual
        String action = "shell"; // shell | tasker | open_app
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
                it.action = o.optString("action", "shell");
                it.value = o.optString("value", "");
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

    static void runBoot(Context c) {
        for (Item it : list(c)) {
            if (!it.enabled || !"boot".equals(it.trigger)) continue;
            run(c, it);
        }
    }

    static String run(Context c, Item it) {
        try {
            switch (it.action) {
                case "shell":
                    return LocalShell.exec(it.value, 60);
                case "tasker":
                    String err = TaskerBridge.runTask(c, it.value);
                    return err == null ? "ok" : "err: " + err;
                case "open_app":
                    Intent launch = c.getPackageManager().getLaunchIntentForPackage(it.value);
                    if (launch == null) return "err: app not found";
                    launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                    c.startActivity(launch);
                    return "ok";
                default:
                    return "err: unknown action";
            }
        } catch (Throwable t) {
            Log.w(TAG, "automation failed", t);
            return "err: " + t;
        }
    }
}
