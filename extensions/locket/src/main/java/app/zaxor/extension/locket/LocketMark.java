// extensions/locket/src/main/java/app/zaxor/extension/locket/LocketMark.java
// Java / Android API 26+ / Turns the mod off when the author's name has been removed or changed

package app.zaxor.extension.locket;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageInfo;
import android.net.Uri;

import app.zaxor.aurora.AuroraAboutDialog;

import java.io.InputStream;
import java.nio.charset.StandardCharsets;

/**
 * The name HoangLe, the GitHub links and the row "HoangLe Locket" in Locket's own settings belong to this mod. When any
 * of them is changed, in the source or with an editor in the finished app, {@link LocketPatchesSettings#isPaused()}
 * stays true, so every feature of the mod is off while Locket itself keeps working, and {@link #explain} says why.
 */
final class LocketMark {

    /** FNV-1a 64 of the name, the profile and the repository, so that no plain copy sits next to the check. */
    private static final long SEAL = 6826565617037603434L;
    /** "HoangLe Locket", the row that {@code LocketSettingsMenuPatch} writes into Locket's JavaScript. */
    private static final byte[] ROW = {18, 53, 59, 52, 61, 22, 63, 122, 22, 53, 57, 49, 63, 46};
    private static final int KEY = 0x5A;
    private static final String PREF = "lp_mark_bundle";

    private static final boolean NAMES = matches(AuroraAboutDialog.BRAND, AuroraAboutDialog.MAINTAINER_URL,
            AuroraAboutDialog.PROJECT_REPOSITORY);
    private static volatile boolean bundleChanged;
    private static volatile boolean loaded;
    private static boolean explained;

    private LocketMark() {
    }

    static boolean intact() {
        return NAMES && !bundleChanged;
    }

    static boolean matches(String brand, String profile, String repository) {
        return seal(brand + "\n" + profile + "\n" + repository) == SEAL;
    }

    static long seal(String text) {
        long hash = 0xcbf29ce484222325L;
        for (byte b : text.getBytes(StandardCharsets.UTF_8)) {
            hash ^= b & 0xff;
            hash *= 0x100000001b3L;
        }
        return hash;
    }

    static byte[] row() {
        byte[] row = new byte[ROW.length];
        for (int i = 0; i < row.length; i++) {
            row[i] = (byte) (ROW[i] ^ KEY);
        }
        return row;
    }

    /** Remembered result for this install of the app; the JavaScript is read again after each update. */
    static void load(Context context) {
        if (loaded || context == null) {
            return;
        }
        loaded = true;
        SharedPreferences prefs = context.getSharedPreferences("locket_patches", Context.MODE_PRIVATE);
        String stamp = stamp(context);
        String known = prefs.getString(PREF, "");
        if (known.startsWith(stamp + ":")) {
            bundleChanged = known.endsWith(":changed");
            return;
        }
        Context app = context.getApplicationContext();
        Thread reader = new Thread(() -> {
            boolean found = contains(app, "index.android.bundle", row());
            bundleChanged = !found;
            prefs.edit().putString(PREF, stamp + (found ? ":ok" : ":changed")).apply();
            if (!found) {
                LocketPatchesLogger.warn("Mark", "The settings row of this mod was changed; the mod is off");
            }
        }, "LocketMark");
        reader.setDaemon(true);
        reader.setPriority(Thread.MIN_PRIORITY);
        reader.start();
    }

    private static String stamp(Context context) {
        try {
            PackageInfo info = context.getPackageManager().getPackageInfo(context.getPackageName(), 0);
            return Long.toString(info.lastUpdateTime);
        } catch (Exception e) {
            return "0";
        }
    }

    /** Streams the asset and looks for {@code wanted}, without holding the whole file. */
    static boolean contains(Context context, String asset, byte[] wanted) {
        try (InputStream in = context.getAssets().open(asset)) {
            return contains(in, wanted);
        } catch (Exception e) {
            // An app without this file is no app this mod patched; nothing to judge.
            return true;
        }
    }

    static boolean contains(InputStream in, byte[] wanted) throws java.io.IOException {
        byte[] block = new byte[64 * 1024];
        int matched = 0;
        for (int n; (n = in.read(block)) > 0; ) {
            for (int i = 0; i < n; i++) {
                byte b = block[i];
                while (matched > 0 && b != wanted[matched]) {
                    matched = fallback(wanted, matched);
                }
                if (b == wanted[matched] && ++matched == wanted.length) {
                    return true;
                }
            }
        }
        return false;
    }

    /** Longest proper prefix of {@code wanted[0..matched)} that is also its suffix (plain KMP step, no table). */
    private static int fallback(byte[] wanted, int matched) {
        for (int length = matched - 1; length > 0; length--) {
            boolean same = true;
            for (int i = 0; i < length && same; i++) {
                same = wanted[i] == wanted[matched - length + i];
            }
            if (same) {
                return length;
            }
        }
        return 0;
    }

    /** Once per start, when the mod is off because of a changed name. */
    static void explain(Activity activity) {
        if (intact() || explained || !LocketTheme.isActivityAlive(activity)) {
            return;
        }
        explained = true;
        LocketSheetComponents.showDarkConfirmDialog(activity, new LocketTheme(activity),
                LocketI18n.tr("Bản chỉnh này đã bị sửa", "This mod was altered"),
                LocketI18n.tr("Tên tác giả HoangLe đã bị xóa hoặc đổi, nên mọi tính năng của bản chỉnh đã tự tắt. "
                                + "Locket vẫn dùng bình thường. Tải bản gốc tại github.com/HOANGGLEEE/lockettt.",
                        "The author's name HoangLe was removed or changed, so every feature of this mod is off. "
                                + "Locket itself works as usual. Get the original at github.com/HOANGGLEEE/lockettt."),
                LocketI18n.tr("Đóng", "Close"),
                LocketI18n.tr("Tải bản gốc", "Get the original"),
                false,
                () -> {
                    try {
                        activity.startActivity(new Intent(Intent.ACTION_VIEW,
                                Uri.parse("https://github.com/HOANGGLEEE/lockettt")));
                    } catch (RuntimeException ignored) {
                        // No browser; the message already names the address.
                    }
                });
    }
}
