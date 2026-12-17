// extensions/locket/src/main/java/app/zaxor/extension/locket/LocketSendLists.java
// Java / Android API 26+ / Saved lists of friends for the recipient row of the send screen

package app.zaxor.extension.locket;

import android.app.Activity;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.net.Uri;
import android.os.Handler;
import android.os.Looper;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.text.Normalizer;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * Locket's recipient row gets one more cell in front ({@link #cellJson}). A tap on it arrives here together with the
 * friends of the row and the current choice ({@link #onCellPressed}); {@link #choose} hands a list of friends back to
 * Locket's own selection, so sending itself stays untouched.
 */
final class LocketSendLists {

    /** The id of the added cell. JavaScript compares with the same text, and no account has it. */
    static final String CELL_ID = "SelectableFriendCell";
    /** Names the message in both directions. */
    static final String CHANNEL = "selectedFriends";
    /** Stands in Locket's selection for everybody. */
    static final String EVERYONE = "__ALL_FRIENDS__";

    static final String PREF = "lp_send_lists_data";
    private static final int MAX_NAME = 40;
    private static final String ICON = "locket_send_lists_1.png";

    static final class Friend {
        final String uid;
        final String name;
        final String picture;

        Friend(String uid, String name, String picture) {
            this.uid = uid;
            this.name = name;
            this.picture = picture;
        }
    }

    static final class SendList {
        final String name;
        final List<String> members;

        SendList(String name, Collection<String> members) {
            this.name = name;
            this.members = Collections.unmodifiableList(new ArrayList<>(new LinkedHashSet<>(members)));
        }
    }

    /** What the row showed at the last tap. */
    static final class Row {
        final List<Friend> friends;
        final Set<String> chosen;

        Row(List<Friend> friends, Set<String> chosen) {
            this.friends = friends;
            this.chosen = chosen;
        }
    }

    private static volatile List<Friend> lastFriends = Collections.emptyList();

    private LocketSendLists() {
    }

    // ------------------------------------------------------------------------------------------------ lists

    static List<SendList> load() {
        return read(LocketPatchesSettings.getExtraString(PREF, ""));
    }

    static void save(Context context, List<SendList> lists) {
        LocketPatchesSettings.setExtraString(context, PREF, write(lists));
    }

    static List<SendList> read(String json) {
        List<SendList> lists = new ArrayList<>();
        if (json == null || json.isEmpty()) {
            return lists;
        }
        try {
            JSONArray all = new JSONArray(json);
            for (int i = 0; i < all.length(); i++) {
                JSONObject one = all.optJSONObject(i);
                if (one == null) {
                    continue;
                }
                Set<String> members = strings(one.optJSONArray("members"));
                if (!members.isEmpty()) {
                    lists.add(new SendList(one.optString("name", ""), members));
                }
            }
        } catch (JSONException e) {
            LocketPatchesLogger.warn("SendLists", "Lists not readable: " + e);
        }
        return lists;
    }

    static String write(List<SendList> lists) {
        JSONArray all = new JSONArray();
        try {
            for (SendList list : lists) {
                all.put(new JSONObject().put("name", list.name).put("members", new JSONArray(list.members)));
            }
        } catch (JSONException e) {
            LocketPatchesLogger.warn("SendLists", "Lists not saved: " + e);
        }
        return all.toString();
    }

    /** The typed name, or one made of the first friends when nothing was typed. */
    static String nameFor(String typed, Collection<String> members, List<Friend> friends) {
        String name = typed == null ? "" : typed.trim().replaceAll("\\s+", " ");
        if (name.isEmpty()) {
            StringBuilder made = new StringBuilder();
            int named = 0;
            for (Friend friend : friends) {
                if (named < 2 && members.contains(friend.uid)) {
                    made.append(named++ == 0 ? "" : ", ").append(shortName(friend.name));
                }
            }
            if (members.size() > named && named > 0) {
                made.append(" +").append(members.size() - named);
            }
            name = made.length() > 0 ? made.toString() : LocketI18n.tr("Danh sách", "List");
        }
        return name.length() <= MAX_NAME ? name : name.substring(0, name.offsetByCodePoints(0,
                Math.min(MAX_NAME, name.codePointCount(0, name.length())))).trim();
    }

    /** For the search: small letters without accents, so that "duc" finds "Đức". */
    static String plain(String text) {
        return Normalizer.normalize(text, Normalizer.Form.NFD).replaceAll("\\p{M}+", "")
                .toLowerCase(Locale.ROOT).replace('đ', 'd').trim();
    }

    private static String shortName(String name) {
        int space = name.indexOf(' ');
        return space > 0 ? name.substring(0, space) : name;
    }

    /** Members that can still get photos: somebody may have left the friends since the list was saved. */
    static List<String> reachable(Collection<String> members, List<Friend> friends) {
        List<String> found = new ArrayList<>();
        for (Friend friend : friends) {
            if (members.contains(friend.uid)) {
                found.add(friend.uid);
            }
        }
        return found;
    }

    // -------------------------------------------------------------------------------------------- JavaScript

    /** The added cell in the form of Locket's own friend items, or an empty text when it cannot be made. */
    static String cellJson(Context context) {
        try {
            JSONObject user = new JSONObject()
                    .put("uid", CELL_ID)
                    .put("first_name", LocketI18n.tr("Danh sách", "Lists"))
                    .put("last_name", "");
            File icon = icon(context);
            if (icon != null) {
                user.put("profile_picture_url", Uri.fromFile(icon).toString());
            }
            return new JSONObject().put("kind", "friend").put("user", user).toString();
        } catch (JSONException e) {
            LocketPatchesLogger.warn("SendLists", "No cell: " + e);
            return "";
        }
    }

    /** {@code [[chosen uids], [items of the row]]} from the tap on the cell. */
    static void onCellPressed(String payload) {
        Row row = readRow(payload);
        if (!row.friends.isEmpty()) {
            lastFriends = row.friends;
        }
        new Handler(Looper.getMainLooper()).post(() -> {
            Activity activity = LocketPatchesEntry.getCurrentActivity();
            if (!LocketTheme.isActivityAlive(activity) || LocketAppLock.isLocked() || LocketPanicShield.isShieldActive()) {
                return;
            }
            new LocketSendListsSheet(activity, row.friends, row.chosen, true).show();
        });
    }

    static Row readRow(String payload) {
        List<Friend> friends = new ArrayList<>();
        Set<String> chosen = new LinkedHashSet<>();
        try {
            JSONArray both = new JSONArray(payload);
            chosen.addAll(strings(both.optJSONArray(0)));
            JSONArray items = both.optJSONArray(1);
            Set<String> seen = new HashSet<>();
            for (int i = 0; items != null && i < items.length(); i++) {
                JSONObject item = items.optJSONObject(i);
                JSONObject user = item == null ? null : item.optJSONObject("user");
                String uid = user == null ? "" : text(user, "uid");
                if (uid.isEmpty() || CELL_ID.equals(uid) || !seen.add(uid)) {
                    continue;
                }
                String name = (text(user, "first_name") + " " + text(user, "last_name")).trim();
                friends.add(new Friend(uid, name.isEmpty() ? text(user, "username") : name,
                        text(user, "profile_picture_url")));
            }
        } catch (JSONException e) {
            LocketPatchesLogger.warn("SendLists", "Row not readable: " + e);
        }
        Set<String> known = new HashSet<>();
        for (Friend friend : friends) {
            known.add(friend.uid);
        }
        // "Everyone" is no list of friends, and neither is somebody the row does not show.
        chosen.retainAll(known);
        return new Row(friends, chosen);
    }

    /** Selects exactly these friends on the send screen. */
    static boolean choose(Collection<String> members) {
        return !members.isEmpty() && LocketJsChannel.emitJson(CHANNEL, new JSONArray(members).toString());
    }

    /** For the settings, where no row is on the screen: the last known row, else the synced friends. */
    static List<Friend> friendsForSettings(Context context) {
        if (!lastFriends.isEmpty()) {
            return lastFriends;
        }
        List<Friend> friends = new ArrayList<>();
        for (LocketFriendMuteStore.FriendEntry entry : LocketFriendMuteStore.getAllFriends(context)) {
            friends.add(new Friend(entry.uid, entry.displayLabel(), ""));
        }
        return friends;
    }

    private static Set<String> strings(JSONArray array) {
        Set<String> found = new LinkedHashSet<>();
        for (int i = 0; array != null && i < array.length(); i++) {
            String one = array.isNull(i) ? "" : array.optString(i, "");
            if (!one.isEmpty()) {
                found.add(one);
            }
        }
        return found;
    }

    private static String text(JSONObject object, String key) {
        return object.isNull(key) ? "" : object.optString(key, "").trim();
    }

    // ------------------------------------------------------------------------------------------------- icon

    /** The cell's picture: Locket loads it like any profile picture, so it has to be a file. */
    private static File icon(Context context) {
        File file = new File(context.getFilesDir(), ICON);
        if (file.length() > 0) {
            return file;
        }
        Bitmap picture = drawIcon(216);
        File part = new File(context.getFilesDir(), ICON + ".part");
        try (FileOutputStream out = new FileOutputStream(part)) {
            picture.compress(Bitmap.CompressFormat.PNG, 100, out);
        } catch (IOException e) {
            LocketPatchesLogger.warn("SendLists", "No icon: " + e);
            return null;
        } finally {
            picture.recycle();
        }
        return part.renameTo(file) ? file : null;
    }

    static Bitmap drawIcon(int side) {
        Bitmap picture = Bitmap.createBitmap(side, side, Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(picture);
        canvas.drawColor(0xFF3A3A3D);
        Paint pen = new Paint(Paint.ANTI_ALIAS_FLAG);
        pen.setColor(0xFFFFFFFF);
        pen.setStyle(Paint.Style.STROKE);
        pen.setStrokeCap(Paint.Cap.ROUND);
        pen.setStrokeJoin(Paint.Join.ROUND);
        pen.setStrokeWidth(side * 0.058f);
        for (int i = 0; i < 3; i++) {
            float y = side * (0.335f + i * 0.165f);
            Path tick = new Path();
            tick.moveTo(side * 0.265f, y);
            tick.lineTo(side * 0.31f, y + side * 0.042f);
            tick.lineTo(side * 0.385f, y - side * 0.045f);
            canvas.drawPath(tick, pen);
            canvas.drawLine(side * 0.5f, y, side * 0.735f, y, pen);
        }
        return picture;
    }
}
