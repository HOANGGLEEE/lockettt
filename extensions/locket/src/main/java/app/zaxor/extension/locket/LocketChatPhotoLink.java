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

import java.lang.reflect.Method;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Locket's chat cannot carry pictures: a message is text and, at most, the id of the Locket it answers. With this
 * feature on, the JavaScript side sends the one receiver of a new photo a message that points at that photo (see
 * {@code ChatPhotoLinkRewriter}), so the photo shows in the conversation with the caption next to it.
 *
 * <p>This class publishes what the JavaScript side needs and tells the user what the server said.
 *
 * <p>Version 1.65.47 sent the message the moment the photo was posted, and the server refused it on the user's
 * phone (2026-12-20). Version 1.65.48 waited eight seconds and showed a refusal in the server's own words.
 *
 * <p>What the server wants was found on 2026-12-23, on the Locket 2.6.2 line of this project, where it works on the
 * user's phone: the post of the photo itself has to carry the token of the message that will point at it
 * ({@code message_client_token}, next to {@code recipients} and {@code md5}), the way the app Forket does it, and
 * the message then uses the same token. The JavaScript side cannot add a field to the post (no new names can be put
 * into the bundle), so {@link #rewriteCallable} adds it on the native side, where the request passes React Native
 * Firebase on its way out. The token is the published start plus twelve characters of the photo's md5, which both
 * sides can work out. The text of a message without a caption is the one Locket itself uses for a photo message,
 * "Sent a Locket": with it Locket shows the photo alone, and no empty bubble.
 */
public final class LocketChatPhotoLink {

    /** Config value with the text for photos without a caption; its presence switches the JavaScript side on. */
    static final String TEXT_KEY = "reply_moment";
    /** Config value with the start of the message token. */
    static final String TOKEN_KEY = "client_token";
    /** Config value with the wait before the message is sent, in milliseconds. */
    static final String DELAY_KEY = "delayMs";
    /**
     * How long the message waits after the photo was posted, so that the server has the photo's picture ready for
     * the conversation. It was 2.5 seconds, as on the 2.6.2 line; on the user's phone a photo took 9 to 10 seconds
     * from the shutter to the message being taken (2026-12-24), of which this wait was the only part that is not
     * the network, so it is one second now. The post has been answered by then, with the id the message points at.
     */
    static final int DELAY_MS = 1000;
    /** The cloud function that posts a photo or video. */
    static final String POST_FUNCTION = "postMomentV2";
    /** The field of the post that names the message which will point at it. */
    static final String POST_TOKEN_FIELD = "message_client_token";
    /** What newer Lockets also put into every post: not to everyone, and not to oneself only. */
    static final String[] POST_WHERE_FIELDS = {"sent_to_all", "sent_to_self_only"};
    /** The JavaScript side takes this many characters of the photo's md5 for the end of the token. */
    static final int TOKEN_TAIL_LENGTH = 12;
    /** Bridge tag of the server's answer. */
    static final String TAG = "replyMoment";
    /** What a message says when the photo has no caption: Locket's own mark of a photo message. */
    static final String DEFAULT_TEXT = "Sent a Locket";
    /** A token is this start plus twelve characters of the photo, which together look like Locket's own tokens. */
    static final int TOKEN_START_LENGTH = 24;

    private static final int LOG_LIMIT = 300;
    private static volatile String tokenStart;
    private static volatile Method toHashMap;
    private static volatile Method makeNativeMap;

    private LocketChatPhotoLink() {
    }

    /** The first 24 characters of a random UUID, hyphens included; new for every start of the app. */
    static String newTokenStart() {
        return UUID.randomUUID().toString().substring(0, TOKEN_START_LENGTH);
    }

    /** The start of this run's tokens: published to the JavaScript side and used for the post, so both agree. */
    static String tokenStart() {
        String start = tokenStart;
        if (start == null) {
            synchronized (LocketChatPhotoLink.class) {
                start = tokenStart;
                if (start == null) {
                    start = newTokenStart();
                    tokenStart = start;
                }
            }
        }
        return start;
    }

    /**
     * Hooked at the start of {@code ReactNativeFirebaseFunctionsModule.httpsCallable} and
     * {@code httpsCallableFromUrl}: gets the name of the function and the request ({@code ReadableMap}) and gives
     * back the request to send. Only the post of a photo or video to exactly one friend is changed, and only while
     * the feature is on: it gets the token of the message that will point at it.
     */
    public static Object rewriteCallable(String nameOrUrl, Object wrapper) {
        try {
            if (wrapper == null || nameOrUrl == null
                    || !(nameOrUrl.equals(POST_FUNCTION) || nameOrUrl.endsWith("/" + POST_FUNCTION))
                    || !LocketPatchesSettings.isActive(LocketPatchFeature.CHAT_PHOTO_LINK)) {
                return wrapper;
            }

            Method read = toHashMap;
            if (read == null) {
                read = wrapper.getClass().getMethod("toHashMap");
                toHashMap = read;
            }
            Object raw = read.invoke(wrapper);
            Map<String, Object> marked = raw instanceof Map ? withToken((Map<?, ?>) raw, tokenStart()) : null;
            if (marked == null) {
                return wrapper;
            }
            if (!firstPost(md5Of((Map<?, ?>) raw))) {
                // Locket posts a photo again when the first post failed. Whatever the reason was, the second one
                // goes as Locket made it, so that a token the server does not take cannot hold a photo back.
                LocketPatchesLogger.warn("ChatPhoto", "The same photo is posted again: this time without the token");
                return wrapper;
            }
            Method make = makeNativeMap;
            if (make == null) {
                make = Class.forName("com.facebook.react.bridge.Arguments").getMethod("makeNativeMap", Map.class);
                makeNativeMap = make;
            }
            Object out = make.invoke(null, marked);
            if (out == null) {
                return wrapper;
            }
            LocketPatchesLogger.info("ChatPhoto", "Photo for one friend posted with the token of its chat message");
            return out;
        } catch (Throwable t) {
            LocketPatchesLogger.warn("ChatPhoto", "Post left as it was: " + t);
            return wrapper;
        }
    }

    /** The checksums of the posts that got a token, newest last; a few are enough to know a repeated post. */
    private static final java.util.ArrayDeque<String> MARKED = new java.util.ArrayDeque<>();
    static final int MARKED_KEPT = 12;

    /** True the first time a post with this checksum asks for a token, false when it comes again. */
    static boolean firstPost(String md5) {
        if (md5 == null) {
            return true;
        }
        synchronized (MARKED) {
            if (MARKED.contains(md5)) {
                return false;
            }
            MARKED.addLast(md5);
            while (MARKED.size() > MARKED_KEPT) {
                MARKED.removeFirst();
            }
            return true;
        }
    }

    static String md5Of(Map<?, ?> request) {
        Object data = request.get("data");
        Object md5 = data instanceof Map ? ((Map<?, ?>) data).get("md5") : null;
        return md5 instanceof String ? (String) md5 : null;
    }

    static void resetForTests() {
        synchronized (MARKED) {
            MARKED.clear();
        }
        refusals = 0;
    }

    /**
     * The request of a post ({@code {data: {recipients, md5, ...}}}) with the message token added, or {@code null}
     * when this post gets none: not to exactly one friend, to a group, without an md5, or marked already.
     */
    static Map<String, Object> withToken(Map<?, ?> request, String start) {
        Object data = request.get("data");
        if (!(data instanceof Map) || start == null) {
            return null;
        }
        Map<?, ?> post = (Map<?, ?>) data;
        Object recipients = post.get("recipients");
        Object group = post.get("group");
        Object md5 = post.get("md5");
        boolean oneFriend = recipients instanceof List && ((List<?>) recipients).size() == 1;
        boolean noGroup = group == null || "".equals(group);
        if (!oneFriend || !noGroup || !(md5 instanceof String) || ((String) md5).length() < TOKEN_TAIL_LENGTH
                || post.get(POST_TOKEN_FIELD) != null) {
            return null;
        }
        Map<String, Object> markedPost = new HashMap<>();
        for (Map.Entry<?, ?> entry : post.entrySet()) {
            markedPost.put(String.valueOf(entry.getKey()), entry.getValue());
        }
        markedPost.put(POST_TOKEN_FIELD, start + ((String) md5).substring(0, TOKEN_TAIL_LENGTH));
        // Newer Lockets, from which the server takes a post with a token, always say where a post goes; this
        // one leaves both out, and its post with a token was refused on the user's phone (2026-12-24).
        for (String where : POST_WHERE_FIELDS) {
            if (!markedPost.containsKey(where)) {
                markedPost.put(where, Boolean.FALSE);
            }
        }
        Map<String, Object> marked = new HashMap<>();
        for (Map.Entry<?, ?> entry : request.entrySet()) {
            marked.put(String.valueOf(entry.getKey()), entry.getValue());
        }
        marked.put("data", markedPost);
        return marked;
    }

    /** Refused posts for one friend since Locket started; for the log. */
    private static volatile int refusals;

    /**
     * The server's answer to a post for one friend that created no Locket, as JSON. It is only written down: the
     * answer does not say whether the post carried a token, and a photo that waits in Locket's queue for somebody
     * who cannot get it is refused again and again. Locket posts a refused photo again by itself, and that second
     * post goes without the token ({@link #firstPost}).
     */
    static void onPostRefused(String answer) {
        int count = ++refusals;
        LocketPatchesLogger.warn("ChatPhoto", "The server did not take a post for one friend (" + count
                + " since the start): " + refusalOf(answer));
    }

    /** The server's words about a post it did not take. */
    static String refusalOf(String answer) {
        String problem = problemOf(answer);
        return problem != null ? problem : clip(String.valueOf(answer));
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
