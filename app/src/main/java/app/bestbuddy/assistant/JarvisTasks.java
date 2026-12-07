package app.bestbuddy.assistant;

import android.content.Context;
import android.content.SharedPreferences;
import android.os.Handler;
import android.os.Looper;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Jarvis-managed work. Each task is a normal BestBuddy chat (its own agent session) owned by a Jarvis manager.
 * The manager gets news when the task finishes, fails, or needs the user.
 */
final class JarvisTasks {
    static final int RESULT_MAX = 3500;

    enum State {
        STARTING("starting"), RUNNING("running"), WAITING_INPUT("waiting_input"), DONE("done"), FAILED("failed"), STOPPED("stopped");
        final String label;
        State(String label) { this.label = label; }
        boolean active() { return this == STARTING || this == RUNNING || this == WAITING_INPUT; }
    }

    static final class Task {
        final String id;      // chat/session id
        final String agent;
        String title;
        String goal;
        String project;
        String owner;         // JarvisManagers.VOICE or manager chat id
        String team;
        State state = State.STARTING;
        long createdAt = System.currentTimeMillis();
        long updatedAt = System.currentTimeMillis();
        String note = "";
        String result = "";
        int resultChars;
        boolean reported;
        boolean adopted;
        int followUps;

        Task(String id, String agent, String title, String goal, String owner) {
            this.id = id;
            this.agent = agent == null ? "" : agent;
            this.title = title == null ? "" : title;
            this.goal = goal == null ? "" : goal;
            this.owner = owner == null ? JarvisManagers.VOICE : owner;
        }

        JSONObject json() throws Exception {
            return new JSONObject().put("id", id).put("agent", agent).put("title", title).put("goal", goal)
                    .put("project", project == null ? "" : project).put("owner", owner).put("team", team == null ? "" : team)
                    .put("state", state.name()).put("createdAt", createdAt).put("updatedAt", updatedAt)
                    .put("note", note).put("result", clipEnd(result, RESULT_MAX)).put("resultChars", resultChars)
                    .put("reported", reported).put("adopted", adopted).put("followUps", followUps);
        }

        static Task of(JSONObject o) {
            Task t = new Task(o.optString("id"), o.optString("agent"), o.optString("title"), o.optString("goal"), o.optString("owner", JarvisManagers.VOICE));
            t.project = o.optString("project", "");
            t.team = o.optString("team", "");
            try { t.state = State.valueOf(o.optString("state", "DONE")); } catch (Exception ignored) { t.state = State.DONE; }
            t.createdAt = o.optLong("createdAt", System.currentTimeMillis());
            t.updatedAt = o.optLong("updatedAt", System.currentTimeMillis());
            t.note = o.optString("note", "");
            t.result = o.optString("result", "");
            t.resultChars = o.optInt("resultChars", t.result.length());
            t.reported = o.optBoolean("reported", true);
            t.adopted = o.optBoolean("adopted", false);
            t.followUps = o.optInt("followUps", 0);
            return t;
        }
    }

    private static final Object LOCK = new Object();
    private static final ConcurrentHashMap<String, Boolean> WATCHING = new ConcurrentHashMap<>();

    private static SharedPreferences sp(Context c) {
        return c.getApplicationContext().getSharedPreferences("jarvis_tasks", Context.MODE_PRIVATE);
    }

    private static List<Task> load(Context c) {
        List<Task> out = new ArrayList<>();
        String raw = sp(c).getString("list", null);
        if (raw == null || raw.isEmpty()) return out;
        try {
            JSONArray a = new JSONArray(raw);
            for (int i = 0; i < a.length(); i++) {
                JSONObject o = a.optJSONObject(i);
                if (o != null && !o.optString("id").isEmpty()) out.add(Task.of(o));
            }
        } catch (Exception ignored) {}
        return out;
    }

    private static void save(Context c, List<Task> all) {
        // keep newest 80
        Collections.sort(all, new Comparator<Task>() { public int compare(Task a, Task b) { return Long.compare(b.createdAt, a.createdAt); } });
        if (all.size() > 80) all = new ArrayList<>(all.subList(0, 80));
        JSONArray a = new JSONArray();
        for (Task t : all) { try { a.put(t.json()); } catch (Exception ignored) {} }
        sp(c).edit().putString("list", a.toString()).apply();
    }

    static List<Task> all(Context c) { synchronized (LOCK) { return load(c); } }

    static Task find(Context c, String id) {
        if (id == null) return null;
        String needle = id.trim();
        if (needle.isEmpty()) return null;
        synchronized (LOCK) {
            for (Task t : load(c)) if (t.id.equals(needle) || (needle.length() >= 4 && t.id.startsWith(needle))) return t;
        }
        return null;
    }

    static List<Task> ownedBy(Context c, String owner) {
        List<Task> out = new ArrayList<>();
        synchronized (LOCK) {
            for (Task t : load(c)) if (owner.equals(JarvisManagers.ownerOrVoice(t.owner))) out.add(t);
        }
        return out;
    }

    static void put(Context c, Task t) {
        synchronized (LOCK) {
            List<Task> all = load(c);
            boolean found = false;
            for (int i = 0; i < all.size(); i++) if (all.get(i).id.equals(t.id)) { all.set(i, t); found = true; break; }
            if (!found) all.add(0, t);
            save(c, all);
        }
    }

    static void remove(Context c, String id) {
        synchronized (LOCK) {
            List<Task> all = load(c);
            for (int i = all.size() - 1; i >= 0; i--) if (all.get(i).id.equals(id)) all.remove(i);
            save(c, all);
        }
    }

    static Task adopt(Context c, ChatHub hub, Sessions.Session ses, String owner, String goal, String title, String team) {
        Task t = find(c, ses.id);
        if (t == null) t = new Task(ses.id, ses.backend, title == null || title.isEmpty() ? (ses.title == null || ses.title.isEmpty() ? "Task" : ses.title) : title, goal == null ? "" : goal, JarvisManagers.ownerOrVoice(owner));
        t.owner = JarvisManagers.ownerOrVoice(owner);
        t.title = title == null || title.isEmpty() ? t.title : title;
        if (goal != null && !goal.isEmpty()) t.goal = goal;
        t.team = team == null ? t.team : team;
        t.project = ses.folder;
        t.state = ses.running ? State.RUNNING : State.DONE;
        t.updatedAt = System.currentTimeMillis();
        t.note = "Adopted";
        put(c, t);
        watch(c, hub, t.id);
        return t;
    }

    static Task start(Context c, ChatHub hub, String owner, String agent, String model, String goal, String title, String project, String team, String brief) {
        String a = agent == null || agent.trim().isEmpty() ? "opencode" : agent.trim().toLowerCase(java.util.Locale.ROOT);
        // normalize aliases
        if ("antigravity".equals(a) || "ag".equals(a)) a = "agy";
        if ("deepseek".equals(a) || "deepseek harness".equals(a)) a = "dsh";
        Sessions.Session ses = hub.sessions.create(a, false, true);
        ses.title = (title != null && !title.trim().isEmpty()) ? clip(title.trim(), 60) : shortTitle(goal);
        ses.model = model == null ? "" : model.trim();
        if (project != null && !project.trim().isEmpty()) ses.folder = project.trim();
        ses.wantsOwn = false;
        hub.sessions.save(ses);
        hub.changed();
        Task t = new Task(ses.id, a, ses.title, goal == null ? "" : goal.trim(), JarvisManagers.ownerOrVoice(owner));
        t.project = ses.folder;
        t.team = team == null ? "" : team.trim();
        t.note = "Started";
        t.state = State.STARTING;
        put(c, t);
        String prompt = (brief != null && !brief.trim().isEmpty() ? brief.trim() + "\n\n" : "") + (goal == null ? "" : goal.trim());
        hub.send(ses, prompt);
        watch(c, hub, t.id);
        return t;
    }

    static String reply(Context c, ChatHub hub, String id, String message, boolean interrupt) {
        Task t = find(c, id);
        if (t == null) return "No task with that id. Use jarvis_task_list.";
        Sessions.Session ses = hub.sessions.find(t.id);
        if (ses == null) return "That task's chat no longer exists.";
        String text = message == null ? "" : message.trim();
        if (text.isEmpty()) return "The message is empty.";
        if (ses.running && !interrupt) return "The task is still working. Pass interrupt=true to stop it and send this instead, or wait for it to finish.";
        if (ses.running) {
            hub.stop(ses);
            // best-effort: don't block main thread; agent may still be stopping, send will queue/fail gracefully
        }
        t.followUps++;
        t.state = State.STARTING;
        t.updatedAt = System.currentTimeMillis();
        t.note = "Follow-up sent";
        t.reported = true;
        t.result = "";
        t.resultChars = 0;
        put(c, t);
        String err = hub.send(ses, text);
        watch(c, hub, t.id);
        return err == null ? "Sent to the task." : ("Could not send: " + err);
    }

    static String stop(Context c, ChatHub hub, String id) {
        Task t = find(c, id);
        if (t == null) return "No task with that id.";
        Sessions.Session ses = hub.sessions.find(t.id);
        if (ses != null && ses.running) hub.stop(ses);
        t.state = State.STOPPED;
        t.updatedAt = System.currentTimeMillis();
        t.note = "Stopped";
        t.reported = true;
        put(c, t);
        return "Stopped.";
    }

    static void watch(Context c, ChatHub hub, String taskId) {
        if (taskId == null || taskId.isEmpty()) return;
        if (WATCHING.putIfAbsent(taskId, Boolean.TRUE) != null) return;
        final Context app = c.getApplicationContext();
        final Handler h = new Handler(Looper.getMainLooper());
        h.post(new Runnable() {
            int quiet = 0;
            int lastMsgCount = -1;
            long lastProgressAt = System.currentTimeMillis();
            boolean stalledSent = false;
            @Override public void run() {
                Task t = find(app, taskId);
                if (t == null) { WATCHING.remove(taskId); return; }
                Sessions.Session ses = hub.sessions.find(taskId);
                if (ses == null) {
                    t.state = State.FAILED; t.note = "Chat missing"; t.updatedAt = System.currentTimeMillis(); t.reported = false;
                    put(app, t); WATCHING.remove(taskId); JarvisEvents.onTaskEvent(app, t, "failed"); return;
                }
                boolean running = ses.running;
                // If this task chat is waiting for a user card (ask/confirm), surface it to Jarvis.
                Bubble.Pending p = pendingFor(app, ses.id);
                if (p != null) {
                    quiet = 0;
                    String note = p.ask ? ("Waiting for answer: " + clip(p.text, 180)) : ("Needs approval: " + clip(p.text, 180));
                    boolean changed = (t.state != State.WAITING_INPUT) || !note.equals(t.note);
                    t.state = State.WAITING_INPUT;
                    t.note = note;
                    if (p.ask && p.options != null && !p.options.isEmpty()) {
                        StringBuilder opts = new StringBuilder();
                        for (int i = 0; i < p.options.size(); i++) { if (i>0) opts.append(" | "); opts.append(p.options.get(i)); }
                        t.result = clipEnd("Question: " + p.text + "\nOptions: " + opts, RESULT_MAX);
                        t.resultChars = t.result.length();
                    } else {
                        t.result = clipEnd((p.ask ? "Question: " : "Approval: ") + p.text, RESULT_MAX);
                        t.resultChars = t.result.length();
                    }
                    t.updatedAt = System.currentTimeMillis();
                    if (changed || !t.reported) {
                        t.reported = false;
                        put(app, t);
                        JarvisEvents.onTaskEvent(app, t, p.ask ? "needs_answer" : "needs_approval");
                        t.reported = true;
                        put(app, t);
                    } else {
                        put(app, t);
                    }
                    h.postDelayed(this, 2000);
                    return;
                }
                if (running) {
                    quiet = 0;
                    int mc = ses.messages == null ? 0 : ses.messages.size();
                    if (mc != lastMsgCount) { lastMsgCount = mc; lastProgressAt = System.currentTimeMillis(); stalledSent = false; }
                    if (t.state != State.RUNNING) { t.state = State.RUNNING; t.note = "Working"; t.updatedAt = System.currentTimeMillis(); put(app, t); }
                    long idle = System.currentTimeMillis() - lastProgressAt;
                    if (!stalledSent && idle > 90_000L) {
                        stalledSent = true;
                        t.note = "Running but no new messages for " + (idle/1000) + "s";
                        t.updatedAt = System.currentTimeMillis();
                        put(app, t);
                        JarvisEvents.onTaskEvent(app, t, "stalled");
                    }
                    h.postDelayed(this, 1500);
                    return;
                }
                // not running: if it was starting/running/waiting, it's done/failed
                if (t.state == State.STARTING || t.state == State.RUNNING || t.state == State.WAITING_INPUT) {
                    // wait a little for message settle
                    if (quiet < 2) { quiet++; h.postDelayed(this, 800); return; }
                    String last = lastAssistant(ses);
                    boolean err = lastLooksLikeError(last, ses);
                    t.result = clipEnd(last, RESULT_MAX);
                    t.resultChars = last.length();
                    t.state = err ? State.FAILED : State.DONE;
                    t.note = err ? "Failed" : "Finished";
                    t.updatedAt = System.currentTimeMillis();
                    t.reported = false;
                    put(app, t);
                    WATCHING.remove(taskId);
                    JarvisEvents.onTaskEvent(app, t, err ? "failed" : "done");
                    return;
                }
                WATCHING.remove(taskId);
            }
        });
    }

    static void resumeWatching(Context c, ChatHub hub) {
        for (Task t : all(c)) {
            if (t.state.active()) watch(c, hub, t.id);
            else if (!t.reported && (t.state == State.DONE || t.state == State.FAILED || t.state == State.STOPPED)) {
                t.reported = true; put(c, t);
                JarvisEvents.onTaskEvent(c, t, t.state == State.FAILED ? "failed" : t.state == State.STOPPED ? "stopped" : "done");
            }
        }
    }

    static boolean hasActive(Context c, String owner) {
        for (Task t : ownedBy(c, owner)) if (t.state.active()) return true;
        return false;
    }

    static String lastAssistant(Sessions.Session ses) {
        for (int i = ses.messages.size() - 1; i >= 0; i--) {
            Sessions.Msg m = ses.messages.get(i);
            if (m.kind == Bubble.Kind.BUDDY && m.text != null && !m.text.trim().isEmpty()) return m.text.trim();
        }
        // fallback to last error/note
        for (int i = ses.messages.size() - 1; i >= 0; i--) {
            Sessions.Msg m = ses.messages.get(i);
            if ((m.kind == Bubble.Kind.ERROR || m.kind == Bubble.Kind.NOTE) && m.text != null) return m.text.trim();
        }
        return "";
    }

    static Bubble.Pending pendingFor(Context c, String chatId) {
        try { return Bubble.pendingFor(c, chatId); } catch (Throwable ignored) { return null; }
    }

    private static boolean lastLooksLikeError(String text, Sessions.Session ses) {
        if (text == null) return false;
        String t = text.toLowerCase(java.util.Locale.ROOT);
        // if last message kind was ERROR, treat as failed
        for (int i = ses.messages.size() - 1; i >= 0; i--) {
            Sessions.Msg m = ses.messages.get(i);
            if (m.kind == Bubble.Kind.BUDDY) return false;
            if (m.kind == Bubble.Kind.ERROR) return true;
        }
        return t.contains("error:") || t.startsWith("could not ");
    }

    private static String shortTitle(String text) {
        if (text == null) return "Task";
        String t = text.trim().replace('\n', ' ');
        if (t.length() > 48) t = t.substring(0, 48).trim() + "…";
        return t.isEmpty() ? "Task" : t;
    }

    static String clip(String s, int n) {
        if (s == null) return "";
        return s.length() > n ? s.substring(0, n) : s;
    }

    static String clipEnd(String s, int max) {
        if (s == null) return "";
        return s.length() > max ? "…" + s.substring(s.length() - max) : s;
    }
}
