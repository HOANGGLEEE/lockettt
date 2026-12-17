// extensions/locket/src/main/java/app/zaxor/extension/locket/LocketWidgetFriends.java
// Java / Android API 26+ / A border color for each friend on the home widget

package app.zaxor.extension.locket;

import android.content.Context;
import android.graphics.Color;

import org.json.JSONException;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Gives every friend a color the first time a photo of theirs is on the widget and keeps it, so that the color says
 * who the photo is from. The user can choose another one or none. Friends are told apart by their name, because the
 * widget knows nothing else about them.
 */
final class LocketWidgetFriends {

    /** Chosen by the user: no border for this friend. */
    static final int NONE = 0;

    private static final String PREF = "lp_widget_friend_colors";
    /** Colors that can be told apart on a small widget; more friends get hues in between. */
    static final int[] COLORS = {
            0xFFFF6B8B, 0xFF4DA3FF, 0xFFFFC23D, 0xFF3FCB8F, 0xFFB07CFF, 0xFFFF8F4A, 0xFF35C9D9, 0xFFF25FC4,
            0xFF9BD34A, 0xFFFF5A4E, 0xFF6C7BFF, 0xFFFFFFFF};

    private LocketWidgetFriends() {
    }

    /** The friend's color, or {@code null} for no border. */
    static Integer colorOf(Context context, String name) {
        if (name == null || name.isEmpty()) {
            return null;
        }
        synchronized (LocketWidgetFriends.class) {
            Map<String, Integer> known = load();
            Integer color = known.get(name);
            if (color == null) {
                color = next(known.size());
                known.put(name, color);
                save(context, known);
            }
            return color == NONE ? null : color;
        }
    }

    static void setColor(Context context, String name, int color) {
        synchronized (LocketWidgetFriends.class) {
            Map<String, Integer> known = load();
            known.put(name, color);
            save(context, known);
        }
    }

    /** {@code null} when no photo of this friend has been on the widget yet and no color was chosen. */
    static Integer chosen(String name) {
        synchronized (LocketWidgetFriends.class) {
            return load().get(name);
        }
    }

    /** Everybody the settings can show: friends with a color first, then the other friends of the account. */
    static List<String> names(Context context) {
        List<String> names;
        synchronized (LocketWidgetFriends.class) {
            names = new ArrayList<>(load().keySet());
        }
        List<String> others = new ArrayList<>();
        for (LocketFriendMuteStore.FriendEntry friend : LocketFriendMuteStore.getAllFriends(context)) {
            String name = friend.name.trim();
            if (!name.isEmpty() && !names.contains(name) && !others.contains(name)) {
                others.add(name);
            }
        }
        Collections.sort(others, String::compareToIgnoreCase);
        names.addAll(others);
        return names;
    }

    /** The color for the friend after {@code count} others. */
    static int next(int count) {
        // White comes last in the list to choose from and is not given away by itself.
        int given = COLORS.length - 1;
        if (count < given) {
            return COLORS[count];
        }
        return hue((count - given) * 137.508f % 360f);
    }

    /** A bright color of the given hue. Plain arithmetic, so that it also runs without Android. */
    static int hue(float degrees) {
        float part = degrees / 60f;
        int high = 0xF5;
        int low = 0x5A;
        int rising = Math.round(low + (high - low) * (1f - Math.abs(part % 2f - 1f)));
        int r = part < 1f || part >= 5f ? high : part < 2f || part >= 4f ? rising : low;
        int g = part < 1f ? rising : part < 3f ? high : part < 4f ? rising : low;
        int b = part < 2f ? low : part < 3f ? rising : part < 5f ? high : rising;
        return 0xFF000000 | r << 16 | g << 8 | b;
    }

    private static Map<String, Integer> load() {
        return read(LocketPatchesSettings.getExtraString(PREF, ""));
    }

    private static void save(Context context, Map<String, Integer> colors) {
        LocketPatchesSettings.setExtraString(context, PREF, write(colors));
    }

    static Map<String, Integer> read(String json) {
        Map<String, Integer> colors = new LinkedHashMap<>();
        if (json == null || json.isEmpty()) {
            return colors;
        }
        try {
            JSONObject object = new JSONObject(json);
            for (Iterator<String> names = object.keys(); names.hasNext(); ) {
                String name = names.next();
                colors.put(name, object.getInt(name));
            }
        } catch (JSONException e) {
            LocketPatchesLogger.warn("WidgetStyle", "Friend colors not readable: " + e);
        }
        return colors;
    }

    static String write(Map<String, Integer> colors) {
        JSONObject object = new JSONObject();
        try {
            for (Map.Entry<String, Integer> entry : colors.entrySet()) {
                object.put(entry.getKey(), entry.getValue().intValue());
            }
        } catch (JSONException e) {
            LocketPatchesLogger.warn("WidgetStyle", "Friend colors not saved: " + e);
        }
        return object.toString();
    }
}
