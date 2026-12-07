package app.bestbuddy.assistant;

import android.content.Context;
import android.content.SharedPreferences;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Jarvis command-center state. Each Jarvis manager (the voice chat, or a Jarvis text chat) owns its tasks, a
 * mission (goal / done-when / steps / autopilot) and named teams. State lives in app prefs and is repeated to the
 * model in every message so a long-running manager does not lose track.
 */
final class JarvisManagers {
    static final String VOICE = "voice";

    static final class Step {
        final int n;
        final String text;
        String status; // todo|doing|done|blocked
        String note;

        Step(int n, String text) {
            this.n = n;
            this.text = text == null ? "" : text;
            this.status = "todo";
            this.note = "";
        }

        JSONObject json() throws Exception {
            return new JSONObject().put("n", n).put("text", text).put("status", status).put("note", note);
        }

        static Step of(JSONObject o) {
            Step s = new Step(o.optInt("n"), o.optString("text"));
            s.status = o.optString("status", "todo");
            s.note = o.optString("note", "");
            return s;
        }
    }

    static final class Mission {
        String goal = "";
        String doneWhen = "";
        final List<Step> steps = new ArrayList<>();
        String status = "active"; // active|done|paused
        boolean autopilot;
        String notes = "";
        long updatedAt = System.currentTimeMillis();
        int nudges;

        boolean isEmpty() { return goal.trim().isEmpty() && steps.isEmpty(); }
        boolean isActive() { return !isEmpty() && "active".equals(status); }
        int doneCount() { int n = 0; for (Step s : steps) if ("done".equals(s.status)) n++; return n; }

        JSONObject json() throws Exception {
            JSONArray a = new JSONArray();
            for (Step s : steps) a.put(s.json());
            return new JSONObject().put("goal", goal).put("doneWhen", doneWhen).put("steps", a)
                    .put("status", status).put("autopilot", autopilot).put("notes", notes)
                    .put("updatedAt", updatedAt).put("nudges", nudges);
        }

        static Mission of(JSONObject o) {
            Mission m = new Mission();
            if (o == null) return m;
            m.goal = o.optString("goal", "");
            m.doneWhen = o.optString("doneWhen", "");
            m.status = o.optString("status", "active");
            m.autopilot = o.optBoolean("autopilot", false);
            m.notes = o.optString("notes", "");
            m.updatedAt = o.optLong("updatedAt", System.currentTimeMillis());
            m.nudges = o.optInt("nudges", 0);
            JSONArray a = o.optJSONArray("steps");
            for (int i = 0; a != null && i < a.length(); i++) {
                JSONObject so = a.optJSONObject(i);
                if (so != null) m.steps.add(Step.of(so));
            }
            return m;
        }
    }

    static final class TeamDef {
        String name = "";
        String agent = ""; // claude/codex/opencode/agy/grok/copilot/pi/vibe/muse or ""
        String model = "";
        String role = "";
        String project = "";

        JSONObject json() throws Exception {
            return new JSONObject().put("name", name).put("agent", agent).put("model", model)
                    .put("role", role).put("project", project);
        }

        static TeamDef of(JSONObject o) {
            TeamDef t = new TeamDef();
            if (o == null) return t;
            t.name = o.optString("name", "");
            t.agent = o.optString("agent", "");
            t.model = o.optString("model", "");
            t.role = o.optString("role", "");
            t.project = o.optString("project", "");
            return t;
        }
    }

    static final class Manager {
        final String key;
        String agent = "";
        boolean speak;
        Mission mission = new Mission();
        final List<TeamDef> teams = new ArrayList<>();
        String bootFor = "";
        long createdAt = System.currentTimeMillis();
        long lastSentAt;

        Manager(String key) { this.key = key; }
        boolean isVoice() { return VOICE.equals(key); }

        JSONObject json() throws Exception {
            JSONArray ta = new JSONArray();
            for (TeamDef t : teams) ta.put(t.json());
            return new JSONObject().put("key", key).put("agent", agent).put("speak", speak)
                    .put("mission", mission.json()).put("teams", ta).put("bootFor", bootFor)
                    .put("createdAt", createdAt).put("lastSentAt", lastSentAt);
        }

        static Manager of(JSONObject o) {
            Manager m = new Manager(o.optString("key", ""));
            m.agent = o.optString("agent", "");
            m.speak = o.optBoolean("speak", false);
            m.mission = Mission.of(o.optJSONObject("mission"));
            m.bootFor = o.optString("bootFor", "");
            m.createdAt = o.optLong("createdAt", System.currentTimeMillis());
            m.lastSentAt = o.optLong("lastSentAt", 0);
            JSONArray ta = o.optJSONArray("teams");
            for (int i = 0; ta != null && i < ta.length(); i++) {
                JSONObject to = ta.optJSONObject(i);
                if (to != null) m.teams.add(TeamDef.of(to));
            }
            return m;
        }
    }

    static final class Caller {
        final String key;
        final boolean sure;
        Caller(String key, boolean sure) { this.key = key; this.sure = sure; }
    }

    private static final Map<String, String> SESSION_OWNER = new ConcurrentHashMap<>();
    private static final Set<String> SHARED_SESSIONS = Collections.newSetFromMap(new ConcurrentHashMap<String, Boolean>());

    private static SharedPreferences sp(Context c) {
        return c.getApplicationContext().getSharedPreferences("jarvis_managers", Context.MODE_PRIVATE);
    }

    private static synchronized Map<String, Manager> load(Context c) {
        Map<String, Manager> out = new HashMap<>();
        String raw = sp(c).getString("all", null);
        if (raw == null || raw.isEmpty()) return out;
        try {
            JSONArray a = new JSONArray(raw);
            for (int i = 0; i < a.length(); i++) {
                JSONObject o = a.optJSONObject(i);
                if (o == null) continue;
                Manager m = Manager.of(o);
                if (m.key != null && !m.key.isEmpty()) out.put(m.key, m);
            }
        } catch (Exception ignored) {
        }
        return out;
    }

    private static synchronized void save(Context c, Map<String, Manager> all) {
        JSONArray a = new JSONArray();
        for (Manager m : all.values()) {
            try { a.put(m.json()); } catch (Exception ignored) {}
        }
        sp(c).edit().putString("all", a.toString()).apply();
    }

    static synchronized Manager get(Context c, String key) {
        if (key == null || key.isEmpty()) return null;
        return load(c).get(key);
    }

    static synchronized Manager of(Context c, String key) {
        Map<String, Manager> all = load(c);
        Manager m = all.get(key);
        if (m == null) m = new Manager(key);
        return m;
    }

    static synchronized void put(Context c, Manager m) {
        Map<String, Manager> all = load(c);
        all.put(m.key, m);
        save(c, all);
    }

    static synchronized void remove(Context c, String key) {
        Map<String, Manager> all = load(c);
        if (all.remove(key) != null) save(c, all);
    }

    static synchronized boolean hasVoice(Context c) {
        return load(c).containsKey(VOICE);
    }

    static synchronized List<String> textKeys(Context c) {
        List<String> out = new ArrayList<>();
        for (String k : load(c).keySet()) if (!VOICE.equals(k)) out.add(k);
        return out;
    }

    static synchronized boolean isTextManager(Context c, String id) {
        return id != null && !id.isEmpty() && !VOICE.equals(id) && load(c).containsKey(id);
    }

    static String ownerOrVoice(String owner) {
        if (owner == null || owner.trim().isEmpty()) return VOICE;
        return owner.trim();
    }

    static synchronized TeamDef team(Context c, String owner, String name) {
        if (name == null || name.trim().isEmpty()) return null;
        Manager m = of(c, owner);
        for (TeamDef t : m.teams) if (t.name.equalsIgnoreCase(name.trim())) return t;
        return null;
    }

    static synchronized void upsertTeam(Context c, String owner, TeamDef team) {
        Map<String, Manager> all = load(c);
        Manager m = all.get(owner);
        if (m == null) m = new Manager(owner);
        for (int i = 0; i < m.teams.size(); i++) {
            if (m.teams.get(i).name.equalsIgnoreCase(team.name)) { m.teams.set(i, team); all.put(owner, m); save(c, all); return; }
        }
        m.teams.add(team);
        all.put(owner, m);
        save(c, all);
    }

    static synchronized boolean removeTeam(Context c, String owner, String name) {
        Map<String, Manager> all = load(c);
        Manager m = all.get(owner);
        if (m == null) return false;
        boolean removed = false;
        for (int i = m.teams.size() - 1; i >= 0; i--) {
            if (m.teams.get(i).name.equalsIgnoreCase(name)) { m.teams.remove(i); removed = true; }
        }
        if (removed) { all.put(owner, m); save(c, all); }
        return removed;
    }

    static synchronized void setMission(Context c, String owner, String goal, String doneWhen, List<String> steps, Boolean autopilot) {
        Map<String, Manager> all = load(c);
        Manager m = all.get(owner); if (m == null) m = new Manager(owner);
        Mission mi = new Mission();
        mi.goal = clip(goal, 600);
        mi.doneWhen = clip(doneWhen, 400);
        int n = 0;
        for (String s : steps) {
            String t = s == null ? "" : s.trim();
            if (t.isEmpty()) continue;
            mi.steps.add(new Step(++n, clip(t, 200)));
            if (mi.steps.size() >= 40) break;
        }
        mi.autopilot = autopilot != null ? autopilot : m.mission.autopilot;
        m.mission = mi;
        all.put(owner, m);
        save(c, all);
    }

    static synchronized String updateMission(Context c, String owner, Integer step, String stepStatus, String note,
                                            List<String> addSteps, String status, Boolean autopilot, String notes) {
        Map<String, Manager> all = load(c);
        Manager m = all.get(owner); if (m == null) m = new Manager(owner);
        Mission mi = m.mission;
        List<String> changes = new ArrayList<>();
        boolean progress = false;
        if (step != null) {
            Step found = null;
            for (Step s : mi.steps) if (s.n == step) { found = s; break; }
            if (found != null) {
                if (("done".equals(stepStatus) && !"done".equals(found.status)) || ("doing".equals(stepStatus) && "todo".equals(found.status))) progress = true;
                if (stepStatus != null && !stepStatus.isEmpty()) found.status = stepStatus;
                if (note != null) found.note = clip(note.trim(), 200);
                changes.add("step " + step + (stepStatus != null ? " -> " + stepStatus : ""));
            } else {
                changes.add("no step " + step);
            }
        }
        if (addSteps != null && !addSteps.isEmpty()) {
            int n = 0; for (Step s : mi.steps) n = Math.max(n, s.n);
            int added = 0;
            for (String s : addSteps) {
                String t = s == null ? "" : s.trim();
                if (t.isEmpty()) continue;
                mi.steps.add(new Step(++n, clip(t, 200)));
                added++;
                if (mi.steps.size() >= 40) break;
            }
            if (added > 0) changes.add(added + " step(s) added");
        }
        if (status != null && ("active".equals(status) || "done".equals(status) || "paused".equals(status))) {
            if (!status.equals(mi.status)) progress = true;
            mi.status = status;
            if (!"active".equals(status)) mi.autopilot = false;
            changes.add("mission " + status);
        }
        if (autopilot != null) {
            if (autopilot != mi.autopilot) progress = true;
            mi.autopilot = autopilot;
            changes.add("autopilot " + (autopilot ? "on" : "off"));
        }
        if (notes != null) { mi.notes = clip(notes.trim(), 1500); changes.add("notes saved"); }
        mi.updatedAt = System.currentTimeMillis();
        if (progress) mi.nudges = 0;
        m.mission = mi;
        all.put(owner, m);
        save(c, all);
        if (changes.isEmpty()) return "nothing changed";
        StringBuilder b = new StringBuilder();
        for (String x : changes) { if (b.length() > 0) b.append(", "); b.append(x); }
        return b.toString();
    }

    static synchronized void clearMission(Context c, String owner) {
        Map<String, Manager> all = load(c);
        Manager m = all.get(owner); if (m == null) return;
        m.mission = new Mission();
        all.put(owner, m); save(c, all);
    }

    static synchronized void resetNudges(Context c, String owner) {
        Map<String, Manager> all = load(c);
        Manager m = all.get(owner); if (m == null || m.mission.nudges == 0) return;
        m.mission.nudges = 0; all.put(owner, m); save(c, all);
    }

    static synchronized boolean canNudge(Context c, String owner) {
        Map<String, Manager> all = load(c);
        Manager m = all.get(owner); if (m == null) return false;
        Mission mi = m.mission;
        if (mi == null || !mi.isActive() || !mi.autopilot) return false;
        long now = System.currentTimeMillis();
        // max 6 nudges, spaced out
        if (mi.nudges >= 6) {
            mi.status = "paused"; mi.autopilot = false; mi.notes = (mi.notes == null ? "" : mi.notes + "\n")
                    + "Autopilot paused after repeated nudges with no progress.";
            mi.updatedAt = now;
            m.mission = mi; all.put(owner, m); save(c, all);
            return false;
        }
        long gap = Math.min(5 * 60_000L, 30_000L * (mi.nudges + 1));
        if (now - mi.updatedAt < gap) return false;
        mi.nudges++; mi.updatedAt = now; m.mission = mi; all.put(owner, m); save(c, all);
        return true;
    }

    static synchronized void markSent(Context c, String owner) {
        Map<String, Manager> all = load(c);
        Manager m = all.get(owner); if (m == null) m = new Manager(owner);
        m.lastSentAt = System.currentTimeMillis();
        all.put(owner, m); save(c, all);
    }

    static synchronized void registerTextChat(Context c, String chatId, String agent, boolean speak) {
        if (chatId == null || chatId.trim().isEmpty() || VOICE.equals(chatId)) return;
        Map<String, Manager> all = load(c);
        Manager m = all.get(chatId);
        if (m == null) m = new Manager(chatId);
        if (agent != null && !agent.trim().isEmpty()) m.agent = agent;
        m.speak = speak || m.speak;
        all.put(chatId, m);
        save(c, all);
    }

    static void learnSession(String session, String key, String agent) {
        if (session == null || session.isEmpty() || SHARED_SESSIONS.contains(session)) return;
        // only one-process-per-chat agents can be tied to a connection safely; be conservative: learn only when key is explicit
        String prev = SESSION_OWNER.putIfAbsent(session, key);
        if (prev != null && !prev.equals(key)) { SESSION_OWNER.remove(session); SHARED_SESSIONS.add(session); }
    }

    static Caller resolveCaller(Context c, String arg, String session) {
        String a = arg == null ? "" : arg.trim();
        if (!a.isEmpty()) {
            if (VOICE.equalsIgnoreCase(a)) { learnSession(session, VOICE, null); return new Caller(VOICE, true); }
            if (isTextManager(c, a)) { learnSession(session, a, of(c, a).agent); return new Caller(a, true); }
            if (a.length() >= 6) {
                for (String k : textKeys(c)) if (k.startsWith(a)) { learnSession(session, k, of(c, k).agent); return new Caller(k, true); }
            }
        }
        if (session != null && !session.isEmpty() && !SHARED_SESSIONS.contains(session)) {
            String k = SESSION_OWNER.get(session);
            if (VOICE.equals(k) || isTextManager(c, k)) return new Caller(k, true);
        }
        List<String> texts = textKeys(c);
        if (texts.isEmpty()) return new Caller(VOICE, true);
        if (texts.size() == 1) return new Caller(texts.get(0), true);
        // ambiguous: prefer the most recently active text manager; still not sure
        String recent = VOICE;
        long best = -1;
        for (String k : texts) {
            Manager m = of(c, k);
            if (m.lastSentAt > best) { best = m.lastSentAt; recent = k; }
        }
        return new Caller(recent, false);
    }

    static String nameOf(Context c, String key) {
        if (VOICE.equals(key)) return "the voice Jarvis chat";
        Sessions.Session s = ChatHub.get(c).sessions.find(key);
        if (s != null && s.title != null && !s.title.trim().isEmpty()) return "the Jarvis chat \"" + clip(s.title.trim(), 40) + "\"";
        return "another Jarvis chat";
    }

    static String brief(Context c, String owner) {
        Manager m = of(c, owner);
        StringBuilder b = new StringBuilder();
        b.append("<mission_brief>\n");
        b.append("manager: ").append(owner).append(owner.equals(VOICE) ? " (voice)" : " (text chat)").append("\n");
        if (m.mission.isEmpty()) {
            b.append("mission: (none)\n");
        } else {
            Mission mi = m.mission;
            b.append("mission_status: ").append(mi.status).append("  autopilot: ").append(mi.autopilot ? "on" : "off").append("\n");
            b.append("goal: ").append(mi.goal).append("\n");
            if (!mi.doneWhen.isEmpty()) b.append("done_when: ").append(mi.doneWhen).append("\n");
            if (!mi.steps.isEmpty()) {
                b.append("steps:\n");
                for (Step s : mi.steps) {
                    b.append("  ").append(s.n).append(". [").append(s.status).append("] ").append(s.text);
                    if (s.note != null && !s.note.isEmpty()) b.append(" — ").append(s.note);
                    b.append("\n");
                }
                b.append("progress: ").append(mi.doneCount()).append("/").append(mi.steps.size()).append(" done\n");
            }
            if (!mi.notes.isEmpty()) b.append("notes: ").append(mi.notes).append("\n");
        }
        b.append("teams:\n");
        if (m.teams.isEmpty()) b.append("  (none)\n");
        else for (TeamDef t : m.teams) {
            b.append("  - ").append(t.name).append(" | agent=").append(t.agent.isEmpty() ? "default" : t.agent)
                    .append(" model=").append(t.model.isEmpty() ? "default" : t.model);
            if (!t.project.isEmpty()) b.append(" project=").append(t.project);
            if (!t.role.isEmpty()) b.append(" role=").append(clip(t.role, 160));
            b.append("\n");
        }
        // tasks summary
        List<JarvisTasks.Task> tasks = JarvisTasks.ownedBy(c, owner);
        b.append("tasks:\n");
        if (tasks.isEmpty()) b.append("  (none)\n");
        else for (JarvisTasks.Task t : tasks) {
            String tid = t.id == null ? "" : t.id;
            b.append("  - ").append(tid.substring(0, Math.min(8, tid.length()))).append(" [").append(t.state.label).append("] ")
                    .append(t.title);
            if (t.team != null && !t.team.isEmpty()) b.append(" team=").append(t.team);
            if (t.note != null && !t.note.isEmpty()) b.append(" — ").append(clip(t.note, 120));
            b.append("\n");
        }
        b.append("</mission_brief>");
        return b.toString();
    }

    private static String clip(String s, int n) {
        if (s == null) return "";
        return s.length() > n ? s.substring(0, n) : s;
    }
}
