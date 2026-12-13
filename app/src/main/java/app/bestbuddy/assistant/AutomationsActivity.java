package app.bestbuddy.assistant;

import android.app.AlertDialog;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.util.List;
import java.util.UUID;

/** Built-in automations editor (BestBuddy-owned). */
public final class AutomationsActivity extends Screen {

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(Ui.BG);
        int pad = Ui.dp(this, 16);
        root.setPadding(pad, Ui.dp(this, 24), pad, pad);

        TextView head = Ui.title(this, "Automations", 24);
        root.addView(head);

        TextView hint = Ui.text(this, "Built-in automations. Triggers: boot, time (HH:mm), notification/app_opened (package/text filter), manual. Actions: shell, tasker, open_app, open_url, notify, chat_prompt.", 13, Ui.MUTED);
        LinearLayout.LayoutParams hlp = new LinearLayout.LayoutParams(-1, -2);
        hlp.topMargin = Ui.dp(this, 8); hlp.bottomMargin = Ui.dp(this, 12);
        root.addView(hint, hlp);

        ScrollView sv = new ScrollView(this);
        LinearLayout list = new LinearLayout(this);
        list.setOrientation(LinearLayout.VERTICAL);
        sv.addView(list);
        root.addView(sv, new LinearLayout.LayoutParams(-1, 0, 1f));

        TextView add = Ui.text(this, "Add automation", 15, Ui.TEXT);
        add.setPadding(pad, pad, pad, pad);
        add.setBackground(Ui.rounded(this, Ui.CARD, 14));
        add.setOnClickListener(v -> {
            Automations.Item n = new Automations.Item();
            n.id = UUID.randomUUID().toString();
            n.name = "New automation";
            edit(n);
        });
        LinearLayout.LayoutParams addLp = new LinearLayout.LayoutParams(-1, -2);
        addLp.topMargin = Ui.dp(this, 12);
        root.addView(add, addLp);

        setContentView(root);
        render(list);
    }


    private void render(LinearLayout list) {
        list.removeAllViews();
        List<Automations.Item> items = Automations.list(this);
        if (items.isEmpty()) {
            list.addView(Ui.text(this, "No automations yet.", 14, Ui.MUTED));
        }
        for (Automations.Item it : items) {
            LinearLayout card = new LinearLayout(this);
            card.setOrientation(LinearLayout.VERTICAL);
            card.setBackground(Ui.rounded(this, Ui.CARD, 14));
            int p = Ui.dp(this, 14);
            card.setPadding(p, p, p, p);
            card.addView(Ui.text(this, (it.enabled ? "● " : "○ ") + safe(it.name, "(unnamed)"), 15, Ui.TEXT));
            card.addView(Ui.text(this, safe(it.trigger, "") + (isEmpty(it.triggerValue) ? "" : " [" + it.triggerValue + "]") + " → " + safe(it.action, "") + (isEmpty(it.value) ? "" : ": " + it.value), 12, Ui.MUTED));
            card.setOnClickListener(v -> edit(it));
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
            lp.bottomMargin = Ui.dp(this, 10);
            list.addView(card, lp);
        }
    }

    private void edit(Automations.Item it) {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        int p = Ui.dp(this, 20);
        box.setPadding(p, Ui.dp(this, 12), p, 0);
        EditText name = input(it.name); box.addView(label("Name")); box.addView(name);
        EditText trigger = input(it.trigger); box.addView(label("Trigger (boot/time/notification/app_opened/manual)")); box.addView(trigger);
        EditText trigVal = input(it.triggerValue); box.addView(label("Trigger value (time HH:mm, package/text filter)")); box.addView(trigVal);
        EditText action = input(it.action); box.addView(label("Action (shell/tasker/open_app/open_url/notify/chat_prompt)")); box.addView(action);
        EditText value = input(it.value); box.addView(label("Action value")); box.addView(value);

        new AlertDialog.Builder(this)
                .setTitle("Automation")
                .setView(box)
                .setPositiveButton("Save", (x, w) -> {
                    it.name = name.getText().toString().trim();
                    it.trigger = trigger.getText().toString().trim().toLowerCase();
                    it.triggerValue = trigVal.getText().toString().trim();
                    it.action = action.getText().toString().trim().toLowerCase();
                    it.value = value.getText().toString().trim();
                    it.enabled = true;
                    Automations.upsert(this, it);
                    recreate();
                })
                .setNeutralButton(it.enabled ? "Disable" : "Enable", (x, w) -> {
                    it.enabled = !it.enabled;
                    Automations.upsert(this, it);
                    recreate();
                })
                .setNegativeButton("Delete", (x, w) -> {
                    Automations.delete(this, it.id);
                    recreate();
                })
                .create().show();
    }

    private TextView label(String s) {
        TextView t = Ui.text(this, s, 12, Ui.MUTED);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.topMargin = Ui.dp(this, 10);
        lp.bottomMargin = Ui.dp(this, 4);
        t.setLayoutParams(lp);
        return t;
    }

    private EditText input(String v) {
        EditText e = new EditText(this);
        e.setText(v == null ? "" : v);
        e.setTextColor(Ui.TEXT);
        e.setHintTextColor(Ui.MUTED);
        return e;
    }

    private static String safe(String s, String def) { return s == null || s.isEmpty() ? def : s; }
    private static boolean isEmpty(String s) { return s == null || s.trim().isEmpty(); }
}
