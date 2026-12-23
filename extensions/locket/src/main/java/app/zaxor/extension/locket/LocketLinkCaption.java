// extensions/locket/src/main/java/app/zaxor/extension/locket/LocketLinkCaption.java
// Java / Android API 26+ / "Add a link" in the caption row: asks for the link and puts it into the photo's caption

package app.zaxor.extension.locket;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.SharedPreferences;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.text.InputType;
import android.util.TypedValue;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import org.json.JSONObject;

import java.lang.reflect.InvocationHandler;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * The iPhone app has a caption called "Add a link": tap it, type an address, and the photo is sent with that
 * link. Locket for Android knows the caption kind ({@code link}) but has no way to make one. This class adds it:
 *
 * <ol>
 *   <li>{@link LocketCaptionPresets} puts a chip "Add a link" into the caption row (id {@link #OVERLAY_ID}).
 *       Locket draws it like any ready-made caption; it cannot be typed into.</li>
 *   <li>A tap on that chip is noticed here ({@link #onActivityTouch}) and opens a dialog with a name and an
 *       address.</li>
 *   <li>When the photo is posted, the request passes {@link #rewriteCallable}: the chip in it becomes a real
 *       link caption, {@code {type: "link", text: name, payload: {url}}}. A chip without a link is taken out, so
 *       that "Add a link" is never sent as a caption.</li>
 * </ol>
 *
 * <p>Nothing here needs new code in Locket's JavaScript: the chip is configuration, the tap is seen by the
 * activity and the request is changed where it reaches the native Firebase module.
 *
 * <p>The first photo the user sent this way came back as "Failed to send" (2026-12-23) and nobody could see why.
 * So the answer to a post that carries a link is watched ({@link #watchPromise}): a refusal is shown in the
 * server's own words, and the photo is remembered, so that sending it again leaves the link out and the photo
 * is not stuck.
 */
public final class LocketLinkCaption {

    /** Id of the chip in the caption row and of a link caption on the server. */
    static final String OVERLAY_ID = "caption:link";
    static final String FUNCTION = "postMomentV2";
    /** Bridge tag under which Locket's JavaScript hands over the link captions it draws. */
    static final String SEEN_TAG = "LinkCaption";

    private static final String LOG = "LinkCaption";
    private static final int MAX_URL_LENGTH = 2000;
    private static final int MAX_NAME_LENGTH = 80;
    private static final long LINK_KEPT_MS = 15L * 60L * 1000L;
    private static final int SENT_KEPT = 8;
    private static final int MAX_REASON_LENGTH = 400;
    private static final int MAX_SEEN_LENGTH = 1500;
    private static final int SEEN_DIALOGS = 2;
    private static final String PREFS = "locket_patches_link_caption";
    private static final String PREF_WORKS = "a_link_was_sent";
    private static final int TAP_SLOP_DP = 12;
    private static final long TAP_MAX_MS = 500L;
    private static final int CHIP_ICON_CHARS = 6;
    private static final int CHIP_PAD_X_DP = 44;
    private static final int CHIP_PAD_Y_DP = 18;

    private static final Handler MAIN = new Handler(Looper.getMainLooper());
    /** Classes of views -> their {@code getText()}, or this class's own marker method for "has none". */
    private static final Map<Class<?>, Method> TEXT_GETTERS = new ConcurrentHashMap<>();
    private static final Method NO_GETTER = firstMethod();
    /** md5 of a photo -> the link it was sent with, so that a retried upload sends the same link again. */
    private static final Map<String, Link> SENT = new LinkedHashMap<String, Link>(16, 0.75f, true) {
        @Override
        protected boolean removeEldestEntry(Map.Entry<String, Link> eldest) {
            return size() > SENT_KEPT;
        }
    };

    /** Photos (md5) whose post with a link the server refused; sent again, they go without the link. */
    private static final Set<String> REFUSED = new LinkedHashSet<>();
    /** The request this thread just prepared, for {@link #watchPromise}, which is called right after. */
    private static final ThreadLocal<Object[]> PREPARED = new ThreadLocal<>();

    /** Link captions already shown to the user in this run, so that each is shown once. */
    private static final Set<String> SEEN = new LinkedHashSet<>();

    private static volatile Link pending;
    private static volatile Method toHashMap;
    private static volatile Method makeNativeMap;
    private static float downX;
    private static float downY;
    private static long downAt;
    private static boolean dialogOpen;
    private static int seenDialogs;

    private LocketLinkCaption() {
    }

    /** What the user entered: the address, the name shown for it, and when. */
    static final class Link {
        final String name;
        final String url;
        final long at;

        Link(String name, String url, long at) {
            this.name = name;
            this.url = url;
            this.at = at;
        }
    }

    static boolean isActive() {
        return LocketPatchesSettings.isApplied(LocketPatchFeature.LINK_CAPTION)
                && LocketPatchesSettings.isActive(LocketPatchFeature.LINK_CAPTION);
    }

    /** Text of the chip; the tap is recognised by this text, so it is used nowhere else. */
    static String chipLabel() {
        return LocketI18n.tr("Thêm một liên kết", "Add a link");
    }

    // ---------------------------------------------------------------------------------------------------------
    // Addresses and the request (no Android needed)
    // ---------------------------------------------------------------------------------------------------------

    /**
     * A usable address or {@code null}: http or https, no spaces, not endless. "vt.tiktok.com/abc" gets
     * {@code https://} in front, because people leave it out.
     */
    static String cleanUrl(String raw) {
        if (raw == null) {
            return null;
        }
        String url = raw.trim();
        if (url.isEmpty() || url.length() > MAX_URL_LENGTH) {
            return null;
        }
        for (int i = 0; i < url.length(); i++) {
            if (Character.isWhitespace(url.charAt(i))) {
                return null;
            }
        }
        String lower = url.toLowerCase(Locale.ROOT);
        if (!lower.startsWith("http://") && !lower.startsWith("https://")) {
            if (lower.contains("://") || lower.startsWith("javascript:") || lower.startsWith("data:")) {
                return null;
            }
            url = "https://" + url;
        }
        String host = hostOf(url);
        return host.isEmpty() || host.indexOf('.') <= 0 || host.endsWith(".") ? null : url;
    }

    /** "vt.tiktok.com" for "https://vt.tiktok.com/abc"; empty when there is none. */
    static String hostOf(String url) {
        if (url == null) {
            return "";
        }
        int start = url.indexOf("://");
        if (start < 0) {
            return "";
        }
        start += 3;
        int end = url.length();
        for (int i = start; i < url.length(); i++) {
            char c = url.charAt(i);
            if (c == '/' || c == '?' || c == '#') {
                end = i;
                break;
            }
        }
        return url.substring(start, end);
    }

    /** The name a link is shown with: what the user typed, otherwise the host. It must not be empty. */
    static String nameFor(String typed, String url) {
        String name = typed == null ? "" : typed.replaceAll("\\s+", " ").trim();
        if (name.length() > MAX_NAME_LENGTH) {
            name = name.substring(0, MAX_NAME_LENGTH).trim();
        }
        if (!name.isEmpty()) {
            return name;
        }
        String host = hostOf(url);
        return host.isEmpty() ? url : host;
    }

    /**
     * True when [shown] is the chip: its label, possibly with the icon in the same piece of text ("🔗 Add a
     * link"), but not a longer sentence that merely mentions it.
     */
    static boolean isChipText(String shown, String label) {
        if (shown == null || label == null || label.isEmpty()) {
            return false;
        }
        String text = shown.trim();
        return text.endsWith(label) && text.length() <= label.length() + CHIP_ICON_CHARS;
    }

    /** True when the first caption of a post request {@code {data: {overlays: [...]}}} is the chip. */
    static boolean hasChip(Map<?, ?> wrapper) {
        return chipOf(wrapper) != null;
    }

    private static Map<?, ?> chipOf(Map<?, ?> wrapper) {
        Object data = wrapper == null ? null : wrapper.get("data");
        Object overlays = data instanceof Map ? ((Map<?, ?>) data).get("overlays") : null;
        if (!(overlays instanceof List) || ((List<?>) overlays).isEmpty()) {
            return null;
        }
        Object first = ((List<?>) overlays).get(0);
        if (!(first instanceof Map) || !OVERLAY_ID.equals(((Map<?, ?>) first).get("overlay_id"))) {
            return null;
        }
        return (Map<?, ?>) first;
    }

    /** True when the first caption already is a link caption with an address (made from a pasted link). */
    static boolean hasFinishedLink(Map<?, ?> wrapper) {
        Map<?, ?> chip = chipOf(wrapper);
        Object data = chip == null ? null : chip.get("data");
        if (!(data instanceof Map) || !"link".equals(((Map<?, ?>) data).get("type"))) {
            return false;
        }
        Object payload = ((Map<?, ?>) data).get("payload");
        Object url = payload instanceof Map ? ((Map<?, ?>) payload).get("url") : null;
        return url instanceof String && !((String) url).isEmpty();
    }

    /**
     * What the answer {@code {data: {status, errors, ...}}} of a post says is wrong, or {@code null} when the
     * post was taken: a status from 400 on or a filled list of errors is a refusal.
     */
    static String refusalIn(Map<?, ?> answer) {
        Object data = answer == null ? null : answer.get("data");
        if (!(data instanceof Map)) {
            return null;
        }
        Object status = ((Map<?, ?>) data).get("status");
        Object errors = ((Map<?, ?>) data).get("errors");
        int code = status instanceof Number ? ((Number) status).intValue() : 200;
        boolean hasErrors = errors instanceof List && !((List<?>) errors).isEmpty();
        if (code < 400 && !hasErrors) {
            return null;
        }
        return clip("status " + code + (hasErrors ? " " + errors : ""));
    }

    /**
     * How a call on the promise of a post ended. {@code null}: taken by the server. Otherwise the reason, and
     * in [refused] whether the server said no (as opposed to "no network", after which the same post may be
     * tried again unchanged).
     */
    static String outcomeOf(Object[] args, boolean[] refused) {
        refused[0] = false;
        if (args == null || args.length == 0) {
            return null;
        }
        boolean rejected = args.length > 1 || args[0] instanceof Throwable || args[0] instanceof String;
        if (!rejected) {
            Map<?, ?> answer = asMap(args[0]);
            String reason = refusalIn(answer);
            refused[0] = reason != null;
            return reason;
        }
        StringBuilder text = new StringBuilder();
        for (Object arg : args) {
            String part = null;
            if (arg instanceof String) {
                part = (String) arg;
            } else if (arg instanceof Throwable) {
                part = String.valueOf(((Throwable) arg).getMessage());
            } else if (arg != null) {
                Map<?, ?> info = asMap(arg);
                part = info == null ? null : String.valueOf(info);
            }
            if (part != null && !part.isEmpty() && text.indexOf(part) < 0) {
                text.append(text.length() > 0 ? " | " : "").append(part);
            }
        }
        String reason = clip(text.length() == 0 ? "rejected without a reason" : text.toString());
        String lower = reason.toLowerCase(Locale.ROOT);
        boolean network = lower.contains("unavailable") || lower.contains("deadline") || lower.contains("network")
                || lower.contains("timeout") || lower.contains("timed out") || lower.contains("cancel")
                || lower.contains("unable to resolve host") || lower.contains("connect");
        refused[0] = !network;
        return reason;
    }

    private static Map<?, ?> asMap(Object value) {
        if (value instanceof Map) {
            return (Map<?, ?>) value;
        }
        if (value == null) {
            return null;
        }
        try {
            Object map = value.getClass().getMethod("toHashMap").invoke(value);
            return map instanceof Map ? (Map<?, ?>) map : null;
        } catch (Exception e) {
            return null;
        }
    }

    private static String clip(String text) {
        return text.length() <= MAX_REASON_LENGTH ? text : text.substring(0, MAX_REASON_LENGTH) + "...";
    }

    static boolean wasRefused(String md5) {
        synchronized (SENT) {
            return md5 != null && REFUSED.contains(md5);
        }
    }

    static void markRefused(String md5) {
        if (md5 == null) {
            return;
        }
        synchronized (SENT) {
            SENT.remove(md5);
            REFUSED.add(md5);
            while (REFUSED.size() > SENT_KEPT) {
                REFUSED.remove(REFUSED.iterator().next());
            }
        }
    }

    /**
     * The post request with its chip turned into a link caption, or with the chip taken out when [link] is
     * {@code null}. Nothing of the request that came in is changed; {@code null} when it has no chip.
     */
    static Map<String, Object> rewrite(Map<?, ?> wrapper, Link link) {
        Map<?, ?> chip = chipOf(wrapper);
        if (chip == null) {
            return null;
        }
        Map<?, ?> data = (Map<?, ?>) wrapper.get("data");
        List<Object> overlays = new ArrayList<>((List<?>) data.get("overlays"));
        if (link == null) {
            overlays.remove(0);
        } else {
            Map<String, Object> caption = copy(chip);
            Object look = chip.get("data");
            Map<String, Object> captionData = look instanceof Map ? copy((Map<?, ?>) look) : new HashMap<>();
            Map<String, Object> payload = new HashMap<>();
            payload.put("url", link.url);
            captionData.put("type", "link");
            captionData.put("text", link.name);
            captionData.put("payload", payload);
            caption.put("data", captionData);
            caption.put("alt_text", link.name);
            overlays.set(0, caption);
        }
        Map<String, Object> newData = copy(data);
        newData.put("overlays", overlays);
        Map<String, Object> out = copy(wrapper);
        out.put("data", newData);
        return out;
    }

    private static Map<String, Object> copy(Map<?, ?> map) {
        Map<String, Object> out = new HashMap<>();
        for (Map.Entry<?, ?> entry : map.entrySet()) {
            out.put(String.valueOf(entry.getKey()), entry.getValue());
        }
        return out;
    }

    /** The link for a post: the one just entered, or the one this same photo was sent with before. */
    static Link linkFor(String md5, Link entered, long now) {
        Link fresh = entered != null && now - entered.at <= LINK_KEPT_MS ? entered : null;
        synchronized (SENT) {
            if (fresh != null) {
                if (md5 != null) {
                    SENT.put(md5, fresh);
                }
                return fresh;
            }
            return md5 == null ? null : SENT.get(md5);
        }
    }

    // ---------------------------------------------------------------------------------------------------------
    // The request on its way to the server
    // ---------------------------------------------------------------------------------------------------------

    /**
     * Hooked at the start of {@code ReactNativeFirebaseFunctionsModule.httpsCallable} and
     * {@code httpsCallableFromUrl}: gets the name of the function and the request ({@code ReadableMap}) and
     * returns the request to send. Everything but a post with the chip in it goes through untouched.
     */
    public static Object rewriteCallable(String nameOrUrl, Object wrapper) {
        PREPARED.remove();
        try {
            if (wrapper == null || nameOrUrl == null
                    || !(nameOrUrl.equals(FUNCTION) || nameOrUrl.endsWith("/" + FUNCTION)) || !isActive()) {
                return wrapper;
            }
            Method read = toHashMap;
            if (read == null) {
                read = wrapper.getClass().getMethod("toHashMap");
                toHashMap = read;
            }
            Object raw = read.invoke(wrapper);
            if (!(raw instanceof Map) || !hasChip((Map<?, ?>) raw)) {
                return wrapper;
            }
            Object data = ((Map<?, ?>) raw).get("data");
            Object md5Value = data instanceof Map ? ((Map<?, ?>) data).get("md5") : null;
            String md5 = md5Value instanceof String ? (String) md5Value : null;

            if (wasRefused(md5)) {
                // The server said no to this photo with its link: the second try goes without it.
                Object out = toNative(rewrite((Map<?, ?>) raw, null));
                LocketPatchesLogger.info(LOG, "Photo posted again without the link the server refused");
                toast(LocketI18n.tr("Gửi lại ảnh không kèm liên kết", "Sending the photo again without the link"));
                return out == null ? wrapper : out;
            }
            if (hasFinishedLink((Map<?, ?>) raw)) {
                // Made by Locket's JavaScript from a link pasted into a text caption: only watch the answer.
                PREPARED.set(new Object[] {wrapper, md5});
                return wrapper;
            }
            Link entered = pending;
            pending = null;
            Link link = linkFor(md5, entered, SystemClock.elapsedRealtime());
            Object out = toNative(rewrite((Map<?, ?>) raw, link));
            if (out == null) {
                return wrapper;
            }
            if (link != null) {
                LocketPatchesLogger.info(LOG, "Photo posted with a link to " + hostOf(link.url));
                PREPARED.set(new Object[] {out, md5});
            } else {
                LocketPatchesLogger.info(LOG, "Photo posted without a caption: no link had been entered");
                toast(LocketI18n.tr("Chưa nhập liên kết nên ảnh gửi không kèm chú thích",
                        "No link entered, so the photo went out without a caption"));
            }
            return out;
        } catch (Throwable t) {
            LocketPatchesLogger.warn(LOG, "Request left as it was: " + t);
            return wrapper;
        }
    }

    private static Object toNative(Map<String, Object> request) throws Exception {
        Method make = makeNativeMap;
        if (make == null) {
            make = Class.forName("com.facebook.react.bridge.Arguments").getMethod("makeNativeMap", Map.class);
            makeNativeMap = make;
        }
        return make.invoke(null, request);
    }

    /**
     * Hooked right behind {@link #rewriteCallable}: gets the request that goes out and the promise of the call,
     * and returns the promise to use. For a post with a link that is a stand-in which tells
     * {@link #onPostEnded} how the call ended and then hands everything on to the real promise.
     */
    public static Object watchPromise(Object request, Object promise) {
        Object[] prepared = PREPARED.get();
        PREPARED.remove();
        try {
            if (prepared == null || prepared[0] != request || promise == null) {
                return promise;
            }
            final String md5 = (String) prepared[1];
            Object stand = standIn(promise, args -> onPostEnded(md5, args));
            return stand == null ? promise : stand;
        } catch (Throwable t) {
            LocketPatchesLogger.warn(LOG, "Answer not watched: " + t);
            return promise;
        }
    }

    /** Sees the arguments of every call on a promise before the promise itself gets them. */
    interface Watcher {
        void onCall(Object[] args);
    }

    /**
     * An object with the interfaces of [promise] that passes every call on, after showing it to [watcher];
     * {@code null} when [promise] has no interface to stand in for.
     */
    static Object standIn(Object promise, Watcher watcher) {
        Set<Class<?>> interfaces = new LinkedHashSet<>();
        for (Class<?> type = promise.getClass(); type != null; type = type.getSuperclass()) {
            for (Class<?> one : type.getInterfaces()) {
                interfaces.add(one);
            }
        }
        if (interfaces.isEmpty()) {
            return null;
        }
        InvocationHandler handler = (proxy, method, args) -> {
            if (method.getDeclaringClass() != Object.class) {
                try {
                    watcher.onCall(args);
                } catch (Throwable t) {
                    LocketPatchesLogger.debug(LOG, "Answer not read: " + t);
                }
            }
            try {
                return method.invoke(promise, args);
            } catch (InvocationTargetException e) {
                throw e.getCause() == null ? e : e.getCause();
            }
        };
        return Proxy.newProxyInstance(promise.getClass().getClassLoader(), interfaces.toArray(new Class<?>[0]), handler);
    }

    private static void onPostEnded(String md5, Object[] args) {
        boolean[] refused = new boolean[1];
        String reason = outcomeOf(args, refused);
        if (reason == null) {
            LocketPatchesLogger.info(LOG, "The server took the photo with its link");
            toast(LocketI18n.tr("Đã gửi ảnh kèm liên kết", "Photo sent with its link"));
            setWorks();
            return;
        }
        LocketPatchesLogger.warn(LOG, "Post with a link failed (" + (refused[0] ? "refused" : "no answer") + "): " + reason);
        if (refused[0]) {
            markRefused(md5);
        }
        showFailure(reason, refused[0]);
    }

    private static void showFailure(String reason, boolean refused) {
        MAIN.post(() -> {
            Activity activity = LocketPatchesEntry.getCurrentActivity();
            String advice = refused
                    ? LocketI18n.tr("Máy chủ không nhận ảnh kèm liên kết này. Bấm gửi lại trong Locket, ảnh sẽ đi không kèm liên kết.",
                            "The server did not take the photo with this link. Send it again in Locket and it goes without the link.")
                    : LocketI18n.tr("Ảnh kèm liên kết chưa gửi được. Kiểm tra mạng rồi bấm gửi lại trong Locket.",
                            "The photo with its link was not sent. Check the network and send it again in Locket.");
            String text = advice + "\n\n" + LocketI18n.tr("Câu trả lời:", "The answer:") + "\n" + reason;
            if (activity == null) {
                toast(text);
                return;
            }
            try {
                new AlertDialog.Builder(activity, android.R.style.Theme_DeviceDefault_Dialog_Alert)
                        .setTitle(LocketI18n.tr("Ảnh kèm liên kết chưa gửi được", "Photo with a link not sent"))
                        .setMessage(text)
                        .setNegativeButton(LocketI18n.tr("Đóng", "Close"), null)
                        .setPositiveButton(LocketI18n.tr("Sao chép", "Copy"), (dialog, which) -> {
                            try {
                                ClipboardManager clipboard =
                                        (ClipboardManager) activity.getSystemService(Context.CLIPBOARD_SERVICE);
                                if (clipboard != null) {
                                    clipboard.setPrimaryClip(ClipData.newPlainText("Locket", reason));
                                }
                            } catch (RuntimeException e) {
                                LocketPatchesLogger.debug(LOG, "Reason not copied: " + e);
                            }
                        })
                        .show();
            } catch (RuntimeException e) {
                LocketPatchesLogger.debug(LOG, "Dialog not shown: " + e);
                toast(text);
            }
        });
    }

    // ---------------------------------------------------------------------------------------------------------
    // Link captions made elsewhere
    // ---------------------------------------------------------------------------------------------------------

    /**
     * What tells two link captions apart: id and address. {@code null} when [json] is no caption of the kind
     * link. The keys come in the app's spelling ({@code overlayId}) or the server's ({@code overlay_id}).
     */
    static String seenKey(String json) {
        try {
            JSONObject item = new JSONObject(json);
            JSONObject data = item.optJSONObject("data");
            if (data == null || !"link".equals(data.optString("type"))) {
                return null;
            }
            JSONObject payload = data.optJSONObject("payload");
            String id = item.optString("overlayId", item.optString("overlay_id", ""));
            return id + "|" + (payload == null ? "" : payload.optString("url", ""));
        } catch (Exception e) {
            return null;
        }
    }

    /**
     * Called with every link caption Locket draws. The server refused the ones made here, so until one of ours
     * gets through, a caption that came from somewhere else (an iPhone) is shown once with all its data: that
     * is the form the server accepts.
     */
    static void onSeen(String json) {
        final String key = seenKey(json);
        if (key == null) {
            return;
        }
        synchronized (SEEN) {
            if (!SEEN.add(key)) {
                return;
            }
        }
        final String shown = json.length() <= MAX_SEEN_LENGTH ? json : json.substring(0, MAX_SEEN_LENGTH) + "...";
        LocketPatchesLogger.info(LOG, "A link caption on screen: " + shown);
        MAIN.post(() -> {
            try {
                if (seenDialogs >= SEEN_DIALOGS || !isActive() || works()) {
                    return;
                }
                Activity activity = LocketPatchesEntry.getCurrentActivity();
                if (activity == null) {
                    return;
                }
                seenDialogs++;
                new AlertDialog.Builder(activity, android.R.style.Theme_DeviceDefault_Dialog_Alert)
                        .setTitle(LocketI18n.tr("Dữ liệu của chú thích liên kết", "Data of this link caption"))
                        .setMessage(LocketI18n.tr(
                                "Ảnh này có chú thích liên kết. Bấm Sao chép rồi gửi dòng dưới đây cho người làm mod.",
                                "This photo has a link caption. Tap Copy and send the text below to the mod's author.")
                                + "\n\n" + shown)
                        .setNegativeButton(LocketI18n.tr("Đóng", "Close"), null)
                        .setPositiveButton(LocketI18n.tr("Sao chép", "Copy"), (dialog, which) -> {
                            try {
                                ClipboardManager clipboard =
                                        (ClipboardManager) activity.getSystemService(Context.CLIPBOARD_SERVICE);
                                if (clipboard != null) {
                                    clipboard.setPrimaryClip(ClipData.newPlainText("Locket", json));
                                }
                            } catch (RuntimeException e) {
                                LocketPatchesLogger.debug(LOG, "Caption not copied: " + e);
                            }
                        })
                        .show();
            } catch (RuntimeException e) {
                LocketPatchesLogger.debug(LOG, "Caption not shown: " + e);
            }
        });
    }

    private static boolean works() {
        Context context = LocketPatchesSettings.getAppContext();
        return context != null && context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getBoolean(PREF_WORKS, false);
    }

    private static void setWorks() {
        Context context = LocketPatchesSettings.getAppContext();
        if (context != null) {
            SharedPreferences prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
            prefs.edit().putBoolean(PREF_WORKS, true).apply();
        }
    }

    // ---------------------------------------------------------------------------------------------------------
    // The tap on the chip
    // ---------------------------------------------------------------------------------------------------------

    /** Sees every touch of the main screen without taking it; a short tap on the chip opens the dialog. */
    static void onActivityTouch(Activity activity, MotionEvent event) {
        if (activity == null || event == null) {
            return;
        }
        int action = event.getActionMasked();
        if (action == MotionEvent.ACTION_DOWN) {
            downX = event.getRawX();
            downY = event.getRawY();
            downAt = SystemClock.uptimeMillis();
            return;
        }
        if (action != MotionEvent.ACTION_UP || dialogOpen) {
            return;
        }
        float density = activity.getResources().getDisplayMetrics().density;
        float slop = TAP_SLOP_DP * density;
        float x = event.getRawX();
        float y = event.getRawY();
        if (SystemClock.uptimeMillis() - downAt > TAP_MAX_MS
                || Math.abs(x - downX) > slop || Math.abs(y - downY) > slop) {
            return;
        }
        try {
            if (!isActive()) {
                return;
            }
            View root = activity.findViewById(android.R.id.content);
            View chip = root == null ? null : findText(root, chipLabel());
            if (chip == null) {
                return;
            }
            int[] at = new int[2];
            chip.getLocationOnScreen(at);
            float padX = CHIP_PAD_X_DP * density;
            float padY = CHIP_PAD_Y_DP * density;
            if (x >= at[0] - padX && x <= at[0] + chip.getWidth() + padX
                    && y >= at[1] - padY && y <= at[1] + chip.getHeight() + padY) {
                LocketPatchesLogger.info(LOG, "The link chip was tapped");
                MAIN.post(() -> showDialog(activity));
            }
        } catch (RuntimeException e) {
            LocketPatchesLogger.debug(LOG, "Tap not checked: " + e);
        }
    }

    /** The first view on screen that shows the chip's [text], or {@code null}. */
    private static View findText(View view, String text) {
        if (view.getVisibility() != View.VISIBLE) {
            return null;
        }
        CharSequence own = textOf(view);
        if (own != null && isChipText(own.toString(), text) && view.isShown()) {
            return view;
        }
        if (view instanceof ViewGroup) {
            ViewGroup group = (ViewGroup) view;
            for (int i = 0; i < group.getChildCount(); i++) {
                View found = findText(group.getChildAt(i), text);
                if (found != null) {
                    return found;
                }
            }
        }
        return null;
    }

    /**
     * The text a view shows. React Native's text view is no {@link TextView} here, but it has the same public
     * {@code getText()}, so the method is looked up once for every class of view.
     */
    private static CharSequence textOf(View view) {
        if (view instanceof TextView) {
            return ((TextView) view).getText();
        }
        Class<?> type = view.getClass();
        Method getter = TEXT_GETTERS.get(type);
        if (getter == null) {
            getter = NO_GETTER;
            try {
                Method found = type.getMethod("getText");
                if (CharSequence.class.isAssignableFrom(found.getReturnType())) {
                    getter = found;
                }
            } catch (NoSuchMethodException | RuntimeException e) {
                // Most views show no text.
            }
            TEXT_GETTERS.put(type, getter);
        }
        if (getter == NO_GETTER) {
            return null;
        }
        try {
            return (CharSequence) getter.invoke(view);
        } catch (Exception e) {
            return null;
        }
    }

    private static Method firstMethod() {
        try {
            return Object.class.getMethod("hashCode");
        } catch (NoSuchMethodException e) {
            throw new IllegalStateException(e);
        }
    }

    // ---------------------------------------------------------------------------------------------------------
    // The dialog
    // ---------------------------------------------------------------------------------------------------------

    private static void showDialog(Activity activity) {
        if (dialogOpen || activity.isFinishing() || activity.isDestroyed()) {
            return;
        }
        Link current = pending;
        int pad = Math.round(20 * activity.getResources().getDisplayMetrics().density);

        LinearLayout box = new LinearLayout(activity);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(pad, pad / 2, pad, 0);

        EditText name = new EditText(activity);
        name.setHint(LocketI18n.tr("Tên hiển thị (không bắt buộc)", "Name shown (optional)"));
        name.setSingleLine(true);
        name.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
        name.setTextSize(TypedValue.COMPLEX_UNIT_SP, 16);
        box.addView(name);

        EditText url = new EditText(activity);
        url.setHint("URL");
        url.setSingleLine(true);
        url.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_URI);
        url.setTextSize(TypedValue.COMPLEX_UNIT_SP, 16);
        box.addView(url);

        if (current != null) {
            name.setText(current.name.equals(hostOf(current.url)) ? "" : current.name);
            url.setText(current.url);
        } else {
            String copied = cleanUrl(clipboardText(activity));
            if (copied != null) {
                url.setText(copied);
            }
        }

        AlertDialog.Builder builder = new AlertDialog.Builder(activity, android.R.style.Theme_DeviceDefault_Dialog_Alert)
                .setTitle(LocketI18n.tr("Thêm liên kết", "Add a link"))
                .setView(box)
                .setNegativeButton(LocketI18n.tr("Hủy", "Cancel"), null)
                .setPositiveButton(LocketI18n.tr("Xong", "Done"), null);
        if (current != null) {
            builder.setNeutralButton(LocketI18n.tr("Bỏ liên kết", "Remove link"), (dialog, which) -> {
                pending = null;
                toast(LocketI18n.tr("Đã bỏ liên kết", "Link removed"));
            });
        }
        AlertDialog dialog = builder.create();
        dialog.setOnDismissListener(d -> dialogOpen = false);
        dialog.setOnShowListener(d -> dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
            // Stays open on a wrong address, so nothing typed is lost.
            String clean = cleanUrl(url.getText().toString());
            if (clean == null) {
                url.setError(LocketI18n.tr("Link chưa đúng, ví dụ https://vt.tiktok.com/...",
                        "Not a link, for example https://vt.tiktok.com/..."));
                return;
            }
            pending = new Link(nameFor(name.getText().toString(), clean), clean, SystemClock.elapsedRealtime());
            LocketPatchesLogger.info(LOG, "Link entered for the next photo: " + hostOf(clean));
            toast(LocketI18n.tr("Đã gắn liên kết, bấm gửi để đăng ảnh", "Link added, send the photo to post it"));
            dialog.dismiss();
        }));
        try {
            dialogOpen = true;
            dialog.show();
        } catch (RuntimeException e) {
            dialogOpen = false;
            LocketPatchesLogger.warn(LOG, "Dialog not shown: " + e);
        }
    }

    private static String clipboardText(Context context) {
        try {
            ClipboardManager clipboard = (ClipboardManager) context.getSystemService(Context.CLIPBOARD_SERVICE);
            ClipData clip = clipboard == null ? null : clipboard.getPrimaryClip();
            if (clip == null || clip.getItemCount() == 0) {
                return null;
            }
            CharSequence text = clip.getItemAt(0).getText();
            return text == null ? null : text.toString();
        } catch (RuntimeException e) {
            return null;
        }
    }

    private static void toast(String text) {
        Context context = LocketPatchesSettings.getAppContext();
        if (context == null) {
            return;
        }
        MAIN.post(() -> {
            try {
                Toast.makeText(context, text, Toast.LENGTH_SHORT).show();
            } catch (RuntimeException e) {
                LocketPatchesLogger.debug(LOG, "Toast not shown: " + e);
            }
        });
    }
}
