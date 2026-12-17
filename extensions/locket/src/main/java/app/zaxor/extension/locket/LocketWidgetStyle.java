// extensions/locket/src/main/java/app/zaxor/extension/locket/LocketWidgetStyle.java
// Java / Android API 26+ / Clock, weather, corners, night dimming, friend border and own frame for the home widget

package app.zaxor.extension.locket;

import android.app.AlarmManager;
import android.app.PendingIntent;
import android.appwidget.AppWidgetManager;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.res.Configuration;
import android.content.res.Resources;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.os.Build;
import android.os.Bundle;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.RemoteViews;

import org.json.JSONException;
import org.json.JSONObject;

import java.util.Calendar;

/**
 * Puts Locket's widget into the layout {@code zaxor_widget}, which the patch adds to the app. The launcher draws the
 * border and the corners itself and runs the clock, so none of them waits for the next widget update and none of
 * them costs a picture.
 */
@SuppressWarnings("unused")
public final class LocketWidgetStyle {

    static final String NIGHT_OFF = "off";
    static final String NIGHT_HOURS = "hours";
    static final String NIGHT_DARK_MODE = "dark";

    private static final String TAG = "WidgetStyle";
    private static final int ALARM_REQUEST = 43_210;
    /** How far a frame without see-through parts looks out around the photo. */
    private static final float MAT_DP = 13f;
    /** Locket cuts the corners of the photo itself, always with this radius. */
    private static final float LOCKET_CORNER_DP = 24f;

    private LocketWidgetStyle() {
    }

    static boolean isActive() {
        return !LocketPatchesSettings.isPaused()
                && LocketPatchesSettings.isApplied(LocketPatchFeature.WIDGET_STYLE)
                && LocketPatchesSettings.isActive(LocketPatchFeature.WIDGET_STYLE);
    }

    static boolean isWeatherOn() {
        return isActive() && LocketPatchesSettings.getOptionBoolean(LocketPatchOption.WIDGET_WEATHER);
    }

    /**
     * Hooked right before {@code AppWidgetManager.updateAppWidget(int, RemoteViews)}. Returns what is shown instead of
     * {@code widget}, or {@code widget} itself when nothing is switched on or something goes wrong.
     */
    public static RemoteViews wrap(Context context, RemoteViews widget, int widgetId) {
        if (context == null || widget == null) {
            return widget;
        }
        try {
            LocketPatchesSettings.init(context);
            if (!isActive()) {
                return widget;
            }
            // A pinned photo of the VIP widget is not from the friend who sent last.
            String friend = LocketVipWidgetEngine.isActive() ? "" : currentFriend(context);
            Bundle size = AppWidgetManager.getInstance(context).getAppWidgetOptions(widgetId);
            RemoteViews styled = build(context, widget, friend,
                    size.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH),
                    size.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT));
            if (styled == null) {
                return widget;
            }
            planNextChange(context);
            if (isWeatherOn()) {
                LocketWidgetWeather.refreshIfOld(context);
            }
            return styled;
        } catch (Throwable t) {
            LocketPatchesLogger.warn(TAG, "Widget left as it is: " + t);
            return widget;
        }
    }

    /**
     * The widget in its frame, or {@code null} when the layout is not in this app. Locket's photo is a square in the
     * middle of the widget, so everything here gets the same square. Any thread.
     */
    static RemoteViews build(Context context, RemoteViews widget, String friend, int widthDp, int heightDp) {
        Resources res = context.getResources();
        String pkg = context.getPackageName();
        int layout = res.getIdentifier("zaxor_widget", "layout", pkg);
        int slot = id(res, pkg, "slot");
        if (layout == 0 || slot == 0) {
            LocketPatchesLogger.warn(TAG, "The widget layout is missing from this build");
            return null;
        }
        RemoteViews out = new RemoteViews(pkg, layout);
        // The launcher updates the views it has, so the previous photo must leave first.
        out.removeAllViews(slot);
        out.addView(slot, widget);

        int aside = px(res, spareDp(widthDp, heightDp));
        int above = px(res, spareDp(heightDp, widthDp));
        // Launchers cut round corners into the view with this id. Locket's own widget has it too, and with two of them
        // the launcher takes the whole widget instead of Locket's part, which would cost the border.
        out.setViewPadding(android.R.id.background, aside, above, aside, above);

        int border = id(res, pkg, "border");
        int inset = 0;
        LocketWidgetFrames.Frame frame = LocketWidgetFrames.current(context);
        int frameView = id(res, pkg, "frame");
        int matView = id(res, pkg, "mat");
        boolean mat = frame != null && !frame.seeThrough;
        out.setViewVisibility(frameView, frame != null && frame.seeThrough ? View.VISIBLE : View.GONE);
        out.setViewVisibility(matView, mat ? View.VISIBLE : View.GONE);
        if (frame != null) {
            out.setImageViewBitmap(frame.seeThrough ? frameView : matView, frame.picture);
        }
        Integer color = LocketPatchesSettings.getOptionBoolean(LocketPatchOption.WIDGET_FRIEND_BORDER)
                ? LocketWidgetFriends.colorOf(context, friend) : null;
        if (mat) {
            inset = px(res, MAT_DP);
            out.setInt(border, "setBackgroundColor", Color.TRANSPARENT);
        } else if (color != null) {
            inset = px(res, LocketPatchesSettings.getOptionInt(LocketPatchOption.WIDGET_BORDER_DP));
            out.setInt(border, "setBackgroundColor", color);
        } else {
            out.setInt(border, "setBackgroundColor", Color.TRANSPARENT);
        }
        out.setViewPadding(border, inset, inset, inset, inset);

        if (Build.VERSION.SDK_INT >= 31) {
            float corner = cornerPx(res, LocketPatchesSettings.getOptionInt(LocketPatchOption.WIDGET_CORNER_DP));
            out.setViewOutlinePreferredRadius(id(res, pkg, "root"), corner, TypedValue.COMPLEX_UNIT_PX);
            float inner = Math.max(0f, corner - inset);
            out.setViewOutlinePreferredRadius(id(res, pkg, "photo"), inner, TypedValue.COMPLEX_UNIT_PX);
            fillWithPhoto(res, pkg, widget, bleed(inner, px(res, LOCKET_CORNER_DP)));
        }
        dim(context, out, id(res, pkg, "dim"));
        hud(out, res, pkg, isNarrow(widthDp, heightDp));
        return out;
    }

    // ----------------------------------------------------------------------------------------------- the parts

    /** Stretches Locket's photo over the whole square, and {@code over} pixels further on every side. */
    private static void fillWithPhoto(Resources res, String pkg, RemoteViews widget, float over) {
        int image = res.getIdentifier("locket_image_view", "id", pkg);
        if (image == 0 || Build.VERSION.SDK_INT < 31) {
            return;
        }
        widget.setViewLayoutWidth(image, ViewGroup.LayoutParams.MATCH_PARENT, TypedValue.COMPLEX_UNIT_PX);
        widget.setViewLayoutHeight(image, ViewGroup.LayoutParams.MATCH_PARENT, TypedValue.COMPLEX_UNIT_PX);
        for (int side : new int[]{RemoteViews.MARGIN_LEFT, RemoteViews.MARGIN_TOP, RemoteViews.MARGIN_RIGHT,
                RemoteViews.MARGIN_BOTTOM}) {
            widget.setViewLayoutMargin(image, side, -over, TypedValue.COMPLEX_UNIT_PX);
        }
    }

    private static void hud(RemoteViews out, Resources res, String pkg, boolean narrow) {
        boolean clock = LocketPatchesSettings.getOptionBoolean(LocketPatchOption.WIDGET_CLOCK);
        LocketWidgetWeather.Sky sky = LocketPatchesSettings.getOptionBoolean(LocketPatchOption.WIDGET_WEATHER)
                ? LocketWidgetWeather.latest() : null;
        // A small widget has no room for both.
        boolean date = LocketPatchesSettings.getOptionBoolean(LocketPatchOption.WIDGET_DATE) && (sky == null || !narrow);
        int hud = id(res, pkg, "hud");
        out.setViewVisibility(hud, clock || date || sky != null ? View.VISIBLE : View.GONE);
        out.setInt(hud, "setGravity", gravity(LocketPatchesSettings.getOptionString(LocketPatchOption.WIDGET_CLOCK_PLACE)));
        out.setViewVisibility(id(res, pkg, "clock"), clock ? View.VISIBLE : View.GONE);
        out.setViewVisibility(id(res, pkg, "line"), date || sky != null ? View.VISIBLE : View.GONE);
        out.setViewVisibility(id(res, pkg, "date"), date ? View.VISIBLE : View.GONE);
        int icon = sky != null ? res.getIdentifier(sky.icon(), "drawable", pkg) : 0;
        out.setViewVisibility(id(res, pkg, "sky"), icon != 0 ? View.VISIBLE : View.GONE);
        out.setViewVisibility(id(res, pkg, "degrees"), sky != null ? View.VISIBLE : View.GONE);
        if (sky != null) {
            out.setTextViewText(id(res, pkg, "degrees"), sky.degrees() + "°");
        }
        if (icon != 0) {
            out.setImageViewResource(id(res, pkg, "sky"), icon);
            out.setInt(id(res, pkg, "sky"), "setColorFilter", Color.WHITE);
        }
    }

    private static void dim(Context context, RemoteViews out, int view) {
        String mode = LocketPatchesSettings.getOptionString(LocketPatchOption.WIDGET_NIGHT);
        int black = dimColor(LocketPatchesSettings.getOptionInt(LocketPatchOption.WIDGET_NIGHT_LEVEL));
        if (NIGHT_HOURS.equals(mode)) {
            boolean night = isNight(Calendar.getInstance().get(Calendar.HOUR_OF_DAY),
                    LocketPatchesSettings.getOptionInt(LocketPatchOption.WIDGET_NIGHT_FROM),
                    LocketPatchesSettings.getOptionInt(LocketPatchOption.WIDGET_NIGHT_TO));
            out.setViewVisibility(view, night ? View.VISIBLE : View.GONE);
            out.setInt(view, "setBackgroundColor", night ? black : Color.TRANSPARENT);
        } else if (NIGHT_DARK_MODE.equals(mode)) {
            out.setViewVisibility(view, View.VISIBLE);
            if (Build.VERSION.SDK_INT >= 31) {
                // The launcher changes between the two by itself.
                out.setColorInt(view, "setBackgroundColor", Color.TRANSPARENT, black);
            } else {
                boolean dark = (context.getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK)
                        == Configuration.UI_MODE_NIGHT_YES;
                out.setInt(view, "setBackgroundColor", dark ? black : Color.TRANSPARENT);
            }
        } else {
            out.setViewVisibility(view, View.GONE);
        }
    }

    /** Redraws the widget when the night begins and when it ends. Nobody is woken up for it. */
    private static void planNextChange(Context context) {
        Intent intent = new Intent(context, LocketWidgetActionReceiver.class);
        intent.setAction(LocketWidgetActionReceiver.ACTION_RESTYLE);
        PendingIntent pending = PendingIntent.getBroadcast(context, ALARM_REQUEST, intent,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        AlarmManager alarms = (AlarmManager) context.getSystemService(Context.ALARM_SERVICE);
        if (alarms == null) {
            return;
        }
        if (!NIGHT_HOURS.equals(LocketPatchesSettings.getOptionString(LocketPatchOption.WIDGET_NIGHT))) {
            alarms.cancel(pending);
            return;
        }
        long now = System.currentTimeMillis();
        alarms.set(AlarmManager.RTC, nextChange(now,
                LocketPatchesSettings.getOptionInt(LocketPatchOption.WIDGET_NIGHT_FROM),
                LocketPatchesSettings.getOptionInt(LocketPatchOption.WIDGET_NIGHT_TO)), pending);
    }

    /** Who sent the photo on the widget, as Locket's own widget knows it. Empty when unknown. */
    static String currentFriend(Context context) {
        SharedPreferences data = context.getSharedPreferences("DATA", Context.MODE_PRIVATE);
        String json = data.getString("appData", null);
        if (json == null) {
            return "";
        }
        try {
            JSONObject moment = new JSONObject(json);
            return friendName(moment.optString("first_name", ""), moment.optString("last_name", ""));
        } catch (JSONException e) {
            return "";
        }
    }

    // ------------------------------------------------------------------------------------------ plain functions

    static String friendName(String first, String last) {
        return ((first == null ? "" : first.trim()) + " " + (last == null ? "" : last.trim())).trim();
    }

    /** {@code true} between {@code from} and {@code to} o'clock, also across midnight. */
    static boolean isNight(int hour, int from, int to) {
        if (from == to) {
            return false;
        }
        return from < to ? hour >= from && hour < to : hour >= from || hour < to;
    }

    /** The next time the clock shows {@code from} or {@code to}, a few seconds later so that the hour has begun. */
    static long nextChange(long now, int from, int to) {
        long next = Long.MAX_VALUE;
        for (int hour : new int[]{from, to}) {
            Calendar at = Calendar.getInstance();
            at.setTimeInMillis(now);
            at.set(Calendar.HOUR_OF_DAY, hour);
            at.set(Calendar.MINUTE, 0);
            at.set(Calendar.SECOND, 5);
            at.set(Calendar.MILLISECOND, 0);
            if (at.getTimeInMillis() <= now) {
                at.add(Calendar.DAY_OF_MONTH, 1);
            }
            next = Math.min(next, at.getTimeInMillis());
        }
        return next;
    }

    static boolean isNarrow(int widthDp, int heightDp) {
        int side = Math.min(widthDp, heightDp);
        return side > 0 && side < 135;
    }

    /** What is left on one side when a square stands in the middle. */
    static float spareDp(int length, int other) {
        return length > other && other > 0 ? (length - other) * 0.5f : 0f;
    }

    /**
     * How far the photo must reach over the edge so that its own round corners (radius {@code cut}) are hidden behind
     * corners of the radius {@code inner}.
     */
    static float bleed(float inner, float cut) {
        return cut > inner ? (cut - inner) * (float) (1d - Math.sqrt(0.5d)) * 1.15f : 0f;
    }

    static int dimColor(int percent) {
        return Math.round(Math.max(0, Math.min(90, percent)) * 2.55f) << 24;
    }

    static int gravity(String place) {
        if ("center".equals(place)) {
            return Gravity.CENTER_HORIZONTAL;
        }
        return "end".equals(place) ? Gravity.END : Gravity.START;
    }

    /** The chosen corner, or the one the phone gives its widgets. */
    private static float cornerPx(Resources res, int dp) {
        if (dp <= 0 && Build.VERSION.SDK_INT >= 31) {
            return res.getDimension(android.R.dimen.system_app_widget_background_radius);
        }
        return px(res, Math.max(0, dp));
    }

    private static int px(Resources res, float dp) {
        return Math.round(dp * res.getDisplayMetrics().density);
    }

    private static int id(Resources res, String pkg, String name) {
        return res.getIdentifier("zaxor_widget_" + name, "id", pkg);
    }

    /** The whole widget with a given photo, for the settings. */
    static RemoteViews preview(Context context, Bitmap photo, String friend) {
        Resources res = context.getResources();
        String pkg = context.getPackageName();
        int layout = res.getIdentifier("widget", "layout", pkg);
        int image = res.getIdentifier("locket_image_view", "id", pkg);
        if (layout == 0 || image == 0) {
            return null;
        }
        RemoteViews widget = new RemoteViews(pkg, layout);
        widget.setImageViewBitmap(image, photo);
        return build(context, widget, friend, 0, 0);
    }
}
