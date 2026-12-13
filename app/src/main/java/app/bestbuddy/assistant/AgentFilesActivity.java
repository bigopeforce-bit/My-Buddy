package app.bestbuddy.assistant;

import android.content.ClipData;
import android.content.ClipboardManager;
import android.os.Bundle;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.nio.charset.StandardCharsets;

/** Edit agent persona/instruction files (SOUL.md, AGENTS.md, USER.md). */
public final class AgentFilesActivity extends Screen {
    private static final String[] FILES = {"SOUL.md", "AGENTS.md", "USER.md"};
    private int index = 0;
    private EditText editor;
    private TextView pathView;

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(Ui.BG);
        int pad = Ui.dp(this, 16);
        root.setPadding(pad, Ui.dp(this, 24), pad, pad);

        root.addView(Ui.title(this, "Agent files", 24));
        TextView hint = Ui.text(this, "Edit your agent's soul, instructions and user files. Copy, paste, edit, then save.", 13, Ui.MUTED);
        LinearLayout.LayoutParams hlp = new LinearLayout.LayoutParams(-1, -2);
        hlp.topMargin = Ui.dp(this, 8); hlp.bottomMargin = Ui.dp(this, 8);
        root.addView(hint, hlp);

        pathView = Ui.text(this, "", 11, Ui.MUTED);
        LinearLayout.LayoutParams plp = new LinearLayout.LayoutParams(-1, -2);
        plp.bottomMargin = Ui.dp(this, 10);
        root.addView(pathView, plp);

        LinearLayout tabs = new LinearLayout(this);
        tabs.setOrientation(LinearLayout.HORIZONTAL);
        root.addView(tabs);

        editor = new EditText(this);
        editor.setTextColor(Ui.TEXT);
        editor.setHintTextColor(Ui.MUTED);
        editor.setHint("File is empty. Write here...");
        editor.setBackground(Ui.rounded(this, Ui.CARD, 14));
        editor.setPadding(pad, pad, pad, pad);
        editor.setGravity(android.view.Gravity.TOP | android.view.Gravity.START);
        editor.setMinLines(14);
        editor.setTextSize(14);
        editor.setTypeface(android.graphics.Typeface.MONOSPACE);
        editor.setHorizontallyScrolling(false);

        ScrollView sv = new ScrollView(this);
        sv.addView(editor, new LinearLayout.LayoutParams(-1, -2));
        LinearLayout.LayoutParams svlp = new LinearLayout.LayoutParams(-1, 0, 1f);
        svlp.topMargin = Ui.dp(this, 10);
        root.addView(sv, svlp);

        LinearLayout actions = new LinearLayout(this);
        actions.setOrientation(LinearLayout.HORIZONTAL);
        actions.setPadding(0, Ui.dp(this, 10), 0, 0);
        root.addView(actions);

        addAction(actions, "Copy", () -> {
            clip().setPrimaryClip(ClipData.newPlainText(FILES[index], editor.getText().toString()));
            Toast.makeText(this, "Copied", Toast.LENGTH_SHORT).show();
        });
        addAction(actions, "Paste", () -> {
            ClipData cd = clip().getPrimaryClip();
            if (cd != null && cd.getItemCount() > 0) {
                CharSequence t = cd.getItemAt(0).coerceToText(this);
                int start = Math.max(editor.getSelectionStart(), 0);
                int end = Math.max(editor.getSelectionEnd(), 0);
                editor.getText().replace(Math.min(start, end), Math.max(start, end), t);
            }
        });
        addAction(actions, "Reload", () -> {
            load();
            Toast.makeText(this, "Reloaded", Toast.LENGTH_SHORT).show();
        });
        addAction(actions, "Save", () -> {
            save();
        });

        setContentView(root);
        buildTabs(tabs);
        load();
    }

    private void buildTabs(LinearLayout tabs) {
        tabs.removeAllViews();
        for (int i = 0; i < FILES.length; i++) {
            final int idx = i;
            TextView t = Ui.text(this, FILES[i], 14, idx == index ? Ui.TEXT : Ui.MUTED);
            t.setPadding(Ui.dp(this, 12), Ui.dp(this, 10), Ui.dp(this, 12), Ui.dp(this, 10));
            t.setBackground(Ui.rounded(this, idx == index ? Ui.CARD2 : 0x00000000, 12));
            t.setOnClickListener(v -> { index = idx; buildTabs(tabs); load(); });
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-2, -2);
            lp.rightMargin = Ui.dp(this, 8);
            tabs.addView(t, lp);
        }
    }

    private void addAction(LinearLayout row, String label, Runnable r) {
        TextView t = Ui.text(this, label, 14, Ui.TEXT);
        t.setPadding(Ui.dp(this, 14), Ui.dp(this, 12), Ui.dp(this, 14), Ui.dp(this, 12));
        t.setBackground(Ui.rounded(this, Ui.CARD2, 12));
        t.setOnClickListener(v -> r.run());
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-2, -2);
        lp.rightMargin = Ui.dp(this, 8);
        row.addView(t, lp);
    }

    private File file() {
        try {
            return new File(FilePlaces.work(this), FILES[index]);
        } catch (Throwable t) {
            // fallback: direct path (may work in some environments)
            return new File("/root/.buddy/work/" + FILES[index]);
        }
    }

    private void load() {
        File f = file();
        pathView.setText(f.getAbsolutePath());
        try {
            if (!f.exists()) { editor.setText(""); return; }
            byte[] b = new byte[(int) Math.min(f.length(), 512 * 1024)];
            int n = 0;
            try (FileInputStream in = new FileInputStream(f)) {
                while (n < b.length) {
                    int r = in.read(b, n, b.length - n);
                    if (r < 0) break;
                    n += r;
                }
            }
            editor.setText(new String(b, 0, n, StandardCharsets.UTF_8));
            editor.setSelection(0);
        } catch (Throwable t) {
            editor.setText("");
            Toast.makeText(this, "Could not load: " + t.getMessage(), Toast.LENGTH_SHORT).show();
        }
    }

    private void save() {
        try {
            File f = file();
            File p = f.getParentFile();
            if (p != null) p.mkdirs();
            File tmp = new File(p, FILES[index] + ".tmp");
            try (FileOutputStream os = new FileOutputStream(tmp)) {
                os.write(editor.getText().toString().getBytes(StandardCharsets.UTF_8));
                os.getFD().sync();
            }
            if (!tmp.renameTo(f)) {
                // fallback for cross-device or other rename issues
                try (FileOutputStream os = new FileOutputStream(f)) {
                    os.write(editor.getText().toString().getBytes(StandardCharsets.UTF_8));
                }
                //noinspection ResultOfMethodCallIgnored
                tmp.delete();
            }
            Toast.makeText(this, "Saved " + FILES[index], Toast.LENGTH_SHORT).show();
        } catch (Throwable t) {
            Toast.makeText(this, "Save failed: " + t.getMessage(), Toast.LENGTH_LONG).show();
        }
    }

    private ClipboardManager clip() {
        return (ClipboardManager) getSystemService(CLIPBOARD_SERVICE);
    }
}
