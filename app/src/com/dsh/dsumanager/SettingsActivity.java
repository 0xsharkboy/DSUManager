package com.dsh.dsumanager;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.BitmapShader;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.content.res.ColorStateList;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.InputType;
import android.text.Editable;
import android.text.TextWatcher;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowInsets;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import org.json.JSONObject;

/** DSU Manager 2.0 App Settings */
public class SettingsActivity extends Activity {

    private ThemeUtil.Palette P;
    private boolean dark;
    private LinearLayout content, slotBox;
    private final ExecutorService io = Executors.newSingleThreadExecutor();
    private final Handler ui = new Handler(Looper.getMainLooper());

    private DsuManager.State state = new DsuManager.State();
    private boolean rootMode = false;
    private boolean shizukuMode = false;
    private boolean inDsu = false;
    private String activeSlot = "";
    private final ArrayList<String> slotOrder = new ArrayList<>();
    private boolean monetSnapshot;
    private int seedSnapshot;
    private boolean darkSnapshot;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        monetSnapshot = AppPrefs.monet(this);
        seedSnapshot = AppPrefs.seedColor(this);
        darkSnapshot = ThemeUtil.isDark(this);
        P = ThemeUtil.palette(this);
        dark = ThemeUtil.isDark(this);
        buildUi();
        loadSlotOrder();
        // Render slots immediately from cache to avoid waiting when opening Settings
        DsuManager.State cached = DsuManager.getCached();
        if (cached != null) {
            state = cached;
            activeSlot = cached.activeSlot;
            rootMode = cached.loadOk;
            renderSlots();
        }
        detectEnv();
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (AppPrefs.monet(this) != monetSnapshot || AppPrefs.seedColor(this) != seedSnapshot) {
            recreate();
            return;
        }
        // Rebuild UI immediately on system dark/light switch without re-scanning DSU slots
        if (ThemeUtil.isDark(this) != darkSnapshot) {
            applyThemeNow();
            return;
        }
        detectEnv();
    }

    @Override
    public void onConfigurationChanged(android.content.res.Configuration newConfig) {
        super.onConfigurationChanged(newConfig);
        if (ThemeUtil.isDark(this) != darkSnapshot) applyThemeNow();
    }

    /** Dark / light switch: rebuild UI from cached slot state without re-scanning DSU slots. */
    private void applyThemeNow() {
        darkSnapshot = ThemeUtil.isDark(this);
        P = ThemeUtil.palette(this);
        dark = darkSnapshot;
        buildUi();
        renderSlots();
    }

    // ---------------- UI Basics ----------------

    private int dp(float v) {
        return (int) TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v, getResources().getDisplayMetrics());
    }

    private GradientDrawable rounded(int color, float radiusDp) {
        GradientDrawable d = new GradientDrawable();
        d.setCornerRadius(dp(radiusDp));
        d.setColor(color);
        return d;
    }

    private GradientDrawable roundedStroke(int color, float radiusDp, int stroke, int strokeDp) {
        GradientDrawable d = rounded(color, radiusDp);
        d.setStroke(dp(strokeDp), stroke);
        return d;
    }

    private RippleDrawable rippleBg(int color, float radiusDp) {
        return new RippleDrawable(ColorStateList.valueOf(withAlpha(P.onSurface, 40)), rounded(color, radiusDp), null);
    }

    private static int withAlpha(int color, int alpha) {
        return Color.argb(alpha, Color.red(color), Color.green(color), Color.blue(color));
    }

    private TextView text(String s, float size, int color, boolean medium) {
        TextView t = new TextView(this);
        t.setText(s);
        t.setTextSize(TypedValue.COMPLEX_UNIT_SP, size);
        t.setTextColor(color);
        t.setTypeface(Typeface.create(medium ? "sans-serif-medium" : "sans-serif", Typeface.NORMAL));
        return t;
    }

    private TextView button(String s, int fg, int bg, View.OnClickListener l) {
        TextView t = text(s, 13f, fg, true);
        t.setGravity(Gravity.CENTER);
        t.setBackground(rippleBg(bg, 100));
        t.setPadding(dp(12), dp(8), dp(12), dp(8));
        t.setClickable(true);
        t.setOnClickListener(l);
        return t;
    }

    private LinearLayout card(int bg) {
        LinearLayout c = new LinearLayout(this);
        c.setOrientation(LinearLayout.VERTICAL);
        c.setBackground(rounded(bg, 24));
        c.setPadding(dp(18), dp(16), dp(18), dp(16));
        return c;
    }

    private LinearLayout.LayoutParams cardParams() {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.topMargin = dp(12);
        return lp;
    }

    private View gap(int d) {
        View v = new View(this);
        v.setLayoutParams(new LinearLayout.LayoutParams(dp(d), dp(1)));
        return v;
    }

    private void buildUi() {
        FrameLayout root = new FrameLayout(this);
        root.setBackgroundColor(P.surface);
        ScrollView sv = new ScrollView(this);
        sv.setFillViewport(true);
        sv.setClipToPadding(false);
        content = new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);
        content.setPadding(dp(20), dp(20), dp(20), dp(40));
        sv.addView(content, new ScrollView.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        root.addView(sv, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        LinearLayout head = new LinearLayout(this);
        head.setOrientation(LinearLayout.HORIZONTAL);
        head.setGravity(Gravity.CENTER_VERTICAL);
        TextView back = text("‹", 30f, P.onSurface, true);
        back.setGravity(Gravity.CENTER);
        back.setClickable(true);
        back.setOnClickListener(v -> finish());
        head.addView(back, new LinearLayout.LayoutParams(dp(44), dp(44)));
        head.addView(text("Settings", 24f, P.onSurface, true),
                new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        content.addView(head);

        slotBox = new LinearLayout(this);
        slotBox.setOrientation(LinearLayout.VERTICAL);
        content.addView(slotBox);

        content.addView(appearanceCard(), cardParams());
        content.addView(installCard(), cardParams());
        content.addView(backupCard(), cardParams());
        content.addView(aboutCard(), cardParams());

        Window w = getWindow();
        w.setStatusBarColor(Color.TRANSPARENT);
        w.setNavigationBarColor(Color.TRANSPARENT);
        int flags = View.SYSTEM_UI_FLAG_LAYOUT_STABLE | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN;
        if (!dark) {
            flags |= View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR | View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR;
        }
        w.getDecorView().setSystemUiVisibility(flags);
        root.setOnApplyWindowInsetsListener((v, insets) -> {
            int top = insets.getInsets(WindowInsets.Type.statusBars()).top;
            content.setPadding(dp(20), top + dp(14), dp(20), dp(40));
            return insets;
        });
        setContentView(root);
    }

    // ---------------- Slot Management ----------------

    private void detectEnv() {
        io.execute(() -> {
            boolean su = RootShell.findSu() != null;
            boolean rootOk = false;
            if (su && !"native".equals(AppPrefs.installDomain(this))) {
                RootShell.Result id = RootShell.runRoot("id", 20);
                rootOk = id.ok() && id.out.contains("uid=0");
            }
            boolean shizuku = false, shizukuPerm = false;
            if (!rootOk) {
                shizuku = ShizukuHelper.ping();
                shizukuPerm = shizuku && ShizukuHelper.hasPermission();
                if (shizuku && !shizukuPerm) ShizukuHelper.requestPermission(81);
            }
            final boolean fRoot = rootOk;
            final boolean fShizuku = shizukuPerm;
            final boolean fInDsu = EnvDetector.isDsu();
            DsuManager.State st;
            if (fRoot) st = DsuManager.load();
            else if (fShizuku) st = DsuManager.loadViaShizuku();
            else st = new DsuManager.State();
            final DsuManager.State fs = st;
            ui.post(() -> {
                rootMode = fRoot;
                shizukuMode = !fRoot && fShizuku;
                inDsu = fInDsu;
                state = fs;
                activeSlot = state.activeSlot;
                renderSlots();
            });
        });
    }

    private void loadSlotOrder() {
        slotOrder.clear();
        for (String n : AppPrefs.slotOrder(this).split(",")) {
            n = n.trim();
            if (!n.isEmpty()) slotOrder.add(n);
        }
    }

    private void saveSlotOrder() {
        StringBuilder sb = new StringBuilder();
        for (String n : slotOrder) {
            if (sb.length() > 0) sb.append(',');
            sb.append(n);
        }
        AppPrefs.setSlotOrder(this, sb.toString());
    }

    private ArrayList<DsuManager.Slot> orderedSlots() {
        ArrayList<DsuManager.Slot> list = new ArrayList<>(state.slots);
        final ArrayList<DsuManager.Slot> orig = new ArrayList<>(state.slots);
        Collections.sort(list, (a, b) -> {
            int ia = slotOrder.indexOf(a.name), ib = slotOrder.indexOf(b.name);
            if (ia < 0 && ib < 0) return orig.indexOf(a) - orig.indexOf(b);
            if (ia < 0) return 1;
            if (ib < 0) return -1;
            return ia - ib;
        });
        return list;
    }

    private void renderSlots() {
        slotBox.removeAllViews();
        LinearLayout c = card(P.surfaceContainer);
        c.addView(text("Slot Management", 16f, P.onSurface, true));
        TextView tip = text(rootMode
                ? "Move up/down to reorder slot cards (saved automatically); rename and resize userdata here."
                : (shizukuMode ? "Shizuku Read-Only Mode: slots can be viewed, management requires Root."
                : "Root permission unavailable; slot management is disabled."), 12f, P.onSurfaceVariant, false);
        tip.setPadding(0, dp(6), 0, dp(8));
        c.addView(tip);
        if ((rootMode || shizukuMode) && !state.slots.isEmpty()) {
            for (DsuManager.Slot s : orderedSlots()) {
                LinearLayout row = new LinearLayout(this);
                row.setOrientation(LinearLayout.VERTICAL);
                row.setPadding(0, dp(10), 0, dp(10));
                LinearLayout title = new LinearLayout(this);
                title.setGravity(Gravity.CENTER_VERTICAL);
                title.addView(text(s.name, 16f, P.onSurface, true),
                        new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
                if (s.name.equals(activeSlot) && inDsu) {
                    TextView chip = text("Running", 11f, Color.WHITE, true);
                    chip.setBackground(rounded(P.success, 100));
                    chip.setPadding(dp(9), dp(3), dp(9), dp(3));
                    title.addView(chip);
                }
                row.addView(title);
                TextView meta = text("Used " + DsuManager.fmtBytes(s.totalKB * 1024), 11f, P.onSurfaceVariant, false);
                meta.setPadding(0, dp(4), 0, dp(6));
                row.addView(meta);
                LinearLayout act = new LinearLayout(this);
                if (rootMode) {
                    act.addView(button("Up", P.primary, withAlpha(P.primary, 26), v -> moveSlot(s, -1)));
                    act.addView(gap(8));
                    act.addView(button("Down", P.primary, withAlpha(P.primary, 26), v -> moveSlot(s, 1)));
                    act.addView(gap(8));
                    act.addView(button("Rename", P.onSurface, withAlpha(P.onSurface, 22), v -> rename(s)));
                    act.addView(gap(8));
                    act.addView(button("Resize", P.onSecondaryContainer, P.secondaryContainer, v -> resize(s)));
                } else {
                    act.addView(text("Read-Only", 11f, P.onSurfaceVariant, false));
                }
                row.addView(act);
                c.addView(row);
            }
        } else if (rootMode || shizukuMode) {
            c.addView(text("No DSU slots yet", 12f, P.onSurfaceVariant, false));
        }
        slotBox.addView(c, cardParams());
    }

    private void moveSlot(DsuManager.Slot s, int dir) {
        ArrayList<DsuManager.Slot> ordered = orderedSlots();
        int idx = -1;
        for (int i = 0; i < ordered.size(); i++) if (ordered.get(i).name.equals(s.name)) { idx = i; break; }
        if (idx < 0) return;
        int to = idx + dir;
        if (to < 0 || to >= ordered.size()) { toast(dir < 0 ? "Already at the top" : "Already at the bottom"); return; }
        slotOrder.clear();
        for (DsuManager.Slot x : ordered) slotOrder.add(x.name);
        Collections.swap(slotOrder, idx, to);
        saveSlotOrder();
        renderSlots();
    }

    private void rename(DsuManager.Slot s) {
        if (inDsu && s.name.equals(activeSlot)) { toast("Cannot rename the currently running OS"); return; }
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(24), dp(24), dp(24), dp(8));
        box.addView(text("Rename slot " + s.name, 24f, P.onSurface, true));
        EditText in = new EditText(this);
        in.setText(s.name);
        in.setSingleLine(true);
        in.setTextSize(TypedValue.COMPLEX_UNIT_SP, 16);
        in.setTextColor(P.onSurface);
        in.setBackground(roundedStroke(P.surfaceVariant, 12, P.outline, 1));
        in.setPadding(dp(12), dp(8), dp(12), dp(8));
        box.addView(in);
        AlertDialog dlg = new M3Dialog.Builder(this)
                .setView(box)
                .setNegativeButton("Cancel", null)
                .setPositiveButton("Rename", null)
                .create();
        dlg.setOnShowListener(d -> dlg.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
            String n = in.getText().toString().trim();
            if (n.equals(s.name)) { dlg.dismiss(); return; }
            if (!n.matches("[A-Za-z0-9_]+")) { toast("Slot name may only contain letters, digits, and underscores"); return; }
            dlg.dismiss();
            runOp("Renaming", "Moving images and metadata…", () -> {
                RootShell.Result r = DsuManager.renameSlot(s.name, n);
                if (!(r.ok() && r.out.contains("RENAMED_OK"))) throw new RuntimeException("Rename failed");
                int i = slotOrder.indexOf(s.name);
                if (i >= 0) { slotOrder.set(i, n); saveSlotOrder(); }
            });
        }));
        dlg.show();
    }

    private void resize(DsuManager.Slot s) {
        if (inDsu && s.name.equals(activeSlot)) { toast("Cannot resize the currently running OS"); return; }
        io.execute(() -> {
            long[] u = DsuManager.slotUsage(s.name);
            ui.post(() -> {
                double gb = u[1] / 1024.0 / 1024.0 / 1024.0;
                int def = (int) Math.max(1, Math.min(256, Math.round(gb)));
                LinearLayout box = new LinearLayout(this);
                box.setOrientation(LinearLayout.VERTICAL);
                box.setPadding(dp(24), dp(24), dp(24), dp(8));
                box.addView(text("Resize Userdata", 24f, P.onSurface, true));
                TextView info = text("Slot: " + s.name
                        + "\nCurrent userdata: " + (gb < 0.1 ? "Unknown" : String.format(Locale.US, "%.1f GB", gb))
                        + "\nSystem images: " + DsuManager.fmtBytes(u[0] + u[2])
                        + "\n\nThis will recreate userdata and wipe all data in this DSU slot; system images are preserved.", 12f, P.onSurfaceVariant, false);
                info.setPadding(0, dp(8), 0, dp(12));
                box.addView(info);
                box.addView(text("New userdata size (GB)", 12f, P.onSurfaceVariant, false));
                EditText gbIn = new EditText(this);
                gbIn.setText(String.valueOf(def));
                gbIn.setInputType(InputType.TYPE_CLASS_NUMBER);
                gbIn.setSingleLine(true);
                gbIn.setTextSize(TypedValue.COMPLEX_UNIT_SP, 16);
                gbIn.setTextColor(P.onSurface);
                gbIn.setBackground(roundedStroke(P.surfaceVariant, 12, P.outline, 1));
                gbIn.setPadding(dp(12), dp(8), dp(12), dp(8));
                box.addView(gbIn);
                AlertDialog dlg = new M3Dialog.Builder(this)
                        .setView(box)
                        .setNegativeButton("Cancel", null)
                        .setPositiveButton("Rebuild", (d, w) -> {
                            int n;
                            try { n = Integer.parseInt(gbIn.getText().toString().trim()); }
                            catch (Exception e) { n = def; }
                            if (n < 1) n = 1;
                            if (n > 256) n = 256;
                            final int fn = n;
                            runOp("Rebuilding userdata", "Copying system image and recreating userdata…", () -> {
                                RootShell.Result r = DsuManager.resizeUserdata(s.name,
                                        (long) fn * 1024L * 1024L * 1024L);
                                if (!(r.out.contains("RESIZE_OK") || r.ok()))
                                    throw new RuntimeException("Resize failed");
                            });
                        })
                        .create();
                dlg.show();
            });
        });
    }

    private void runOp(String title, String working, Runnable task) {
        ProgressBar pb = new ProgressBar(this);
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(24), dp(24), dp(24), dp(20));
        box.addView(text(title, 24f, P.onSurface, true));
        TextView wt = text(working, 13f, P.onSurfaceVariant, false);
        wt.setPadding(0, dp(6), 0, dp(14));
        box.addView(wt);
        box.addView(pb);
        AlertDialog dlg = new M3Dialog.Builder(this).setView(box).setCancelable(false).create();
        dlg.show();
        io.execute(() -> {
            String err = null;
            try { task.run(); } catch (Throwable t) { err = String.valueOf(t.getMessage()); }
            final String fe = err;
            ui.post(() -> {
                try { dlg.dismiss(); } catch (Exception ignored) { }
                if (fe != null) toast("Failed: " + fe);
                detectEnv();
            });
        });
    }

    // ---------------- Settings Cards ----------------

    private static final String[] COLOR_NAMES = {
            "Follow System (Monet)", "Default Purple", "Blue", "Green", "Teal",
            "Orange", "Red", "Pink"
    };
    private static final int[] COLOR_VALUES = {
            0, 0, 0xFF1565C0, 0xFF2E7D32, 0xFF00838F,
            0xFFEF6C00, 0xFFC62828, 0xFFAD1457
    };

    private String themeSummary() {
        if (AppPrefs.seedColor(this) == 0) {
            return AppPrefs.monet(this) && ThemeUtil.isDynamicSupported(this)
                    ? "Follow System (Monet)" : "Default Purple";
        }
        int seed = AppPrefs.seedColor(this);
        for (int i = 2; i < COLOR_VALUES.length; i++) {
            if (COLOR_VALUES[i] == seed) return COLOR_NAMES[i];
        }
        return String.format(Locale.US, "Custom Color #%06X", seed & 0xFFFFFF);
    }

    private LinearLayout appearanceCard() {
        LinearLayout c = card(P.surfaceContainer);
        c.addView(text("Appearance", 16f, P.onSurface, true));
        c.addView(settingRow("Theme Color", themeSummary(), v -> showThemeDialog()));
        return c;
    }

    private LinearLayout installCard() {
        LinearLayout c = card(P.surfaceContainer);
        c.addView(text("Installation", 16f, P.onSurface, true));
        c.addView(switchRow("Show Install Details", "Display real-time detailed logs during installation",
                AppPrefs.showInstallDetails(this), v -> AppPrefs.setShowInstallDetails(this, v)));
        c.addView(settingRow("Install Mode",
                "native".equals(AppPrefs.installDomain(this)) ? "Native Install (Rootless)" : "Software Install (Requires Root)",
                v -> showDomainDialog()));
        c.addView(settingRow("File Picker Mode", pickerSourceSummary(), v -> showPickerSourceDialog()));
        TextView hint = text(EnvDetector.hasShizuku(this)
                ? "Shizuku SDK integrated: selecting \"Native Install\" uses rootless mode via Shizuku to view slots read-only and install a single system.img without Root; enable/disable/delete still requires Root."
                : "After installing and authorizing Shizuku, selecting \"Native Install\" uses rootless mode to view slots read-only and install a single system.img without Root; enable/disable/delete still requires Root.",
                11f, P.onSurfaceVariant, false);
        hint.setPadding(dp(4), dp(6), dp(4), 0);
        c.addView(hint);
        return c;
    }

    private LinearLayout backupCard() {
        LinearLayout c = card(P.surfaceContainer);
        c.addView(text("DSU Backup", 16f, P.onSurface, true));
        TextView t = text("Backups include system images and userdata, saved to Download/DSUManager/backups",
                11f, P.onSurfaceVariant, false);
        t.setPadding(0, dp(6), 0, 0);
        c.addView(t);

        LinearLayout actions = new LinearLayout(this);
        actions.setOrientation(LinearLayout.HORIZONTAL);
        actions.setPadding(0, dp(10), 0, 0);
        actions.addView(actionButton("Backup Slot", P.onPrimary, P.primary, v -> showBackupSlotPicker()));
        actions.addView(gap(dp(8)));
        actions.addView(actionButton("Restore Backup", P.onPrimaryContainer, P.primaryContainer,
                v -> showRestorePicker()));
        c.addView(actions);
        return c;
    }

    private TextView actionButton(String s, int fg, int bg, View.OnClickListener l) {
        TextView t = text(s, 13f, fg, true);
        t.setGravity(Gravity.CENTER);
        t.setBackground(rippleBg(bg, 100));
        t.setPadding(dp(14), dp(9), dp(14), dp(9));
        t.setClickable(true);
        t.setOnClickListener(l);
        return t;
    }

    private void showBackupSlotPicker() {
        io.execute(() -> {
            if (!rootNow()) { ui.post(() -> toast("Root permission required")); return; }
            if (EnvDetector.isDsu()) { ui.post(() -> toast("Please back up from the primary OS")); return; }
            final DsuManager.State st = DsuManager.load();
            if (st.slots.isEmpty()) { ui.post(() -> toast("No slots available to back up")); return; }
            ui.post(() -> {
                String[] items = new String[st.slots.size()];
                for (int i = 0; i < st.slots.size(); i++) {
                    DsuManager.Slot s = st.slots.get(i);
                    items[i] = s.name
                            + (s.name.equals(st.activeSlot) ? " (Active)" : "")
                            + " · " + DsuManager.fmtBytes(s.totalKB * 1024);
                }
                ThemeUtil.applyDialogTheme(this);
                new M3Dialog.Builder(this)
                        .setTitle("Select Slot to Back Up")
                        .setItems(items, (d, which) -> confirmBackup(st.slots.get(which).name))
                        .setNegativeButton("Cancel", null)
                        .show();
            });
        });
    }

    /** Check root in real time on tap to avoid stale state if authorization happened after UI init. */
    private boolean rootNow() {
        RootShell.Result r = RootShell.runRoot("id", 20);
        return r != null && r.ok() && r.out.contains("uid=0");
    }

    private void confirmBackup(String slot) {
        long kb = 0;
        for (DsuManager.Slot s : state.slots) if (s.name.equals(slot)) kb = s.totalKB;
        String size = kb > 0 ? DsuManager.fmtBytes(kb * 1024) : "Unknown";
        ThemeUtil.applyDialogTheme(this);
        new M3Dialog.Builder(this)
                .setTitle("Back up \"" + slot + "\"?")
                .setMessage("Includes system images and userdata, approx. " + size + ".\n"
                        + "Saved to Download/DSUManager/backups/. Do not power off during backup.")
                .setNegativeButton("Cancel", null)
                .setPositiveButton("Start Backup", (d, w) -> runBackup(slot))
                .show();
    }

    private void runBackup(String slot) {
        final ProgressUi pui = new ProgressUi("Backing up " + slot, "Preparing…", () -> DsuBackup.cancel());
        io.execute(() -> {
            RootShell.Result r = DsuBackup.backup(slot, pui);
            pui.dismiss();
            final String out = r == null ? "" : r.out;
            ui.post(() -> {
                if (out.contains("BACKUP_OK")) {
                    String dir = "";
                    for (String line : out.split("\n")) {
                        if (line.trim().startsWith("BACKUP_OK ")) {
                            dir = line.trim().substring("BACKUP_OK ".length()).trim();
                        }
                    }
                    ThemeUtil.applyDialogTheme(this);
                    new M3Dialog.Builder(this)
                            .setTitle("Backup Complete")
                            .setMessage(dir.replace("/data/media/0/", "/sdcard/"))
                            .setPositiveButton("Got It", null)
                            .show();
                } else if (out.contains("CANCELLED")) {
                    toast("Backup canceled");
                } else {
                    showOpFail(out);
                }
            });
        });
    }

    private void showRestorePicker() {
        io.execute(() -> {
            if (!rootNow()) { ui.post(() -> toast("Root permission required")); return; }
            if (EnvDetector.isDsu()) { ui.post(() -> toast("Please restore from the primary OS")); return; }
            final ArrayList<DsuBackup.Backup> list = DsuBackup.list();
            ui.post(() -> {
                if (list.isEmpty()) { toast("No backups found"); return; }
                String[] items = new String[list.size()];
                for (int i = 0; i < list.size(); i++) items[i] = list.get(i).display();
                ThemeUtil.applyDialogTheme(this);
                new M3Dialog.Builder(this)
                        .setTitle("Select Backup to Restore")
                        .setItems(items, (d, which) -> confirmRestore(list.get(which)))
                        .setNegativeButton("Cancel", null)
                        .show();
            });
        });
    }

    private void confirmRestore(DsuBackup.Backup b) {
        final String slot = b.slot.isEmpty() ? b.name : b.slot;
        ThemeUtil.applyDialogTheme(this);
        new M3Dialog.Builder(this)
                .setTitle("Restore to \"" + slot + "\"?")
                .setMessage("This will overwrite existing system images and userdata in this slot. This cannot be undone.\n"
                        + "Backup size: " + DsuManager.fmtBytes(b.kb * 1024))
                .setNegativeButton("Cancel", null)
                .setPositiveButton("Overwrite & Restore", (d, w) -> runRestore(b, slot))
                .show();
    }

    private void runRestore(DsuBackup.Backup b, String slot) {
        final ProgressUi pui = new ProgressUi("Restoring to " + slot, "Preparing…", () -> DsuBackup.cancel());
        io.execute(() -> {
            RootShell.Result r = DsuBackup.restore(b.dir, slot, pui);
            pui.dismiss();
            final String out = r == null ? "" : r.out;
            ui.post(() -> {
                if (out.contains("RESTORE_OK")) {
                    detectEnv();
                    ThemeUtil.applyDialogTheme(this);
                    new M3Dialog.Builder(this)
                            .setTitle("Restore Complete")
                            .setMessage("Enable \"" + slot + "\" and reboot now?")
                            .setNegativeButton("Later", null)
                            .setPositiveButton("Enable & Reboot", (d, w) -> bootAfterRestore(slot))
                            .show();
                } else if (out.contains("CANCELLED")) {
                    toast("Restore canceled");
                } else {
                    showOpFail(out);
                }
            });
        });
    }

    private void bootAfterRestore(String slot) {
        io.execute(() -> {
            RootShell.Result r = DsuManager.enableOnce(slot);
            if (r == null || !r.ok()) {
                ui.post(() -> toast("Enable failed: " + (r == null ? "no output" : r.out.trim())));
                return;
            }
            DsuManager.bootMainSystem(inDsu);
        });
    }

    private void showOpFail(String out) {
        String reason = "Unknown error";
        if (out.contains("ERR_NO_DATA")) reason = "Slot image directory not found";
        else if (out.contains("ERR_NO_SPACE")) reason = "Insufficient storage space";
        else if (out.contains("ERR_NO_BACKUP")) reason = "Backup directory does not exist";
        else if (out.contains("ERR_INCOMPLETE")) reason = "Backup is incomplete and cannot be used";
        else if (out.contains("ERR_MKDIR") || out.contains("ERR_TMP")) reason = "Failed to create backup directory";
        else if (out.contains("ERR_CP_DATA")) reason = "Failed to copy images";
        else if (out.contains("ERR_RENAME")) reason = "Failed to rename backup directory";
        String tail = out == null ? "" : out.trim();
        if (tail.length() > 800) tail = tail.substring(tail.length() - 800);
        ThemeUtil.applyDialogTheme(this);
        new M3Dialog.Builder(this)
                .setTitle("Operation Failed")
                .setMessage(reason + "\n\n" + tail)
                .setPositiveButton("Close", null)
                .show();
    }

    /** Backup / restore progress dialog. */
    private final class ProgressUi implements DsuBackup.Progress {
        private final AlertDialog dlg;
        private final TextView status;
        private final TextView logView;
        private final StringBuilder logBuf = new StringBuilder();

        ProgressUi(String title, String initStatus, Runnable cancelAction) {
            LinearLayout box = new LinearLayout(SettingsActivity.this);
            box.setOrientation(LinearLayout.VERTICAL);
            box.setPadding(dp(24), dp(24), dp(24), dp(16));
            box.addView(text(title, 24f, P.onSurface, true));
            status = text(initStatus, 13f, P.onSurfaceVariant, false);
            status.setPadding(0, dp(8), 0, dp(8));
            box.addView(status);
            logView = text("", 10f, P.onSurfaceVariant, false);
            logView.setTypeface(Typeface.MONOSPACE);
            ScrollView sv = new ScrollView(SettingsActivity.this);
            sv.addView(logView);
            box.addView(sv, new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, dp(120)));
            dlg = new M3Dialog.Builder(SettingsActivity.this)
                    .setView(box)
                    .setNegativeButton("Cancel", (d, w) -> cancelAction.run())
                    .create();
            dlg.setCancelable(false);
            dlg.show();
        }

        @Override
        public void onLine(String line) {
            if (line == null || line.isEmpty()) return;
            final String l = line;
            ui.post(() -> {
                logBuf.append(l).append('\n');
                if (logBuf.length() > 8000) logBuf.delete(0, logBuf.length() - 8000);
                logView.setText(logBuf.toString());
            });
        }

        @Override
        public void onProgress(long doneKB, long totalKB) {
            final String s = totalKB > 0
                    ? "Copied " + DsuManager.fmtBytes(doneKB * 1024)
                        + " / " + DsuManager.fmtBytes(totalKB * 1024)
                    : "Copied " + DsuManager.fmtBytes(doneKB * 1024);
            ui.post(() -> status.setText(s));
        }

        void dismiss() {
            ui.post(() -> {
                try {
                    if (dlg.isShowing()) dlg.dismiss();
                } catch (Throwable ignored) { }
            });
        }
    }

    private LinearLayout aboutCard() {
        LinearLayout c = card(P.surfaceContainer);
        c.addView(text("About", 16f, P.onSurface, true));
        c.addView(text("DSU Manager v2.9.1", 12f, P.onSurfaceVariant, false));
        c.addView(settingRow("Changelog", "1.0 → 2.9.1", v -> showChangelog()));
        c.addView(settingRow("Check for Updates", "Current v" + currentVersionName(), v -> checkUpdate()));
        c.addView(settingRow("GitHub Repository", "github.com/XZY-01/DSUManager",
                v -> openUrl("https://github.com/XZY-01/DSUManager")));
        c.addView(devRow("XZY", "CoolApk Profile", "https://www.coolapk.com/u/28096321", R.drawable.dev_xzy));
        c.addView(devRow("DaFeiYu", "DeepSeek Website", "https://www.deepseek.com/", R.drawable.dev_dfy));
        return c;
    }

    private View settingRow(String title, String value, View.OnClickListener click) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(dp(4), dp(12), dp(4), dp(12));
        row.setClickable(true);
        row.setBackground(rippleBg(Color.TRANSPARENT, 18));
        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        col.addView(text(title, 14f, P.onSurface, true));
        col.addView(text(value, 11f, P.primary, false));
        row.addView(col, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        row.addView(text("›", 18f, P.onSurfaceVariant, false));
        row.setOnClickListener(click);
        return row;
    }

    private View devRow(String name, String desc, String url, int avatarRes) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(dp(4), dp(10), dp(4), dp(10));
        row.setClickable(true);
        row.setBackground(rippleBg(Color.TRANSPARENT, 18));

        ImageView iv = new ImageView(this);
        iv.setImageBitmap(circleCrop(avatarRes));
        GradientDrawable ring = new GradientDrawable();
        ring.setShape(GradientDrawable.OVAL);
        ring.setStroke(dp(2), P.primary);
        ring.setColor(Color.TRANSPARENT);
        iv.setBackground(ring);
        iv.setPadding(dp(3), dp(3), dp(3), dp(3));
        row.addView(iv, new LinearLayout.LayoutParams(dp(52), dp(52)));

        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setPadding(dp(14), 0, 0, 0);
        col.addView(text(name, 14f, P.onSurface, true));
        col.addView(text(desc, 11f, P.onSurfaceVariant, false));
        row.addView(col, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        row.addView(text("›", 18f, P.onSurfaceVariant, false));
        row.setOnClickListener(v -> openUrl(url));
        return row;
    }

    private Bitmap circleCrop(int resId) {
        Bitmap src = BitmapFactory.decodeResource(getResources(), resId);
        if (src == null) return null;
        int size = Math.min(src.getWidth(), src.getHeight());
        Bitmap out = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(out);
        Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        BitmapShader shader = new BitmapShader(src, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP);
        Matrix m = new Matrix();
        float scale = (float) size / Math.min(src.getWidth(), src.getHeight());
        m.setScale(scale, scale);
        m.postTranslate((size - src.getWidth() * scale) / 2f, (size - src.getHeight() * scale) / 2f);
        shader.setLocalMatrix(m);
        paint.setShader(shader);
        canvas.drawCircle(size / 2f, size / 2f, size / 2f, paint);
        return out;
    }

    private View switchRow(String title, String desc, boolean checked, SwitchCallback cb) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(dp(4), dp(10), dp(4), dp(10));
        row.setBackground(rippleBg(Color.TRANSPARENT, 18));
        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        col.addView(text(title, 14f, P.onSurface, true));
        col.addView(text(desc, 11f, P.onSurfaceVariant, false));
        row.addView(col, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        Toggle toggle = new Toggle(P);
        toggle.setChecked(checked);
        toggle.setClickable(false);
        toggle.setFocusable(false);
        row.addView(toggle, new LinearLayout.LayoutParams(dp(52), dp(32)));
        row.setClickable(true);
        row.setFocusable(true);
        row.setOnClickListener(v -> {
            boolean now = !toggle.checked;
            toggle.setChecked(now);
            cb.onChanged(now);
        });
        return row;
    }

    private interface SwitchCallback {
        void onChanged(boolean checked);
    }

    private class Toggle extends View {
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private boolean checked;
        private final int on, off, thumbOn, thumbOff;

        Toggle(ThemeUtil.Palette p) {
            super(SettingsActivity.this);
            on = p.primary;
            off = p.surfaceVariant;
            thumbOn = p.onPrimary;
            thumbOff = p.onSurfaceVariant;
        }

        void setChecked(boolean v) {
            checked = v;
            invalidate();
        }

        @Override
        protected void onDraw(Canvas canvas) {
            float w = getWidth(), h = getHeight(), r = h / 2f;
            Paint t = new Paint(Paint.ANTI_ALIAS_FLAG);
            t.setColor(checked ? on : off);
            canvas.drawRoundRect(0, 0, w, h, r, r, t);
            Paint th = new Paint(Paint.ANTI_ALIAS_FLAG);
            th.setColor(checked ? thumbOn : thumbOff);
            canvas.drawCircle(checked ? w - r : r, h / 2f, r - dp(3), th);
        }
    }

    private void showThemeDialog() {
        int current;
        if (AppPrefs.seedColor(this) != 0) current = 2;
        else current = (AppPrefs.monet(this) && ThemeUtil.isDynamicSupported(this)) ? 0 : 1;
        final String[] names = new String[COLOR_NAMES.length + 1];
        names[0] = "Custom Color…";
        System.arraycopy(COLOR_NAMES, 0, names, 1, COLOR_NAMES.length);
        ThemeUtil.applyDialogTheme(this);
        new M3Dialog.Builder(this)
                .setTitle("Change Theme Color")
                .setSingleChoiceItems(names, -1, (d, which) -> {
                    if (which == 0) {
                        d.dismiss();
                        showCustomColorDialog();
                        return;
                    } else if (which == 1) {
                        AppPrefs.setMonet(this, true);
                        AppPrefs.setSeedColor(this, 0);
                    } else if (which == 2) {
                        AppPrefs.setMonet(this, false);
                        AppPrefs.setSeedColor(this, 0);
                    } else {
                        AppPrefs.setMonet(this, false);
                        AppPrefs.setSeedColor(this, COLOR_VALUES[which - 1]);
                    }
                    d.dismiss();
                    recreate();
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    /** Parse #RGB / #RRGGBB color; returns 0 if invalid. */
    private static int parseHexColor(String s) {
        if (s == null) return 0;
        s = s.trim();
        if (s.startsWith("#")) s = s.substring(1);
        if (s.length() == 3) {
            s = "" + s.charAt(0) + s.charAt(0) + s.charAt(1) + s.charAt(1) + s.charAt(2) + s.charAt(2);
        }
        if (s.length() != 6) return 0;
        try {
            return 0xFF000000 | Integer.parseInt(s, 16);
        } catch (Exception e) {
            return 0;
        }
    }

    private void showCustomColorDialog() {
        int seed = AppPrefs.seedColor(this);
        String init = seed == 0 ? "#3F51B5" : String.format(Locale.US, "#%06X", seed & 0xFFFFFF);
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(24), dp(24), dp(24), dp(8));
        box.addView(text("Custom Theme Color", 24f, P.onSurface, true));
        TextView tip = text("Enter a hex color, e.g. #4CAF50 or #ABC", 12f, P.onSurfaceVariant, false);
        tip.setPadding(0, dp(6), 0, dp(10));
        box.addView(tip);
        final EditText in = new EditText(this);
        in.setText(init);
        in.setSingleLine(true);
        in.setTextSize(TypedValue.COMPLEX_UNIT_SP, 16);
        in.setTextColor(P.onSurface);
        in.setBackground(roundedStroke(P.surfaceVariant, 12, P.outline, 1));
        in.setPadding(dp(12), dp(8), dp(12), dp(8));
        box.addView(in);
        final View swatch = new View(this);
        swatch.setBackground(rounded(parseHexColor(init) != 0 ? parseHexColor(init) : 0xFF3F51B5, 12));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(48));
        lp.topMargin = dp(10);
        box.addView(swatch, lp);
        in.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) { }

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) { }

            @Override
            public void afterTextChanged(Editable s) {
                int c = parseHexColor(s.toString());
                if (c != 0) swatch.setBackground(rounded(c, 12));
            }
        });
        ThemeUtil.applyDialogTheme(this);
        AlertDialog dlg = new M3Dialog.Builder(this)
                .setView(box)
                .setNegativeButton("Cancel", null)
                .setPositiveButton("Apply", null)
                .create();
        dlg.setOnShowListener(d -> dlg.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
            int c = parseHexColor(in.getText().toString());
            if (c == 0) { toast("Invalid color format; please enter #RRGGBB"); return; }
            AppPrefs.setMonet(this, false);
            AppPrefs.setSeedColor(this, c);
            dlg.dismiss();
            recreate();
        }));
        dlg.show();
    }

    private String currentVersionName() {
        try {
            return getPackageManager().getPackageInfo(getPackageName(), 0).versionName;
        } catch (Throwable t) {
            return "";
        }
    }

    private static int[] parseVer(String v) {
        if (v == null) v = "";
        v = v.trim();
        if (v.startsWith("v") || v.startsWith("V")) v = v.substring(1);
        String[] p = v.split("[^0-9]+");
        int[] r = new int[3];
        for (int i = 0; i < r.length && i < p.length; i++) {
            try {
                r[i] = Integer.parseInt(p[i]);
            } catch (Exception ignored) { }
        }
        return r;
    }

    private static int compareVer(String a, String b) {
        int[] x = parseVer(a), y = parseVer(b);
        for (int i = 0; i < 3; i++) {
            if (x[i] != y[i]) return x[i] - y[i];
        }
        return 0;
    }

    /** Check GitHub Releases for the latest version. */
    private void checkUpdate() {
        toast("Checking for updates…");
        io.execute(() -> {
            String tag = "", body = "", url = "";
            try {
                HttpURLConnection c = (HttpURLConnection) new URL(
                        "https://api.github.com/repos/XZY-01/DSUManager/releases/latest").openConnection();
                c.setConnectTimeout(15000);
                c.setReadTimeout(15000);
                c.setRequestProperty("User-Agent", "DSUManager");
                c.setRequestProperty("Accept", "application/vnd.github+json");
                int code = c.getResponseCode();
                if (code != 200) throw new RuntimeException("HTTP " + code);
                StringBuilder sb = new StringBuilder();
                try (BufferedReader r = new BufferedReader(new InputStreamReader(c.getInputStream(), "UTF-8"))) {
                    String line;
                    while ((line = r.readLine()) != null) sb.append(line);
                }
                c.disconnect();
                JSONObject j = new JSONObject(sb.toString());
                tag = j.optString("tag_name", "");
                body = j.optString("body", "");
                url = j.optString("html_url", "");
            } catch (Throwable t) {
                final String err = String.valueOf(t.getMessage());
                ui.post(() -> toast("Update check failed: " + err));
                return;
            }
            final String fTag = tag, fBody = body, fUrl = url;
            ui.post(() -> showUpdateResult(fTag, fBody, fUrl));
        });
    }

    private void showUpdateResult(String tag, String body, String url) {
        String cur = currentVersionName();
        if (tag == null || tag.isEmpty()) { toast("Update check failed: no version info"); return; }
        ThemeUtil.applyDialogTheme(this);
        if (compareVer(tag, cur) <= 0) {
            new M3Dialog.Builder(this)
                    .setTitle("Check for Updates")
                    .setMessage("You are already on the latest version: " + cur + "\n(Latest on GitHub: " + tag + ")")
                    .setPositiveButton("Got It", null)
                    .show();
            return;
        }
        String shown = body == null ? "" : body.trim();
        if (shown.isEmpty()) shown = "New version " + tag + " available";
        final String link = (url == null || url.isEmpty())
                ? "https://github.com/XZY-01/DSUManager/releases/latest" : url;
        new M3Dialog.Builder(this)
                .setTitle("New Version " + tag)
                .setMessage(shown)
                .setNegativeButton("Close", null)
                .setPositiveButton("Download", (d, w) -> openUrl(link))
                .show();
    }

    private String pickerSourceSummary() {
        if (!"mt".equals(AppPrefs.pickerSource(this))) return "System File Picker (SAF)";
        return mtInstalled() ? "MT Manager" : "MT Manager (Not Installed)";
    }

    private boolean mtInstalled() {
        android.content.pm.PackageManager pm = getPackageManager();
        for (String pkg : new String[]{"bin.mt.plus", "bin.mt.plus.canary"}) {
            try {
                pm.getPackageInfo(pkg, 0);
                return true;
            } catch (Throwable ignored) {
            }
        }
        return false;
    }

    private void showPickerSourceDialog() {
        String[] items = {
                "System File Picker (SAF, Android built-in)",
                "MT Manager" + (mtInstalled() ? "" : " (Not installed, falls back to System File Picker)")
        };
        int cur = "mt".equals(AppPrefs.pickerSource(this)) ? 1 : 0;
        ThemeUtil.applyDialogTheme(this);
        new M3Dialog.Builder(this)
                .setTitle("File Picker Mode")
                .setSingleChoiceItems(items, cur, (d, which) -> {
                    AppPrefs.setPickerSource(this, which == 1 ? "mt" : "saf");
                    d.dismiss();
                    recreate();
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    private void showDomainDialog() {
        String[] items = {
                "Software Install (super / full ROM multi-partition, requires Root)",
                "Native Install (rootless mode via Shizuku, single system.img only)"
        };
        int cur = "native".equals(AppPrefs.installDomain(this)) ? 1 : 0;
        ThemeUtil.applyDialogTheme(this);
        new M3Dialog.Builder(this)
                .setTitle("Install Mode")
                .setSingleChoiceItems(items, cur, (d, which) -> {
                    AppPrefs.setInstallDomain(this, which == 1 ? "native" : "software");
                    d.dismiss();
                    recreate();
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    private void showChangelog() {
        String text = "DSU Manager Changelog\n\n"
                + "2.9.1 (2026-12)\n"
                + "· Unified all Settings dialogs to Material 3 style\n"
                + "\n"
                + "2.9 (2026-12)\n"
                + "· Added \"File Picker Mode\" in Settings: System File Picker (SAF) or MT Manager (select any .img inside a ROM folder for full ROM)\n"
                + "· Automatically cleans up install cache (copied / extracted / converted temp images) after installation, whether it succeeds or fails\n"
                + "· Also cleans up cache when canceling installation or abandoning retry\n"
                + "\n"
                + "2.8 (2026-12)\n"
                + "· Prefer Android's built-in file picker (DocumentsUI) when selecting images/folders\n"
                + "· Added \"MT Manager\" source: pick images or select any .img inside a ROM folder as a full ROM\n"
                + "· Remember last selected file/folder and request persistent read permission\n"
                + "\n"
                + "2.7 (2026-12)\n"
                + "· Added app update checker via GitHub Releases\n"
                + "· Added custom theme color picker: choose \"Custom Color\" and enter a hex code\n"
                + "\n"
                + "2.6 (2026-12)\n"
                + "· Removed \"Rootless Mode\" toggle: choosing \"Native Install\" automatically uses rootless mode (Shizuku)\n"
                + "\n"
                + "2.5.2 (2026-12)\n"
                + "· Removed \"Experimental Features\" card and merged \"Rootless Mode\" into Installation settings\n"
                + "\n"
                + "2.5.1 (2026-12)\n"
                + "· Removed \"Reboot Phone\" button from the primary OS card\n"
                + "\n"
                + "2.5 (2026-12)\n"
                + "· Added instant dark/light switching: UI refreshes immediately without restarting or re-scanning DSU slots\n"
                + "· Fixed dialog background and text colors in light mode\n"
                + "· Display running OS based on active boot slot instead of falsely showing primary OS as running in DSU\n"
                + "\n"
                + "2.4 (2026-11)\n"
                + "· Added DSU Backup in Settings: back up any slot (including userdata) to Download/DSUManager/backups\n"
                + "· Added backup restore: overwrite/restore to a slot and optionally enable & reboot\n"
                + "· Added progress display and cancellation for backups; sparse images copied sparsely\n"
                + "· Reboot button on DSU status card also lets you pick target slot inside DSU\n"
                + "\n"
                + "2.3.1 (2026-11)\n"
                + "· Restored \"Reboot to Primary OS\" button on DSU status card while in DSU\n"
                + "· Fixed slot usage falsely showing 0B in DSU; now notes primary OS data is unreadable\n"
                + "\n"
                + "2.3 (2026-11)\n"
                + "· Fixed primary OS falsely showing as \"Running\" in DSU (handles true boolean property)\n"
                + "· Added GitHub repository link in Settings\n"
                + "\n"
                + "2.2 (2026-11)\n"
                + "· Consolidated 2.1.12 into official 2.2 release\n"
                + "· Added reboot button to primary OS card: normal reboot in primary OS, reboot to primary OS in DSU\n"
                + "\n"
                + "2.1.11 (2026-11)\n"
                + "· Removed built-in fingerprint/face backup (moved to standalone KernelSU module dsu_bio_guard)\n"
                + "\n"
                + "2.1.10 (2026-11)\n"
                + "· Restored \"Reboot to DSU\" button on DSU status card: pick a slot, enable, and reboot\n\n"
                + "2.1.9 (2026-11)\n"
                + "· Added \"Biometric Protection\": auto-backs up primary OS fingerprint/face templates & persist calibration before DSU\n"
                + "· Restores missing fingerprint/face data and reboots upon returning to primary OS\n"
                + "· Fixed fingerprint/face loss after returning from HyperOS DSU\n\n"
                + "2.1.8 (2026-11)\n"
                + "· Fixed zip/tar only recognizing system partition: now supports multi-partition images (system/vendor/product…)\n"
                + "· Auto-installs as super if archive contains super.img; flashes partition-by-partition for multiple images\n\n"
                + "2.1.7 (2026-11)\n"
                + "· Fixed all install modes routing through Native Install: Software and Native Install work independently again\n"
                + "· Added \"Switch to Native Install\" retry button on Software Install failure (single system.img)\n\n"
                + "2.1.6 (2026-11)\n"
                + "· Fixed single system.img Software Install failure: auto-uses system DSU installer\n"
                + "· Software Install used only for super.img / full ROMs; rootless single system.img supported\n\n"
                + "2.1.5 (2026-11)\n"
                + "· Auto-clean install cache after successful installation (both Native and Software Install)\n\n"
                + "2.1.4 (2026-11)\n"
                + "· Fixed test image auto-installing after changing theme color (removed hidden test entry)\n\n"
                + "2.1.3 (2026-11)\n"
                + "· Removed \"No Root / Shizuku authorization\" helper text from Native Install dialog\n\n"
                + "2.1.2 (2026-11)\n"
                + "· Stopped displaying archive save path in Native Install success dialog\n\n"
                + "2.1.1 (2026-11)\n"
                + "· Auto-delete temporary .img.gz archive under Download/DSUManager after Native Install completes\n\n"
                + "2.1.0 (2026-11)\n"
                + "· Switched Native Install to DSU Sideloader method: compresses to gz and launches system DSU installer\n"
                + "· Native Install requires no Root: Shizuku authorization suffices for a single system.img\n"
                + "· Software Install continues using gsi_tool (requires Root)\n\n"
                + "2.0.4 (2026-11)\n"
                + "· Fixed insensitive toggles in Settings (single tap anywhere on row toggles)\n"
                + "· Tightened spacing of the four main screen DSU slot buttons\n\n"
                + "2.0.3 (2026-11)\n"
                + "· Simplified install success dialog text\n\n"
                + "2.0.2 (2026-11)\n"
                + "· Install logs no longer auto-written to app dir; exported manually via SAF after install\n"
                + "· Moved changelog into \"About\" section\n\n"
                + "2.0.1 (2026-11)\n"
                + "· Integrated Shizuku SDK for rootless read-only slot inspection\n"
                + "· Restored developer avatars\n"
                + "· Export install logs via SAF after installation\n"
                + "· Display OS name (HyperOS / ColorOS / Android) for current OS\n"
                + "· Fixed delayed slot management rendering in Settings\n\n"
                + "2.0 (2026-11)\n"
                + "· Renamed to DSU Manager\n"
                + "· MD3 style with dynamic colors and custom theme colors\n"
                + "· Format detection: system.img / super.img / zip / tar / gzip / sparse (zst/xz require system binaries)\n"
                + "· Merged super and system install entries; kept full ROM folder install\n"
                + "· Complete install logs + success/failure dialogs + failure reasons + log export\n"
                + "· Install details toggle, install mode (Software/Native)\n"
                + "· Rootless read-only mode (experimental)\n"
                + "· Fixed environment detection and primary OS status misdetection\n"
                + "· Android 11-17 compatibility\n\n"
                + "1.9.2 (2026-11)\n· Instant cached loading for Settings and main screen; sorting applies immediately\n\n"
                + "1.9 (2026-11)\n· Top-right overflow menu; developer avatars\n\n"
                + "1.8 (2026-11)\n· App Settings page; developer credits; dynamic colors\n\n"
                + "1.7 (2026-11)\n· Dedicated Settings page; fixed rename interaction\n\n"
                + "1.6 (2026-11)\n· Slot ordering\n\n"
                + "1.5 (2026-11)\n· Resize userdata\n\n"
                + "1.4 (2026-11)\n· Automatic super.img splitting\n\n"
                + "1.3 (2026-11)\n· Full ROM multi-partition installation\n\n"
                + "1.2 (2026-11)\n· Installation stability fixes, app icon\n\n"
                + "1.0 (2026-11)\n· Initial multi-DSU slot manager release";
        ThemeUtil.applyDialogTheme(this);
        new M3Dialog.Builder(this)
                .setTitle("Changelog")
                .setMessage(text)
                .setPositiveButton("Got It", null)
                .show();
    }

    private void openUrl(String url) {
        try {
            startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(url)));
        } catch (Throwable t) {
            toast("No app available to open link");
        }
    }

    private void toast(String s) {
        ui.post(() -> Toast.makeText(this, s, Toast.LENGTH_LONG).show());
    }
}
