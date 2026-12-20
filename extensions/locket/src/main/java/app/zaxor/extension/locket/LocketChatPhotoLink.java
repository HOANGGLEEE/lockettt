// extensions/locket/src/main/java/app/zaxor/extension/locket/LocketChatPhotoLink.java
// Java / Android API 26+ / A photo sent to exactly one friend also becomes a message in the chat with them

package app.zaxor.extension.locket;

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
 * <p>This class publishes what the JavaScript side needs and tells the user what the server said. Whether the
 * server accepts a message that points at the sender's own Locket was not known when this was written; the answer
 * is logged so that it can be read from the phone.
 */
public final class LocketChatPhotoLink {

    /** Config value with the text for photos without a caption; its presence switches the JavaScript side on. */
    static final String TEXT_KEY = "reply_moment";
    /** Config value with the start of the message token. */
    static final String TOKEN_KEY = "client_token";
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
            toast(LocketI18n.tr("Ảnh đã gửi, nhưng máy chủ không cho đưa vào đoạn chat",
                    "Photo sent, but the server did not add it to the chat"));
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
                Toast.makeText(context, text, Toast.LENGTH_SHORT).show();
            } catch (RuntimeException e) {
                LocketPatchesLogger.debug("ChatPhoto", "Toast not shown: " + e);
            }
        });
    }
}
