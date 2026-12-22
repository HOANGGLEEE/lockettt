// extensions/locket/src/main/java/app/zaxor/extension/locket/LocketLinkPlayer.java
// Java / Android API 26+ / Plays the TikTok behind a link caption in a small card on the photo

package app.zaxor.extension.locket;

import android.app.Activity;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Outline;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Handler;
import android.os.Looper;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewOutlineProvider;
import android.view.ViewTreeObserver;
import android.webkit.WebResourceRequest;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;

import org.json.JSONObject;
import org.json.JSONTokener;

import java.net.HttpURLConnection;
import java.net.URL;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Locket shows a link caption as underlined text that opens the address. The iPhone app shows a TikTok link as a
 * small card on the photo that plays the video with its sound; this class does the same here.
 *
 * <p>The JavaScript side ({@code LinkPlayerRewriter}) reports every link caption with its address and whether its
 * photo is the one being looked at: {@code "1" + url} and {@code "0" + url}. For a TikTok address this class
 * finds the post behind it, waits until the photo is on screen, and puts a card with TikTok's own embedded player
 * (<a href="https://developers.tiktok.com/doc/embed-player">Embed Player</a>) on its top left corner, with the
 * post's text and its author's name under it; both are read from the player, TikTok's oEmbed service left them
 * out when this was written (2026-12-22). The card goes away when the photo is no longer the current one, when
 * its caption leaves the screen and when Locket is left.
 *
 * <p>Only {@code tiktok.com} is ever loaded, and nothing is loaded for a caption whose photo is not on screen as a
 * large picture: the same captions also sit on the small pictures inside a chat, where a player would be a
 * surprise.
 */
public final class LocketLinkPlayer {

    /** Bridge tag of the reports from the JavaScript side. */
    static final String TAG = "captionLink";

    private static final String LOG = "LinkPlayer";
    private static final Pattern POST_ID = Pattern.compile("/(?:video|photo|player/v1)/(\\d{6,25})(?:[/?#]|$)");
    private static final int MAX_REDIRECTS = 5;
    private static final int TIMEOUT_MS = 8000;
    private static final int CACHE_SIZE = 64;

    /** The photo is square and nearly as wide as the screen. */
    static final float MIN_PHOTO_WIDTH = 0.72f;
    static final float MIN_PHOTO_RATIO = 0.8f;
    static final float MAX_PHOTO_RATIO = 1.3f;
    /** A photo that is still sliding in counts once this much of it shows. */
    static final float MIN_PHOTO_SHOWN = 0.9f;

    private static final long LOOK_EVERY_MS = 120L;
    private static final int LOOK_TIMES = 20;
    private static final int LOOK_TIMES_WITH_PHOTO = 150;
    private static final int CARD_WIDTH_DP = 62;
    private static final int CARD_HEIGHT_DP = 84;
    private static final int CARD_INSET_DP = 10;
    private static final int PAGE_WIDTH_PX = 320;
    private static final int TITLE_LENGTH = 80;
    private static final long ASK_EVERY_MS = 1000L;
    private static final int ASK_TIMES = 15;

    private static final Handler MAIN = new Handler(Looper.getMainLooper());
    private static final ExecutorService NETWORK = Executors.newSingleThreadExecutor(r -> {
        Thread thread = new Thread(r, "locket-link-player");
        thread.setDaemon(true);
        return thread;
    });
    /** Address of a link -> id of the TikTok post behind it; only touched on the main thread. */
    private static final Map<String, String> POSTS = new LinkedHashMap<String, String>(16, 0.75f, true) {
        @Override
        protected boolean removeEldestEntry(Map.Entry<String, String> eldest) {
            return size() > CACHE_SIZE;
        }
    };

    // Everything below is only touched on the main thread.
    private static String wanted;
    private static int turn;
    private static boolean muted;
    private static boolean paused;
    private static Card card;

    private LocketLinkPlayer() {
    }

    /** One report from the JavaScript side. */
    static final class Report {
        final boolean current;
        final String url;

        Report(boolean current, String url) {
            this.current = current;
            this.url = url;
        }
    }

    // ---------------------------------------------------------------------------------------------------------
    // Reading reports and addresses (no Android needed)
    // ---------------------------------------------------------------------------------------------------------

    /** {@code "1https://..."} or {@code "0https://..."}; {@code null} for anything else. */
    static Report parse(String payload) {
        if (payload == null || payload.length() < 2) {
            return null;
        }
        char flag = payload.charAt(0);
        if (flag != '0' && flag != '1') {
            return null;
        }
        String url = payload.substring(1).trim();
        if (url.isEmpty() || "null".equals(url) || "undefined".equals(url)) {
            return null;
        }
        return new Report(flag == '1', url);
    }

    /** True for {@code http(s)://tiktok.com/...} and its subdomains ({@code www.}, {@code vt.}, {@code vm.}). */
    static boolean isTikTok(String url) {
        if (url == null) {
            return false;
        }
        String lower = url.toLowerCase(Locale.ROOT);
        int start;
        if (lower.startsWith("https://")) {
            start = 8;
        } else if (lower.startsWith("http://")) {
            start = 7;
        } else {
            return false;
        }
        int end = lower.length();
        for (int i = start; i < lower.length(); i++) {
            char c = lower.charAt(i);
            if (c == '/' || c == '?' || c == '#') {
                end = i;
                break;
            }
        }
        String host = lower.substring(start, end);
        // No user names, ports or anything else that makes a host look like another one.
        if (host.isEmpty() || host.indexOf('@') >= 0 || host.indexOf(':') >= 0 || host.indexOf('\\') >= 0) {
            return false;
        }
        return host.equals("tiktok.com") || host.endsWith(".tiktok.com");
    }

    /** The id of the post in a full TikTok address, {@code null} for a short link. */
    static String postIdOf(String url) {
        if (url == null) {
            return null;
        }
        Matcher matcher = POST_ID.matcher(url);
        return matcher.find() ? matcher.group(1) : null;
    }

    /** Always asks over https: Android refuses plain http, and TikTok answers both. */
    static String secure(String url) {
        return url != null && url.regionMatches(true, 0, "http://", 0, 7) ? "https://" + url.substring(7) : url;
    }

    /**
     * The embedded player without any of its buttons: only the picture and the sound. The description stays on
     * because that puts the post's text into the page, where {@link #page} reads it.
     */
    static String playerUrl(String id) {
        return "https://www.tiktok.com/player/v1/" + id
                + "?autoplay=1&loop=1&controls=0&progress_bar=0&play_button=0&volume_control=0"
                + "&fullscreen_button=0&timestamp=0&music_info=0&description=1&rel=0&native_context_menu=0"
                + "&closed_caption=0";
    }

    /**
     * The page around the player. The player takes its orders as messages ({@code play}, {@code mute},
     * {@code unMute}) and reports back the same way; {@code window.__s} keeps what it reported. The player comes
     * from the same site as this page, so the page can also read the post's text and the author's name in it.
     */
    static String page(String id, boolean withSound) {
        return "<!doctype html><html><head><meta name=\"viewport\" content=\"width=" + PAGE_WIDTH_PX + "\">"
                + "<style>html,body{margin:0;height:100%;background:#000;overflow:hidden}"
                + "iframe{position:absolute;left:0;top:0;width:100%;height:100%;border:0}</style></head><body>"
                + "<iframe id=\"p\" src=\"" + playerUrl(id) + "\" allow=\"autoplay; encrypted-media\"></iframe>"
                + "<script>"
                + "var s={ready:false,state:-1,muted:null,error:null,title:'',author:'',sound:" + withSound + "};"
                + "window.__s=s;"
                + "var f=document.getElementById('p');"
                + "function send(t,v){try{f.contentWindow.postMessage({type:t,value:v,'x-tiktok-player':true},'*');}"
                + "catch(e){s.error=String(e);}}"
                + "function sound(on){s.sound=on;send(on?'unMute':'mute');}"
                + "function start(){send(s.sound?'unMute':'mute');send('play');}"
                + "window.addEventListener('message',function(e){var d=e.data;"
                + "if(!d||!d['x-tiktok-player'])return;"
                + "if(d.type==='onPlayerReady'){s.ready=true;start();}"
                + "else if(d.type==='onStateChange'){s.state=d.value;}"
                + "else if(d.type==='onMute'){s.muted=d.value;}"
                + "else if(d.type==='onPlayerError'||d.type==='onError'){s.error=d.value;}});"
                + "function text(d,q){var e=d.querySelector(q);return e&&e.textContent?e.textContent:'';}"
                + "function names(){try{var d=f.contentDocument;if(!d)return;"
                + "s.title=text(d,'.desc')||s.title;s.author=text(d,'.nickname')||s.author;}catch(e){}}"
                + "setTimeout(start,1500);setTimeout(start,4000);setInterval(names,700);"
                + "</script></body></html>";
    }

    /**
     * Title and author out of what {@code JSON.stringify(window.__s)} gave back through
     * {@code evaluateJavascript} (a JSON text inside a JSON string); empty strings when there are none yet.
     */
    static String[] names(String evaluated) {
        String[] out = {"", ""};
        if (evaluated == null) {
            return out;
        }
        try {
            Object text = new JSONTokener(evaluated).nextValue();
            if (text instanceof String) {
                JSONObject state = new JSONObject((String) text);
                out[0] = tidy(state.optString("title", ""));
                out[1] = tidy(state.optString("author", ""));
            }
        } catch (Exception e) {
            // Not the state yet: the page is still loading.
        }
        return out;
    }

    /** One line without the hashtags at the end: "Song name | artist #fyp #lyrics" becomes "Song name | artist". */
    static String tidy(String text) {
        String line = text == null ? "" : text.replaceAll("\\s+", " ").trim();
        int tags = line.indexOf(" #");
        if (tags > 0) {
            line = line.substring(0, tags).trim();
        }
        return line.length() <= TITLE_LENGTH ? line : line.substring(0, TITLE_LENGTH).trim() + "\u2026";
    }

    /**
     * True when a view of this size, of which this much shows, is the photo being looked at: about square,
     * nearly as wide as the screen, and (almost) completely on screen.
     */
    static boolean looksLikePhoto(int width, int height, int shownWidth, int shownHeight, int screenWidth) {
        if (width <= 0 || height <= 0 || screenWidth <= 0) {
            return false;
        }
        float ratio = height / (float) width;
        return width >= screenWidth * MIN_PHOTO_WIDTH
                && ratio >= MIN_PHOTO_RATIO && ratio <= MAX_PHOTO_RATIO
                && shownWidth >= width * MIN_PHOTO_SHOWN && shownHeight >= height * MIN_PHOTO_SHOWN;
    }

    // ---------------------------------------------------------------------------------------------------------
    // Reports from JavaScript and from the activity
    // ---------------------------------------------------------------------------------------------------------

    /** Called for every {@code locket:captionLink:} message, on any thread. */
    static void onReport(String payload) {
        Report report = parse(payload);
        if (report == null) {
            return;
        }
        MAIN.post(() -> {
            try {
                handle(report);
            } catch (RuntimeException e) {
                LocketPatchesLogger.warn(LOG, "Report not handled: " + e);
            }
        });
    }

    private static void handle(Report report) {
        if (!report.current) {
            if (report.url.equals(wanted)) {
                stop("its photo is no longer the current one");
            }
            return;
        }
        if (report.url.equals(wanted)) {
            return;
        }
        if (wanted != null) {
            stop("another link caption took over");
        }
        if (!isTikTok(report.url) || !LocketPatchesSettings.isActive(LocketPatchFeature.LINK_PLAYER)) {
            return;
        }
        wanted = report.url;
        final int mine = ++turn;
        LocketPatchesLogger.info(LOG, "A photo with a TikTok link is the current one");
        if (POSTS.get(report.url) == null) {
            final String url = report.url;
            final String agent = userAgent();
            NETWORK.execute(() -> {
                String found = null;
                try {
                    found = lookUp(url, agent);
                } catch (Exception e) {
                    LocketPatchesLogger.warn(LOG, "Post not found: " + e);
                }
                final String post = found;
                MAIN.post(() -> {
                    if (post != null) {
                        POSTS.put(url, post);
                    }
                    if (mine == turn && post == null) {
                        stop("TikTok did not say which post the link is");
                    }
                });
            });
        }
        look(mine, 0);
    }

    /**
     * Waits for the photo and for the post, then shows the card. The photo has to be there soon (it is only
     * sliding in); the post may take as long as the network needs while the photo stays.
     */
    private static void look(int mine, int tries) {
        if (mine != turn || wanted == null) {
            return;
        }
        Activity activity = LocketPatchesEntry.getCurrentActivity();
        String post = POSTS.get(wanted);
        View photo = activity == null || paused ? null : findPhoto(activity);
        if (photo != null && post != null) {
            show(activity, photo, post);
            return;
        }
        if (tries >= (photo == null ? LOOK_TIMES : LOOK_TIMES_WITH_PHOTO)) {
            stop(photo == null ? "no large photo on screen" : "the post took too long");
            return;
        }
        MAIN.postDelayed(() -> look(mine, tries + 1), LOOK_EVERY_MS);
    }

    /**
     * Leaving Locket takes the card away for good: a page that is only told to pause went on playing in the
     * background (seen on the emulator, 2026-12-22). What was playing is remembered for the way back.
     */
    static void onActivityPaused() {
        paused = true;
        if (card != null) {
            card.remove();
            card = null;
        }
    }

    static void onActivityResumed() {
        paused = false;
        if (wanted != null && card == null) {
            look(++turn, 0);
        }
    }

    static void onActivityDestroyed(Activity activity) {
        if (card != null && card.activity == activity) {
            stop("the screen was closed");
        }
    }

    private static void stop(String why) {
        if (wanted != null) {
            LocketPatchesLogger.info(LOG, "Stopped: " + why);
        }
        wanted = null;
        turn++;
        if (card != null) {
            card.remove();
            card = null;
        }
    }

    private static void show(Activity activity, View photo, String post) {
        if (card != null) {
            card.remove();
            card = null;
        }
        try {
            card = new Card(activity, photo, post);
            LocketPatchesLogger.info(LOG, "Card shown on a photo of " + photo.getWidth() + "x" + photo.getHeight());
        } catch (RuntimeException e) {
            // No WebView on the phone, or it is being updated.
            LocketPatchesLogger.warn(LOG, "Card not shown: " + e);
            stop("the card could not be made");
        }
    }

    // ---------------------------------------------------------------------------------------------------------
    // Finding the post behind a link
    // ---------------------------------------------------------------------------------------------------------

    /** Follows a short link to the full address of the post, never leaving TikTok; {@code null} if there is none. */
    private static String lookUp(String url, String agent) throws Exception {
        String current = secure(url);
        String id = postIdOf(current);
        for (int hop = 0; id == null && hop < MAX_REDIRECTS; hop++) {
            if (!isTikTok(current)) {
                return null;
            }
            HttpURLConnection connection = open(current, agent);
            String next;
            try {
                int code = connection.getResponseCode();
                next = code >= 300 && code < 400 ? connection.getHeaderField("Location") : null;
            } finally {
                connection.disconnect();
            }
            if (next == null) {
                return null;
            }
            current = secure(new URL(new URL(current), next).toString());
            id = postIdOf(current);
        }
        return id != null && isTikTok(current) ? id : null;
    }

    private static HttpURLConnection open(String url, String agent) throws Exception {
        HttpURLConnection connection = (HttpURLConnection) new URL(url).openConnection();
        connection.setInstanceFollowRedirects(false);
        connection.setConnectTimeout(TIMEOUT_MS);
        connection.setReadTimeout(TIMEOUT_MS);
        if (agent != null && !agent.isEmpty()) {
            connection.setRequestProperty("User-Agent", agent);
        }
        return connection;
    }

    private static String userAgent() {
        try {
            Context context = LocketPatchesSettings.getAppContext();
            return context == null ? null : WebSettings.getDefaultUserAgent(context);
        } catch (RuntimeException e) {
            return null;
        }
    }

    // ---------------------------------------------------------------------------------------------------------
    // Finding the photo
    // ---------------------------------------------------------------------------------------------------------

    /** The smallest view on screen that {@link #looksLikePhoto}, or {@code null}. */
    private static View findPhoto(Activity activity) {
        View root = activity.findViewById(android.R.id.content);
        if (root == null || root.getWidth() <= 0) {
            return null;
        }
        return findPhoto(root, root.getWidth(), new Rect(), null);
    }

    private static View findPhoto(View view, int screenWidth, Rect shown, View best) {
        if (view.getVisibility() != View.VISIBLE || view.getAlpha() <= 0.01f) {
            return best;
        }
        if (view.getWidth() >= screenWidth * MIN_PHOTO_WIDTH && view.getGlobalVisibleRect(shown)
                && looksLikePhoto(view.getWidth(), view.getHeight(), shown.width(), shown.height(), screenWidth)
                && (best == null || area(view) <= area(best))) {
            best = view;
        }
        if (view instanceof ViewGroup && !(view instanceof WebView)) {
            ViewGroup group = (ViewGroup) view;
            for (int i = 0; i < group.getChildCount(); i++) {
                best = findPhoto(group.getChildAt(i), screenWidth, shown, best);
            }
        }
        return best;
    }

    private static long area(View view) {
        return (long) view.getWidth() * view.getHeight();
    }

    // ---------------------------------------------------------------------------------------------------------
    // The card
    // ---------------------------------------------------------------------------------------------------------

    /** The small player with the title under it; follows the photo it sits on. */
    private static final class Card implements ViewTreeObserver.OnPreDrawListener {
        final Activity activity;
        private final ViewGroup root;
        private final View photo;
        private final LinearLayout box;
        private final WebView web;
        private final Speaker speaker;
        private final TextView title;
        private final TextView author;
        private final int[] at = new int[2];
        private final int[] rootAt = new int[2];
        private final int inset;
        private boolean removed;

        Card(Activity activity, View photo, String post) {
            this.activity = activity;
            this.photo = photo;
            this.root = activity.findViewById(android.R.id.content);
            this.inset = dp(activity, CARD_INSET_DP);

            box = new LinearLayout(activity);
            box.setOrientation(LinearLayout.VERTICAL);

            FrameLayout frame = new FrameLayout(activity);
            final float radius = dp(activity, 10);
            frame.setOutlineProvider(new ViewOutlineProvider() {
                @Override
                public void getOutline(View view, Outline outline) {
                    outline.setRoundRect(0, 0, view.getWidth(), view.getHeight(), radius);
                }
            });
            frame.setClipToOutline(true);
            frame.setBackgroundColor(Color.BLACK);
            frame.setElevation(dp(activity, 4));

            web = new WebView(activity);
            web.setBackgroundColor(Color.BLACK);
            web.setVerticalScrollBarEnabled(false);
            web.setHorizontalScrollBarEnabled(false);
            WebSettings settings = web.getSettings();
            settings.setJavaScriptEnabled(true);
            settings.setDomStorageEnabled(true);
            settings.setMediaPlaybackRequiresUserGesture(false);
            settings.setUseWideViewPort(true);
            settings.setLoadWithOverviewMode(true);
            settings.setAllowFileAccess(false);
            settings.setAllowContentAccess(false);
            settings.setSupportMultipleWindows(false);
            web.setWebViewClient(new WebViewClient() {
                @Override
                public boolean shouldOverrideUrlLoading(WebView view, WebResourceRequest request) {
                    // The card never leaves TikTok and never opens another app.
                    return request == null || request.getUrl() == null || !isTikTok(request.getUrl().toString());
                }
            });
            frame.addView(web, new FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

            View border = new View(activity);
            GradientDrawable line = new GradientDrawable();
            line.setColor(Color.TRANSPARENT);
            line.setCornerRadius(radius);
            line.setStroke(Math.max(1, dp(activity, 1)), 0xCCFFFFFF);
            border.setBackground(line);
            frame.addView(border, new FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

            speaker = new Speaker(activity);
            FrameLayout.LayoutParams speakerAt = new FrameLayout.LayoutParams(dp(activity, 20), dp(activity, 20));
            speakerAt.leftMargin = dp(activity, 4);
            speakerAt.topMargin = dp(activity, 4);
            frame.addView(speaker, speakerAt);
            speaker.show(muted);

            // Touches go to this view, not to the page: one tap switches the sound.
            View touch = new View(activity);
            touch.setContentDescription(LocketI18n.tr("Bật hoặc tắt tiếng", "Sound on or off"));
            touch.setOnClickListener(v -> {
                muted = !muted;
                speaker.show(muted);
                run("sound(" + !muted + ")");
                MAIN.postDelayed(this::logState, 1200L);
            });
            frame.addView(touch, new FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

            box.addView(frame, new LinearLayout.LayoutParams(
                    dp(activity, CARD_WIDTH_DP), dp(activity, CARD_HEIGHT_DP)));
            title = label(activity, 11, true, 2);
            author = label(activity, 10, false, 1);
            box.addView(title);
            box.addView(author);

            FrameLayout.LayoutParams where = new FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            where.gravity = Gravity.TOP | Gravity.LEFT;
            root.addView(box, where);
            place();
            root.getViewTreeObserver().addOnPreDrawListener(this);

            web.loadDataWithBaseURL("https://www.tiktok.com/", page(post, !muted), "text/html", "utf-8", null);
            ask(0);
            MAIN.postDelayed(this::logState, 3000L);
            MAIN.postDelayed(this::logState, 8000L);
        }

        /** What the player reported so far, for reading the log from a phone. */
        private void logState() {
            if (!removed) {
                web.evaluateJavascript("JSON.stringify(window.__s||null)",
                        value -> LocketPatchesLogger.info(LOG, "Player says " + value));
            }
        }

        /** Asks the page for the post's text and author until it has them, and writes them under the card. */
        private void ask(int times) {
            if (removed || times >= ASK_TIMES) {
                return;
            }
            MAIN.postDelayed(() -> {
                if (removed) {
                    return;
                }
                web.evaluateJavascript("JSON.stringify(window.__s||null)", value -> {
                    if (removed) {
                        return;
                    }
                    String[] found = names(value);
                    write(title, found[0]);
                    write(author, found[1]);
                    if (found[0].isEmpty() || found[1].isEmpty()) {
                        ask(times + 1);
                    }
                });
            }, ASK_EVERY_MS);
        }

        private static void write(TextView view, String text) {
            if (!text.isEmpty() && !text.contentEquals(view.getText())) {
                view.setText(text);
                view.setVisibility(View.VISIBLE);
            }
        }

        private static TextView label(Context context, int sp, boolean bold, int lines) {
            TextView view = new TextView(context);
            view.setVisibility(View.GONE);
            view.setTextSize(TypedValue.COMPLEX_UNIT_SP, sp);
            view.setTextColor(Color.WHITE);
            view.setTypeface(Typeface.DEFAULT, bold ? Typeface.BOLD : Typeface.NORMAL);
            view.setShadowLayer(dp(context, 3), 0, dp(context, 1), 0xCC000000);
            view.setMaxLines(lines);
            view.setEllipsize(TextUtils.TruncateAt.END);
            view.setMaxWidth(dp(context, 124));
            LinearLayout.LayoutParams at = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            at.topMargin = dp(context, bold ? 4 : 0);
            view.setLayoutParams(at);
            return view;
        }

        /** Keeps the card on the top left corner of the photo while the photo moves. */
        private void place() {
            photo.getLocationInWindow(at);
            root.getLocationInWindow(rootAt);
            box.setTranslationX(at[0] - rootAt[0] + inset);
            box.setTranslationY(at[1] - rootAt[1] + inset);
        }

        @Override
        public boolean onPreDraw() {
            if (removed) {
                return true;
            }
            if (!photo.isAttachedToWindow() || !photo.isShown()) {
                // The caption's own report normally comes first; this is for screens that go without one.
                MAIN.post(() -> {
                    if (card == Card.this) {
                        stop("its photo left the screen");
                    }
                });
                return true;
            }
            place();
            return true;
        }

        private void run(String script) {
            if (!removed) {
                web.evaluateJavascript(script, null);
            }
        }

        void remove() {
            if (removed) {
                return;
            }
            removed = true;
            try {
                root.getViewTreeObserver().removeOnPreDrawListener(this);
                root.removeView(box);
                web.stopLoading();
                web.loadUrl("about:blank");
                web.destroy();
            } catch (RuntimeException e) {
                LocketPatchesLogger.debug(LOG, "Card not removed cleanly: " + e);
            }
        }
    }

    /** A white loudspeaker on a dark dot, with waves while the sound is on and a cross while it is off. */
    private static final class Speaker extends View {
        private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint line = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint dot = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Path body = new Path();
        private final RectF arc = new RectF();
        private boolean off;

        Speaker(Context context) {
            super(context);
            fill.setColor(Color.WHITE);
            line.setColor(Color.WHITE);
            line.setStyle(Paint.Style.STROKE);
            line.setStrokeCap(Paint.Cap.ROUND);
            dot.setColor(0x99000000);
        }

        void show(boolean muted) {
            off = muted;
            invalidate();
        }

        @Override
        protected void onDraw(Canvas canvas) {
            float w = getWidth();
            float h = getHeight();
            float u = Math.min(w, h) / 20f; // the drawing is laid out on a 20 x 20 grid
            canvas.drawCircle(w / 2f, h / 2f, Math.min(w, h) / 2f, dot);
            body.reset();
            body.moveTo(4.5f * u, 8f * u);
            body.lineTo(7f * u, 8f * u);
            body.lineTo(10.5f * u, 5f * u);
            body.lineTo(10.5f * u, 15f * u);
            body.lineTo(7f * u, 12f * u);
            body.lineTo(4.5f * u, 12f * u);
            body.close();
            canvas.drawPath(body, fill);
            line.setStrokeWidth(1.3f * u);
            if (off) {
                canvas.drawLine(12.5f * u, 8f * u, 16f * u, 12f * u, line);
                canvas.drawLine(16f * u, 8f * u, 12.5f * u, 12f * u, line);
            } else {
                arc.set(8.5f * u, 7f * u, 13.5f * u, 13f * u);
                canvas.drawArc(arc, -55f, 110f, false, line);
                arc.set(7f * u, 4.5f * u, 16.5f * u, 15.5f * u);
                canvas.drawArc(arc, -50f, 100f, false, line);
            }
        }
    }

    private static int dp(Context context, int value) {
        return Math.round(value * context.getResources().getDisplayMetrics().density);
    }
}
