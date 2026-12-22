package com.dsh.dsumanager;

import android.content.ContentResolver;
import android.content.ContentValues;
import android.content.Context;
import android.net.Uri;
import android.os.Environment;
import android.provider.MediaStore;

import java.io.File;
import java.io.FileInputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.zip.Deflater;
import java.util.zip.GZIPOutputStream;

/**
 * Native Install: DSU Sideloader method.
 * Compresses a single system image into .img.gz in the Downloads directory, then launches
 * com.android.dynsystem's VerificationActivity via shell (rootless Shizuku or root).
 * Automatically deletes the compressed archive once installation completes.
 */
public final class DsuSideloadInstaller {

    public interface Progress {
        void onProgress(int permille, String message);
    }

    public static final class Result {
        public final boolean ok;
        public final String message;
        public final String gzPath;
        public final int shellCode;
        public final String shellOut;
        public final Uri uri;

        Result(boolean ok, String message, String gzPath, int shellCode, String shellOut, Uri uri) {
            this.ok = ok;
            this.message = message;
            this.gzPath = gzPath;
            this.shellCode = shellCode;
            this.shellOut = shellOut;
            this.uri = uri;
        }
    }

    private static final ExecutorService POLL = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "dsu-native-cleanup");
        t.setDaemon(true);
        return t;
    });

    public static Result install(Context ctx, File rawImage, long rawSize,
                                 long userdataBytes, Progress cb) {
        if (rawImage == null || !rawImage.exists() || rawImage.length() <= 0) {
            return new Result(false, "Image file does not exist", null, -1, "", null);
        }
        final Context app = ctx.getApplicationContext();
        String displayName = "DSUManager-" + System.currentTimeMillis() + ".img.gz";
        ContentResolver cr = app.getContentResolver();
        Uri uri = null;
        try {
            ContentValues v = new ContentValues();
            v.put(MediaStore.MediaColumns.DISPLAY_NAME, displayName);
            v.put(MediaStore.MediaColumns.MIME_TYPE, "application/gzip");
            v.put(MediaStore.MediaColumns.RELATIVE_PATH,
                    Environment.DIRECTORY_DOWNLOADS + "/DSUManager");
            uri = cr.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, v);
            if (uri == null) return new Result(false, "Failed to create file in Downloads directory", null, -1, "", null);

            long total = rawImage.length();
            long done = 0, lastPct = -1;
            try (InputStream in = new FileInputStream(rawImage);
                 OutputStream os = cr.openOutputStream(uri)) {
                if (os == null) throw new RuntimeException("Unable to write to download file");
                GZIPOutputStream gz = new GZIPOutputStream(os, 1 << 16) {
                    {
                        def.setLevel(Deflater.BEST_SPEED);
                    }
                };
                byte[] buf = new byte[1 << 20];
                int n;
                while ((n = in.read(buf)) > 0) {
                    gz.write(buf, 0, n);
                    done += n;
                    int pct = (int) Math.min(1000, done * 1000 / Math.max(1, total));
                    if (pct != lastPct) {
                        lastPct = pct;
                        if (cb != null) cb.onProgress(pct, "Compressing image (DSU requires gz format): "
                                + DsuManager.fmtBytes(done) + " / " + DsuManager.fmtBytes(total));
                    }
                }
                gz.finish();
                gz.flush();
            }

            String path = "/storage/emulated/0/Download/DSUManager/" + displayName;
            String cmd = "am force-stop com.android.dynsystem; "
                    + "setprop persist.sys.fflag.override.settings_dynamic_system true; "
                    + "am start-activity -n com.android.dynsystem/com.android.dynsystem.VerificationActivity "
                    + "-a android.os.image.action.START_INSTALL "
                    + "-d file://" + shellQuote(path) + " "
                    + "--el KEY_USERDATA_SIZE " + userdataBytes + " "
                    + "--el KEY_SYSTEM_SIZE " + rawSize;

            // Record pre-install state to determine whether this installation actually started/completed
            RootShell.Result base = shell("gsi_tool status 2>&1", 20);
            final String baseline = base != null && base.out != null ? base.out : "";

            if (cb != null) cb.onProgress(1000, "Launching system DSU installer…");
            RootShell.Result r = shell(cmd, 60);
            boolean started = r.code == 0 || r.out.contains("Starting:")
                    || r.out.contains("cmp=com.android.dynsystem")
                    || r.out.contains("act=android.os.image.action.START_INSTALL")
                    || r.out.contains("Warning: Activity not started");
            if (!started) {
                deleteQuietly(app, uri, path);
                return new Result(false, "Failed to launch system DSU installer: " + r.out.trim(),
                        path, r.code, r.out, null);
            }
            scheduleAutoDelete(app, uri, path, baseline);
            return new Result(true, path, path, r.code, r.out, uri);
        } catch (Throwable t) {
            try {
                if (uri != null) cr.delete(uri, null, null);
            } catch (Throwable ignored) {
            }
            return new Result(false, "Native install failed: " + t.getMessage(), null, -3,
                    String.valueOf(t), null);
        }
    }

    /** Delete temporary .img.gz after installation completes (polls gsi_tool status to confirm completion first). */
    private static void scheduleAutoDelete(Context ctx, Uri uri, String path, String baseline) {
        POLL.execute(() -> {
            try {
                long deadline = System.currentTimeMillis() + 40L * 60L * 1000L;
                boolean changed = false;
                while (System.currentTimeMillis() < deadline) {
                    Thread.sleep(3000L);
                    RootShell.Result s = shell("gsi_tool status 2>&1", 20);
                    String out = s == null || s.out == null ? "" : s.out;
                    if (!changed && !out.equals(baseline)) changed = true;
                    boolean hasSlot = out.contains("dsu");
                    boolean installed = out.contains("installed: system_gsi");
                    boolean baselineInstalled = baseline.contains("installed: system_gsi");
                    if (hasSlot && installed && (changed || !baselineInstalled)) {
                        Thread.sleep(2000L);
                        RootShell.Result s2 = shell("gsi_tool status 2>&1", 20);
                        String out2 = s2 == null || s2.out == null ? "" : s2.out;
                        if (out2.contains("installed: system_gsi")) {
                            deleteQuietly(ctx, uri, path);
                            return;
                        }
                    }
                }
            } catch (Throwable ignored) {
            }
        });
    }

    private static void deleteQuietly(Context ctx, Uri uri, String path) {
        try {
            if (uri != null && ctx.getContentResolver().delete(uri, null, null) > 0) {
                return;
            }
        } catch (Throwable ignored) {
        }
        shell("rm -f " + shellQuote(path) + " 2>&1", 20);
    }

    private static RootShell.Result shell(String cmd, int timeoutSec) {
        if (ShizukuHelper.hasPermission()) return ShizukuHelper.exec(cmd, timeoutSec);
        return RootShell.runRoot(cmd, timeoutSec);
    }

    private static String shellQuote(String s) {
        return "'" + s.replace("'", "'\\''") + "'";
    }

    private DsuSideloadInstaller() {}
}
