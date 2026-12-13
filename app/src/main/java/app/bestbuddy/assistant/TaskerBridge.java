package app.bestbuddy.assistant;

import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;

/** Optional Tasker integration: run Tasker tasks / send intents when Tasker is installed. */
final class TaskerBridge {
    private static final String TASKER = "net.dinglisch.android.taskerm";
    private static final String TASKER_OLD = "net.dinglisch.android.tasker";
    static final String ACTION_TASK = "net.dinglisch.android.tasker.ACTION_TASK";
    static final String EXTRA_TASK_NAME = "task_name";
    static final String EXTRA_VAR_NAMES = "varNames";
    static final String EXTRA_VAR_VALUES = "varValues";

    private TaskerBridge() {}

    static boolean installed(Context c) {
        return hasPackage(c, TASKER) || hasPackage(c, TASKER_OLD);
    }

    static String status(Context c) {
        if (hasPackage(c, TASKER)) return "Tasker installed";
        if (hasPackage(c, TASKER_OLD)) return "Tasker installed";
        return "Tasker not installed";
    }

    /** Trigger a Tasker task by name. Returns null on success, or an error string. */
    static String runTask(Context c, String taskName) {
        if (taskName == null || taskName.trim().isEmpty()) return "task name missing";
        if (!installed(c)) return "Tasker not installed";
        try {
            Intent i = new Intent(ACTION_TASK);
            i.putExtra(EXTRA_TASK_NAME, taskName.trim());
            i.setPackage(hasPackage(c, TASKER) ? TASKER : TASKER_OLD);
            i.addFlags(Intent.FLAG_INCLUDE_STOPPED_PACKAGES);
            c.sendBroadcast(i);
            return null;
        } catch (Throwable t) {
            return t.getMessage() == null ? "failed to send Tasker task" : t.getMessage();
        }
    }

    private static boolean hasPackage(Context c, String pkg) {
        try {
            c.getPackageManager().getPackageInfo(pkg, 0);
            return true;
        } catch (Throwable t) {
            return false;
        }
    }
}
