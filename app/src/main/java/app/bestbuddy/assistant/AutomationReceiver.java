package app.bestbuddy.assistant;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

/** Fires BestBuddy-owned time automations. */
public final class AutomationReceiver extends BroadcastReceiver {
    @Override
    public void onReceive(Context c, Intent i) {
        String id = i == null ? null : i.getStringExtra(Automations.EXTRA_ID);
        Context app = c.getApplicationContext();
        new Thread(() -> {
            Automations.Item it = id == null ? null : Automations.find(app, id);
            if (it != null && it.enabled && "time".equals(it.trigger)) {
                Automations.run(app, it);
            }
            Automations.scheduleAll(app);
        }).start();
    }
}
