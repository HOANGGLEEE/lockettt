// extensions/locket/src/main/java/app/zaxor/extension/locket/LocketChatButton.java
// Java / Android API 26+ / A camera button on the message bar of a direct chat

package app.zaxor.extension.locket;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.net.Uri;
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
import android.widget.Toast;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.lang.ref.WeakReference;
import java.util.ArrayDeque;

/**
 * A camera button on the message bar of a direct chat, built the way the 2.6.2 line of this project has it: press
 * it, the mod's own camera opens over the chat, and its shutter sends the photo to the friend of that chat at
 * once. The chat is never left. The photo lands in the chat through {@link LocketChatPhotoLink}; both belong to
 * the feature {@code CHAT_PHOTO_LINK}.
 *
 * <p>How it works on Locket 1.247.3 (React Native):
 * <ul>
 *   <li>{@code locket:lock:1} / {@code locket:lock:0} say that a chat was entered or left (the {@code AppChatLock}
 *       mutation).</li>
 *   <li>The command {@code route} of the command channel is answered with {@code locket:route:{"name","uid"}}:
 *       the focused route and the friend of an open direct chat ({@code Conversation} is opened with
 *       {@code params.uid}). That is where the button knows from whom the chat is with.</li>
 *   <li>The photo is written to a file and handed to Locket's own upload queue: the command
 *       {@code addToUploadQueue} calls the function of that name which Locket's send button calls
 *       ({@code useUploadQueueManager}), with the file as a captured image and the friend as the only recipient.
 *       From there everything is Locket's: the upload picture, the checksum, the entry in the history, the
 *       upload, the post and its retries. The answer is {@code locket:addToUploadQueue:undefined} when the photo
 *       is in the queue, else the text of what went wrong.</li>
 * </ul>
 *
 * <p>The place of the button comes from the chat's real input field: Locket's style sheet puts the bar 16 from the
 * edge and the text 24 further in, which leaves room for an icon in front of the first letter.
 */
final class LocketChatButton {

    /** Command type and bridge tag of the route question. */
    static final String CHANNEL = "route";
    static final String DM_ROUTE = "Conversation";
    /** Command type and bridge tag of the hand-over to Locket's upload queue; also the name of its function. */
    static final String QUEUE_CHANNEL = "addToUploadQueue";
    /** What the function resolves to when the photo is in the queue, and when nobody is signed in. */
    static final String QUEUE_TAKEN = "undefined";
    static final String QUEUE_NOBODY = "null";
    /** Locket's name for a photo from its camera, as opposed to a library picture or a video. */
    static final String MEDIA_TYPE = "capturedImage";
    /** Locket makes its own upload picture from the file; the file only has to be a good original. */
    static final int JPEG_QUALITY = 95;

    /** How often Locket is asked while a chat is open. */
    static final long THREAD_MS = 2500L;
    /** A press waits this long for Locket to say who the chat is with. */
    static final long PRESS_MS = 2500L;
    /** Locket's queue takes a photo within a moment; after this long without a word the user is told. */
    static final long QUEUE_WAIT_MS = 15000L;
    /** Photo files of earlier sends are cleared from the cache after this long. */
    static final long KEEP_MS = 24L * 60L * 60L * 1000L;

    static final float ICON_DP = 18f;
    static final float ICON_GAP_DP = 4f;
    static final float BAR_LEFT_DP = 16f;
    static final float TOUCH_LEFT_DP = 12f;
    static final float TOUCH_HEIGHT_DP = 44f;
    static final int NAME_LETTERS = 12;

    private static final String TAG = "ChatButton";
    private static final String TAG_BUTTON = "hl_chat_button";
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
    /** The route Locket reported last, for the log. */
    private static String lastRoute;
    private static long pressedAt;
    /** The hand-over that Locket has not answered yet: who it is for and when it began. */
    private static String queuedFor;
    private static long queuedAt;
    private static int queueRun;
    private static boolean ticking;
    private static boolean placeLogged;
    private static WeakReference<EditText> input = new WeakReference<>(null);
    private static long lookedAt;

    private LocketChatButton() {
    }

    /** What Locket answered to the route question. */
    static final class Report {
        final String name;
        final String uid;

        Report(String name, String uid) {
            this.name = name;
            this.uid = uid;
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
            return new Report(name, uid instanceof String ? (String) uid : null);
        } catch (JSONException e) {
            return null;
        }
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
                    // The chat was left under an open viewfinder: there is nobody to send to any more.
                    LocketChatCamera.close();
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

    static void onResumed(Activity activity) {
        resumed = true;
        MAIN.post(new Runnable() {
            @Override
            public void run() {
                if (!on()) {
                    return;
                }
                if (inChat) {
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
    // The chat, the camera, the hand-over
    // ------------------------------------------------------------------------------------------------------------

    private static void handle(Report report) {
        if (!TextUtils.equals(report.name, lastRoute)) {
            lastRoute = report.name;
            LocketPatchesLogger.info(TAG, "Locket's screen: " + report.name);
        }
        String seen = report.directChat() ? report.uid : null;
        if (!TextUtils.equals(seen, threadUid)) {
            threadUid = seen;
            if (seen != null) {
                LocketPatchesLogger.info(TAG, "A direct chat is open: button on its message bar");
            }
        }
        if (pressedAt != 0L) {
            if (SystemClock.uptimeMillis() - pressedAt > PRESS_MS) {
                pressedAt = 0L;
            } else if (seen != null) {
                pressedAt = 0L;
                openCamera(seen);
            }
        }
        sync();
    }

    /** Opens the mod's own camera over the chat with this friend. */
    private static void openCamera(final String uid) {
        Activity activity = LocketPatchesEntry.getCurrentActivity();
        if (activity == null) {
            return;
        }
        boolean open = LocketChatCamera.open(activity, nameOf(uid), new LocketChatCamera.Owner() {
            @Override
            public void onPicture(Bitmap square) {
                LocketChatCamera.close();
                try {
                    send(uid, square);
                } finally {
                    square.recycle();
                }
            }

            @Override
            public void onLibrary() {
                pick(uid);
            }

            @Override
            public void onFailed() {
                toast(LocketI18n.tr("Không mở được camera.", "The camera could not be opened."));
                sync();
            }

            @Override
            public void onClosed() {
                sync();
            }
        });
        if (!open) {
            toast(LocketI18n.tr("Không mở được camera.", "The camera could not be opened."));
        }
    }

    /** The picture goes into a file and from there into Locket's own upload queue, for this one friend. */
    private static void send(String uid, Bitmap picture) {
        Context context = LocketPatchesSettings.getAppContext();
        if (context == null || uid == null || picture == null) {
            return;
        }
        File file = null;
        try {
            File dir = new File(context.getCacheDir(), "hl_chat");
            if (!dir.isDirectory() && !dir.mkdirs()) {
                throw new IllegalStateException("no folder for the photo");
            }
            long now = System.currentTimeMillis();
            clearOld(dir, now);
            file = new File(dir, "chat_" + now + ".jpg");
            FileOutputStream out = new FileOutputStream(file);
            try {
                picture.compress(Bitmap.CompressFormat.JPEG, JPEG_QUALITY, out);
            } finally {
                out.close();
            }
            String request = request(file.getAbsolutePath(), picture.getWidth(), picture.getHeight(), uid);
            if (!LocketJsChannel.emit(QUEUE_CHANNEL, request, 0d)) {
                throw new IllegalStateException("Locket is not listening");
            }
        } catch (Throwable t) {
            LocketPatchesLogger.warn(TAG, "Photo not handed to Locket: " + t);
            if (file != null) {
                file.delete();
            }
            toast(LocketI18n.tr("Ảnh chưa gửi được, thử lại nhé.", "The photo was not sent, try again."));
            return;
        }
        queuedFor = uid;
        queuedAt = SystemClock.uptimeMillis();
        final int run = ++queueRun;
        LocketPatchesLogger.info(TAG, "Photo for the chat handed to Locket's upload queue: " + (file.length() / 1024)
                + " KB, " + picture.getWidth() + " px");
        String name = nameOf(uid);
        toast(name.isEmpty()
                ? LocketI18n.tr("Đang gửi ảnh vào đoạn chat\u2026", "Sending the photo into the chat\u2026")
                : LocketI18n.tr("Đang gửi ảnh cho " + name + "\u2026", "Sending the photo to " + name + "\u2026"));
        MAIN.postDelayed(new Runnable() {
            @Override
            public void run() {
                if (queuedFor != null && queueRun == run) {
                    queuedFor = null;
                    LocketPatchesLogger.warn(TAG, "No word from Locket's upload queue after " + (QUEUE_WAIT_MS / 1000L)
                            + " s");
                    toast(LocketI18n.tr("Locket chưa nhận ảnh, thử lại nhé.", "Locket did not take the photo, try again."));
                }
            }
        }, QUEUE_WAIT_MS);
        sync();
    }

    /** {@code locket:addToUploadQueue:<answer>}: what came of the hand-over. */
    static void onQueue(final String answer) {
        MAIN.post(new Runnable() {
            @Override
            public void run() {
                String text = answer == null ? "" : answer.trim();
                if (queuedFor == null) {
                    return;
                }
                long took = SystemClock.uptimeMillis() - queuedAt;
                queuedFor = null;
                queueRun++;
                String problem = problemOf(text);
                if (problem == null) {
                    LocketPatchesLogger.info(TAG, "Locket took the photo into its upload queue after " + took + " ms");
                    return;
                }
                LocketPatchesLogger.warn(TAG, "Locket did not take the photo after " + took + " ms: " + problem);
                toast(LocketI18n.tr("Ảnh chưa gửi được: ", "The photo was not sent: ")
                        + (problem.length() > 140 ? problem.substring(0, 140) + "\u2026" : problem));
            }
        });
    }

    /** {@code null} when the answer says the photo is in Locket's queue, otherwise why it is not. */
    static String problemOf(String answer) {
        if (QUEUE_TAKEN.equals(answer)) {
            return null;
        }
        if (answer == null || answer.isEmpty()) {
            return "Locket's upload queue cannot be reached";
        }
        if (QUEUE_NOBODY.equals(answer)) {
            return "nobody is signed in";
        }
        return answer.length() > 300 ? answer.substring(0, 300) + "..." : answer;
    }

    /**
     * What {@code addToUploadQueue} takes, as Locket's send button gives it: the photo as a captured image with its
     * size, the one friend, an empty caption and no group. The numbers for Locket's statistics say what is true
     * here: one friend, no flash, no caption.
     */
    static String request(String path, int width, int height, String uid) throws JSONException {
        return new JSONObject()
                .put("mediaToUpload", new JSONObject()
                        .put("uri", "file://" + path)
                        .put("type", MEDIA_TYPE)
                        .put("width", width)
                        .put("height", height))
                .put("recipients", new JSONArray().put(uid))
                .put("caption", "")
                .put("group_id", JSONObject.NULL)
                .put("analyticsData", new JSONObject()
                        .put("showPersonally", false)
                        .put("friendsCount", 1)
                        .put("totalFriendCount", 1)
                        .put("destination", "friends")
                        .put("group", JSONObject.NULL)
                        .put("sentToGroupOnly", false)
                        .put("flashOn", false)
                        .put("isMirrored", false)
                        .put("captionLinesCount", 0))
                .toString();
    }

    /** A picture from the library instead of the camera: the same square, the same way into the queue. */
    private static void pick(final String uid) {
        Activity activity = LocketPatchesEntry.getCurrentActivity();
        if (activity == null) {
            return;
        }
        Intent choose = new Intent(Intent.ACTION_GET_CONTENT);
        choose.setType("image/*");
        choose.addCategory(Intent.CATEGORY_OPENABLE);
        LocketResultActivity.launch(activity, choose, new LocketResultActivity.Callback() {
            @Override
            public void onResult(int resultCode, Intent data) {
                final Uri chosen = resultCode == Activity.RESULT_OK && data != null ? data.getData() : null;
                if (chosen == null) {
                    return;
                }
                MAIN.post(new Runnable() {
                    @Override
                    public void run() {
                        Bitmap square = null;
                        try {
                            square = squareOf(chosen);
                            if (square == null) {
                                toast(LocketI18n.tr("Không đọc được ảnh này.", "This picture could not be read."));
                                return;
                            }
                            send(uid, square);
                        } finally {
                            if (square != null) {
                                square.recycle();
                            }
                        }
                    }
                });
            }
        });
    }

    /** The middle square of a library picture, upright, at the size of the camera's photos; {@code null} if unreadable. */
    private static Bitmap squareOf(Uri picture) {
        Context context = LocketPatchesSettings.getAppContext();
        if (context == null) {
            return null;
        }
        try {
            Bitmap whole;
            if (android.os.Build.VERSION.SDK_INT >= 28) {
                // Reads the picture upright, whatever its EXIF says, and never larger than needed.
                whole = android.graphics.ImageDecoder.decodeBitmap(
                        android.graphics.ImageDecoder.createSource(context.getContentResolver(), picture),
                        new android.graphics.ImageDecoder.OnHeaderDecodedListener() {
                            @Override
                            public void onHeaderDecoded(android.graphics.ImageDecoder decoder,
                                    android.graphics.ImageDecoder.ImageInfo info,
                                    android.graphics.ImageDecoder.Source source) {
                                decoder.setAllocator(android.graphics.ImageDecoder.ALLOCATOR_SOFTWARE);
                                int shorter = Math.min(info.getSize().getWidth(), info.getSize().getHeight());
                                int sample = Math.max(1, shorter / LocketChatCamera.PICTURE_SIDE);
                                decoder.setTargetSampleSize(sample);
                            }
                        });
            } else {
                InputStream in = context.getContentResolver().openInputStream(picture);
                try {
                    whole = BitmapFactory.decodeStream(in);
                } finally {
                    if (in != null) {
                        in.close();
                    }
                }
            }
            if (whole == null) {
                return null;
            }
            Bitmap square = LocketChatCamera.square(whole, 0, false, LocketChatCamera.PICTURE_SIDE);
            if (square != whole) {
                whole.recycle();
            }
            return square;
        } catch (Throwable t) {
            LocketPatchesLogger.warn(TAG, "Library picture not read: " + t);
            return null;
        }
    }

    private static void clearOld(File dir, long now) {
        File[] files = dir.listFiles();
        if (files == null) {
            return;
        }
        for (File old : files) {
            if (now - old.lastModified() > KEEP_MS) {
                old.delete();
            }
        }
    }

    private static boolean ask() {
        return LocketJsChannel.emit(CHANNEL, "", 0d);
    }

    /** Asks again and again while a chat is open. */
    private static void tick() {
        if (ticking) {
            return;
        }
        ticking = true;
        MAIN.postDelayed(new Runnable() {
            @Override
            public void run() {
                ticking = false;
                if (!resumed || !on() || !inChat) {
                    return;
                }
                ask();
                tick();
            }
        }, THREAD_MS);
    }

    /** The button was pressed: Locket is asked who the chat is with, and the camera opens for that friend. */
    private static void pressed(Activity activity) {
        if (threadUid != null) {
            hideKeyboard(activity);
            openCamera(threadUid);
            return;
        }
        if (!ask()) {
            toast(LocketI18n.tr("Locket chưa sẵn sàng, thử lại sau giây lát.", "Locket is not ready yet, try again."));
            return;
        }
        pressedAt = SystemClock.uptimeMillis();
        hideKeyboard(activity);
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

    private static void hideKeyboard(Activity activity) {
        try {
            InputMethodManager keyboard = (InputMethodManager) activity.getSystemService(Context.INPUT_METHOD_SERVICE);
            View focus = activity.getCurrentFocus();
            if (keyboard != null && focus != null) {
                keyboard.hideSoftInputFromWindow(focus.getWindowToken(), 0);
            }
        } catch (RuntimeException e) {
            LocketPatchesLogger.debug(TAG, "Keyboard not hidden: " + e);
        }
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

    // ------------------------------------------------------------------------------------------------------------
    // The button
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
        boolean wanted = on() && threadUid != null;
        View button = root.findViewWithTag(TAG_BUTTON);
        if (wanted && button == null) {
            addButton(activity, root);
        } else if (!wanted && button != null) {
            root.removeView(button);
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
        button.setContentDescription(LocketI18n.tr("Chụp ảnh gửi vào đoạn chat này", "Take a photo for this chat"));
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
                    pressed(activity);
                } catch (RuntimeException e) {
                    LocketPatchesLogger.warn(TAG, "Press not handled: " + e);
                }
            }
        });
        MAIN.post(place);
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
