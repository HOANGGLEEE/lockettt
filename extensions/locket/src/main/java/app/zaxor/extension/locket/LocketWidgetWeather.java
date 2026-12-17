// extensions/locket/src/main/java/app/zaxor/extension/locket/LocketWidgetWeather.java
// Java / Android API 26+ / Real weather for the home widget

package app.zaxor.extension.locket;

import android.Manifest;
import android.content.Context;
import android.content.pm.PackageManager;
import android.location.Location;
import android.location.LocationManager;

import java.util.Locale;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Keeps the temperature for the widget. The place is the phone's last known one, taken while Locket is open and
 * rounded to a tenth of a degree, which is about ten kilometres: enough for the weather, and the weather service does
 * not learn more.
 */
final class LocketWidgetWeather {

    private static final String PREF_PLACE = "lp_widget_place";
    private static final String PREF_SKY = "lp_widget_sky";
    private static final long FRESH_MS = 40L * 60_000L;
    /** Older than this the temperature is not shown any more. */
    private static final long USABLE_MS = 3L * 3_600_000L;
    private static final long RETRY_MS = 10L * 60_000L;

    private static final AtomicBoolean RUNNING = new AtomicBoolean();
    private static volatile long lastTry;

    private LocketWidgetWeather() {
    }

    static final class Sky {
        final double celsius;
        final String condition;
        final boolean day;
        final long time;

        Sky(double celsius, String condition, boolean day, long time) {
            this.celsius = celsius;
            this.condition = condition;
            this.day = day;
            this.time = time;
        }

        int degrees() {
            return (int) Math.round(celsius);
        }

        /** The name of one of Locket's own weather pictures. */
        String icon() {
            switch (condition) {
                case "Clear":
                case "MostlyClear":
                    return day ? "ic_sun" : "ic_moon_stars";
                case "PartlyCloudy":
                    return day ? "ic_partly_cloudy_day" : "ic_partly_cloudy_night";
                case "Foggy":
                    return "ic_foggy";
                case "Drizzle":
                case "FreezingDrizzle":
                    return "ic_rainy_light";
                case "Rain":
                case "HeavyRain":
                case "FreezingRain":
                    return "ic_rainy";
                case "Thunderstorms":
                case "StrongStorms":
                    return "ic_thunderstorm";
                case "Sleet":
                    return "ic_rainy_snow";
                case "Hail":
                    return "ic_weather_hail";
                case "Snow":
                case "Flurries":
                    return "ic_snowy";
                case "HeavySnow":
                    return "ic_snowing_heavy";
                default:
                    return "ic_cloud";
            }
        }

        String store() {
            return String.format(Locale.US, "%.1f|%s|%b|%d", celsius, condition, day, time);
        }

        static Sky read(String text) {
            String[] v = text == null ? new String[0] : text.split("\\|");
            if (v.length != 4) {
                return null;
            }
            try {
                return new Sky(Double.parseDouble(v[0]), v[1], Boolean.parseBoolean(v[2]), Long.parseLong(v[3]));
            } catch (NumberFormatException e) {
                return null;
            }
        }
    }

    /** The last weather while it is recent enough to be shown. */
    static Sky latest() {
        Sky sky = Sky.read(LocketPatchesSettings.getExtraString(PREF_SKY, ""));
        return sky != null && isWithin(sky.time, System.currentTimeMillis(), USABLE_MS) ? sky : null;
    }

    /** Locket is open and may read the location: remember roughly where the phone is. */
    static void onOpened(Context context) {
        if (!LocketWidgetStyle.isWeatherOn()) {
            return;
        }
        Location newest = null;
        if (context.checkSelfPermission(Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED) {
            LocationManager manager = (LocationManager) context.getSystemService(Context.LOCATION_SERVICE);
            if (manager != null) {
                for (String provider : manager.getProviders(true)) {
                    try {
                        Location at = manager.getLastKnownLocation(provider);
                        if (at != null && (newest == null || at.getTime() > newest.getTime())) {
                            newest = at;
                        }
                    } catch (SecurityException | IllegalArgumentException ignored) {
                        // This provider is not for us.
                    }
                }
            }
        }
        if (newest != null) {
            String place = roughly(newest.getLatitude(), newest.getLongitude());
            if (!place.equals(LocketPatchesSettings.getExtraString(PREF_PLACE, ""))) {
                LocketPatchesSettings.setExtraString(context, PREF_PLACE, place);
                lastTry = 0L;
            }
        }
        refreshIfOld(context);
    }

    /** Fetches the weather when the last one is getting old, then redraws the widget. Any thread. */
    static void refreshIfOld(Context context) {
        long now = System.currentTimeMillis();
        Sky sky = Sky.read(LocketPatchesSettings.getExtraString(PREF_SKY, ""));
        String[] place = LocketPatchesSettings.getExtraString(PREF_PLACE, "").split(",");
        if (place.length != 2 || sky != null && isWithin(sky.time, now, FRESH_MS) || isWithin(lastTry, now, RETRY_MS)
                || !RUNNING.compareAndSet(false, true)) {
            return;
        }
        lastTry = now;
        Context app = context.getApplicationContext() != null ? context.getApplicationContext() : context;
        Thread worker = new Thread(() -> {
            try {
                Sky fresh = LocketOverlayFallback.skyAt(Double.parseDouble(place[0]), Double.parseDouble(place[1]));
                if (fresh != null) {
                    LocketPatchesSettings.setExtraString(app, PREF_SKY, fresh.store());
                    LocketCleanWidget.requestWidgetRefresh(app);
                }
                LocketPatchesLogger.info("WidgetStyle", fresh != null ? "Weather updated" : "No weather service answered");
            } catch (RuntimeException e) {
                LocketPatchesLogger.warn("WidgetStyle", "Weather not updated: " + e);
            } finally {
                RUNNING.set(false);
            }
        }, "LocketWidgetWeather");
        worker.setDaemon(true);
        worker.start();
    }

    static boolean isWithin(long time, long now, long span) {
        // A time in the future comes from a clock that was set back.
        return time > 0L && now >= time && now - time < span;
    }

    static String roughly(double latitude, double longitude) {
        return String.format(Locale.US, "%.1f,%.1f", latitude, longitude);
    }
}
