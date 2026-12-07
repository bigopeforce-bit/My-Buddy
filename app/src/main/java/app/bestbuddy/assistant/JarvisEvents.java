package app.bestbuddy.assistant;

import android.content.Context;
import android.os.Handler;
import android.os.Looper;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;

/**
 * News from Jarvis tasks/teams delivered to the owning Jarvis manager chat as a user message.
 * Events are batched so the manager isn't spammed.
 */
final class JarvisEvents {
    static final class Event {
        final String owner;
        final String kind;   // task_done|task_failed|task_stopped|note
        final String taskId;
        final String taskTitle;
        final String agent;
        final String text;
        final long at = System.currentTimeMillis();

        Event(String owner, String kind, String taskId, String taskTitle, String agent, String text) {
            this.owner = JarvisManagers.ownerOrVoice(owner);
            this.kind = kind;
            this.taskId = taskId == null ? "" : taskId;
            this.taskTitle = taskTitle == null ? "" : taskTitle;
            this.agent = agent == null ? "" : agent;
            this.text = text == null ? "" : text;
        }

        JSONObject json() throws Exception {
            return new JSONObject().put("kind", kind).put("taskId", taskId).put("taskTitle", taskTitle)
                    .put("agent", agent).put("text", text).put("at", at);
        }
    }

    private static final Object LOCK = new Object();
    private static final Map<String, List<Event>> QUEUES = new HashMap<>();
    private static final Map<String, Runnable> PENDING = new HashMap<>();
    private static final long BATCH_MS = 3500;

    static void onTaskEvent(Context c, JarvisTasks.Task t, String kind) {
        if (t == null) return;
        String owner = JarvisManagers.ownerOrVoice(t.owner);
        String head;
        if ("done".equals(kind)) head = "Task finished";
        else if ("failed".equals(kind)) head = "Task failed";
        else if ("needs_approval".equals(kind)) head = "Task needs approval";
        else if ("needs_answer".equals(kind)) head = "Task needs answer";
        else if ("stalled".equals(kind)) head = "Task may be stalled";
        else head = "Task update";
        StringBuilder body = new StringBuilder();
        body.append(head).append(": ").append(t.title).append(" (").append(t.agent).append(", id ").append(shortId(t.id)).append(")\n");
        if (t.goal != null && !t.goal.isEmpty()) body.append("Goal: ").append(clip(t.goal, 220)).append("\n");
        if (t.result != null && !t.result.isEmpty()) {
            body.append("Result:\n").append(t.resultChars > JarvisTasks.RESULT_MAX ? JarvisTasks.clipEnd(t.result, JarvisTasks.RESULT_MAX) : t.result);
        } else if (t.note != null) {
            body.append("Note: ").append(t.note);
        }
        enqueue(c.getApplicationContext(), new Event(owner, "task_" + kind, t.id, t.title, t.agent, body.toString()));
        maybeNudge(c.getApplicationContext(), owner);
    }

    private static void maybeNudge(Context app, String owner) {
        try {
            JarvisManagers.Manager m = JarvisManagers.of(app, owner);
            JarvisManagers.Mission mi = m.mission;
            if (mi == null || !mi.isActive() || !mi.autopilot) return;
            // only nudge when no active tasks remain
            for (JarvisTasks.Task t : JarvisTasks.ownedBy(app, owner)) if (t.state.active()) return;
            if (!JarvisManagers.canNudge(app, owner)) {
                // canNudge may have paused it; notify once
                JarvisManagers.Manager m2 = JarvisManagers.of(app, owner);
                if (m2.mission != null && "paused".equals(m2.mission.status) && m2.mission.notes != null && m2.mission.notes.contains("Autopilot paused")) {
                    enqueue(app, new Event(owner, "autopilot_paused", "", "", "", "Autopilot paused after repeated nudges with no progress.\n" + JarvisManagers.brief(app, owner)));
                }
                return;
            }
            String nudge = "Mission autopilot nudge: no active tasks are running, but mission is still active.\n"
                    + JarvisManagers.brief(app, owner) + "\n\n"
                    + "Continue: delegate the next step, verify results, or if done_when is met call jarvis_mission_update(status=\"done\") and report. "
                    + "If blocked, explain what you need from the user. Then END YOUR TURN.";
            enqueue(app, new Event(owner, "nudge", "", "", "", nudge));
        } catch (Exception ignored) {}
    }

    static void post(Context c, String owner, String kind, String text) {
        enqueue(c.getApplicationContext(), new Event(owner, kind, "", "", "", text));
    }

    private static void enqueue(Context app, Event e) {
        synchronized (LOCK) {
            List<Event> q = QUEUES.get(e.owner);
            if (q == null) { q = new ArrayList<>(); QUEUES.put(e.owner, q); }
            q.add(e);
            if (PENDING.containsKey(e.owner)) return;
            Handler h = new Handler(Looper.getMainLooper());
            Runnable r = new Runnable() { @Override public void run() { flush(app, e.owner); } };
            PENDING.put(e.owner, r);
            h.postDelayed(r, BATCH_MS);
        }
    }

    private static void flush(Context app, String owner) {
        List<Event> batch;
        synchronized (LOCK) {
            PENDING.remove(owner);
            batch = QUEUES.remove(owner);
        }
        if (batch == null || batch.isEmpty()) return;
        deliver(app, owner, batch);
    }

    private static void deliver(Context app, String owner, List<Event> batch) {
        if (JarvisManagers.VOICE.equals(owner)) {
            deliverVoice(app, batch);
            return;
        }
        ChatHub hub = ChatHub.get(app);
        Sessions.Session ses = hub.sessions.find(owner);
        if (ses == null) {
            deliverVoice(app, batch);
            return;
        }
        String msg = format(batch);
        // if busy, queue as note so it arrives at next tool activity; else send as a user turn
        if (ses.running) {
            hub.addNote(ses, msg);
        } else {
            String prompt = "<jarvis_events>\n" + msg + "\n</jarvis_events>\n\n"
                    + JarvisManagers.brief(app, owner) + "\n\n"
                    + "Jarvis news arrived (above). Review it, update mission/task state if needed, and decide the next step. "
                    + "If a task needs approval/answer, use jarvis_task_answer when appropriate. "
                    + "If the work is done, report clearly. If a task needs follow-up, act on it. Then END YOUR TURN (no wait/poll loops).";
            hub.send(ses, prompt);
        }
    }

    private static void deliverVoice(Context app, List<Event> batch) {
        String summary = formatShort(batch);
        // speak when voice replies are enabled or when voice Jarvis is in use
        try {
            if (Prefs.speakReplies(app) || JarvisManagers.hasVoice(app)) Voice.speak(app, summary);
        } catch (Exception ignored) {}
        try {
            WorkNotice.showJarvis(app, "Jarvis", summary);
        } catch (Throwable ignored) {}
    }

    private static String format(List<Event> batch) {
        StringBuilder b = new StringBuilder();
        b.append("Jarvis updates (").append(batch.size()).append("):\n\n");
        for (int i = 0; i < batch.size(); i++) {
            Event e = batch.get(i);
            if (batch.size() > 1) b.append(i + 1).append(". ");
            b.append(e.text).append("\n\n");
        }
        b.append("Use jarvis_task_list/jarvis_task_read for details, jarvis_task_reply to follow up, jarvis_task_answer for pending ask/approval cards, jarvis_mission_update to track progress.");
        return b.toString().trim();
    }

    private static String formatShort(List<Event> batch) {
        if (batch.size() == 1) {
            Event e = batch.get(0);
            String t = e.taskTitle.isEmpty() ? "Jarvis update" : e.taskTitle;
            String k = e.kind.replace("task_", "");
            return t + ": " + k + ". " + clip(e.text, 180);
        }
        return batch.size() + " Jarvis updates. Open BestBuddy to see them.";
    }

    private static String shortId(String id) {
        if (id == null) return "";
        return id.length() > 8 ? id.substring(0, 8) : id;
    }

    private static String clip(String s, int n) {
        if (s == null) return "";
        s = s.replace('\n', ' ').trim();
        return s.length() > n ? s.substring(0, n) + "…" : s;
    }
}
