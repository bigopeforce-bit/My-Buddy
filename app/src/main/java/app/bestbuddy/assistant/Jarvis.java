package app.bestbuddy.assistant;

import android.content.Context;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/** BestBuddy Jarvis MCP control plane (/jarvis). Exposes manager/mission/task/team controls. */
final class Jarvis {
    static final String INSTRUCTIONS =
            "BestBuddy Jarvis control tools. Use these to act as a manager: set a mission, register teams, start/reply/stop tasks, "
            + "and report status. Tasks are BestBuddy chats owned by this manager. "
            + "When you start a task, give a clear goal and include role/context in brief if needed. "
            + "Prefer jarvis_task_start for delegated work; use jarvis_task_reply to follow up; jarvis_task_stop to interrupt. "
            + "Mission state is persisted and included in jarvis_status/jarvis_mission_get.";

    private static final Set<String> AGENTS = new HashSet<>(Arrays.asList(
            "claude", "codex", "opencode", "agy", "grok", "copilot", "pi", "vibe", "muse", "dsh"));

    private Jarvis() {}

    static JSONArray tools() throws Exception {
        JSONArray t = new JSONArray();
        JSONObject callerProp = props().put("caller", strProp("Manager id (optional). Use 'voice' for voice Jarvis, or a Jarvis chat id. Omit when called from a Jarvis chat session."))
                .put("manager_id", strProp("Alias for caller."));
        t.put(tool("jarvis_help",
                "Show Jarvis manager guide and available commands.",
                props()));

        t.put(tool("jarvis_status",
                "Get Jarvis state for this manager: mission, teams, tasks, and identity. Call this first.",
                callerProp));

        t.put(tool("jarvis_mission_get", "Get the current mission for this manager.",
                props().put("caller", strProp("Manager id (optional)."))));

        t.put(tool("jarvis_mission_set",
                "Set/replace the mission goal, done condition, and steps.",
                props().put("caller", strProp("Manager id (optional)."))
                        .put("goal", strProp("The mission goal."))
                        .put("done_when", strProp("What 'done' means (optional)."))
                        .put("steps", arrProp("Ordered mission steps (strings)."))
                        .put("autopilot", boolProp("Whether autopilot is on (optional).")),
                "goal"));

        t.put(tool("jarvis_mission_update",
                "Update mission progress/notes/status.",
                props().put("caller", strProp("Manager id (optional)."))
                        .put("step", intProp("Step number to update (optional)."))
                        .put("step_status", strProp("todo|doing|done|blocked (optional)."))
                        .put("note", strProp("Note for the step (optional)."))
                        .put("add_steps", arrProp("Append new steps (strings, optional)."))
                        .put("status", strProp("active|done|paused (optional)."))
                        .put("autopilot", boolProp("Turn autopilot on/off (optional)."))
                        .put("notes", strProp("Mission notes (optional)."))));

        t.put(tool("jarvis_mission_clear", "Clear the current mission.",
                props().put("caller", strProp("Manager id (optional)."))));

        t.put(tool("jarvis_team_register",
                "Register or update a named team preset for this manager (agent/model/role/project).",
                props().put("caller", strProp("Manager id (optional)."))
                        .put("name", strProp("Team name."))
                        .put("agent", strProp("Agent id: claude|codex|opencode|agy|grok|copilot|pi|vibe|muse."))
                        .put("model", strProp("Model id/name for that agent (optional)."))
                        .put("role", strProp("What this team is for / system role (optional)."))
                        .put("project", strProp("Project folder/path inside workspace (optional).")),
                "name"));

        t.put(tool("jarvis_team_list", "List teams registered for this manager.",
                props().put("caller", strProp("Manager id (optional)."))));

        t.put(tool("jarvis_team_remove", "Remove a team preset.",
                props().put("caller", strProp("Manager id (optional)."))
                        .put("name", strProp("Team name.")),
                "name"));

        t.put(tool("jarvis_task_list", "List Jarvis tasks owned by this manager.",
                props().put("caller", strProp("Manager id (optional)."))));

        t.put(tool("jarvis_task_read", "Read a task's details and latest result.",
                props().put("caller", strProp("Manager id (optional)."))
                        .put("id", strProp("Task id (or prefix).")),
                "id"));

        t.put(tool("jarvis_task_answer",
                "Answer a task's pending question/ask card (or provide free-form text).",
                props().put("caller", strProp("Manager id (optional)."))
                        .put("id", strProp("Task id."))
                        .put("answer", strProp("Answer text / option label."))
                        .put("approve", boolProp("For approval cards: true=approve, false=deny (optional).")),
                "id"));

        t.put(tool("jarvis_task_start",
                "Start a delegated task (a new BestBuddy agent chat) owned by this manager.",
                props().put("caller", strProp("Manager id (optional)."))
                        .put("goal", strProp("The task goal / prompt."))
                        .put("title", strProp("Short task title (optional)."))
                        .put("agent", strProp("Agent id (optional; uses team/default)."))
                        .put("model", strProp("Model id (optional)."))
                        .put("project", strProp("Project folder/path (optional)."))
                        .put("team", strProp("Registered team name to use (optional)."))
                        .put("brief", strProp("Extra role/context prepended to the goal (optional).")),
                "goal"));

        t.put(tool("jarvis_task_reply",
                "Send a follow-up message to a task. Optionally interrupt a running task first.",
                props().put("caller", strProp("Manager id (optional)."))
                        .put("id", strProp("Task id."))
                        .put("message", strProp("Message to send."))
                        .put("interrupt", boolProp("Stop current run first if running (default false).")),
                "id", "message"));

        t.put(tool("jarvis_task_stop", "Stop a running task.",
                props().put("caller", strProp("Manager id (optional)."))
                        .put("id", strProp("Task id.")),
                "id"));

        t.put(tool("jarvis_task_close", "Forget a finished/stopped task from Jarvis list (chat remains).",
                props().put("caller", strProp("Manager id (optional)."))
                        .put("id", strProp("Task id.")),
                "id"));

        t.put(tool("jarvis_task_open",
                "Open/focus a task's chat in BestBuddy UI (returns the chat id).",
                props().put("caller", strProp("Manager id (optional)."))
                        .put("id", strProp("Task id.")),
                "id"));

        t.put(tool("jarvis_task_adopt",
                "Adopt an existing BestBuddy chat as a Jarvis task owned by this manager (for chats started manually).",
                props().put("caller", strProp("Manager id (optional)."))
                        .put("chat_id", strProp("Existing chat id to adopt."))
                        .put("title", strProp("Task title (optional)."))
                        .put("goal", strProp("Task goal/context (optional)."))
                        .put("team", strProp("Team name (optional).")),
                "chat_id"));

        t.put(tool("jarvis_report",
                "Post a short Jarvis note/event to this manager (for logging).",
                props().put("caller", strProp("Manager id (optional).")).put("manager_id", strProp("Alias for caller."))
                        .put("text", strProp("Note text.")),
                "text"));

        t.put(tool("jarvis_speak",
                "Speak a short status/update out loud on the device (TTS) and also post it as a Jarvis note.",
                props().put("caller", strProp("Manager id (optional).")).put("manager_id", strProp("Alias for caller."))
                        .put("text", strProp("Text to speak.")),
                "text"));

        return t;
    }

    static JSONObject call(Context c, McpServer.Handler handler, String name, JSONObject args) throws Exception {
        final JSONObject[] out = new JSONObject[1];
        final Exception[] err = new Exception[1];
        java.util.concurrent.CountDownLatch latch = new java.util.concurrent.CountDownLatch(1);
        android.os.Handler main = new android.os.Handler(android.os.Looper.getMainLooper());
        main.post(() -> {
            try {
                out[0] = callOnMain(c, handler, name, args);
            } catch (Exception e) {
                err[0] = e;
            } finally {
                latch.countDown();
            }
        });
        if (!latch.await(120, java.util.concurrent.TimeUnit.SECONDS)) return err("Jarvis call timed out.");
        if (err[0] != null) throw err[0];
        return out[0];
    }

    private static JSONObject callOnMain(Context c, McpServer.Handler handler, String name, JSONObject args) throws Exception {
        ChatHub hub = ChatHub.get(c);
        String session = args.optString("_mcp_session", null);
        String callerArg = args.optString("caller", null);
        if ((callerArg == null || callerArg.trim().isEmpty()) && args.has("manager_id")) callerArg = args.optString("manager_id", null);
        String owner = resolveOwner(c, callerArg, session);

        // aliases for papyGem-style names
        if ("jarvis_task_get".equals(name)) name = "jarvis_task_read";
        if ("jarvis_team_create".equals(name)) name = "jarvis_team_register";
        if ("jarvis_team_delete".equals(name)) name = "jarvis_team_remove";
        if ("jarvis_mission_get".equals(name) && args.has("owner")) { /* no-op */ }
        switch (name) {
            case "jarvis_help":
                return ok(INSTRUCTIONS + "\n\nTools: jarvis_status, jarvis_mission_get/set/update/clear, jarvis_team_register/list/remove, jarvis_task_start/list/read/reply/answer/stop/close/open/adopt, jarvis_report, jarvis_speak. "
                        + "Task results/approval/answer requests arrive as <jarvis_events> to this manager chat. Use jarvis_task_answer for pending ask/approval cards. End your turn after handling events (no wait/poll loops).");
            case "jarvis_status":
                return ok(status(c, hub, owner));
            case "jarvis_mission_get":
                return ok(JarvisManagers.brief(c, owner)); // includes mission; simple and useful
            case "jarvis_mission_set": {
                String goal = req(args, "goal");
                String doneWhen = args.optString("done_when", "");
                List<String> steps = strList(args.optJSONArray("steps"));
                Boolean autopilot = args.has("autopilot") ? args.optBoolean("autopilot") : null;
                JarvisManagers.setMission(c, owner, goal, doneWhen, steps, autopilot);
                JarvisManagers.markSent(c, owner);
                return ok("Mission set.\n\n" + JarvisManagers.brief(c, owner));
            }
            case "jarvis_mission_update": {
                Integer step = args.has("step") ? args.optInt("step") : null;
                String stepStatus = opt(args, "step_status");
                String note = args.has("note") ? args.optString("note", "") : null;
                List<String> addSteps = args.has("add_steps") ? strList(args.optJSONArray("add_steps")) : null;
                String status = opt(args, "status");
                Boolean autopilot = args.has("autopilot") ? args.optBoolean("autopilot") : null;
                String notes = args.has("notes") ? args.optString("notes", "") : null;
                String res = JarvisManagers.updateMission(c, owner, step, stepStatus, note, addSteps, status, autopilot, notes);
                JarvisManagers.markSent(c, owner);
                return ok(res + "\n\n" + JarvisManagers.brief(c, owner));
            }
            case "jarvis_mission_clear":
                JarvisManagers.clearMission(c, owner);
                return ok("Mission cleared.");
            case "jarvis_team_register": {
                JarvisManagers.TeamDef t = new JarvisManagers.TeamDef();
                t.name = req(args, "name").trim();
                t.agent = normAgent(args.optString("agent", ""));
                t.model = args.optString("model", "").trim();
                t.role = args.optString("role", "").trim();
                t.project = args.optString("project", "").trim();
                JarvisManagers.upsertTeam(c, owner, t);
                return ok("Team saved: " + t.name + " (agent=" + (t.agent.isEmpty() ? "default" : t.agent)
                        + ", model=" + (t.model.isEmpty() ? "default" : t.model) + ")");
            }
            case "jarvis_team_list": {
                JarvisManagers.Manager m = JarvisManagers.of(c, owner);
                if (m.teams.isEmpty()) return ok("No teams registered.");
                StringBuilder b = new StringBuilder();
                for (JarvisManagers.TeamDef t : m.teams) {
                    b.append("- ").append(t.name).append(" | agent=").append(t.agent.isEmpty() ? "default" : t.agent)
                            .append(" model=").append(t.model.isEmpty() ? "default" : t.model);
                    if (!t.project.isEmpty()) b.append(" project=").append(t.project);
                    if (!t.role.isEmpty()) b.append("\n  role: ").append(t.role);
                    b.append("\n");
                }
                return ok(b.toString().trim());
            }
            case "jarvis_team_remove": {
                String tn = req(args, "name");
                boolean removed = JarvisManagers.removeTeam(c, owner, tn);
                return ok(removed ? "Removed team: " + tn : "No team named: " + tn);
            }
            case "jarvis_task_list": {
                List<JarvisTasks.Task> tasks = JarvisTasks.ownedBy(c, owner);
                if (tasks.isEmpty()) return ok("No tasks.");
                StringBuilder b = new StringBuilder();
                for (JarvisTasks.Task task : tasks) {
                    b.append("- ").append(shortId(task.id)).append(" [").append(task.state.label).append("] ")
                            .append(task.title).append(" | agent=").append(task.agent);
                    if (task.team != null && !task.team.isEmpty()) b.append(" team=").append(task.team);
                    if (task.note != null && !task.note.isEmpty()) b.append("\n  ").append(clip(task.note, 180));
                    b.append("\n");
                }
                return ok(b.toString().trim());
            }
            case "jarvis_task_read": {
                JarvisTasks.Task task = ownedTask(c, owner, req(args, "id"));
                if (task == null) return err("No task with that id for this manager. Use jarvis_task_list.");
                Sessions.Session ses = hub.sessions.find(task.id);
                StringBuilder b = new StringBuilder();
                b.append("id: ").append(task.id).append("\n");
                b.append("title: ").append(task.title).append("\n");
                b.append("agent: ").append(task.agent).append("\n");
                b.append("state: ").append(task.state.label).append("\n");
                b.append("owner: ").append(task.owner).append("\n");
                if (task.team != null && !task.team.isEmpty()) b.append("team: ").append(task.team).append("\n");
                if (task.project != null && !task.project.isEmpty()) b.append("project: ").append(task.project).append("\n");
                b.append("goal: ").append(task.goal).append("\n");
                if (task.note != null && !task.note.isEmpty()) b.append("note: ").append(task.note).append("\n");
                if (ses != null) b.append("running: ").append(ses.running).append("\n");
                if (task.result != null && !task.result.isEmpty()) b.append("result:\n").append(task.result).append("\n");
                else if (ses != null) {
                    String last = JarvisTasks.lastAssistant(ses);
                    if (!last.isEmpty()) b.append("last_reply:\n").append(JarvisTasks.clipEnd(last, JarvisTasks.RESULT_MAX)).append("\n");
                }
                return ok(b.toString().trim());
            }
            case "jarvis_task_start": {
                String goal = req(args, "goal");
                String title = opt(args, "title");
                String teamName = opt(args, "team");
                JarvisManagers.TeamDef team = teamName == null ? null : JarvisManagers.team(c, owner, teamName);
                String agent = normAgent(firstNonEmpty(opt(args, "agent"), team == null ? null : team.agent, defaultAgent(c)));
                String model = firstNonEmpty(opt(args, "model"), team == null ? null : team.model, "");
                String project = firstNonEmpty(opt(args, "project"), team == null ? null : team.project, "");
                String brief = opt(args, "brief");
                StringBuilder fullBrief = new StringBuilder();
                fullBrief.append("You are a BestBuddy Jarvis task agent. Complete the goal precisely and report the result clearly.\n");
                fullBrief.append("Do not run wait/poll loops. If blocked on user approval/answer, stop and report what is needed.\n");
                fullBrief.append("If you need to use phone/browser/file tools, use the available tools directly.\n");
                fullBrief.append("When you are fully done, include a clear final result.\n");
                fullBrief.append("Manager: ").append(owner).append("\n");
                if (team != null) {
                    fullBrief.append("Team: ").append(team.name).append("\n");
                    if (team.role != null && !team.role.isEmpty()) fullBrief.append("Role: ").append(team.role).append("\n");
                }
                if (brief != null && !brief.isEmpty()) fullBrief.append("Extra brief: ").append(brief).append("\n");
                JarvisTasks.Task task = JarvisTasks.start(c, hub, owner, agent, model, goal, title, project, teamName, fullBrief.toString());
                JarvisManagers.markSent(c, owner);
                return ok("Started task " + shortId(task.id) + " (" + task.agent + ") titled \"" + task.title + "\"."
                        + "\nUse jarvis_task_list/jarvis_task_read to monitor, jarvis_task_reply to follow up.");
            }
            case "jarvis_task_reply": {
                JarvisTasks.Task task = ownedTask(c, owner, req(args, "id"));
                if (task == null) return err("No task with that id for this manager. Use jarvis_task_list.");
                String message = req(args, "message");
                boolean interrupt = args.optBoolean("interrupt", false);
                String res = JarvisTasks.reply(c, hub, task.id, message, interrupt);
                JarvisManagers.markSent(c, owner);
                return ok(res);
            }
            case "jarvis_task_answer": {
                JarvisTasks.Task task = ownedTask(c, owner, req(args, "id"));
                if (task == null) return err("No task with that id for this manager. Use jarvis_task_list.");
                boolean approved = args.optBoolean("approve", true);
                String answer = opt(args, "answer");
                Bubble.Pending p = Bubble.pendingFor(c, task.id);
                if (p == null) return err("This task has no pending question/approval card.");
                boolean ok = Bubble.answerPending(c, task.id, approved, answer);
                if (!ok) return err("Could not answer the pending card (it may have changed).");
                JarvisTasks.Task t2 = JarvisTasks.find(c, task.id);
                if (t2 != null) { t2.state = JarvisTasks.State.RUNNING; t2.note = "Answer sent"; t2.updatedAt = System.currentTimeMillis(); JarvisTasks.put(c, t2); JarvisTasks.watch(c, hub, t2.id); }
                return ok("Answer sent to task " + shortId(task.id) + ".");
            }
            case "jarvis_task_stop": {
                JarvisTasks.Task task = ownedTask(c, owner, req(args, "id"));
                if (task == null) return err("No task with that id for this manager. Use jarvis_task_list.");
                return ok(JarvisTasks.stop(c, hub, task.id));
            }
            case "jarvis_task_close": {
                JarvisTasks.Task task = ownedTask(c, owner, req(args, "id"));
                if (task == null) return err("No task with that id for this manager. Use jarvis_task_list.");
                JarvisTasks.remove(c, task.id);
                return ok("Closed task " + shortId(task.id) + " from Jarvis list (chat kept).");
            }
            case "jarvis_task_open": {
                JarvisTasks.Task task = ownedTask(c, owner, req(args, "id"));
                if (task == null) return err("No task with that id for this manager. Use jarvis_task_list.");
                Sessions.Session ses = hub.sessions.find(task.id);
                if (ses == null) return err("That task chat no longer exists.");
                try {
                    android.content.Intent i = new android.content.Intent(c, ChatActivity.class)
                            .putExtra("id", ses.id)
                            .addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK);
                    c.startActivity(i);
                } catch (Exception e) {
                    return err("Could not open chat: " + e.getMessage());
                }
                return ok("Opened task chat " + shortId(task.id) + ".");
            }
            case "jarvis_task_adopt": {
                String chatId = req(args, "chat_id");
                Sessions.Session ses = hub.sessions.find(chatId);
                if (ses == null) return err("No chat with that id.");
                JarvisTasks.Task task = JarvisTasks.adopt(c, hub, ses, owner, opt(args, "goal"), opt(args, "title"), opt(args, "team"));
                return ok("Adopted chat " + shortId(task.id) + " as a Jarvis task.");
            }
            case "jarvis_report": {
                String text = req(args, "text");
                JarvisEvents.post(c, owner, "note", text);
                return ok("Noted.");
            }
            case "jarvis_speak": {
                String text = req(args, "text");
                try { Voice.speak(c, text); } catch (Exception ignored) {}
                JarvisEvents.post(c, owner, "note", text);
                return ok("Spoken.");
            }
            default:
                return err("Unknown jarvis tool: " + name);
        }
    }

    private static String status(Context c, ChatHub hub, String owner) {
        JarvisManagers.Manager m = JarvisManagers.of(c, owner);
        List<JarvisTasks.Task> tasks = JarvisTasks.ownedBy(c, owner);
        int active = 0; for (JarvisTasks.Task t : tasks) if (t.state.active()) active++;
        StringBuilder b = new StringBuilder();
        b.append("owner: ").append(owner).append(owner.equals(JarvisManagers.VOICE) ? " (voice)" : " (text)").append("\n");
        b.append("tasks: ").append(tasks.size()).append(" total, ").append(active).append(" active\n");
        b.append("teams: ").append(m.teams.size()).append("\n");
        b.append("\n").append(JarvisManagers.brief(c, owner));
        return b.toString();
    }

    private static String resolveOwner(Context c, String callerArg, String session) {
        JarvisManagers.Caller caller = JarvisManagers.resolveCaller(c, callerArg, session);
        String owner = caller.key;
        // Bind this MCP session to the resolved manager so future calls without caller stay attached.
        if (session != null && !session.isEmpty()) {
            JarvisManagers.learnSession(session, owner, null);
        }
        // If the caller is a real BestBuddy chat marked as Jarvis manager and not yet registered, register it.
        if (!JarvisManagers.VOICE.equals(owner) && !JarvisManagers.isTextManager(c, owner)) {
            Sessions.Session ses = ChatHub.get(c).sessions.find(owner);
            if (ses != null && ses.jarvis) JarvisManagers.registerTextChat(c, owner, ses.backend, false);
        }
        // Also, if this call came from a chat-bound MCP session, prefer that chat as manager when caller arg absent.
        if ((callerArg == null || callerArg.trim().isEmpty()) && session != null && !session.isEmpty()) {
            String bound = McpServer.CALLER_CHAT.get();
            if (bound != null && !bound.isEmpty()) {
                owner = bound;
                Sessions.Session ses = ChatHub.get(c).sessions.find(owner);
                if (ses != null) {
                    if (!ses.jarvis) { ses.jarvis = true; ChatHub.get(c).sessions.save(ses); ChatHub.get(c).changed(); }
                    if (!JarvisManagers.isTextManager(c, owner)) JarvisManagers.registerTextChat(c, owner, ses.backend, false);
                }
                JarvisManagers.learnSession(session, owner, null);
            }
        }
        return JarvisManagers.ownerOrVoice(owner);
    }

    private static JarvisTasks.Task ownedTask(Context c, String owner, String id) {
        JarvisTasks.Task t = JarvisTasks.find(c, id);
        if (t == null) return null;
        if (!owner.equals(JarvisManagers.ownerOrVoice(t.owner))) return null;
        return t;
    }

    private static String defaultAgent(Context c) {
        String b = Prefs.backend(c);
        if (b == null || b.trim().isEmpty()) return "opencode";
        b = b.trim().toLowerCase(Locale.ROOT);
        return AGENTS.contains(b) ? b : "opencode";
    }

    private static String normAgent(String a) {
        if (a == null) return "";
        String s = a.trim().toLowerCase(Locale.ROOT);
        if (s.isEmpty()) return "";
        if ("antigravity".equals(s) || "ag".equals(s)) return "agy";
        if ("deepseek".equals(s) || "deepseek harness".equals(s)) return "dsh";
        return AGENTS.contains(s) ? s : s; // allow unknown but keep
    }

    private static String req(JSONObject o, String k) throws Exception {
        String v = o.optString(k, "").trim();
        if (v.isEmpty()) throw new IllegalArgumentException("Missing " + k);
        return v;
    }
    private static String opt(JSONObject o, String k) {
        if (!o.has(k) || o.isNull(k)) return null;
        String v = o.optString(k, "").trim();
        return v.isEmpty() ? null : v;
    }
    private static List<String> strList(JSONArray a) {
        List<String> out = new ArrayList<>();
        if (a == null) return out;
        for (int i = 0; i < a.length(); i++) {
            String s = a.optString(i, "").trim();
            if (!s.isEmpty()) out.add(s);
        }
        return out;
    }
    private static String firstNonEmpty(String... vals) {
        for (String v : vals) if (v != null && !v.trim().isEmpty()) return v.trim();
        return "";
    }
    private static String shortId(String id) { return id == null ? "" : (id.length() > 8 ? id.substring(0, 8) : id); }
    private static String clip(String s, int n) { if (s == null) return ""; s = s.replace('\n',' ').trim(); return s.length()>n?s.substring(0,n)+"…":s; }

    private static JSONObject ok(String text) throws Exception {
        return new JSONObject().put("content", new JSONArray().put(new JSONObject().put("type", "text").put("text", text)));
    }
    private static JSONObject err(String text) throws Exception {
        return new JSONObject().put("content", new JSONArray().put(new JSONObject().put("type", "text").put("text", text))).put("isError", true);
    }

    private static JSONObject tool(String name, String description, JSONObject properties, String... required) throws Exception {
        // common manager identity args for all tools
        if (!properties.has("caller")) properties.put("caller", strProp("Manager id (optional). Use 'voice' for voice Jarvis, or a Jarvis chat id."));
        if (!properties.has("manager_id")) properties.put("manager_id", strProp("Alias for caller."));
        JSONObject schema = new JSONObject().put("type", "object").put("properties", properties);
        if (required.length > 0) schema.put("required", new JSONArray(Arrays.asList(required)));
        return new JSONObject().put("name", name).put("description", description).put("inputSchema", schema);
    }
    private static JSONObject props() { return new JSONObject(); }
    private static JSONObject strProp(String desc) throws Exception { return new JSONObject().put("type", "string").put("description", desc); }
    private static JSONObject boolProp(String desc) throws Exception { return new JSONObject().put("type", "boolean").put("description", desc); }
    private static JSONObject intProp(String desc) throws Exception { return new JSONObject().put("type", "integer").put("description", desc); }
    private static JSONObject arrProp(String desc) throws Exception { return new JSONObject().put("type", "array").put("items", new JSONObject().put("type", "string")).put("description", desc); }
}
return new JSONObject().put("content", new JSONArray().put(new JSONObject().put("type", "text").put("text", text))).put("isError", true);
    }

    private static JSONObject tool(String name, String description, JSONObject properties, String... required) throws Exception {
        JSONObject schema = new JSONObject().put("type", "object").put("properties", properties);
        if (required.length > 0) schema.put("required", new JSONArray(Arrays.asList(required)));
        return new JSONObject().put("name", name).put("description", description).put("inputSchema", schema);
    }
    private static JSONObject props() { return new JSONObject(); }
    private static JSONObject strProp(String desc) throws Exception { return new JSONObject().put("type", "string").put("description", desc); }
    private static JSONObject boolProp(String desc) throws Exception { return new JSONObject().put("type", "boolean").put("description", desc); }
    private static JSONObject intProp(String desc) throws Exception { return new JSONObject().put("type", "integer").put("description", desc); }
    private static JSONObject arrProp(String desc) throws Exception { return new JSONObject().put("type", "array").put("items", new JSONObject().put("type", "string")).put("description", desc); }
}
