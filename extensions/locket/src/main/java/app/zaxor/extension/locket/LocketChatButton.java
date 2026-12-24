// extensions/locket/src/main/java/app/zaxor/extension/locket/LocketChatButton.java
// Java / Android API 26+ / A camera button on the message bar of a direct chat

package app.zaxor.extension.locket;

import android.app.Activity;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.text.Layout;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewTreeObserver;
import android.view.inputmethod.InputMethodManager;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.TextView;
import android.widget.Toast;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.lang.ref.WeakReference;
import java.security.MessageDigest;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * A camera button on the message bar of a direct chat, the way the app Forket has one: press it, Locket's camera
 * comes up with the friend of that chat already chosen, and the photo that is sent lands in the chat (the chat part
 * is {@link LocketChatPhotoLink}; both belong to the feature {@code CHAT_PHOTO_LINK}).
 *
 * <p>How it knows things, on Locket 1.247.3 (React Native):
 * <ul>
 *   <li>{@code locket:lock:1} / {@code locket:lock:0} say that a chat was entered or left (the {@code AppChatLock}
 *       mutation).</li>
 *   <li>The command {@code route} of the command channel is answered with
 *       {@code locket:route:{"name","uid","selectedFriends"}}: the focused route, the friend of an open direct chat
 *       ({@code Conversation} is opened with {@code params.uid}) and what the friends row under a new photo has
 *       selected. Every answer is a snapshot and is handled as one, so a lost answer shifts nothing.</li>
 *   <li>The command {@code selectedFriends} sets that selection (the {@code SendLists} mutation keeps the setter of
 *       the row, which {@code Home} renders from the start). Locket puts the selection back to everyone when a photo
 *       was sent or thrown away.</li>
 * </ul>
 *
 * <p>The shutter sends: the round button under the viewfinder is Locket's shutter and, on the review screen, its
 * send button ({@code mode} "send"). The route answer says which one it is, and the route command with the friend's
 * id as key presses send, the way the button's own tap does, and only while the review screen shows exactly that
 * friend. So a press on the chat's button, then one on the shutter, and the photo is on its way, as on the 2.6.2
 * line of this project. A photo that was already waiting on the review screen when the button was pressed is never
 * sent this way, and holding the chat's button arms without it, for a photo that should get a caption first.
 *
 * <p>The chat's own camera: a press opens {@link LocketChatCamera}, a layer over the chat with the mod's own
 * viewfinder, as on the 2.6.2 line. Nothing in Locket changes until its shutter is pressed. Then the photo is
 * staged as Locket's next capture (the way the photobooth hands over its pictures), the friend is chosen, Locket's
 * camera page comes up underneath, Locket's shutter is pressed for the staged photo and then its send; the layer
 * shows the photo with "sending" all the while and goes when the chat is back. If this camera cannot be used, or
 * the user asks for it there, Locket's own camera page is used as before.
 *
 * <p>What a press does: the friend is chosen and stays chosen ("armed") while the camera page is used; whenever
 * Locket has put the selection back to everyone it is chosen again, so a second try after a discarded shot still
 * goes to the chat. A line on the camera page says so and ends it. The post of the photo ends it too and brings the
 * chat back. Going back to a chat ends it. What the friends row shows is always what is sent: when the user picks
 * somebody else there, the button lets go.
 *
 * <p>The place of the button comes from the chat's real input field: Locket's style sheet puts the bar 16 from the
 * edge and the text 24 further in, which leaves room for an icon in front of the first letter.
 */
final class LocketChatButton {

    /** Command type and bridge tag of the route question. */
    static final String CHANNEL = "route";
    static final String DM_ROUTE = "Conversation";
    static final String CAMERA_ROUTE = "Home";
    /**
     * What Locket reports as the focused route while its camera page is in front. "Home" is the tab, and that is
     * what the page is asked for by; but the tab holds a navigator of its own (the history: "Gallery" with
     * "History" on top of it), and the focused route of the whole tree is the screen of that navigator. On the
     * user's phone the page was never reported as "Home" (1.65.59, 2026-12-24).
     */
    static final String[] CAMERA_ROUTES = {CAMERA_ROUTE, "Gallery", "History"};
    static final String CHAT_TAB = "ConversationStack";
    /**
     * The command that hands a picture file to Locket's own upload function ({@code uploadImages}), and the tag of
     * what comes back. With an empty key it only asks whether the function can be reached.
     */
    static final String UPLOAD_CHANNEL = "uploadImages";
    /** The answer to that question when the function is there. */
    static final String UPLOAD_READY = "function";
    /** The name of the error Locket throws when the server did not take a post. */
    static final String POST_ERROR = "PostMomentError";
    /** Locket's storage refuses heavy pictures; a picture for the chat is written below this size. */
    static final int DIRECT_MAX_BYTES = 900 * 1024;
    static final int DIRECT_QUALITY = 92;
    static final int DIRECT_MIN_QUALITY = 70;
    /** A direct send with no word from Locket after this long is given up for the user to see. */
    static final long DIRECT_WAIT_MS = 60000L;
    /** Pictures of earlier direct sends are cleared from the cache after this long. */
    static final long DIRECT_KEEP_MS = 24L * 60L * 60L * 1000L;
    /** Locket's own mark for "everyone" in the selection of the friends row. */
    static final String ALL_FRIENDS = "__ALL_FRIENDS__";
    /** What the round button under the viewfinder is: the shutter, or the send button of the review screen. */
    static final String MODE_CAPTURE = "capture";
    static final String MODE_SEND = "send";

    static final int WAIT = 0;
    static final int KEEP = 1;
    static final int CHOOSE_AGAIN = 2;
    static final int LET_GO = 3;
    static final int CANCEL = 4;
    static final int HIDE = 5;

    /** How often Locket is asked while a chat is open, and while a friend is armed. */
    static final long THREAD_MS = 2500L;
    static final long ARMED_MS = 1000L;
    /** While the shutter is to send, the review screen has to be noticed quickly. */
    static final long QUICK_MS = 120L;
    /** The review screen is up this long before send is pressed, so that the picture is in place: two looks. */
    static final long REVIEW_MS = 240L;
    /** Locket's camera page has to be up this long before its shutter is pressed for a staged photo. */
    static final long FIRE_SETTLE_MS = 600L;
    /** A press of Locket's shutter that did nothing is repeated after this long, so many times at most. */
    static final long FIRE_AGAIN_MS = 1500L;
    static final int FIRES = 2;
    /** A photo from the chat's own camera that has not left after this long is handed back to the user. */
    static final long OWN_MS = 12000L;
    /** The layer of the chat's own camera stays this long after the chat was asked back, so nothing flashes. */
    static final long LAYER_OFF_MS = 350L;
    static final long FIRST_MS = 300L;
    /** After a press the chat may still be reported as the focused route for this long. */
    static final long SETTLE_MS = 1500L;
    /** A press waits this long for Locket to say who the chat is with. */
    static final long PRESS_MS = 2500L;
    /** A post this soon after the selection went back to everyone is the photo that was just sent. */
    static final long SENT_MS = 6000L;
    /** A post may also come first; then the selection has to go back to everyone within this time. */
    static final long POSTED_MS = 1500L;
    /** So many times the friend is chosen without Locket ever showing it before the button gives up. */
    static final int TRIES = 4;

    static final float ICON_DP = 18f;
    static final float ICON_GAP_DP = 4f;
    static final float BAR_LEFT_DP = 16f;
    static final float TOUCH_LEFT_DP = 12f;
    static final float TOUCH_HEIGHT_DP = 44f;
    static final float NOTICE_TOP_DP = 98f;
    static final float NOTICE_MAX_DP = 236f;
    static final int NAME_LETTERS = 12;

    private static final String TAG = "ChatButton";
    private static final String TAG_BUTTON = "hl_chat_button";
    private static final String TAG_NOTICE = "hl_chat_notice";
    private static final long FIND_MS = 300L;

    /** Whatever goes wrong in here must never take Locket down with it. */
    private static final Handler MAIN = new Handler(Looper.getMainLooper()) {
        @Override
        public void dispatchMessage(android.os.Message message) {
            try {
                super.dispatchMessage(message);
            } catch (RuntimeException e) {
                LocketPatchesLogger.warn(TAG, "Left alone after an error: " + e);
            }
        }
    };

    // All of this is read and written on the main thread only.
    private static boolean resumed;
    private static boolean inChat;
    private static String threadUid;
    /** The route Locket reported last, for the log: what the screens are called is only known from a phone. */
    private static String lastRoute;
    /** Whether Locket's upload function answers: asked once when a direct chat is open. */
    private static boolean directAsked;
    private static boolean directReady;
    /** The direct send that is under way: who it is for, its file, when it began. */
    private static String directUid;
    private static File directFile;
    private static long directAt;
    private static int directRun;
    /** The request of the direct send under way, and whether it was sent a second time already. */
    private static String directAsk;
    private static boolean directAgain;
    private static long pressedAt;
    private static boolean pressedForShutter = true;
    private static String armedUid;
    private static long armedAt;
    private static boolean confirmed;
    private static boolean chosen;
    private static boolean noticeShown;
    private static int tries;
    private static long flippedAt;
    private static long postedAt;
    private static boolean sendsAtOnce;
    private static boolean sawShutter;
    private static long reviewSince;
    private static boolean sendAsked;
    /** A photo from the chat's own camera is staged and on its way through Locket. */
    private static boolean ownPicture;
    private static long firedAt;
    private static int fires;
    private static int ownRun;
    /** How often send was pressed since the app started; for the log. */
    private static int sendPresses;
    private static boolean ticking;
    private static boolean placeLogged;
    private static WeakReference<EditText> input = new WeakReference<>(null);
    private static long lookedAt;

    /** Read by the thread that posts photos. */
    private static volatile String armedForPost;

    private LocketChatButton() {
    }

    /** What Locket answered to the route question. */
    static final class Report {
        final String name;
        final String uid;
        /** The ids the friends row has selected; {@code null} when Locket did not say. */
        final List<String> selection;
        /** {@link #MODE_CAPTURE} or {@link #MODE_SEND}; {@code null} when Locket did not say. */
        final String mode;
        /** True while Locket does not allow sending, for instance because it is sending already. */
        final boolean sendDisabled;

        Report(String name, String uid, List<String> selection) {
            this(name, uid, selection, null, false);
        }

        Report(String name, String uid, List<String> selection, String mode, boolean sendDisabled) {
            this.name = name;
            this.uid = uid;
            this.selection = selection;
            this.mode = mode;
            this.sendDisabled = sendDisabled;
        }

        boolean directChat() {
            return DM_ROUTE.equals(name) && uid != null && !uid.isEmpty();
        }
    }

    /** The answer as an object, or {@code null} when it is not one. */
    static Report read(String payload) {
        if (payload == null) {
            return null;
        }
        try {
            JSONObject object = new JSONObject(payload.trim());
            String name = object.optString("name", "");
            if (name.isEmpty()) {
                return null;
            }
            Object uid = object.opt("uid");
            JSONArray selected = object.optJSONArray("selectedFriends");
            List<String> selection = null;
            if (selected != null) {
                selection = new ArrayList<>(selected.length());
                for (int i = 0; i < selected.length(); i++) {
                    Object item = selected.opt(i);
                    if (item instanceof String) {
                        selection.add((String) item);
                    }
                }
            }
            Object mode = object.opt("mode");
            return new Report(name, uid instanceof String ? (String) uid : null, selection,
                    mode instanceof String ? (String) mode : null, object.optBoolean("isSendDisabled", false));
        } catch (JSONException e) {
            return null;
        }
    }

    static boolean chatRoute(String name) {
        return name != null && name.contains(DM_ROUTE);
    }

    /**
     * True when this route is Locket's camera page. While a photo of the chat's own camera is on its way
     * ([ownPicture]) the camera's layer covers Locket and takes every touch, so the only move away from the chat is
     * the one this class asked for: whatever is reported then that is not a chat is the camera page.
     */
    static boolean cameraRoute(String name, boolean ownPicture) {
        if (name == null) {
            return false;
        }
        for (String known : CAMERA_ROUTES) {
            if (known.equals(name)) {
                return true;
            }
        }
        return ownPicture && !chatRoute(name);
    }

    /** True when the selection is this one friend and nobody else. */
    static boolean only(List<?> selection, String uid) {
        return uid != null && selection != null && selection.size() == 1 && uid.equals(selection.get(0));
    }

    /** True when the selection is Locket's "everyone", or nobody at all. */
    static boolean everyone(List<?> selection) {
        return selection != null && (selection.isEmpty() || only(selection, ALL_FRIENDS));
    }

    /**
     * What to do with an armed friend when Locket reports this: {@link #KEEP} it is still chosen,
     * {@link #CHOOSE_AGAIN} Locket went back to everyone, {@link #LET_GO} the user picked somebody else,
     * {@link #CANCEL} the user is back in a chat, {@link #HIDE} another screen is in front, {@link #WAIT} nothing
     * can be said yet.
     */
    static int decide(String armed, Report report, long sinceArmedMs) {
        return decide(armed, report, sinceArmedMs, false);
    }

    static int decide(String armed, Report report, long sinceArmedMs, boolean ownPicture) {
        if (armed == null || report == null) {
            return WAIT;
        }
        if (!cameraRoute(report.name, ownPicture)) {
            if (chatRoute(report.name)) {
                return sinceArmedMs < SETTLE_MS ? WAIT : CANCEL;
            }
            return HIDE;
        }
        if (report.selection == null) {
            return WAIT;
        }
        if (only(report.selection, armed)) {
            return KEEP;
        }
        return everyone(report.selection) ? CHOOSE_AGAIN : LET_GO;
    }

    /**
     * True when send is to be pressed now for the photo on the review screen: the shutter was seen since the button
     * was pressed (so the photo is a new one), the review screen has been up for a moment with exactly the armed
     * friend selected, Locket allows sending, and send was not pressed for this photo yet.
     */
    static boolean sendNow(boolean sendsAtOnce, boolean sawShutter, boolean asked, String armed, Report report,
            long reviewForMs) {
        return sendNow(sendsAtOnce, sawShutter, asked, armed, report, reviewForMs, false);
    }

    static boolean sendNow(boolean sendsAtOnce, boolean sawShutter, boolean asked, String armed, Report report,
            long reviewForMs, boolean ownPicture) {
        return sendsAtOnce && sawShutter && !asked && armed != null && report != null
                && cameraRoute(report.name, ownPicture) && MODE_SEND.equals(report.mode) && !report.sendDisabled
                && only(report.selection, armed) && reviewForMs >= REVIEW_MS;
    }

    /**
     * True when Locket's shutter is to be pressed now for a photo that the chat's own camera staged: the staged
     * photo is still waiting, Locket's camera page is up with its viewfinder and the shutter, exactly the armed
     * friend is selected, and the shutter was not pressed just now or too often already.
     */
    static boolean fireNow(boolean ownPicture, boolean staged, boolean viewfinder, String armed, Report report,
            long sinceArmedMs, long sinceFiredMs, int fires) {
        return ownPicture && staged && viewfinder && armed != null && report != null
                && cameraRoute(report.name, ownPicture) && MODE_CAPTURE.equals(report.mode)
                && only(report.selection, armed) && sinceArmedMs >= FIRE_SETTLE_MS
                && fires < FIRES && (fires == 0 || sinceFiredMs >= FIRE_AGAIN_MS);
    }

    /**
     * True when the chat can come back without waiting for the upload: the photo is one of the chat's own camera,
     * send was pressed for it here, and Locket has put the selection back to everyone, which it does when it takes
     * a photo for sending. Nobody else can have emptied the review screen, the camera's layer covers it.
     */
    static boolean leftAtSend(boolean ownPicture, boolean sendAsked) {
        return ownPicture && sendAsked;
    }

    /**
     * True when a post for the armed friend is the photo that was just sent from the camera page: Locket puts the
     * selection back to everyone when a photo is sent, so the two come close together. An upload that took long
     * arrives when the camera page may be in use again for this chat; then nothing is ended.
     */
    static boolean justSent(long flippedAt, long now) {
        return flippedAt != 0L && now - flippedAt <= SENT_MS;
    }

    /** The left edge of the icon: just in front of the first letter, never left of {@code minLeft}. */
    static int iconLeft(int textStart, int icon, int gap, int minLeft) {
        return Math.max(minLeft, textStart - gap - icon);
    }

    /**
     * The height at which the icon is centred: the middle of a one-line field, and the last line of a field that
     * has grown, where Locket's own send button sits.
     */
    static int iconCentre(int top, int height, int lines, int textTop, int lineTop, int lineBottom, int scrollY) {
        if (lines <= 1 || lineBottom <= lineTop) {
            return top + height / 2;
        }
        int centre = top + textTop + (lineTop + lineBottom) / 2 - scrollY;
        return Math.max(top, Math.min(top + height, centre));
    }

    /** A name short enough for the line on the camera page. */
    static String shortName(String name) {
        String text = name == null ? "" : name.trim();
        if (text.length() <= NAME_LETTERS) {
            return text;
        }
        return text.substring(0, NAME_LETTERS - 1).trim() + "\u2026";
    }

    /** The {@code recipients} of a post as it leaves the app, or {@code null}. */
    static Object recipients(Map<?, ?> request) {
        Object data = request == null ? null : request.get("data");
        return data instanceof Map ? ((Map<?, ?>) data).get("recipients") : null;
    }

    private static boolean on() {
        try {
            return LocketPatchesSettings.isActive(LocketPatchFeature.CHAT_PHOTO_LINK);
        } catch (RuntimeException e) {
            return false;
        }
    }

    // ------------------------------------------------------------------------------------------------------------
    // What comes in
    // ------------------------------------------------------------------------------------------------------------

    /** {@code locket:lock:1} and {@code locket:lock:0}: a chat was entered or left. */
    static void onChat(final boolean entered) {
        MAIN.post(new Runnable() {
            @Override
            public void run() {
                inChat = entered;
                if (!entered) {
                    threadUid = null;
                    pressedAt = 0L;
                    if (LocketChatCamera.isOpen() && !LocketChatCamera.hasPicture()) {
                        // The chat was left under an open viewfinder: there is nobody to send to any more.
                        LocketChatCamera.close();
                    }
                    sync();
                    return;
                }
                if (!on()) {
                    return;
                }
                ask();
                tick();
            }
        });
    }

    /** {@code locket:route:<json>}: Locket's answer to the route question. */
    static void onRoute(final String payload) {
        MAIN.post(new Runnable() {
            @Override
            public void run() {
                Report report = read(payload);
                if (report == null || !on()) {
                    return;
                }
                handle(report);
            }
        });
    }

    /** A photo or video is being posted to these recipients. Comes from the thread that makes the request. */
    static void onPost(Object recipients) {
        final String armed = armedForPost;
        if (armed == null || !(recipients instanceof List) || !only((List<?>) recipients, armed)) {
            return;
        }
        MAIN.post(new Runnable() {
            @Override
            public void run() {
                if (!armed.equals(armedUid)) {
                    return;
                }
                long now = SystemClock.uptimeMillis();
                if (justSent(flippedAt, now)) {
                    sent();
                    return;
                }
                // The post may be quicker than the look at the friends row: ask at once and wait a moment.
                postedAt = now;
                ask();
            }
        });
    }

    static void onResumed(Activity activity) {
        resumed = true;
        MAIN.post(new Runnable() {
            @Override
            public void run() {
                if (!on()) {
                    return;
                }
                if (inChat || armedUid != null) {
                    ask();
                    tick();
                }
                sync();
            }
        });
    }

    static void onPaused() {
        resumed = false;
        MAIN.post(new Runnable() {
            @Override
            public void run() {
                LocketChatCamera.onPaused();
            }
        });
    }

    // ------------------------------------------------------------------------------------------------------------
    // The state
    // ------------------------------------------------------------------------------------------------------------

    private static void handle(Report report) {
        long now = SystemClock.uptimeMillis();
        if (!TextUtils.equals(report.name, lastRoute)) {
            lastRoute = report.name;
            LocketPatchesLogger.info(TAG, "Locket's screen: " + report.name + ", button " + report.mode
                    + (armedUid != null ? ", a friend is chosen for the next photo" : ""));
        }
        String seen = report.directChat() ? report.uid : null;
        if (!TextUtils.equals(seen, threadUid)) {
            threadUid = seen;
            if (seen != null) {
                LocketPatchesLogger.info(TAG, "A direct chat is open: button on its message bar");
                if (!directAsked) {
                    directAsked = LocketJsChannel.emit(UPLOAD_CHANNEL, "", 0d);
                }
            }
        }
        if (pressedAt != 0L) {
            if (now - pressedAt > PRESS_MS) {
                pressedAt = 0L;
            } else if (seen != null) {
                pressedAt = 0L;
                if (!pressedForShutter || !openOwnCamera(seen)) {
                    arm(seen, now);
                }
            }
        }
        if (armedUid != null) {
            follow(report, now);
        }
        sync();
    }

    /** The photo for the chat has left, or Locket has taken it for sending: everyone again, and back to the chat. */
    private static void sent() {
        LocketPatchesLogger.info(TAG, "The photo for the chat is on its way: back to the chat");
        release(true);
        LocketJsChannel.emit("navigate", CHAT_TAB, 0d);
    }

    /** Opens the chat's own camera for this friend. False when it cannot be shown; Locket's camera is used then. */
    private static boolean openOwnCamera(final String uid) {
        if (ALL_FRIENDS.equals(uid)) {
            return false;
        }
        Activity activity = LocketPatchesEntry.getCurrentActivity();
        if (activity == null) {
            return false;
        }
        return LocketChatCamera.open(activity, nameOf(uid), new LocketChatCamera.Owner() {
            @Override
            public void onPicture(Bitmap square) {
                ownTaken(uid, square);
            }

            @Override
            public void onLocketCamera(boolean failed) {
                if (failed) {
                    toast(LocketI18n.tr("Không mở được camera riêng, dùng camera của Locket.",
                            "The chat's own camera could not be opened, using Locket's camera."));
                }
                pressedForShutter = true;
                arm(uid, SystemClock.uptimeMillis());
                sync();
            }

            @Override
            public void onClosed() {
                sync();
            }
        });
    }

    /** The chat's own camera took a photo: it becomes Locket's next capture and goes the usual way from there. */
    private static void ownTaken(String uid, Bitmap square) {
        if (sendDirect(uid, square)) {
            square.recycle();
            return;
        }
        try {
            LocketTextStatusRenderer.stageNextCameraReview(square);
        } finally {
            square.recycle();
        }
        String name = nameOf(uid);
        LocketChatCamera.showSending(name.isEmpty()
                ? LocketI18n.tr("Đang gửi vào đoạn chat\u2026", "Sending into the chat\u2026")
                : LocketI18n.tr("Đang gửi cho " + name + "\u2026", "Sending to " + name + "\u2026"));
        pressedForShutter = true;
        arm(uid, SystemClock.uptimeMillis());
        ownPicture = true;
        final int run = ++ownRun;
        LocketPatchesLogger.info(TAG, "Own photo staged as Locket's next capture");
        MAIN.postDelayed(new Runnable() {
            @Override
            public void run() {
                if (ownPicture && ownRun == run) {
                    ownTimedOut();
                }
            }
        }, OWN_MS);
    }

    // ------------------------------------------------------------------------------------------------------------
    // The direct way: the photo goes to Locket's own upload function, no camera page and no review screen
    // ------------------------------------------------------------------------------------------------------------

    /**
     * Hands the photo of the chat's own camera to Locket's upload function as a file, the way newer Lockets send a
     * photo from a chat: the camera closes at once and the chat is still there, the upload goes on behind it.
     * False when that is not possible; the photo then goes the long way over Locket's camera page.
     */
    private static boolean sendDirect(String uid, Bitmap square) {
        if (!directReady || directUid != null || uid == null || square == null) {
            return false;
        }
        Context context = LocketPatchesSettings.getAppContext();
        if (context == null) {
            return false;
        }
        File file = null;
        try {
            byte[] jpeg = jpegUnder(square, DIRECT_MAX_BYTES);
            File dir = new File(context.getCacheDir(), "hl_chat");
            if (!dir.isDirectory() && !dir.mkdirs()) {
                return false;
            }
            clearOld(dir, System.currentTimeMillis());
            file = new File(dir, "chat_" + System.currentTimeMillis() + ".jpg");
            FileOutputStream out = new FileOutputStream(file);
            try {
                out.write(jpeg);
            } finally {
                out.close();
            }
            String request = directRequest(file.getAbsolutePath(), md5OfBase64(jpeg), uid);
            if (!LocketJsChannel.emit(UPLOAD_CHANNEL, request, 0d)) {
                file.delete();
                return false;
            }
            directUid = uid;
            directFile = file;
            directAsk = request;
            directAgain = false;
            directAt = SystemClock.uptimeMillis();
            final int run = ++directRun;
            LocketPatchesLogger.info(TAG, "Photo of the chat's own camera handed to Locket's upload function: "
                    + (jpeg.length / 1024) + " KB");
            MAIN.postDelayed(new Runnable() {
                @Override
                public void run() {
                    if (directUid != null && directRun == run) {
                        LocketPatchesLogger.warn(TAG, "No word from Locket's upload function after "
                                + (DIRECT_WAIT_MS / 1000L) + " s");
                        directUid = null;
                        toast(LocketI18n.tr("Chưa biết ảnh đã gửi được chưa, mạng có thể đang chậm.",
                                "Not known yet whether the photo was sent, the network may be slow."));
                    }
                }
            }, DIRECT_WAIT_MS);
        } catch (Throwable t) {
            LocketPatchesLogger.warn(TAG, "Direct send not started: " + t);
            if (file != null) {
                file.delete();
            }
            return false;
        }
        LocketChatCamera.close();
        String name = nameOf(uid);
        toast(name.isEmpty()
                ? LocketI18n.tr("Đang gửi ảnh vào đoạn chat\u2026", "Sending the photo into the chat\u2026")
                : LocketI18n.tr("Đang gửi ảnh cho " + name + "\u2026", "Sending the photo to " + name + "\u2026"));
        sync();
        return true;
    }

    /** What Locket's upload function answered: nothing (cannot be reached), "function", a result, or an error. */
    static void onUpload(final String answer) {
        MAIN.post(new Runnable() {
            @Override
            public void run() {
                String text = answer == null ? "" : answer.trim();
                if (UPLOAD_READY.equals(text)) {
                    if (!directReady) {
                        LocketPatchesLogger.info(TAG, "Locket's upload function can be reached: photos go the direct way");
                    }
                    directReady = true;
                    return;
                }
                if (directUid == null) {
                    if (text.isEmpty()) {
                        LocketPatchesLogger.warn(TAG, "Locket's upload function cannot be reached: photos go over its camera page");
                    }
                    return;
                }
                long took = SystemClock.uptimeMillis() - directAt;
                if (sendAgain(text, directAgain, directAsk, directFile != null && directFile.isFile())
                        && LocketJsChannel.emit(UPLOAD_CHANNEL, directAsk, 0d)) {
                    // The server did not take the post. The same picture posted again goes without the message
                    // token (LocketChatPhotoLink.firstPost), as a Locket for that friend: the photo is not lost.
                    directAgain = true;
                    LocketPatchesLogger.warn(TAG, "The post was refused after " + took + " ms (" + text
                            + "): the photo goes once more, as a plain Locket");
                    return;
                }
                File file = directFile;
                boolean second = directAgain;
                directUid = null;
                directFile = null;
                directAsk = null;
                directAgain = false;
                directRun++;
                if (uploaded(text)) {
                    LocketPatchesLogger.info(TAG, "Locket uploaded and posted the photo of the chat's own camera in "
                            + took + " ms" + (second ? ", the second time and without the token" : ""));
                    if (file != null) {
                        file.delete();
                    }
                    if (second) {
                        toast(LocketI18n.tr("Ảnh đã gửi như một Locket thường; máy chủ chưa nhận ảnh vào đoạn chat.",
                                "The photo was sent as a normal Locket; the server did not take it into the chat."));
                    }
                    return;
                }
                String why = text.isEmpty() ? "Locket's upload function cannot be reached" : text;
                LocketPatchesLogger.warn(TAG, "The photo of the chat's own camera was not sent after " + took
                        + " ms: " + (why.length() > 300 ? why.substring(0, 300) + "..." : why));
                if (text.isEmpty()) {
                    directReady = false;
                }
                toast(LocketI18n.tr("Ảnh chưa gửi được: ", "The photo was not sent: ")
                        + (why.length() > 140 ? why.substring(0, 140) + "\u2026" : why));
            }
        });
    }

    /**
     * True when a direct send that failed is to be tried once more: the post was refused (Locket's own error for
     * that, so nothing was posted), it was not tried twice yet, and the request and the picture are still there.
     */
    static boolean sendAgain(String answer, boolean again, String request, boolean fileThere) {
        return !again && request != null && fileThere && answer != null && answer.contains(POST_ERROR);
    }

    /** True when the answer is what {@code uploadImages} returns after the post: an object, as JSON. */
    static boolean uploaded(String answer) {
        return answer != null && answer.startsWith("{") && answer.endsWith("}");
    }

    /** The request for {@code uploadImages}: the file, Locket's checksum of it, and the one friend it is for. */
    static String directRequest(String path, String md5, String uid) throws JSONException {
        return new JSONObject()
                .put("thumbnailUrl", "file://" + path)
                .put("md5", md5)
                .put("fileExtension", ".jpg")
                .put("recipients", new JSONArray().put(uid))
                .put("overlays", new JSONArray())
                .toString();
    }

    /** Locket's checksum of a picture: the MD5 of the file's Base64 text, in hex. */
    static String md5OfBase64(byte[] file) throws Exception {
        byte[] text = java.util.Base64.getEncoder().encode(file);
        byte[] sum = MessageDigest.getInstance("MD5").digest(text);
        StringBuilder hex = new StringBuilder(sum.length * 2);
        for (byte b : sum) {
            hex.append(Character.forDigit((b >> 4) & 0xf, 16)).append(Character.forDigit(b & 0xf, 16));
        }
        return hex.toString();
    }

    /** The picture as a JPEG below [maxBytes] where the quality allows it: quality first, never the size. */
    static byte[] jpegUnder(Bitmap picture, int maxBytes) {
        int quality = DIRECT_QUALITY;
        while (true) {
            ByteArrayOutputStream out = new ByteArrayOutputStream(maxBytes);
            picture.compress(Bitmap.CompressFormat.JPEG, quality, out);
            if (out.size() <= maxBytes || quality <= DIRECT_MIN_QUALITY) {
                return out.toByteArray();
            }
            quality = Math.max(DIRECT_MIN_QUALITY, quality - 6);
        }
    }

    private static void clearOld(File dir, long now) {
        File[] files = dir.listFiles();
        if (files == null) {
            return;
        }
        for (File old : files) {
            if (now - old.lastModified() > DIRECT_KEEP_MS) {
                old.delete();
            }
        }
    }

    /** The photo of the chat's own camera has not left in time: the layer goes and the user sees where it is. */
    private static void ownTimedOut() {
        boolean waiting = LocketTextStatusRenderer.hasStagedNextReview();
        LocketPatchesLogger.warn(TAG, "Own photo not sent in time: still staged " + waiting + ", send pressed " + sendAsked
                + ", shutter pressed " + fires + " times");
        if (sendAsked) {
            // Send was pressed and the upload is slow: the photo comes into the chat when it is through.
            toast(LocketI18n.tr("Ảnh đang được gửi, mạng hơi chậm.", "The photo is being sent, the network is slow."));
            sent();
            return;
        }
        ownPicture = false;
        LocketChatCamera.close();
        if (waiting) {
            LocketTextStatusRenderer.clearStagedNextReview();
            toast(LocketI18n.tr("Chưa đưa được ảnh vào Locket. Bạn chụp lại bằng camera của Locket nhé.",
                    "The photo did not reach Locket. Please take it again with Locket's camera."));
        } else {
            toast(LocketI18n.tr("Ảnh đang ở màn hình gửi của Locket, bạn bấm gửi giúp nhé.",
                    "The photo is on Locket's send screen, please press send."));
        }
        sync();
    }

    private static void arm(String uid, long now) {
        if (ALL_FRIENDS.equals(uid)) {
            return;
        }
        armedUid = uid;
        armedForPost = uid;
        armedAt = now;
        confirmed = false;
        chosen = false;
        noticeShown = false;
        tries = 1;
        flippedAt = 0L;
        postedAt = 0L;
        sendsAtOnce = pressedForShutter;
        sawShutter = false;
        reviewSince = 0L;
        sendAsked = false;
        ownPicture = false;
        firedAt = 0L;
        fires = 0;
        choose(uid);
        boolean moved = LocketJsChannel.emit("navigate", CAMERA_ROUTE, 0d);
        LocketPatchesLogger.info(TAG, "Pressed: friend chosen for the next photo, camera asked for (" + moved
                + "), the shutter sends: " + sendsAtOnce);
        MAIN.postDelayed(new Runnable() {
            @Override
            public void run() {
                ask();
            }
        }, FIRST_MS);
        tick();
    }

    private static void follow(Report report, long now) {
        String armed = armedUid;
        switch (decide(armed, report, now - armedAt, ownPicture)) {
            case KEEP:
                if (!confirmed) {
                    LocketPatchesLogger.info(TAG, "Locket shows the chat's friend as the only recipient");
                }
                confirmed = true;
                chosen = true;
                tries = 0;
                noticeShown = true;
                shutter(report, armed, now);
                break;
            case CHOOSE_AGAIN:
                boolean accepted = leftAtSend(ownPicture, sendAsked);
                shutterSeen(report);
                if (accepted) {
                    // Send was pressed here for the photo of the chat's own camera and Locket has taken it: the
                    // chat comes back now, the upload goes on behind it, as with the camera of newer Lockets.
                    LocketPatchesLogger.info(TAG, "Locket took the photo of the chat's own camera for sending");
                    sent();
                    break;
                }
                if (postedAt != 0L && now - postedAt <= POSTED_MS) {
                    sent();
                    break;
                }
                if (chosen) {
                    // Locket went back to everyone: the photo was sent or thrown away.
                    chosen = false;
                    flippedAt = now;
                    tries = 0;
                }
                if (++tries > TRIES && !confirmed) {
                    giveUp("the selection never changed");
                    break;
                }
                choose(armed);
                break;
            case LET_GO:
                LocketPatchesLogger.info(TAG, "Somebody else was picked in the friends row: the button lets go");
                release(false);
                break;
            case CANCEL:
                LocketPatchesLogger.info(TAG, "Back in a chat without a photo: everyone again");
                release(true);
                break;
            case HIDE:
                noticeShown = false;
                break;
            default:
                if (cameraRoute(report.name, ownPicture) && report.selection == null && ++tries > TRIES) {
                    giveUp("Locket does not report the selection");
                }
                break;
        }
    }

    /**
     * The friend is the only recipient on the camera page. When the round button has become the send button for a
     * photo taken since the press, send is pressed once for it; Locket checks the recipient again at that moment.
     */
    private static void shutter(Report report, String armed, long now) {
        shutterSeen(report);
        if (ownPicture) {
            boolean staged = LocketTextStatusRenderer.hasStagedNextReview();
            if (fireNow(true, staged, LocketGridDrawable.hasLiveViewfinder(), armed, report, now - armedAt,
                    now - firedAt, fires)) {
                fires++;
                firedAt = now;
                boolean pressed = LocketJsChannel.emit("timer", "fire", 0d);
                LocketPatchesLogger.info(TAG, "Locket's shutter pressed for the staged photo (" + pressed + ", " + fires + ")");
                return;
            }
            if (staged) {
                // Whatever the review screen shows, it is not the photo of the chat's own camera.
                return;
            }
        }
        if (!MODE_SEND.equals(report.mode)) {
            return;
        }
        if (reviewSince == 0L) {
            reviewSince = now;
            if (sendsAtOnce && !sawShutter) {
                LocketPatchesLogger.info(TAG, "A photo was already waiting on the review screen: it is left to the user");
            }
        }
        if (sendNow(sendsAtOnce, sawShutter, sendAsked, armed, report, now - reviewSince, ownPicture)) {
            sendAsked = true;
            sendPresses++;
            boolean asked = LocketJsChannel.emit(CHANNEL, armed, 0d);
            LocketPatchesLogger.info(TAG, "The photo is on the review screen for the chat's friend: send pressed ("
                    + asked + ", " + sendPresses + ")");
        }
    }

    /**
     * Only the sight of the shutter starts a new photo: send is pressed once between two of them, also when Locket
     * goes back to everyone while it is still sending and the friend is chosen again on the same screen.
     */
    private static void shutterSeen(Report report) {
        if (MODE_CAPTURE.equals(report.mode)) {
            sawShutter = true;
            reviewSince = 0L;
            sendAsked = false;
        }
    }

    private static void giveUp(String why) {
        LocketPatchesLogger.warn(TAG, "The friend could not be chosen for the photo: " + why);
        String name = nameOf(armedUid);
        release(false);
        toast(LocketI18n.tr(
                "Không chọn sẵn được người nhận. Chụp xong hãy tự chọn " + (name.isEmpty() ? "người đó" : name)
                        + " ở hàng bạn bè.",
                "The recipient could not be chosen for you. After the shot, pick "
                        + (name.isEmpty() ? "them" : name) + " in the friends row."));
    }

    /** Ends the armed state; with [everyone] the friends row goes back to everyone. */
    private static void release(boolean everyone) {
        armedUid = null;
        armedForPost = null;
        confirmed = false;
        chosen = false;
        noticeShown = false;
        flippedAt = 0L;
        postedAt = 0L;
        tries = 0;
        sendsAtOnce = false;
        sawShutter = false;
        reviewSince = 0L;
        sendAsked = false;
        if (ownPicture) {
            ownPicture = false;
            ownRun++;
            if (LocketTextStatusRenderer.hasStagedNextReview()) {
                LocketTextStatusRenderer.clearStagedNextReview();
            }
        }
        if (LocketChatCamera.hasPicture()) {
            // The chat is asked back at the same moment: the layer goes once it is there.
            MAIN.postDelayed(new Runnable() {
                @Override
                public void run() {
                    if (LocketChatCamera.hasPicture() && !ownPicture) {
                        LocketChatCamera.close();
                    }
                }
            }, LAYER_OFF_MS);
        }
        if (everyone) {
            choose(ALL_FRIENDS);
        }
        sync();
    }

    private static void choose(String uid) {
        LocketJsChannel.emitJson(LocketSendLists.CHANNEL, new JSONArray().put(uid).toString());
    }

    private static boolean ask() {
        return LocketJsChannel.emit(CHANNEL, "", 0d);
    }

    /** Asks again and again while there is something to follow. */
    private static void tick() {
        if (ticking) {
            return;
        }
        ticking = true;
        MAIN.postDelayed(new Runnable() {
            @Override
            public void run() {
                ticking = false;
                if (!resumed || !on() || (armedUid == null && !inChat)) {
                    return;
                }
                ask();
                tick();
            }
        }, armedUid == null ? THREAD_MS : sendsAtOnce ? QUICK_MS : ARMED_MS);
    }

    /** [shutterSends] false: the photo waits on the review screen, for a caption, and the user presses send. */
    private static void pressed(Activity activity, boolean shutterSends) {
        pressedForShutter = shutterSends;
        if (!ask()) {
            toast(LocketI18n.tr("Locket chưa sẵn sàng, thử lại sau giây lát.", "Locket is not ready yet, try again."));
            return;
        }
        pressedAt = SystemClock.uptimeMillis();
        try {
            InputMethodManager keyboard = (InputMethodManager) activity.getSystemService(Context.INPUT_METHOD_SERVICE);
            View focus = activity.getCurrentFocus();
            if (keyboard != null && focus != null) {
                keyboard.hideSoftInputFromWindow(focus.getWindowToken(), 0);
            }
        } catch (RuntimeException e) {
            LocketPatchesLogger.debug(TAG, "Keyboard not hidden: " + e);
        }
        MAIN.postDelayed(new Runnable() {
            @Override
            public void run() {
                if (pressedAt != 0L && SystemClock.uptimeMillis() - pressedAt >= PRESS_MS) {
                    pressedAt = 0L;
                    LocketPatchesLogger.warn(TAG, "Pressed, but Locket did not say who the chat is with");
                    toast(LocketI18n.tr("Locket chưa cho biết đang chat với ai, thử lại nhé.",
                            "Locket did not say who this chat is with, try again."));
                }
            }
        }, PRESS_MS + 50L);
    }

    private static String nameOf(String uid) {
        if (uid == null) {
            return "";
        }
        try {
            for (LocketFriendMuteStore.FriendEntry friend
                    : LocketFriendMuteStore.getAllFriends(LocketPatchesSettings.getAppContext())) {
                if (uid.equals(friend.uid)) {
                    return shortName(friend.name);
                }
            }
        } catch (RuntimeException e) {
            LocketPatchesLogger.debug(TAG, "Friend's name not read: " + e);
        }
        return "";
    }

    static String noticeText(String name, boolean shutterSends) {
        boolean named = name != null && !name.isEmpty();
        if (shutterSends) {
            return named
                    ? LocketI18n.tr("Chụp là gửi cho " + name + "  ·  Hủy", "Shutter sends to " + name + "  ·  Cancel")
                    : LocketI18n.tr("Chụp là gửi vào đoạn chat  ·  Hủy", "Shutter sends to the chat  ·  Cancel");
        }
        return named
                ? LocketI18n.tr("Gửi cho " + name + "  ·  Hủy", "For " + name + "  ·  Cancel")
                : LocketI18n.tr("Gửi vào đoạn chat  ·  Hủy", "Goes into the chat  ·  Cancel");
    }

    // ------------------------------------------------------------------------------------------------------------
    // What is drawn
    // ------------------------------------------------------------------------------------------------------------

    private static void sync() {
        Activity activity = LocketPatchesEntry.getCurrentActivity();
        if (activity == null) {
            return;
        }
        View content;
        try {
            content = activity.findViewById(android.R.id.content);
        } catch (RuntimeException e) {
            return;
        }
        if (!(content instanceof FrameLayout)) {
            return;
        }
        FrameLayout root = (FrameLayout) content;
        boolean active = on();
        boolean wantButton = active && threadUid != null && armedUid == null;
        boolean wantNotice = active && armedUid != null && noticeShown;
        View button = root.findViewWithTag(TAG_BUTTON);
        if (wantButton && button == null) {
            addButton(activity, root);
        } else if (!wantButton && button != null) {
            root.removeView(button);
        }
        View notice = root.findViewWithTag(TAG_NOTICE);
        if (wantNotice && notice == null) {
            addNotice(activity, root);
        } else if (!wantNotice && notice != null) {
            root.removeView(notice);
        } else if (wantNotice && notice instanceof TextView) {
            String text = noticeText(nameOf(armedUid), sendsAtOnce);
            if (!text.contentEquals(((TextView) notice).getText())) {
                ((TextView) notice).setText(text);
            }
        }
    }

    private static int dp(Context context, float value) {
        return Math.round(TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, value,
                context.getResources().getDisplayMetrics()));
    }

    /** The chat's input field: the lowest text field that is on screen. */
    private static EditText field(ViewGroup root) {
        EditText known = input.get();
        if (known != null && known.isAttachedToWindow() && known.isShown() && known.getWidth() > 0) {
            return known;
        }
        long now = SystemClock.uptimeMillis();
        if (now - lookedAt < FIND_MS) {
            return null;
        }
        lookedAt = now;
        EditText best = null;
        int bestBottom = Integer.MIN_VALUE;
        int[] at = new int[2];
        ArrayDeque<View> open = new ArrayDeque<>();
        open.add(root);
        while (!open.isEmpty()) {
            View view = open.removeLast();
            if (view.getVisibility() != View.VISIBLE) {
                continue;
            }
            if (view instanceof EditText) {
                if (view.getWidth() > 0 && view.isShown()) {
                    view.getLocationInWindow(at);
                    int bottom = at[1] + view.getHeight();
                    if (bottom > bestBottom) {
                        bestBottom = bottom;
                        best = (EditText) view;
                    }
                }
            } else if (view instanceof ViewGroup) {
                ViewGroup group = (ViewGroup) view;
                for (int i = 0; i < group.getChildCount(); i++) {
                    open.add(group.getChildAt(i));
                }
            }
        }
        input = new WeakReference<>(best);
        return best;
    }

    private static void addButton(final Activity activity, final FrameLayout root) {
        final int icon = dp(activity, ICON_DP);
        final int gap = dp(activity, ICON_GAP_DP);
        final int minLeft = dp(activity, BAR_LEFT_DP + 2f);
        final int touchLeft = dp(activity, TOUCH_LEFT_DP);
        final int width = touchLeft + icon + gap / 2;
        final int height = dp(activity, TOUCH_HEIGHT_DP);
        final ImageView button = new ImageView(activity);
        button.setTag(TAG_BUTTON);
        button.setImageDrawable(new LocketGlyph(LocketGlyph.CAMERA, 0xE6FFFFFF, 1.9f));
        button.setScaleType(ImageView.ScaleType.FIT_CENTER);
        int vertical = Math.max(0, (height - icon) / 2);
        button.setPadding(touchLeft, vertical, Math.max(0, width - touchLeft - icon), vertical);
        button.setContentDescription(LocketI18n.tr("Chụp ảnh gửi vào đoạn chat này. Giữ để chụp rồi tự bấm gửi",
                "Take a photo for this chat. Hold to review it before sending"));
        button.setVisibility(View.INVISIBLE);
        FrameLayout.LayoutParams params = new FrameLayout.LayoutParams(width, height);
        params.gravity = Gravity.TOP | Gravity.START;
        root.addView(button, params);
        final int[] at = new int[2];
        final int[] base = new int[2];
        final Runnable place = new Runnable() {
            @Override
            public void run() {
                EditText field = field(root);
                if (field == null) {
                    if (button.getVisibility() == View.VISIBLE) {
                        button.setVisibility(View.INVISIBLE);
                    }
                    return;
                }
                field.getLocationInWindow(at);
                root.getLocationInWindow(base);
                int left = at[0] - base[0];
                int top = at[1] - base[1];
                Layout layout = field.getLayout();
                int lines = layout == null ? 1 : layout.getLineCount();
                int last = Math.max(0, lines - 1);
                int centre = iconCentre(top, field.getHeight(), lines, field.getTotalPaddingTop(),
                        layout == null ? 0 : layout.getLineTop(last), layout == null ? 0 : layout.getLineBottom(last),
                        field.getScrollY());
                int x = iconLeft(left + field.getPaddingLeft(), icon, gap, minLeft) - touchLeft;
                int y = centre - height / 2;
                if (button.getTranslationX() != x) {
                    button.setTranslationX(x);
                }
                if (button.getTranslationY() != y) {
                    button.setTranslationY(y);
                }
                if (button.getVisibility() != View.VISIBLE) {
                    button.setVisibility(View.VISIBLE);
                }
                if (!placeLogged) {
                    placeLogged = true;
                    float density = activity.getResources().getDisplayMetrics().density;
                    LocketPatchesLogger.info(TAG, "Message field at " + Math.round(left / density) + "," + Math.round(top / density)
                            + " dp, " + Math.round(field.getWidth() / density) + "x" + Math.round(field.getHeight() / density)
                            + ", padding left " + Math.round(field.getPaddingLeft() / density) + "; icon at "
                            + Math.round((x + touchLeft) / density) + "," + Math.round((centre - icon / 2f) / density));
                }
            }
        };
        // The keyboard comes and goes and the field grows without telling anyone here: look before every frame.
        final ViewTreeObserver.OnPreDrawListener follow = new ViewTreeObserver.OnPreDrawListener() {
            @Override
            public boolean onPreDraw() {
                try {
                    place.run();
                } catch (RuntimeException e) {
                    button.setVisibility(View.INVISIBLE);
                    LocketPatchesLogger.debug(TAG, "Button not placed: " + e);
                }
                return true;
            }
        };
        button.addOnAttachStateChangeListener(new View.OnAttachStateChangeListener() {
            @Override
            public void onViewAttachedToWindow(View view) {
                view.getViewTreeObserver().addOnPreDrawListener(follow);
            }

            @Override
            public void onViewDetachedFromWindow(View view) {
                view.getViewTreeObserver().removeOnPreDrawListener(follow);
            }
        });
        if (button.isAttachedToWindow()) {
            button.getViewTreeObserver().addOnPreDrawListener(follow);
        }
        // A press dims the icon for as long as the finger is down.
        button.setOnTouchListener(new View.OnTouchListener() {
            @Override
            public boolean onTouch(View view, MotionEvent event) {
                int action = event.getActionMasked();
                if (action == MotionEvent.ACTION_DOWN) {
                    view.setAlpha(0.45f);
                } else if (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL) {
                    view.setAlpha(1f);
                }
                return false;
            }
        });
        button.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View view) {
                try {
                    pressed(activity, true);
                } catch (RuntimeException e) {
                    LocketPatchesLogger.warn(TAG, "Press not handled: " + e);
                }
            }
        });
        button.setOnLongClickListener(new View.OnLongClickListener() {
            @Override
            public boolean onLongClick(View view) {
                view.setAlpha(1f);
                try {
                    pressed(activity, false);
                } catch (RuntimeException e) {
                    LocketPatchesLogger.warn(TAG, "Hold not handled: " + e);
                }
                return true;
            }
        });
        MAIN.post(place);
    }

    private static void addNotice(final Activity activity, final FrameLayout root) {
        final TextView notice = new TextView(activity);
        notice.setTag(TAG_NOTICE);
        notice.setText(noticeText(nameOf(armedUid), sendsAtOnce));
        notice.setTextColor(Color.WHITE);
        notice.setTypeface(Typeface.DEFAULT_BOLD);
        notice.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f);
        notice.setSingleLine(true);
        notice.setEllipsize(TextUtils.TruncateAt.MIDDLE);
        notice.setMaxWidth(dp(activity, NOTICE_MAX_DP));
        notice.setGravity(Gravity.CENTER);
        int side = dp(activity, 12f);
        int upright = dp(activity, 7f);
        notice.setPadding(side, upright, side, upright);
        int glyph = dp(activity, 15f);
        LocketGlyph camera = new LocketGlyph(LocketGlyph.CAMERA, 0xFFFFFFFF, 1.8f);
        camera.setBounds(0, 0, glyph, glyph);
        notice.setCompoundDrawables(camera, null, null, null);
        notice.setCompoundDrawablePadding(dp(activity, 7f));
        GradientDrawable pill = new GradientDrawable();
        pill.setCornerRadius(dp(activity, 17f));
        pill.setColor(0xB3000000);
        notice.setBackground(pill);
        FrameLayout.LayoutParams params = new FrameLayout.LayoutParams(FrameLayout.LayoutParams.WRAP_CONTENT,
                FrameLayout.LayoutParams.WRAP_CONTENT);
        params.gravity = Gravity.TOP | Gravity.CENTER_HORIZONTAL;
        int inset = 0;
        android.view.WindowInsets insets = root.getRootWindowInsets();
        if (insets != null) {
            inset = insets.getSystemWindowInsetTop();
        }
        params.topMargin = inset + dp(activity, NOTICE_TOP_DP);
        root.addView(notice, params);
        notice.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View view) {
                MAIN.post(new Runnable() {
                    @Override
                    public void run() {
                        LocketPatchesLogger.info(TAG, "Cancelled on the camera page: everyone again, back to the chat");
                        release(true);
                        LocketJsChannel.emit("navigate", CHAT_TAB, 0d);
                    }
                });
            }
        });
    }

    private static void toast(final String text) {
        final Context context = LocketPatchesSettings.getAppContext();
        if (context == null) {
            return;
        }
        MAIN.post(new Runnable() {
            @Override
            public void run() {
                try {
                    Toast.makeText(context, text, Toast.LENGTH_LONG).show();
                } catch (RuntimeException e) {
                    LocketPatchesLogger.debug(TAG, "Toast not shown: " + e);
                }
            }
        });
    }
}
