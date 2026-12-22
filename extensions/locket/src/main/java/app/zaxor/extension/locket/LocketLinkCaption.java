// extensions/locket/src/main/java/app/zaxor/extension/locket/LocketLinkCaption.java
// Java / Android API 26+ / "Add a link" in the caption row: asks for the link and puts it into the photo's caption

package app.zaxor.extension.locket;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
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

import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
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
 */
public final class LocketLinkCaption {

    /** Id of the chip in the caption row and of a link caption on the server. */
    static final String OVERLAY_ID = "caption:link";
    static final String FUNCTION = "postMomentV2";

    private static final String LOG = "LinkCaption";
    private static final int MAX_URL_LENGTH = 2000;
    private static final int MAX_NAME_LENGTH = 80;
    private static final long LINK_KEPT_MS = 15L * 60L * 1000L;
    private static final int SENT_KEPT = 8;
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

    private static volatile Link pending;
    private static volatile Method toHashMap;
    private static volatile Method makeNativeMap;
    private static float downX;
    private static float downY;
    private static long downAt;
    private static boolean dialogOpen;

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
            Object md5 = data instanceof Map ? ((Map<?, ?>) data).get("md5") : null;
            Link entered = pending;
            pending = null;
            Link link = linkFor(md5 instanceof String ? (String) md5 : null, entered, SystemClock.elapsedRealtime());
            Map<String, Object> changed = rewrite((Map<?, ?>) raw, link);
            Method make = makeNativeMap;
            if (make == null) {
                make = Class.forName("com.facebook.react.bridge.Arguments").getMethod("makeNativeMap", Map.class);
                makeNativeMap = make;
            }
            Object out = make.invoke(null, changed);
            if (out == null) {
                return wrapper;
            }
            if (link != null) {
                LocketPatchesLogger.info(LOG, "Photo posted with a link to " + hostOf(link.url));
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
