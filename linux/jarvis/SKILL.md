---
name: jarvis
description: Use when the user wants to delegate work to other agents, run/monitor background tasks, manage a mission with steps, or coordinate multiple agents/teams from one manager chat.
---

# Jarvis (BestBuddy)

Jarvis is BestBuddy's manager mode over MCP server `jarvis` (`jarvis_*` tools).

## Use it for
- Delegating work to another agent/chat as a task
- Tracking a mission (goal, done-when, steps, notes, autopilot state)
- Registering reusable team presets (agent/model/role/project)
- Monitoring task progress and following up

## Core tools
- `jarvis_status` – current manager state (mission, teams, tasks)
- `jarvis_mission_set` / `jarvis_mission_update` / `jarvis_mission_get` / `jarvis_mission_clear`
- `jarvis_team_register` / `jarvis_team_list` / `jarvis_team_remove`
- `jarvis_task_start` / `jarvis_task_list` / `jarvis_task_read` / `jarvis_task_reply` / `jarvis_task_stop` / `jarvis_task_close`

## How to work
1. Call `jarvis_status` first.
2. If the user gave a multi-step objective, set a mission with clear steps.
3. For delegated work, start a task with a precise goal. Use `team` or `brief` when role/context matters.
4. When task news arrives (`<jarvis_events>` message), review results, update mission, and either follow up or report completion.
5. Don't claim a task finished until you checked its result.

## Notes
- Task ids may be passed as full id or unique prefix.
- Each manager owns its own tasks/mission/teams.
- `jarvis_task_reply` with `interrupt=true` stops a running task before sending new instructions.
