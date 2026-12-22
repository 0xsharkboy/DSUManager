package com.dsh.dsumanager;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.ContentResolver;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.database.Cursor;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.content.res.ColorStateList;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.provider.DocumentsContract;
import android.provider.OpenableColumns;
import android.text.InputType;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowInsets;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import rikka.shizuku.Shizuku;

/** DSU Manager 2.0 Main Screen */
public class MainActivity extends Activity {

    private static final int REQ_IMAGE = 71;
    private static final int REQ_TREE = 72;
    private static final int REQ_SAVE_LOG = 73;
    private static final int REQ_SHIZUKU = 81;
    private static final int REQ_IMAGE_MT = 74;
    private static final int REQ_TREE_MT = 75;
    /** MT Manager (release / canary) package names; declares ACTION_OPEN_DOCUMENT so it can act as a file picker. */
    private static final String[] MT_PKGS = {"bin.mt.plus", "bin.mt.plus.canary"};
    private static final String LAST_URI_KEY = "last_uri_";
    /** Built-in Android file picker (DocumentsUI) package names, preferred over OEM file managers. */
    private static final String[] DOCUMENTS_UI_PKGS = {
            "com.google.android.documentsui", "com.android.documentsui"
    };

    private ThemeUtil.Palette P;
    private boolean dark;
    private FrameLayout rootFrame;
    private LinearLayout content, bodyBox;
    private TextView fab, subtitleView;
    private final ExecutorService io = Executors.newSingleThreadExecutor();
    private final Handler ui = new Handler(Looper.getMainLooper());

    private DsuManager.State state = new DsuManager.State();
    private boolean rootMode = false;
    private boolean rootAvailable = false;
    private boolean inDsu = false;
    private boolean noRootMode = false;
    private boolean shizukuMode = false;
    private String activeSlot = "";
    private final ArrayList<String> slotOrder = new ArrayList<>();
    private boolean monetSnapshot;
    private int seedSnapshot;
    private boolean darkSnapshot;
    private File imageCache;
    private String pendingLogText;
    private String pendingLogName;
    private Shizuku.OnRequestPermissionResultListener permissionListener;

    // Pending installation data
    private ImageFormatDetector.Plan pendingPlan;
    private final ArrayList<PartInput> pendingFolder = new ArrayList<>();
    private boolean forceNativeOnce = false;

    private static class PartInput {
        String name, display;
        Uri uri;
        long size;
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        monetSnapshot = AppPrefs.monet(this);
        seedSnapshot = AppPrefs.seedColor(this);
        darkSnapshot = ThemeUtil.isDark(this);
        P = ThemeUtil.palette(this);
        dark = ThemeUtil.isDark(this);
        imageCache = new File(getCacheDir(), "images");
        clearInstallCache();
        buildUi();
        loadSlotOrder();
        permissionListener = (requestCode, grantResult) -> {
            if (grantResult == PackageManager.PERMISSION_GRANTED) detectEnvAndRefresh();
        };
        ShizukuHelper.addPermissionListener(permissionListener);
        ShizukuHelper.addBinderListener(() -> ui.post(this::detectEnvAndRefresh));
        detectEnvAndRefresh();
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        if (permissionListener != null) ShizukuHelper.removePermissionListener(permissionListener);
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
        render();
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (AppPrefs.monet(this) != monetSnapshot || AppPrefs.seedColor(this) != seedSnapshot) {
            recreate();
            return;
        }
        // Immediately rebuild UI on system dark/light switch without re-scanning DSU slots
        if (ThemeUtil.isDark(this) != darkSnapshot) {
            applyThemeNow();
            return;
        }
        loadSlotOrder();
        detectEnvAndRefresh();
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

    private TextView chip(String s, int bg, int fg) {
        TextView t = text(s, 11f, fg, true);
        t.setBackground(rounded(bg, 100));
        t.setPadding(dp(9), dp(3), dp(9), dp(3));
        return t;
    }

    private TextView actionButton(String s, int fg, int bg, View.OnClickListener l) {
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

    private void buildUi() {
        rootFrame = new FrameLayout(this);
        rootFrame.setBackgroundColor(P.surface);

        ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        scroll.setClipToPadding(false);
        content = new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);
        content.setPadding(dp(20), dp(20), dp(20), dp(120));
        scroll.addView(content, new ScrollView.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        LinearLayout top = new LinearLayout(this);
        top.setOrientation(LinearLayout.HORIZONTAL);
        top.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout titleBox = new LinearLayout(this);
        titleBox.setOrientation(LinearLayout.VERTICAL);
        titleBox.addView(text("DSU Manager", 28f, P.onSurface, true));
        subtitleView = text("Detecting environment…", 13f, P.onSurfaceVariant, false);
        subtitleView.setPadding(0, dp(2), 0, 0);
        titleBox.addView(subtitleView);
        top.addView(titleBox, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        DotsButton dots = new DotsButton(P);
        dots.setOnClickListener(v -> startActivity(new Intent(this, SettingsActivity.class)));
        top.addView(dots, new LinearLayout.LayoutParams(dp(48), dp(48)));
        content.addView(top);

        bodyBox = new LinearLayout(this);
        bodyBox.setOrientation(LinearLayout.VERTICAL);
        content.addView(bodyBox);

        fab = text("+", 30f, P.onPrimaryContainer, false);
        fab.setGravity(Gravity.CENTER);
        fab.setBackground(rounded(P.primaryContainer, 100));
        fab.setElevation(dp(6));
        fab.setClickable(true);
        fab.setOnClickListener(v -> showInstallChooser());
        FrameLayout.LayoutParams fabLp = new FrameLayout.LayoutParams(dp(60), dp(60));
        fabLp.gravity = Gravity.BOTTOM | Gravity.END;
        fabLp.setMargins(dp(20), dp(20), dp(24), dp(28));
        rootFrame.addView(scroll, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        rootFrame.addView(fab, fabLp);

        Window w = getWindow();
        w.setStatusBarColor(Color.TRANSPARENT);
        w.setNavigationBarColor(Color.TRANSPARENT);
        int flags = View.SYSTEM_UI_FLAG_LAYOUT_STABLE | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN;
        if (!dark) {
            flags |= View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR | View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR;
        }
        w.getDecorView().setSystemUiVisibility(flags);
        rootFrame.setOnApplyWindowInsetsListener((v, insets) -> {
            int topInset = insets.getInsets(WindowInsets.Type.statusBars()).top;
            content.setPadding(dp(20), topInset + dp(14), dp(20), dp(120));
            return insets;
        });
        setContentView(rootFrame);
    }

    private class DotsButton extends View {
        private final android.graphics.Paint paint = new android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG);

        DotsButton(ThemeUtil.Palette p) {
            super(MainActivity.this);
            paint.setColor(p.onSurface);
            setClickable(true);
        }

        @Override
        protected void onDraw(android.graphics.Canvas canvas) {
            float r = dp(2.8f), gap = dp(3.8f);
            float cx = getWidth() / 2f, cy = getHeight() / 2f, step = 2 * r + gap;
            canvas.drawCircle(cx, cy - step, r, paint);
            canvas.drawCircle(cx, cy, r, paint);
            canvas.drawCircle(cx, cy + step, r, paint);
        }
    }

    // ---------------- Environment Detection ----------------

    private void detectEnvAndRefresh() {
        noRootMode = nativeDomain();
        io.execute(() -> {
            boolean su = RootShell.findSu() != null;
            boolean rootOk = false;
            if (su && !noRootMode) {
                RootShell.Result id = RootShell.runRoot("id", 20);
                rootOk = id.ok() && id.out.contains("uid=0");
            }
            boolean shizuku = false, shizukuPerm = false;
            if (!rootOk) {
                shizuku = ShizukuHelper.ping();
                shizukuPerm = shizuku && ShizukuHelper.hasPermission();
            }
            final boolean fRoot = rootOk;
            final boolean fShizukuPerm = shizukuPerm;
            final boolean needRequest = shizuku && !shizukuPerm;
            final boolean fInDsu = EnvDetector.isDsu();
            ui.post(() -> {
                rootAvailable = su;
                rootMode = fRoot;
                shizukuMode = !fRoot && fShizukuPerm;
                inDsu = fInDsu;
                if (needRequest) ShizukuHelper.requestPermission(REQ_SHIZUKU);
                refreshAsync();
            });
        });
    }

    private void refreshAsync() {
        io.execute(() -> {
            DsuManager.State st;
            if (rootMode) {
                st = DsuManager.load();
                if (!st.loadOk) st = new DsuManager.State();
            } else if (shizukuMode) {
                st = DsuManager.loadViaShizuku();
                if (!st.loadOk) st = new DsuManager.State();
            } else {
                st = new DsuManager.State();
            }
            final DsuManager.State fs = st;
            ui.post(() -> {
                state = fs;
                activeSlot = state.activeSlot;
                // Trust gsi_tool's running flag: system property detection may fail
                if (state.running) inDsu = true;
                if (!inDsu) AppPrefs.setMainName(this, EnvDetector.mainSystemName(this));
                render();
            });
        });
    }

    // ---------------- Rendering ----------------

    private void render() {
        bodyBox.removeAllViews();
        String sub;
        if (inDsu) {
            String slot = activeSlot == null || activeSlot.isEmpty() ? "" : activeSlot;
            sub = "Current OS: " + (slot.isEmpty() ? "DSU" : slot + " (DSU)");
        } else {
            sub = "Current OS: " + EnvDetector.systemDisplayName(this);
        }
        subtitleView.setText(sub);

        // DSU Status Card
        LinearLayout st = card(P.surfaceContainerHigh);
        LinearLayout head = new LinearLayout(this);
        head.setOrientation(LinearLayout.HORIZONTAL);
        head.setGravity(Gravity.CENTER_VERTICAL);
        head.addView(text("DSU Status", 18f, P.onSurface, true),
                new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        String summary;
        if (rootMode) {
            if (inDsu) {
                summary = "DSU Running" + (activeSlot == null || activeSlot.isEmpty() ? "" : ": " + activeSlot);
            } else {
                summary = "Primary OS";
            }
        } else if (shizukuMode) summary = nativeDomain() ? "Shizuku Rootless" : "Shizuku Read-Only";
        else summary = "Unauthorized";
        head.addView(chip(summary, P.secondaryContainer, P.onSecondaryContainer));
        st.addView(head);

        String info = "Slots: " + state.slots.size();
        if (activeSlot != null && !activeSlot.isEmpty()) info += "  ·  Active: " + activeSlot;
        if (state.freeKB > 0) info += "\nFree space: " + DsuManager.fmtBytes(state.freeKB * 1024);
        TextView infoTv = text(info, 12f, P.onSurfaceVariant, false);
        infoTv.setPadding(0, dp(8), 0, 0);
        st.addView(infoTv);

        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setPadding(0, dp(12), 0, 0);
        row.addView(actionButton("Refresh", P.onPrimary, P.primary, v -> detectEnvAndRefresh()));
        if (rootMode) {
            LinearLayout.LayoutParams gap = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            gap.leftMargin = dp(8);
            row.addView(actionButton("Reboot", P.onPrimaryContainer, P.primaryContainer,
                    v -> showRebootPicker()), gap);
        }
        st.addView(row);
        bodyBox.addView(st, cardParams());

        // Primary OS Card
        bodyBox.addView(mainSystemCard(), cardParams());

        // Slots
        if (!rootMode && !shizukuMode) {
            LinearLayout c = card(P.surfaceContainer);
            c.addView(text(noRootMode ? "Native Install (Rootless)" : "Root Permission Required", 16f, P.onSurface, true));
            StringBuilder sb = new StringBuilder();
            if (noRootMode) {
                sb.append("Install mode is set to \"Native Install\" (rootless): Shizuku authorization required.\nEnvironment: ");
                sb.append(inDsu ? "DSU Running" : "Primary OS");
                sb.append("\nInstall and authorize Shizuku to view slots read-only and install a single system.img without Root.");
            } else {
                sb.append("Please grant root permission to this app in KernelSU / Magisk / APatch.\n");
                if (EnvDetector.hasShizuku(this)) {
                    sb.append("Shizuku detected: switch Install Mode to \"Native Install\" in Settings for rootless support.");
                }
            }
            TextView t = text(sb.toString(), 12f, P.onSurfaceVariant, false);
            t.setPadding(0, dp(6), 0, 0);
            c.addView(t);
            bodyBox.addView(c, cardParams());
        } else {
            if (shizukuMode) {
                LinearLayout hint = card(P.surfaceContainer);
                hint.addView(text(nativeDomain() ? "Shizuku Rootless Mode" : "Shizuku Read-Only Mode",
                        14f, P.onSurface, true));
                hint.addView(text(nativeDomain()
                                ? "Slot status loaded via Shizuku; you can use \"Native Install\" (DSU Sideloader method) to install a single system.img without Root. Enable/disable/delete still requires Root."
                                : "Slot status loaded via Shizuku; installing and managing slots require Root. Switch Install Mode to \"Native Install\" in Settings for rootless installation.",
                        11f, P.onSurfaceVariant, false));
                bodyBox.addView(hint, cardParams());
            }
            if (state.slots.isEmpty()) {
                LinearLayout c = card(P.surfaceContainer);
                c.addView(text("No DSU slots found", 16f, P.onSurface, true));
                bodyBox.addView(c, cardParams());
            } else {
                for (DsuManager.Slot s : orderedSlots()) {
                    bodyBox.addView(slotCard(s), cardParams());
                }
            }
        }

        TextView footer = text("DSU Manager v2.9.1  ·  Developers: XZY / DaFeiYu", 11f, P.onSurfaceVariant, false);
        footer.setGravity(Gravity.CENTER);
        footer.setPadding(0, dp(14), 0, dp(8));
        bodyBox.addView(footer);

        fab.setVisibility(rootMode || shizukuMode ? View.VISIBLE : View.GONE);
    }

    private View mainSystemCard() {
        LinearLayout c = card(P.surfaceContainerHigh);
        LinearLayout head = new LinearLayout(this);
        head.setOrientation(LinearLayout.HORIZONTAL);
        head.setGravity(Gravity.CENTER_VERTICAL);
        head.addView(text("Primary OS", 18f, P.onSurface, true),
                new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        boolean mainRunning = !inDsu;
        head.addView(chip(mainRunning ? "Running" : "Not Running",
                mainRunning ? P.success : P.surfaceVariant,
                mainRunning ? Color.WHITE : P.onSurfaceVariant));
        c.addView(head);

        String name = inDsu ? AppPrefs.mainName(this) : EnvDetector.mainSystemName(this);
        if (name == null || name.isEmpty()) name = "Primary OS";
        String meta = name + "\nAndroid " + android.os.Build.VERSION.RELEASE;
        if (inDsu) meta = "Not running (currently in DSU)\n" + name;
        TextView m = text(meta, 12f, P.onSurfaceVariant, false);
        m.setPadding(0, dp(8), 0, 0);
        c.addView(m);

        if (rootMode && inDsu) {
            LinearLayout actions = new LinearLayout(this);
            actions.setOrientation(LinearLayout.HORIZONTAL);
            actions.setPadding(0, dp(12), 0, 0);
            actions.addView(actionButton("Reboot to Primary OS",
                    P.onPrimary, P.primary, v -> confirmRebootFromMainCard()));
            c.addView(actions);
        }
        return c;
    }

    private void confirmRebootFromMainCard() {
        ThemeUtil.applyDialogTheme(this);
        new AlertDialog.Builder(this)
                .setTitle(inDsu ? "Reboot to Primary OS?" : "Reboot Phone?")
                .setMessage(inDsu
                        ? "This will disable DSU and reboot into the primary OS."
                        : "Reboot your phone immediately.")
                .setNegativeButton("Cancel", null)
                .setPositiveButton("Reboot", (d, w) -> confirmBootMain())
                .show();
    }

    private View slotCard(DsuManager.Slot s) {
        LinearLayout c = card(P.surfaceContainerHigh);
        LinearLayout head = new LinearLayout(this);
        head.setOrientation(LinearLayout.HORIZONTAL);
        head.setGravity(Gravity.CENTER_VERTICAL);
        TextView nameTv = text(s.name, 18f, P.onSurface, true);
        if (rootMode) {
            nameTv.setOnLongClickListener(v -> {
                showRenameDialog(s);
                return true;
            });
        }
        head.addView(nameTv, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        boolean running = inDsu && s.name.equals(activeSlot);
        if (running) head.addView(chip("Running", P.success, Color.WHITE));
        else if (s.active) head.addView(chip("One-Shot", P.secondaryContainer, P.onSecondaryContainer));
        c.addView(head);

        StringBuilder meta = new StringBuilder(
                inDsu && s.totalKB == 0
                        ? "Usage: unreadable in DSU (primary OS data unmounted)"
                        : "Used " + DsuManager.fmtBytes(s.totalKB * 1024));
        if (s.hasSystem) meta.append(" · system ✓");
        if (s.hasUserdata) meta.append(" · userdata ✓");
        if (s.imageCount > 2) meta.append(" · ").append(s.imageCount).append(" partitions");
        TextView m = text(meta.toString(), 12f, P.onSurfaceVariant, false);
        m.setPadding(0, dp(6), 0, 0);
        c.addView(m);

        if (rootMode) {
            LinearLayout actions = new LinearLayout(this);
            actions.setOrientation(LinearLayout.HORIZONTAL);
            actions.setPadding(0, dp(12), 0, 0);
            actions.addView(actionButton("Boot Once", P.primary, withAlpha(P.primary, 26), v -> slotAction("enableOnce", s)));
            actions.addView(gap(dp(2)));
            actions.addView(actionButton("Sticky", P.onPrimaryContainer, P.secondaryContainer, v -> slotAction("enableSticky", s)));
            actions.addView(gap(dp(2)));
            actions.addView(actionButton("Disable", P.onSurface, withAlpha(P.onSurface, 22), v -> slotAction("disable", s)));
            actions.addView(gap(dp(2)));
            actions.addView(actionButton("Delete", P.error, withAlpha(P.error, 22), v -> confirmDelete(s)));
            c.addView(actions);
        }
        return c;
    }

    private View gap(int d) {
        View v = new View(this);
        v.setLayoutParams(new LinearLayout.LayoutParams(dp(d), dp(1)));
        return v;
    }

    private int indexOfPart(String name) {
        for (int i = 0; i < DsuManager.ROM_PARTITIONS.length; i++)
            if (DsuManager.ROM_PARTITIONS[i].equals(name)) return i;
        return 100;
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

    private void slotAction(String action, DsuManager.Slot s) {
        io.execute(() -> {
            RootShell.Result r;
            switch (action) {
                case "enableOnce": r = DsuManager.enableOnce(s.name); break;
                case "enableSticky": r = DsuManager.enableSticky(s.name); break;
                default: r = DsuManager.disable(); break;
            }
            final boolean ok = r.ok();
            ui.post(() -> {
                toast(ok ? "Operation succeeded (takes effect after reboot)" : "Operation failed: " + r.out.trim());
                refreshAsync();
            });
        });
    }

    private void confirmDelete(DsuManager.Slot s) {
        ThemeUtil.applyDialogTheme(this);
        new AlertDialog.Builder(this)
                .setTitle("Delete slot " + s.name + "?")
                .setMessage("This will permanently delete the slot's system images and userdata. This cannot be undone.")
                .setNegativeButton("Cancel", null)
                .setPositiveButton("Delete", (d, w) -> io.execute(() -> {
                    RootShell.Result r = DsuManager.deleteSlot(s.name, activeSlot);
                    ui.post(() -> {
                        toast(r.ok() ? "Deleted " + s.name : "Delete failed");
                        refreshAsync();
                    });
                }))
                .show();
    }

    private void confirmBootMain() {
        io.execute(() -> {
            RootShell.Result r = DsuManager.bootMainSystem(inDsu);
            ui.post(() -> toast(r.ok() ? "Rebooting…" : "Reboot failed: " + r.out.trim()));
        });
    }

    private void showRenameDialog(DsuManager.Slot s) {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(24), dp(20), dp(24), dp(8));
        box.addView(text("Rename slot " + s.name, 18f, P.onSurface, true));
        EditText in = new EditText(this);
        in.setText(s.name);
        in.setSingleLine(true);
        in.setTextSize(TypedValue.COMPLEX_UNIT_SP, 16);
        in.setTextColor(P.onSurface);
        in.setBackground(roundedStroke(P.surfaceVariant, 12, P.outline, 1));
        in.setPadding(dp(12), dp(8), dp(12), dp(8));
        box.addView(in);
        AlertDialog dlg = new AlertDialog.Builder(this)
                .setView(box)
                .setNegativeButton("Cancel", null)
                .setPositiveButton("Rename", null)
                .create();
        dlg.setOnShowListener(d -> dlg.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
            String n = in.getText().toString().trim();
            if (n.equals(s.name)) { dlg.dismiss(); return; }
            if (!n.matches("[A-Za-z0-9_]+")) { toast("Slot name may only contain letters, digits, and underscores"); return; }
            dlg.dismiss();
            io.execute(() -> {
                RootShell.Result r = DsuManager.renameSlot(s.name, n);
                if (r.ok() && r.out.contains("RENAMED_OK")) {
                    int i = slotOrder.indexOf(s.name);
                    if (i >= 0) { slotOrder.set(i, n); saveSlotOrder(); }
                }
                ui.post(() -> {
                    toast(r.ok() && r.out.contains("RENAMED_OK") ? "Renamed to " + n : "Rename failed: " + r.out.trim());
                    refreshAsync();
                });
            });
        }));
        dlg.show();
    }

    // ---------------- Installation ----------------

    private void showInstallChooser() {
        boolean shizukuOk = shizukuMode && ShizukuHelper.hasPermission();
        if (!rootMode && !shizukuOk) {
            toast("Requires Root; or enable rootless mode and authorize Shizuku (single system.img only)");
            return;
        }
        String[] items;
        if (rootMode) {
            items = new String[]{
                    "Install Image / Archive (img / super / zip / tar / gz)",
                    "Install Full ROM (extracted partitions folder)"
            };
        } else {
            items = new String[]{
                    "Install system.img / zip / tar / gz (Native Install, DSU Sideloader method)"
            };
        }
        ThemeUtil.applyDialogTheme(this);
        AlertDialog dlg = new AlertDialog.Builder(this)
                .setTitle("Install DSU")
                .setItems(items, (d, which) -> {
                    if (which == 0) pickImageFile();
                    else if (rootMode) pickFolder();
                })
                .setNegativeButton("Cancel", null)
                .create();
        dlg.show();
        if (dlg.getWindow() != null) dlg.getWindow().setBackgroundDrawable(rounded(P.surfaceContainerHigh, 28));
    }

    private void pickImageFile() {
        final String mt = mtPackage();
        if ("mt".equals(AppPrefs.pickerSource(this)) && mt != null) {
            pickViaMt(mt, REQ_IMAGE_MT);
            return;
        }
        if ("mt".equals(AppPrefs.pickerSource(this))) toast("MT Manager not installed; falling back to System File Picker");
        pickImageFileSystem();
    }

    private void pickImageFileSystem() {
        Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        i.addCategory(Intent.CATEGORY_OPENABLE);
        i.setType("*/*");
        i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION);
        startSystemPicker(i, REQ_IMAGE);
    }

    private void pickFolder() {
        final String mt = mtPackage();
        if ("mt".equals(AppPrefs.pickerSource(this)) && mt != null) {
            pickViaMt(mt, REQ_TREE_MT);
            return;
        }
        if ("mt".equals(AppPrefs.pickerSource(this))) toast("MT Manager not installed; falling back to System File Picker");
        pickFolderSystem();
    }

    private void pickFolderSystem() {
        Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT_TREE);
        i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION
                | Intent.FLAG_GRANT_PREFIX_URI_PERMISSION);
        i.putExtra("android.content.extra.SHOW_ADVANCED", true);
        startSystemPicker(i, REQ_TREE);
    }

    /** Installed MT Manager package name (release / canary), or null if not installed. */
    private String mtPackage() {
        PackageManager pm = getPackageManager();
        for (String pkg : MT_PKGS) {
            try {
                pm.getPackageInfo(pkg, 0);
                return pkg;
            } catch (Throwable ignored) {
            }
        }
        return null;
    }

    /** Use MT Manager's own file picker UI (declares ACTION_OPEN_DOCUMENT / GET_CONTENT). */
    private void pickViaMt(String pkg, int req) {
        Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        i.addCategory(Intent.CATEGORY_OPENABLE);
        i.setType("*/*");
        i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
        i.setPackage(pkg);
        if (getPackageManager().queryIntentActivities(i, 0).isEmpty()) {
            i.setAction(Intent.ACTION_GET_CONTENT);
        }
        try {
            startActivityForResult(i, req);
        } catch (Throwable t) {
            toast("Unable to open MT Manager: " + t.getMessage());
        }
    }

    /**
     * Launch Android's built-in file picker (DocumentsUI); its sidebar lists storage providers such as MT Manager.
     * Falls back to system default resolution if DocumentsUI is absent.
     */
    private void startSystemPicker(Intent i, int req) {
        try {
            java.util.List<android.content.pm.ResolveInfo> list =
                    getPackageManager().queryIntentActivities(i, 0);
            for (android.content.pm.ResolveInfo ri : list) {
                String pkg = ri.activityInfo.packageName;
                for (String want : DOCUMENTS_UI_PKGS) {
                    if (want.equals(pkg)) {
                        i.setPackage(pkg);
                        break;
                    }
                }
                if (i.getPackage() != null) break;
            }
        } catch (Throwable ignored) {
        }
        startActivityForResult(i, req);
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode == REQ_SAVE_LOG) {
            if (resultCode == RESULT_OK && data != null && data.getData() != null
                    && pendingLogText != null) {
                try (java.io.OutputStream out = getContentResolver().openOutputStream(data.getData())) {
                    if (out == null) throw new RuntimeException("Unable to write");
                    out.write(pendingLogText.getBytes("UTF-8"));
                    toast("Log saved");
                } catch (Throwable t) {
                    toast("Failed to save log: " + t.getMessage());
                }
            }
            pendingLogText = null;
            pendingLogName = null;
            return;
        }
        if (resultCode != RESULT_OK || data == null || data.getData() == null) return;
        if (requestCode == REQ_IMAGE || requestCode == REQ_IMAGE_MT) {
            Uri uri = data.getData();
            if (requestCode == REQ_IMAGE) {
                takePersist(uri);
                rememberUri(REQ_IMAGE, uri);
            }
            String name = queryName(uri);
            long size = querySize(uri);
            analyzePackage(uri, name, size);
        } else if (requestCode == REQ_TREE) {
            Uri tree = data.getData();
            takePersist(tree);
            rememberUri(REQ_TREE, tree);
            scanFolder(tree);
        } else if (requestCode == REQ_TREE_MT) {
            // MT Manager can only pick files: use the selected file's parent directory as the full ROM folder
            String path = pathOf(data.getData());
            String dir = null;
            if (path != null) {
                File f = new File(path);
                dir = f.isDirectory() ? path : f.getParent();
            }
            if (dir == null) {
                toast("Could not locate folder from MT Manager path; please use System File Picker instead");
            } else {
                scanFolderPath(dir);
            }
        }
    }

    /** Open input stream for selected file: prefer ContentResolver (SAF / MT Manager FileProvider), fall back to root cat if real path is available. */
    private InputStream openUriStream(Uri uri) throws Exception {
        try {
            InputStream in = getContentResolver().openInputStream(uri);
            if (in != null) return in;
        } catch (Throwable ignored) {
        }
        String path = pathOf(uri);
        String su = RootShell.findSu();
        if (path != null && su != null) {
            return new ProcessBuilder(su, "-c", "cat '" + path.replace("'", "'\\''") + "'")
                    .redirectError(ProcessBuilder.Redirect.DISCARD).start().getInputStream();
        }
        throw new RuntimeException("Unable to read selected file");
    }

    /** Extract filesystem path from a URI returned by MT Manager etc.; returns null if unavailable. */
    private String pathOf(Uri uri) {
        if (uri == null) return null;
        String p = uri.getPath();
        if (p == null || p.isEmpty()) return null;
        if ("file".equals(uri.getScheme())) return p;
        if (p.startsWith("/storage/") || p.startsWith("/mnt/") || p.startsWith("/sdcard/")
                || p.startsWith("/data/")) {
            return p;
        }
        return null;
    }

    /** Request persistent URI permission so the same source can be accessed next time. */
    private void takePersist(Uri uri) {
        try {
            getContentResolver().takePersistableUriPermission(uri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION);
        } catch (Throwable ignored) {
        }
    }

    private void rememberUri(int requestCode, Uri uri) {
        if (uri == null) return;
        String key = LAST_URI_KEY + (requestCode == REQ_IMAGE ? "image" : "tree");
        try {
            AppPrefs.p(this).edit().putString(key, uri.toString()).apply();
        } catch (Throwable ignored) {
        }
    }

    private String queryName(Uri uri) {
        try (Cursor c = getContentResolver().query(uri, null, null, null, null)) {
            if (c != null && c.moveToFirst()) {
                int i = c.getColumnIndex(OpenableColumns.DISPLAY_NAME);
                if (i >= 0 && !c.isNull(i)) return c.getString(i);
            }
        } catch (Throwable ignored) {
        }
        return uri.getLastPathSegment();
    }

    private long querySize(Uri uri) {
        try (Cursor c = getContentResolver().query(uri, null, null, null, null)) {
            if (c != null && c.moveToFirst()) {
                int i = c.getColumnIndex(OpenableColumns.SIZE);
                if (i >= 0 && !c.isNull(i)) return c.getLong(i);
            }
        } catch (Throwable ignored) {
        }
        return 0;
    }

    private void analyzePackage(Uri uri, String name, long size) {
        final ArrayList<String> logs = new ArrayList<>();
        clearInstallCache();
        AlertDialog dlg = progressDialog("Analyzing package…", false);
        dlg.show();
        io.execute(() -> {
            ImageFormatDetector.Plan plan;
            try (InputStream in = openUriStream(uri)) {
                if (in == null) throw new RuntimeException("Unable to read file");
                plan = ImageFormatDetector.prepare(in, size, imageCache, s -> {
                    logs.add(s);
                    ui.post(() -> setProgressText(dlg, s));
                });
            } catch (Throwable t) {
                plan = new ImageFormatDetector.Plan();
                plan.error = "Read failed: " + t.getMessage();
                logs.add(plan.error);
            }
            final ImageFormatDetector.Plan fp = plan;
            ui.post(() -> {
                dlg.dismiss();
                if (fp.error != null && !fp.error.isEmpty()) {
                    clearInstallCache();
                    showFailureDialog("Failed to parse package", fp.error, logs, null);
                    return;
                }
                boolean planOk = fp.rawFile != null
                        || fp.kind == ImageFormatDetector.KIND_SUPER
                        || (fp.kind == ImageFormatDetector.KIND_MULTI && !fp.partFiles.isEmpty());
                if (!planOk) {
                    clearInstallCache();
                    showFailureDialog("No installable image found",
                            "Please select system.img, super.img, or a zip/tar containing partition images", logs, null);
                    return;
                }
                pendingPlan = fp;
                pendingFolder.clear();
                showPlanDialog("Install Image: " + fp.label, planSummary(fp), fp.totalBytes);
            });
        });
    }

    private void scanFolder(Uri tree) {
        io.execute(() -> {
            final ArrayList<PartInput> parts = new ArrayList<>();
            try {
                Uri children = DocumentsContract.buildChildDocumentsUriUsingTree(tree,
                        DocumentsContract.getTreeDocumentId(tree));
                try (Cursor c = getContentResolver().query(children,
                        new String[]{DocumentsContract.Document.COLUMN_DOCUMENT_ID,
                                DocumentsContract.Document.COLUMN_DISPLAY_NAME,
                                DocumentsContract.Document.COLUMN_SIZE}, null, null, null)) {
                    if (c != null) {
                        while (c.moveToNext()) {
                            String docId = c.getString(0);
                            String n = c.getString(1);
                            long sz = c.isNull(2) ? 0 : c.getLong(2);
                            String part = nameToPartition(n);
                            if (part == null) continue;
                            PartInput pi = new PartInput();
                            pi.name = part;
                            pi.display = n;
                            pi.size = sz;
                            pi.uri = DocumentsContract.buildDocumentUriUsingTree(tree, docId);
                            parts.add(pi);
                        }
                    }
                }
            } catch (Throwable t) {
                ui.post(() -> showFailureDialog("Failed to read folder", String.valueOf(t.getMessage()),
                        new ArrayList<>(), null));
                return;
            }
            finishFolderScan(parts);
        });
    }

    /** Scan an extracted ROM folder by path using root (used when picking a folder via MT Manager). */
    private void scanFolderPath(String dir) {
        io.execute(() -> {
            final ArrayList<PartInput> parts = new ArrayList<>();
            try {
                String safe = dir.replace("'", "'\\''");
                RootShell.Result r = RootShell.runRoot("cd '" + safe + "' 2>/dev/null && for f in *.img; do "
                        + "[ -f \"$f\" ] && echo \"$f|$(stat -c %s \"$f\")\"; done", 60);
                if (r != null && r.out != null) {
                    for (String line : r.out.split("\n")) {
                        line = line.trim();
                        int bar = line.lastIndexOf('|');
                        if (bar <= 0) continue;
                        String n = line.substring(0, bar);
                        long sz = 0;
                        try {
                            sz = Long.parseLong(line.substring(bar + 1).trim());
                        } catch (Throwable ignored) {
                        }
                        String part = nameToPartition(n);
                        if (part == null) continue;
                        PartInput pi = new PartInput();
                        pi.name = part;
                        pi.display = n;
                        pi.size = sz;
                        pi.uri = Uri.fromFile(new File(dir, n));
                        parts.add(pi);
                    }
                }
            } catch (Throwable t) {
                ui.post(() -> showFailureDialog("Failed to read folder", String.valueOf(t.getMessage()),
                        new ArrayList<>(), null));
                return;
            }
            finishFolderScan(parts);
        });
    }

    private void finishFolderScan(final ArrayList<PartInput> parts) {
        parts.sort((a, b) -> indexOfPart(a.name) - indexOfPart(b.name));
        boolean hasSystem = false;
        for (PartInput pi : parts) if ("system".equals(pi.name)) hasSystem = true;
        if (!hasSystem) {
            ui.post(() -> toast("Folder is missing system.img"));
            return;
        }
        ui.post(() -> {
            pendingFolder.clear();
            pendingFolder.addAll(parts);
            pendingPlan = null;
            long total = 0;
            StringBuilder sb = new StringBuilder();
            for (PartInput pi : parts) {
                total += pi.size;
                sb.append("  · ").append(pi.name).append(": ")
                        .append(DsuManager.fmtBytes(pi.size)).append('\n');
            }
            showPlanDialog("Full ROM (" + parts.size() + " partitions)",
                    sb + "Total: " + DsuManager.fmtBytes(total), total);
        });
    }

    /** Open partition stream for a full ROM: SAF content:// via ContentResolver, MT Manager file paths via root. */
    private InputStream openPartStream(PartInput pi) throws Exception {
        if ("file".equals(pi.uri.getScheme())) {
            String su = RootShell.findSu();
            if (su == null) throw new RuntimeException("No root permission to read " + pi.display);
            String path = pi.uri.getPath().replace("'", "'\\''");
            return new ProcessBuilder(su, "-c", "cat '" + path + "'")
                    .redirectError(ProcessBuilder.Redirect.DISCARD).start().getInputStream();
        }
        return getContentResolver().openInputStream(pi.uri);
    }

    private String nameToPartition(String fileName) {
        if (fileName == null) return null;
        String n = fileName.toLowerCase(Locale.US).trim();
        if (!n.endsWith(".img")) return null;
        n = n.substring(0, n.length() - 4);
        if (n.endsWith("_a") || n.endsWith("_b")) n = n.substring(0, n.length() - 2);
        for (String p : DsuManager.ROM_PARTITIONS) if (p.equals(n)) return p;
        return null;
    }

    private String planSummary(ImageFormatDetector.Plan p) {
        if (p.kind == ImageFormatDetector.KIND_SINGLE) {
            return "Single system image detected\nSize: " + DsuManager.fmtBytes(p.totalBytes)
                    + "\nWill be installed as the system partition.";
        }
        if (p.kind == ImageFormatDetector.KIND_MULTI) {
            StringBuilder sb = new StringBuilder("Detected " + p.partFiles.size() + " partition images:\n");
            int shown = 0;
            long total = 0;
            for (ImageFormatDetector.PartFile pf : p.partFiles) {
                total += pf.size;
                if (shown++ < 8) {
                    sb.append("  · ").append(pf.name).append(": ")
                            .append(DsuManager.fmtBytes(pf.size)).append('\n');
                }
            }
            if (p.partFiles.size() > 8) sb.append("  · ").append(p.partFiles.size()).append(" partitions total\n");
            sb.append("Total: ").append(DsuManager.fmtBytes(total));
            return sb.toString();
        }
        StringBuilder sb = new StringBuilder("Detected " + p.partitions.size() + " partitions:\n");
        int shown = 0;
        long total = 0;
        for (SuperImage.Partition sp : p.partitions) {
            total += sp.size;
            if (shown++ < 8) sb.append("  · ").append(sp.name).append(": ").append(DsuManager.fmtBytes(sp.size)).append('\n');
        }
        if (p.partitions.size() > 8) sb.append("  · ").append(p.partitions.size()).append(" partitions total\n");
        sb.append("Total: ").append(DsuManager.fmtBytes(total));
        return sb.toString();
    }

    private void showPlanDialog(String title, String summary, long totalBytes) {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(24), dp(20), dp(24), dp(8));
        box.addView(text(title, 18f, P.onSurface, true));
        TextView info = text(summary, 12f, P.onSurfaceVariant, false);
        info.setPadding(0, dp(8), 0, dp(12));
        box.addView(info);
        box.addView(text("Slot Name", 12f, P.onSurfaceVariant, false));
        EditText slotIn = new EditText(this);
        slotIn.setText(DsuManager.guessNewSlot(state));
        slotIn.setSingleLine(true);
        slotIn.setTextSize(TypedValue.COMPLEX_UNIT_SP, 16);
        slotIn.setTextColor(P.onSurface);
        slotIn.setBackground(roundedStroke(P.surfaceVariant, 12, P.outline, 1));
        slotIn.setPadding(dp(12), dp(8), dp(12), dp(8));
        box.addView(slotIn);
        box.addView(text("userdata Size (GB)", 12f, P.onSurfaceVariant, false));
        EditText gbIn = new EditText(this);
        gbIn.setText("8");
        gbIn.setInputType(InputType.TYPE_CLASS_NUMBER);
        gbIn.setSingleLine(true);
        gbIn.setTextSize(TypedValue.COMPLEX_UNIT_SP, 16);
        gbIn.setTextColor(P.onSurface);
        gbIn.setBackground(roundedStroke(P.surfaceVariant, 12, P.outline, 1));
        gbIn.setPadding(dp(12), dp(8), dp(12), dp(8));
        box.addView(gbIn);
        TextView hint = text("Install mode: " + ("native".equals(AppPrefs.installDomain(this))
                ? "Native Install (DSU Sideloader method, Shizuku rootless, single system.img only)"
                : "Software Install (super / full ROM multi-partition, requires Root; Native Install recommended for single system.img)")
                + "\nDefaults to one-shot boot after installation; next reboot returns to primary OS.", 11f, P.onSurfaceVariant, false);
        hint.setPadding(0, dp(10), 0, 0);
        box.addView(hint);

        AlertDialog dlg = new AlertDialog.Builder(this)
                .setView(box)
                .setNegativeButton("Cancel", (d, w) -> discardPendingPlan())
                .setOnCancelListener(d -> discardPendingPlan())
                .setPositiveButton("Start Install", null)
                .create();
        dlg.setOnShowListener(d -> dlg.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
            String slot = slotIn.getText().toString().trim();
            if (!slot.matches("[A-Za-z0-9_]+")) { toast("Slot name may only contain letters, digits, and underscores"); return; }
            int gb;
            try { gb = Integer.parseInt(gbIn.getText().toString().trim()); } catch (Exception e) { gb = 8; }
            if (gb < 1) gb = 1;
            if (gb > 256) gb = 256;
            dlg.dismiss();
            startInstall(slot, (long) gb * 1024L * 1024L * 1024L);
        }));
        dlg.show();
    }

    private void showRebootPicker() {
        final String[] names = new String[state.slots.size() + 1];
        names[0] = "Primary OS";
        for (int i = 0; i < state.slots.size(); i++) {
            DsuManager.Slot s = state.slots.get(i);
            names[i + 1] = s.name + (s.name.equals(activeSlot) ? " (Current)" : "");
        }
        ThemeUtil.applyDialogTheme(this);
        new AlertDialog.Builder(this)
                .setTitle("Reboot To")
                .setItems(names, (d, which) -> {
                    if (which == 0) {
                        confirmRebootFromMainCard();
                    } else {
                        askRebootToDsu(state.slots.get(which - 1).name);
                    }
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    private void confirmRebootToDsu() {
        if (state.slots.isEmpty()) { toast("No bootable DSU slots available"); return; }
        if (state.slots.size() == 1) {
            askRebootToDsu(state.slots.get(0).name);
            return;
        }
        String[] names = new String[state.slots.size()];
        for (int i = 0; i < state.slots.size(); i++) names[i] = state.slots.get(i).name;
        ThemeUtil.applyDialogTheme(this);
        new AlertDialog.Builder(this)
                .setTitle("Reboot to which DSU slot?")
                .setItems(names, (d, which) -> askRebootToDsu(names[which]))
                .setNegativeButton("Cancel", null)
                .show();
    }

    private void askRebootToDsu(String slot) {
        String msg = inDsu
                ? "Switch to this DSU slot and reboot immediately."
                : "Enable this slot for a one-shot boot and reboot immediately; next reboot will return to the primary OS.";
        ThemeUtil.applyDialogTheme(this);
        new AlertDialog.Builder(this)
                .setTitle("Reboot to DSU \"" + slot + "\"?")
                .setMessage(msg)
                .setNegativeButton("Cancel", null)
                .setPositiveButton("Enable & Reboot", (d, w) -> rebootToDsu(slot))
                .show();
    }

    private void rebootToDsu(String slot) {
        io.execute(() -> {
            RootShell.Result r = DsuManager.enableOnceFallback(slot);
            if (r == null || !(r.ok() || r.out.contains("ENABLED_OK"))) {
                ui.post(() -> toast("Failed to enable DSU: " + (r == null ? "no output" : r.out.trim())));
                return;
            }
            if (inDsu) {
                // Switching slots inside DSU: do not run gsi_tool disable or it will return to primary OS
                RootShell.runRoot("reboot", 120);
            } else {
                DsuManager.bootMainSystem(false);
            }
        });
    }

    private boolean nativeDomain() {
        return "native".equals(AppPrefs.installDomain(this));
    }

    private void showNativeLaunchedDialog() {
        ThemeUtil.applyDialogTheme(this);
        AlertDialog dlg = new AlertDialog.Builder(this)
                .setTitle("System DSU Installer Launched")
                .setMessage("Tap \"Install\" in the system \"Dynamic System Updates\" confirmation dialog. "
                        + "Once installation finishes, you can boot into DSU from the system notification; return here and refresh to see the new slot.")
                .setPositiveButton("Got It", null)
                .create();
        dlg.show();
        if (dlg.getWindow() != null) {
            dlg.getWindow().setBackgroundDrawable(rounded(P.surfaceContainerHigh, 28));
        }
    }

    private void startInstall(String slot, long userdataBytes) {
        if (state.running) {
            clearInstallCache();
            toast("Currently running in DSU; please return to the primary OS before installing");
            return;
        }
        final boolean nativeModeDomain = nativeDomain() || forceNativeOnce;
        forceNativeOnce = false;
        if (!rootMode && !nativeModeDomain) {
            clearInstallCache();
            toast("Root required; for rootless install, switch Install Mode to \"Native Install\" and authorize Shizuku");
            return;
        }
        if (!rootMode && !ShizukuHelper.hasPermission()) {
            clearInstallCache();
            toast("Rootless install requires Shizuku authorization");
            return;
        }
        boolean detail = AppPrefs.showInstallDetails(this);
        final InstallLogger log = new InstallLogger(this, slot);
        log.add("=== DSU Manager 2.9.1 Install Start ===");
        log.add("slot=" + slot + " userdata=" + DsuManager.fmtBytes(userdataBytes)
                + " domain=" + AppPrefs.installDomain(this));

        ProgressBar bar = new ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal);
        bar.setMax(1000);
        bar.setProgress(0);
        TextView status = text("Preparing…", 13f, P.onSurfaceVariant, false);
        status.setPadding(0, dp(6), 0, dp(10));
        TextView logView = null;
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(24), dp(20), dp(24), dp(16));
        box.addView(text("Installing", 16f, P.onSurface, true));
        box.addView(status);
        box.addView(bar);
        if (detail) {
            ScrollView sv = new ScrollView(this);
            logView = text("", 10f, P.onSurfaceVariant, false);
            logView.setTypeface(Typeface.MONOSPACE);
            logView.setPadding(0, dp(10), 0, 0);
            sv.addView(logView);
            box.addView(sv, new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, dp(150)));
        }
        AlertDialog dlg = new AlertDialog.Builder(this).setView(box).setCancelable(false).create();
        dlg.show();
        if (dlg.getWindow() != null) dlg.getWindow().setBackgroundDrawable(rounded(P.surfaceContainerHigh, 24));

        final TextView fLogView = logView;
        final ImageFormatDetector.Plan plan = pendingPlan;
        final ArrayList<PartInput> folder = new ArrayList<>(pendingFolder);

        io.execute(() -> {
            int parts = plan != null
                    ? (plan.kind == ImageFormatDetector.KIND_SUPER
                        ? plan.partitions.size()
                        : (plan.kind == ImageFormatDetector.KIND_MULTI ? plan.partFiles.size() : 1))
                    : folder.size();
            final int[] doneParts = {0};
            final long totalBytes = plan != null ? plan.totalBytes : sumFolder(folder);
            final long[] doneBytes = {0};
            try {
                if (nativeModeDomain) {
                    if (plan == null || plan.kind != ImageFormatDetector.KIND_SINGLE) {
                        throw new RuntimeException("Native Install (DSU Sideloader method) only supports a single system.img; "
                                + "please use Software Install (requires Root) for super.img or full ROM folders");
                    }
                    log.add("Native Install (DSU Sideloader method, Shizuku rootless supported)");
                    final int[] lastPct = {-1};
                    DsuSideloadInstaller.Result nr = DsuSideloadInstaller.install(
                            this, plan.rawFile, plan.totalBytes, userdataBytes,
                            (permille, msg) -> {
                                ui.post(() -> {
                                    bar.setProgress(permille);
                                    status.setText(msg);
                                });
                                if (permille - lastPct[0] >= 50) {
                                    lastPct[0] = permille;
                                    log.add(msg);
                                }
                            });
                    log.add("gz=" + nr.gzPath + " shell_rc=" + nr.shellCode);
                    if (nr.shellOut != null && !nr.shellOut.trim().isEmpty()) {
                        log.add("shell: " + nr.shellOut.trim());
                    }
                    if (!nr.ok) throw new RuntimeException(nr.message);
                    clearInstallCache();
                    log.add("=== INSTALL_OK ===");
                    ui.post(() -> {
                        dlg.dismiss();
                        showNativeLaunchedDialog();
                        refreshAsync();
                    });
                    return;
                }
                if (plan != null) {
                    log.add("plan=" + plan.label + " file="
                            + (plan.rawFile != null ? plan.rawFile.getName() : "-")
                            + " size=" + DsuManager.fmtBytes(plan.size));
                    if (plan.kind == ImageFormatDetector.KIND_SINGLE) {
                        try (InputStream sysIn = new FileInputStream(plan.rawFile)) {
                            installOne(slot, "system", sysIn, plan.size, userdataBytes, true,
                                    log, status, bar, fLogView, doneBytes, totalBytes, actual -> {
                                log.add("system write complete");
                            });
                        }
                    } else if (plan.kind == ImageFormatDetector.KIND_MULTI) {
                        for (ImageFormatDetector.PartFile pf : plan.partFiles) {
                            log.add("Installing partition " + pf.name + " (" + DsuManager.fmtBytes(pf.size) + ")");
                            ui.post(() -> status.setText("Installing " + pf.name
                                    + " (" + (doneParts[0] + 1) + "/" + parts + ")"));
                            try (InputStream in = new FileInputStream(pf.file)) {
                                installOne(slot, pf.name, in, pf.size, userdataBytes,
                                        "system".equals(pf.name) && doneParts[0] == 0,
                                        log, status, bar, fLogView, doneBytes, totalBytes, null);
                            }
                            doneParts[0]++;
                        }
                    } else {
                        for (SuperImage.Partition sp : plan.partitions) {
                            log.add("Installing partition " + sp.name + " (" + DsuManager.fmtBytes(sp.size) + ")");
                            ui.post(() -> status.setText("Installing " + sp.name
                                    + " (" + (doneParts[0] + 1) + "/" + parts + ")"));
                            InputStream in = SuperImage.openPartition(plan.rawFile, sp);
                            installOne(slot, sp.name, in, sp.size, userdataBytes,
                                    "system".equals(sp.name) && doneParts[0] == 0,
                                    log, status, bar, fLogView, doneBytes, totalBytes, null);
                            doneParts[0]++;
                        }
                    }
                } else {
                    for (PartInput pi : folder) {
                        log.add("Installing partition " + pi.name + " (" + DsuManager.fmtBytes(pi.size) + ")");
                        ui.post(() -> status.setText("Installing " + pi.name
                                + " (" + (doneParts[0] + 1) + "/" + parts + ")"));
                        InputStream in = openPartStream(pi);
                        if (in == null) throw new RuntimeException("Unable to read " + pi.display);
                        try {
                            installOne(slot, pi.name, in, pi.size, userdataBytes,
                                    "system".equals(pi.name) && doneParts[0] == 0,
                                    log, status, bar, fLogView, doneBytes, totalBytes, null);
                        } finally {
                            try {
                                in.close();
                            } catch (Throwable ignored) {
                            }
                        }
                        doneParts[0]++;
                    }
                }
                clearInstallCache();
                log.add("=== INSTALL_OK ===");
                ui.post(() -> {
                    dlg.dismiss();
                    showSuccessDialog(slot, parts, log);
                    refreshAsync();
                });
            } catch (Throwable t) {
                log.add("=== INSTALL_FAILED ===", t);
                final String reason = analyzeFailure(t.getMessage() + "\n");
                final boolean canFallback = !nativeModeDomain
                        && plan != null && plan.kind == ImageFormatDetector.KIND_SINGLE;
                if (canFallback) {
                    RootShell.runRoot("gsi_tool cancel >/dev/null 2>&1; "
                            + "rm -rf '/data/gsi/dsu/" + slot + "/' '/metadata/gsi/dsu/" + slot + "/'; "
                            + "if [ \"$(cat /metadata/gsi/dsu/active 2>/dev/null)\" = \"" + slot + "\" ]; then "
                            + "  : > /metadata/gsi/dsu/active; rm -f /metadata/gsi/dsu/one_shot_boot; fi", 60);
                    log.add("Cleaned up failed slot; Native Install retry available");
                } else {
                    // No retry: clean up install cache regardless of outcome
                    clearInstallCache();
                }
                ui.post(() -> {
                    dlg.dismiss();
                    if (canFallback) {
                        showSoftwareFallbackDialog(reason, log, slot, userdataBytes);
                    } else {
                        showFailureDialog("Installation Failed", reason, null, log);
                    }
                    refreshAsync();
                });
            }
        });
    }

    /** Discard pending package (on cancel or dismissing retry dialog): clear cache so no temp files remain. */
    private void discardPendingPlan() {
        pendingPlan = null;
        pendingFolder.clear();
        clearInstallCache();
    }

    /** Clean up temporary install cache (raw, extracted, sparse-converted files under cache/images) after install finishes. */
    private void clearInstallCache() {
        final int[] deleted = {0};
        try {
            File[] files = imageCache.listFiles();
            if (files != null) {
                for (File f : files) deleteRecursively(f, deleted);
            }
        } catch (Throwable ignored) {
        }
        android.util.Log.i("DSUAPP", "clearInstallCache deleted=" + deleted[0]);
    }

    private static void deleteRecursively(File f, int[] deleted) {
        if (f == null) return;
        if (f.isDirectory()) {
            File[] children = f.listFiles();
            if (children != null) {
                for (File c : children) deleteRecursively(c, deleted);
            }
        }
        if (f.delete()) deleted[0]++;
    }

    private long sumFolder(ArrayList<PartInput> parts) {
        long t = 0;
        for (PartInput p : parts) t += p.size;
        return t;
    }

    private interface After {
        void run(boolean ok);
    }

    private void installOne(String slot, String partition, InputStream in, long size,
                            long userdataBytes, boolean guard, InstallLogger log,
                            TextView status, ProgressBar bar, TextView logView,
                            long[] doneBytes, long totalBytes, After after) throws Exception {
        final long[] last = {0};
        boolean nativeMode = "native".equals(AppPrefs.installDomain(this)) && size == totalBytes;
        RootShell.Result r;
        if (nativeMode) {
            log.add("Native install (file redirection)");
            File tmp = new File(imageCache, "native_" + System.currentTimeMillis() + ".img");
            try {
                try (java.io.FileOutputStream fos = new java.io.FileOutputStream(tmp)) {
                    byte[] buf = new byte[1024 * 1024];
                    int n;
                    while ((n = in.read(buf)) > 0) {
                        fos.write(buf, 0, n);
                    }
                }
                r = DsuManager.install(slot, tmp.getAbsolutePath(), size, userdataBytes);
            } finally {
                tmp.delete();
            }
        } else {
            r = DsuManager.installPartitionStream(slot, partition, in, size, userdataBytes, guard,
                    (written, total) -> {
                        long base = doneBytes[0];
                        long now = base + written;
                        if (totalBytes > 0) {
                            int permille = (int) Math.min(1000, now * 1000 / totalBytes);
                            ui.post(() -> bar.setProgress(permille));
                        }
                        if (written - last[0] >= 128L * 1024 * 1024) {
                            last[0] = written;
                            String line = partition + " " + DsuManager.fmtBytes(written)
                                    + " / " + DsuManager.fmtBytes(total);
                            log.add(line);
                            if (logView != null) ui.post(() -> logView.append("\n" + line));
                        }
                    });
        }
        doneBytes[0] += size;
        String out = r.out;
        log.add("gsi_tool rc=" + r.code + " " + (out.length() > 500 ? out.substring(0, 500) : out));
        if (after != null) after.run(r.ok() && (out.contains("INSTALL_OK") || out.contains("Please reboot")));
        if (!(out.contains("INSTALL_OK") || out.contains("Please reboot") || (r.ok() && nativeMode))) {
            throw new RuntimeException(partition + " install failed: " + out.trim());
        }
    }

    private String analyzeFailure(String out) {
        String s = out == null ? "" : out.toLowerCase(Locale.US);
        if (s.contains("err_slot_exists")) return "Slot already exists; choose another slot name or delete the old slot first.";
        if (s.contains("no su binary")) return "Root permission not granted.";
        if (s.contains("operation not permitted") || s.contains("eperm")) return "Permission denied by SELinux (gsid restriction).";
        if (s.contains("in progress")) return "Previous gsid installation did not finish; attempted cancel, please retry.";
        if (s.contains("no space")) return "Insufficient storage space.";
        if (s.contains("err_no_tool")) return "System is missing gsi_tool.";
        if (s.contains("timeout")) return "Execution timed out (large image or write stalled).";
        if (s.contains("install_failed")) return "gsi_tool returned failure (see log for exit code).";
        if (out == null || out.trim().isEmpty()) return "Unknown error; please check the log.";
        String first = out.trim().split("\n")[0];
        return first.length() > 200 ? first.substring(0, 200) : first;
    }

    private long queryTotal(String slot, long userdataBytes) {
        return userdataBytes;
    }

    // ---------------- Result Dialogs ----------------

    private void showSuccessDialog(String slot, int parts, InstallLogger log) {
        ThemeUtil.applyDialogTheme(this);
        AlertDialog dlg = new AlertDialog.Builder(this)
                .setTitle("Installation Successful")
                .setMessage("Installed to DSU slot \"" + slot + "\"\nTotal: " + parts + " partition(s).")
                .setPositiveButton("Save Log", (d, w) -> saveLogViaSaf(log.text(), log.fileName()))
                .setNeutralButton("Reboot Now", (d, w) -> io.execute(() -> {
                    DsuManager.enableOnce(slot);
                    RootShell.Result r = DsuManager.bootMainSystem(inDsu);
                    ui.post(() -> toast("Rebooting…"));
                }))
                .setNegativeButton("Close", null)
                .create();
        dlg.show();
        if (dlg.getWindow() != null) dlg.getWindow().setBackgroundDrawable(rounded(P.surfaceContainerHigh, 28));
    }

    private void saveLogViaSaf(String content, String fileName) {
        if (content == null) content = "";
        pendingLogText = content;
        pendingLogName = fileName;
        Intent i = new Intent(Intent.ACTION_CREATE_DOCUMENT);
        i.addCategory(Intent.CATEGORY_OPENABLE);
        i.setType("text/plain");
        i.putExtra(Intent.EXTRA_TITLE, fileName);
        try {
            startActivityForResult(i, REQ_SAVE_LOG);
        } catch (Throwable t) {
            toast("No file saver app available");
        }
    }

    private void showSoftwareFallbackDialog(String reason, InstallLogger log, String slot, long userdataBytes) {
        ThemeUtil.applyDialogTheme(this);
        AlertDialog dlg = new AlertDialog.Builder(this)
                .setTitle("Software Install Failed")
                .setMessage(reason + "\n\n"
                        + "Under root solutions such as KernelSU, gsi_tool committing image data to gsid may be denied by SELinux.\n"
                        + "You can retry this single system.img using \"Native Install\" (system DSU installer).")
                .setPositiveButton("Switch to Native Install", (d, w) -> {
                    forceNativeOnce = true;
                    startInstall(slot, userdataBytes);
                })
                .setNeutralButton("Save Log", (d, w) -> {
                    clearInstallCache();
                    saveLogViaSaf(log.text(), log.fileName());
                })
                .setNegativeButton("Close", (d, w) -> clearInstallCache())
                .setOnCancelListener(d -> clearInstallCache())
                .create();
        dlg.show();
        if (dlg.getWindow() != null) {
            dlg.getWindow().setBackgroundDrawable(rounded(P.surfaceContainerHigh, 28));
        }
    }

    private void showFailureDialog(String title, String reason, ArrayList<String> extra, InstallLogger log) {
        StringBuilder msg = new StringBuilder();
        msg.append("Reason: ").append(reason).append('\n');
        if (extra != null && !extra.isEmpty()) {
            msg.append('\n');
            for (int i = 0; i < Math.min(6, extra.size()); i++) msg.append(extra.get(i)).append('\n');
        }
        ThemeUtil.applyDialogTheme(this);
        AlertDialog.Builder b = new AlertDialog.Builder(this)
                .setTitle(title)
                .setMessage(msg.toString())
                .setNegativeButton("Close", null);
        if (log != null) {
            b.setPositiveButton("Save Log", (d, w) -> saveLogViaSaf(log.text(), log.fileName()));
        }
        AlertDialog dlg = b.create();
        dlg.show();
        if (dlg.getWindow() != null) dlg.getWindow().setBackgroundDrawable(rounded(P.surfaceContainerHigh, 28));
    }

    // ---------------- Progress Dialog ----------------

    private AlertDialog progressDialog(String title, boolean horizontal) {
        ProgressBar bar = new ProgressBar(this, null,
                horizontal ? android.R.attr.progressBarStyleHorizontal : android.R.attr.progressBarStyle);
        bar.setMax(1000);
        TextView status = text(title, 13f, P.onSurfaceVariant, false);
        status.setPadding(0, dp(6), 0, dp(10));
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(24), dp(20), dp(24), dp(16));
        box.addView(status);
        box.addView(bar);
        AlertDialog dlg = new AlertDialog.Builder(this).setView(box).setCancelable(false).create();
        dlg.show();
        if (dlg.getWindow() != null) dlg.getWindow().setBackgroundDrawable(rounded(P.surfaceContainerHigh, 24));
        return dlg;
    }

    private void setProgressText(AlertDialog dlg, String s) {
        try {
            LinearLayout box = (LinearLayout) ((ViewGroup) dlg.getWindow().getDecorView())
                    .getChildAt(0);
            // Simple fallback: ignore, progress text is already set on creation
        } catch (Throwable ignored) {
        }
    }

    // ---------------- Utilities ----------------

    private void toast(String s) {
        ui.post(() -> Toast.makeText(this, s, Toast.LENGTH_LONG).show());
    }
}

