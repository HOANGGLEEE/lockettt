// extensions/locket/src/main/java/app/zaxor/extension/locket/LocketChatPhotoLink.java
// Java / Android API 26+ / A photo sent to exactly one friend also becomes a message in the chat with them

package app.zaxor.extension.locket;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.os.Handler;
import android.os.Looper;
import android.widget.Toast;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.util.UUID;

/**
 * Locket's chat cannot carry pictures: a message is text and, at most, the id of the Locket it answers. With this
 * feature on, the JavaScript side sends the one receiver of a new photo a message that points at that photo (see
 * {@code ChatPhotoLinkRewriter}), so the photo shows in the conversation with the caption next to it.
 *
 * <p>This class publishes what the JavaScript side needs and tells the user what the server said.
 *
 * <p>Version 1.65.47 sent the message the moment the photo was posted, and the server refused it on the user's
 * phone (2026-12-20; the reason could not be read, the phone was not connected). Two things changed because of
 * that: the message now waits {@link #DELAY_MS} so that the new Locket has reached the friend, and a refusal is
 * shown with the server's own words, so that the user can pass them on without a cable.
 */
public final class LocketChatPhotoLink {

    /** Config value with the text for photos without a caption; its presence switches the JavaScript side on. */
    static final String TEXT_KEY = "reply_moment";
    /** Config value with the start of the message token. */
    static final String TOKEN_KEY = "client_token";
    /** Config value with the wait before the message is sent, in milliseconds. */
    static final String DELAY_KEY = "delayMs";
    /**
     * How long the message waits after the photo was posted. The server refused a message sent at once; whether
     * waiting is what it needs is not known yet, so the wait is long enough to rule out "too early".
     */
    static final int DELAY_MS = 8000;
    /** Bridge tag of the server's answer. */
    static final String TAG = "replyMoment";
    /** Camera emoji: what a message says when the photo has no caption. */
    static final String DEFAULT_TEXT = "\uD83D\uDCF7";
    /** A token is this start plus twelve characters of the photo, which together look like Locket's own tokens. */
    static final int TOKEN_START_LENGTH = 24;

    private static final int LOG_LIMIT = 300;

    private LocketChatPhotoLink() {
    }

    /** The first 24 characters of a random UUID, hyphens included; new for every start of the app. */
    static String newTokenStart() {
        return UUID.randomUUID().toString().substring(0, TOKEN_START_LENGTH);
    }

    /** Called with what the server answered, as JSON, or with the text of the error. */
    static void onAnswer(String answer) {
        String problem = problemOf(answer);
        if (problem == null) {
            LocketPatchesLogger.info("ChatPhoto", "The server took the message that points at the new photo");
            toast(LocketI18n.tr("Ảnh đã vào đoạn chat", "Photo added to the chat"));
        } else {
            LocketPatchesLogger.warn("ChatPhoto", "The server refused the message that points at the new photo: "
                    + problem);
            showRefusal(problem);
        }
    }

    /** What the user reads when the server said no: the reason in the server's own words. */
    static String refusalText(String problem) {
        return LocketI18n.tr(
                "Ảnh vẫn đã gửi như một Locket bình thường, chỉ không vào được đoạn chat.\n\nMáy chủ trả lời:\n",
                "The photo was sent as a normal Locket, it just did not get into the chat.\n\nThe server said:\n")
                + problem;
    }

    private static void showRefusal(String problem) {
        new Handler(Looper.getMainLooper()).post(() -> {
            Activity activity = LocketPatchesEntry.getCurrentActivity();
            if (activity == null) {
                toast(LocketI18n.tr("Máy chủ không cho đưa ảnh vào đoạn chat: ", "Not added to the chat: ") + problem);
                return;
            }
            try {
                new AlertDialog.Builder(activity, android.R.style.Theme_DeviceDefault_Dialog_Alert)
                        .setTitle(LocketI18n.tr("Ảnh không vào được đoạn chat", "Photo not added to the chat"))
                        .setMessage(refusalText(problem))
                        .setNegativeButton(LocketI18n.tr("Đóng", "Close"), null)
                        .setPositiveButton(LocketI18n.tr("Sao chép", "Copy"), (dialog, which) -> copy(activity, problem))
                        .show();
            } catch (RuntimeException e) {
                LocketPatchesLogger.debug("ChatPhoto", "Dialog not shown: " + e);
                toast(LocketI18n.tr("Máy chủ không cho đưa ảnh vào đoạn chat: ", "Not added to the chat: ") + problem);
            }
        });
    }

    private static void copy(Context context, String text) {
        try {
            ClipboardManager clipboard = (ClipboardManager) context.getSystemService(Context.CLIPBOARD_SERVICE);
            if (clipboard != null) {
                clipboard.setPrimaryClip(ClipData.newPlainText("Locket", text));
            }
        } catch (RuntimeException e) {
            LocketPatchesLogger.debug("ChatPhoto", "Reason not copied: " + e);
        }
    }

    /**
     * {@code null} when [answer] says the message was taken, otherwise a short reason. The answer of the cloud
     * function is {@code {"data": {"status": 200, ...}}}; a status from 400 on or a filled {@code errors} list is
     * a refusal, and so is anything that is not JSON (the text of a thrown error).
     */
    static String problemOf(String answer) {
        String text = answer == null ? "" : answer.trim();
        if (!text.startsWith("{")) {
            return clip(text.isEmpty() ? "no answer" : text);
        }
        try {
            JSONObject data = new JSONObject(text).optJSONObject("data");
            if (data == null) {
                return clip("no data in " + text);
            }
            int status = data.optInt("status", 200);
            JSONArray errors = data.optJSONArray("errors");
            if (status >= 400 || errors != null && errors.length() > 0) {
                return clip("status " + status + (errors != null ? " " + errors : ""));
            }
            return null;
        } catch (JSONException e) {
            return clip("unreadable answer: " + text);
        }
    }

    private static String clip(String text) {
        return text.length() <= LOG_LIMIT ? text : text.substring(0, LOG_LIMIT) + "...";
    }

    private static void toast(String text) {
        Context context = LocketPatchesSettings.getAppContext();
        if (context == null) {
            return;
        }
        new Handler(Looper.getMainLooper()).post(() -> {
            try {
                Toast.makeText(context, text, Toast.LENGTH_LONG).show();
            } catch (RuntimeException e) {
                LocketPatchesLogger.debug("ChatPhoto", "Toast not shown: " + e);
            }
        });
    }
}
