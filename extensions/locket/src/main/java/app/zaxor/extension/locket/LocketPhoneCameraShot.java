// extensions/locket/src/main/java/app/zaxor/extension/locket/LocketPhoneCameraShot.java
// Java / Android API 26+ (gallery parts on 30+/33+) / Opens the phone's camera app and brings the new shot into Locket

package app.zaxor.extension.locket;

import android.Manifest;
import android.app.Activity;
import android.content.ActivityNotFoundException;
import android.content.ClipData;
import android.content.ContentResolver;
import android.content.ContentUris;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.database.Cursor;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.provider.MediaStore;
import android.view.View;

import java.lang.reflect.Method;

/**
 * Opens the phone's own camera app with all its modes (photo, video, portrait, night...). When the user comes
 * back to Locket with something new in the gallery, Locket's camera roll button is pressed:
 * <ul>
 *   <li>with access to photos and videos, the picker is not shown at all and the newest photo or video is handed
 *       to Locket as if it had been picked, so Locket goes straight to its send screen;</li>
 *   <li>without it, the picker opens with the new shot first. The change is seen through
 *       {@link MediaStore#getGeneration}, which needs no permission.</li>
 * </ul>
 * Locket's camera roll is expo-image-picker's {@code launchImageLibraryAsync}; its picker is started through
 * {@code MainActivity.startActivityForResult}, which is hooked into {@link #interceptPicker}. Main thread.
 */
public final class LocketPhoneCameraShot {

    static final String PHONE_CAMERA_PACKAGE = "com.oplus.camera";
    private static final String PREF_ASKED_MEDIA = "lp_phone_camera_media_asked";
    private static final int PERMISSION_REQUEST = 0x4C43;
    /** A visit to the camera longer than this is not a quick shot for Locket any more. */
    private static final long SESSION_MAX_MS = 15L * 60L * 1000L;
    /** The camera app may still be saving a photo or video when Locket is back. */
    private static final long SAVE_WAIT_MS = 4000L;
    private static final long POLL_MS = 200L;
    /** How long to wait for Locket's camera page to be back on screen. */
    private static final long VIEWFINDER_WAIT_MS = 6000L;
    /** The page needs a moment to settle before its library button reacts. */
    private static final long OPEN_DELAY_MS = 500L;
    /** A picked shot not taken by the picker in this time is dropped. */
    private static final long PICK_TTL_MS = 10_000L;

    private static final Handler MAIN = new Handler(Looper.getMainLooper());

    private static long sessionStartedMs;
    private static long sessionStartedWallSec;
    private static long sessionGeneration = -1L;
    private static boolean openAfterPermission;
    private static Uri pendingPick;
    private static long pendingPickUntilMs;

    private LocketPhoneCameraShot() {
    }

    /** Opens the phone's camera app, asking once for gallery access first; returns {@code false} when impossible. */
    static boolean start(Activity activity) {
        if (shouldAskForMedia(activity)) {
            LocketPatchesSettings.setExtraString(activity, PREF_ASKED_MEDIA, "1");
            openAfterPermission = true;
            activity.requestPermissions(new String[]{
                    Manifest.permission.READ_MEDIA_IMAGES, Manifest.permission.READ_MEDIA_VIDEO}, PERMISSION_REQUEST);
            LocketPatchesLogger.info("PhoneCamera", "Asked for photo and video access before opening the camera");
            return true;
        }
        return openCamera(activity);
    }

    private static boolean openCamera(Activity activity) {
        long generation = generation(activity);
        Intent intent = new Intent(MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA);
        intent.setPackage(PHONE_CAMERA_PACKAGE);
        try {
            activity.startActivity(intent);
        } catch (ActivityNotFoundException e) {
            try {
                activity.startActivity(new Intent(MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA));
            } catch (ActivityNotFoundException | SecurityException e2) {
                LocketPatchesLogger.warn("PhoneCamera", "No camera app to open: " + e2);
                return false;
            }
        } catch (SecurityException e) {
            LocketPatchesLogger.warn("PhoneCamera", "Phone camera not allowed: " + e);
            return false;
        }
        sessionStartedMs = SystemClock.uptimeMillis();
        sessionStartedWallSec = System.currentTimeMillis() / 1000L;
        sessionGeneration = generation;
        LocketPatchesLogger.info("PhoneCamera", "Opened the phone camera (gallery access "
                + (hasMediaAccess(activity) ? "granted" : "missing") + ")");
        return true;
    }

    /** Called when Locket's main screen is in front again. */
    static void onLocketResumed(Activity activity) {
        if (openAfterPermission) {
            // The permission dialog has closed; open the camera whatever the answer was.
            openAfterPermission = false;
            openCamera(activity);
            return;
        }
        long started = sessionStartedMs;
        if (started == 0L) {
            return;
        }
        sessionStartedMs = 0L;
        long away = SystemClock.uptimeMillis() - started;
        if (away > SESSION_MAX_MS) {
            return;
        }
        if (hasMediaAccess(activity)) {
            waitForNewestShot(activity, sessionStartedWallSec, SystemClock.uptimeMillis(), away);
        } else if (sessionGeneration >= 0L) {
            waitForGalleryChange(activity, sessionGeneration, SystemClock.uptimeMillis(), away);
        }
    }

    // ----------------------------------------------------------------------------------- with gallery access

    private static void waitForNewestShot(Activity activity, long sinceWallSec, long sinceMs, long awayMs) {
        Uri newest = newestShot(activity, sinceWallSec);
        if (newest != null) {
            pendingPick = newest;
            pendingPickUntilMs = SystemClock.uptimeMillis() + PICK_TTL_MS;
            LocketPatchesLogger.info("PhoneCamera", "New shot after " + awayMs / 1000 + " s away: " + newest);
            whenLibraryButtonReady(activity, SystemClock.uptimeMillis(), true);
            return;
        }
        if (SystemClock.uptimeMillis() - sinceMs < SAVE_WAIT_MS) {
            MAIN.postDelayed(() -> waitForNewestShot(activity, sinceWallSec, sinceMs, awayMs), POLL_MS);
        } else {
            LocketPatchesLogger.info("PhoneCamera", "No new photo or video after " + awayMs / 1000 + " s away");
        }
    }

    /** The photo or video added last since {@code sinceWallSec}, or {@code null}. */
    private static Uri newestShot(Context context, long sinceWallSec) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) {
            return null;
        }
        Bundle args = new Bundle();
        args.putString(ContentResolver.QUERY_ARG_SQL_SELECTION,
                "(" + MediaStore.Files.FileColumns.MEDIA_TYPE + "=? OR " + MediaStore.Files.FileColumns.MEDIA_TYPE
                        + "=?) AND " + MediaStore.MediaColumns.DATE_ADDED + ">=?");
        args.putStringArray(ContentResolver.QUERY_ARG_SQL_SELECTION_ARGS, new String[]{
                Integer.toString(MediaStore.Files.FileColumns.MEDIA_TYPE_IMAGE),
                Integer.toString(MediaStore.Files.FileColumns.MEDIA_TYPE_VIDEO),
                Long.toString(sinceWallSec - 2L)});
        args.putStringArray(ContentResolver.QUERY_ARG_SORT_COLUMNS, new String[]{MediaStore.MediaColumns.DATE_ADDED});
        args.putInt(ContentResolver.QUERY_ARG_SORT_DIRECTION, ContentResolver.QUERY_SORT_DIRECTION_DESCENDING);
        args.putInt(ContentResolver.QUERY_ARG_LIMIT, 1);
        String[] columns = {MediaStore.MediaColumns._ID, MediaStore.Files.FileColumns.MEDIA_TYPE};
        try (Cursor cursor = context.getContentResolver().query(
                MediaStore.Files.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY), columns, args, null)) {
            if (cursor == null || !cursor.moveToFirst()) {
                return null;
            }
            long id = cursor.getLong(0);
            boolean video = cursor.getInt(1) == MediaStore.Files.FileColumns.MEDIA_TYPE_VIDEO;
            Uri collection = video
                    ? MediaStore.Video.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
                    : MediaStore.Images.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY);
            return ContentUris.withAppendedId(collection, id);
        } catch (RuntimeException e) {
            LocketPatchesLogger.warn("PhoneCamera", "Gallery query failed: " + e);
            return null;
        }
    }

    /**
     * Hooked at the start of {@code MainActivity.startActivityForResult}. Answers Locket's photo picker with the
     * shot just taken instead of opening it; returns {@code true} when the picker must not start.
     */
    public static boolean interceptPicker(Activity activity, Intent intent, int requestCode) {
        try {
            return answerPicker(activity, intent, requestCode);
        } catch (Throwable t) {
            // Every activity Locket starts passes here; never let this stop one.
            LocketPatchesLogger.warn("PhoneCamera", "Picker check skipped: " + t);
            return false;
        }
    }

    private static boolean answerPicker(Activity activity, Intent intent, int requestCode) {
        Uri pick = pendingPick;
        // A plain startActivity arrives with request code -1.
        if (pick == null || activity == null || requestCode < 0 || !isPicker(intent)) {
            return false;
        }
        pendingPick = null;
        if (SystemClock.uptimeMillis() > pendingPickUntilMs) {
            return false;
        }
        Intent result = new Intent();
        result.setData(pick);
        result.setClipData(ClipData.newRawUri("", pick));
        result.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
        MAIN.post(() -> deliverResult(activity, requestCode, result));
        LocketPatchesLogger.info("PhoneCamera", "Handed the new shot to Locket's picker (" + intent.getAction() + ")");
        return true;
    }

    static boolean isPicker(Intent intent) {
        String action = intent != null ? intent.getAction() : null;
        if (action == null) {
            return false;
        }
        return action.endsWith(".PICK_IMAGES")
                || Intent.ACTION_GET_CONTENT.equals(action)
                || Intent.ACTION_PICK.equals(action)
                || Intent.ACTION_OPEN_DOCUMENT.equals(action);
    }

    /** Sends the answer the way a finished picker would, through {@code Activity.onActivityResult}. */
    private static void deliverResult(Activity activity, int requestCode, Intent result) {
        try {
            Method onResult = Activity.class.getDeclaredMethod("onActivityResult", int.class, int.class, Intent.class);
            onResult.setAccessible(true);
            onResult.invoke(activity, requestCode, Activity.RESULT_OK, result);
        } catch (ReflectiveOperationException | RuntimeException e) {
            LocketPatchesLogger.warn("PhoneCamera", "Shot not handed over: " + e);
        }
    }

    // -------------------------------------------------------------------------------- without gallery access

    private static void waitForGalleryChange(Activity activity, long before, long sinceMs, long awayMs) {
        long now = generation(activity);
        if (now > before) {
            LocketPatchesLogger.info("PhoneCamera", "Gallery changed while away for " + awayMs / 1000
                    + " s: opening the camera roll");
            whenLibraryButtonReady(activity, SystemClock.uptimeMillis(), false);
            return;
        }
        if (SystemClock.uptimeMillis() - sinceMs < SAVE_WAIT_MS) {
            MAIN.postDelayed(() -> waitForGalleryChange(activity, before, sinceMs, awayMs), POLL_MS);
        } else {
            LocketPatchesLogger.info("PhoneCamera", "Nothing new in the gallery after " + awayMs / 1000 + " s away");
        }
    }

    // ---------------------------------------------------------------------------------------------- helpers

    private static void whenLibraryButtonReady(Activity activity, long sinceMs, boolean direct) {
        boolean shown = !activity.isFinishing() && activity.hasWindowFocus()
                && LocketGridDrawable.hasVisibleCameraViewfinder()
                && LocketCameraButtons.find(LocketCameraButtons.CAMERA_ROLL) != null;
        if (!shown) {
            if (SystemClock.uptimeMillis() - sinceMs < VIEWFINDER_WAIT_MS) {
                MAIN.postDelayed(() -> whenLibraryButtonReady(activity, sinceMs, direct), POLL_MS);
            } else {
                pendingPick = null;
                LocketGridDrawable.showCustomHud(LocketI18n.tr("📷 Mở thư viện để gửi ảnh/video vừa chụp",
                        "📷 Open the library to send what you just shot"));
            }
            return;
        }
        MAIN.postDelayed(() -> {
            View button = LocketCameraButtons.find(LocketCameraButtons.CAMERA_ROLL);
            if (button == null) {
                pendingPick = null;
                return;
            }
            if (direct) {
                pendingPickUntilMs = SystemClock.uptimeMillis() + PICK_TTL_MS;
                LocketGridDrawable.showCustomHud(LocketI18n.tr("📷 Đang mở ảnh/video vừa chụp",
                        "📷 Opening what you just shot"));
            } else {
                LocketGridDrawable.showCustomHud(LocketI18n.tr("📷 Chọn ảnh/video vừa chụp ở đầu thư viện",
                        "📷 Pick what you just shot at the top of the library"));
            }
            LocketViewfinderGestures.tapForLocket(activity, button);
        }, OPEN_DELAY_MS);
    }

    static boolean hasMediaAccess(Context context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
            return false;
        }
        return context.checkSelfPermission(Manifest.permission.READ_MEDIA_IMAGES) == PackageManager.PERMISSION_GRANTED
                && context.checkSelfPermission(Manifest.permission.READ_MEDIA_VIDEO) == PackageManager.PERMISSION_GRANTED;
    }

    private static boolean shouldAskForMedia(Activity activity) {
        return Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU
                && !hasMediaAccess(activity)
                && LocketPatchesSettings.getExtraString(PREF_ASKED_MEDIA, "").isEmpty();
    }

    /** A number that grows whenever the gallery changes; -1 when unknown. */
    private static long generation(Context context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) {
            return -1L;
        }
        try {
            return MediaStore.getGeneration(context, MediaStore.VOLUME_EXTERNAL_PRIMARY);
        } catch (RuntimeException e) {
            LocketPatchesLogger.debug("PhoneCamera", "Gallery generation unknown: " + e);
            return -1L;
        }
    }
}
