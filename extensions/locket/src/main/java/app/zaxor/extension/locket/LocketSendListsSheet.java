// extensions/locket/src/main/java/app/zaxor/extension/locket/LocketSendListsSheet.java
// Java / Android API 26+ / Sheet with the saved recipient lists, and the editor for one list

package app.zaxor.extension.locket;

import android.app.Activity;
import android.app.Dialog;
import android.content.Context;
import android.graphics.Outline;
import android.graphics.drawable.GradientDrawable;
import android.os.Build;
import android.text.Editable;
import android.text.InputFilter;
import android.text.InputType;
import android.text.TextUtils;
import android.text.TextWatcher;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.HapticFeedbackConstants;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewOutlineProvider;
import android.view.Window;
import android.view.WindowInsets;
import android.view.animation.DecelerateInterpolator;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputMethodManager;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/** Looks like Locket's own sheets: dark, rounded on all corners, one yellow button. */
final class LocketSendListsSheet extends Dialog {

    private static final int SHEET = 0xFF1E1E1E;
    private static final int FIELD = 0xFF2B2B2D;
    private static final int GREY = 0xFF9A9AA6;
    private static final int PLACEHOLDER = 0xFF46464B;
    private static final int SEARCH_FROM = 9;

    private final Activity activity;
    private final LocketTheme theme;
    private final List<LocketSendLists.Friend> friends;
    /** Who is selected in the row under the photo. */
    private final Set<String> chosen;
    /** Opened from the send screen, so that a list can be selected. */
    private final boolean sending;
    private List<LocketSendLists.SendList> lists;
    private FrameLayout backdrop;
    private LinearLayout sheet;
    private boolean editing;

    LocketSendListsSheet(Activity activity, List<LocketSendLists.Friend> friends, Set<String> chosen, boolean sending) {
        super(activity, android.R.style.Theme_Translucent_NoTitleBar);
        this.activity = activity;
        this.theme = new LocketTheme(activity);
        this.friends = friends;
        this.chosen = chosen;
        this.sending = sending;
        this.lists = LocketSendLists.load();
        requestWindowFeature(Window.FEATURE_NO_TITLE);
        setCanceledOnTouchOutside(true);
        build();
        showLists();
    }

    @Override
    protected void onStart() {
        super.onStart();
        LocketSheetComponents.configureEdgeToEdgeWindow(this, true);
        Window window = getWindow();
        if (window != null) {
            window.setNavigationBarColor(0);
        }
        sheet.setTranslationY(theme.dp(320));
        sheet.animate().translationY(0f).setDuration(240L).setInterpolator(new DecelerateInterpolator(1.8f)).start();
    }

    @Override
    public void dismiss() {
        LocketPatchesEntry.unregisterDialog(this);
        super.dismiss();
    }

    @Override
    public void onBackPressed() {
        if (editing) {
            showLists();
        } else {
            super.onBackPressed();
        }
    }

    private void build() {
        backdrop = new FrameLayout(activity);
        backdrop.setBackgroundColor(LocketTheme.COLOR_BACKDROP);
        backdrop.setOnClickListener(v -> dismiss());
        sheet = new LinearLayout(activity);
        sheet.setOrientation(LinearLayout.VERTICAL);
        sheet.setClickable(true);
        sheet.setBackground(rounded(SHEET, 34));
        sheet.setPadding(0, theme.dp(10), 0, theme.dp(20));
        backdrop.addView(sheet, place(false, 0));
        backdrop.setOnApplyWindowInsetsListener((v, insets) -> {
            int bottom;
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                bottom = insets.getInsets(WindowInsets.Type.systemBars() | WindowInsets.Type.ime()).bottom;
            } else {
                bottom = insets.getSystemWindowInsetBottom();
            }
            backdrop.setPadding(0, 0, 0, bottom);
            return insets;
        });
        setContentView(backdrop);
    }

    private FrameLayout.LayoutParams place(boolean tall, int top) {
        FrameLayout.LayoutParams place = new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                tall ? ViewGroup.LayoutParams.MATCH_PARENT : ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.BOTTOM);
        place.setMargins(theme.dp(6), theme.dp(top), theme.dp(6), theme.dp(6));
        return place;
    }

    // ------------------------------------------------------------------------------------------------ lists

    private void showLists() {
        editing = false;
        hideKeyboard();
        sheet.removeAllViews();
        sheet.setLayoutParams(place(false, 0));
        sheet.addView(grabber());
        TextView title = text(LocketI18n.tr("Danh sách tùy chỉnh", "Custom lists"), 22f, LocketTheme.COLOR_WHITE, theme.fontBold);
        title.setPadding(theme.dp(20), theme.dp(20), theme.dp(20), theme.dp(8));
        sheet.addView(title);

        if (lists.isEmpty()) {
            TextView none = text(LocketI18n.tr("Chưa có danh sách nào", "No lists yet"), 14.5f, GREY, theme.fontSemibold);
            none.setPadding(theme.dp(20), theme.dp(6), theme.dp(20), theme.dp(6));
            sheet.addView(none);
        } else {
            LinearLayout rows = new LinearLayout(activity);
            rows.setOrientation(LinearLayout.VERTICAL);
            for (LocketSendLists.SendList list : lists) {
                rows.addView(listRow(list));
            }
            ScrollView scroll = new LimitedScroll(activity, theme.dp(340));
            scroll.setVerticalScrollBarEnabled(false);
            scroll.addView(rows);
            sheet.addView(scroll, new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        }
        TextView add = button(LocketI18n.tr("Danh sách tùy chỉnh mới", "New custom list"), true);
        add.setOnClickListener(v -> {
            tap(v);
            edit(null);
        });
        sheet.addView(add, wide(52, 14));
    }

    private View listRow(LocketSendLists.SendList list) {
        List<String> reach = LocketSendLists.reachable(list.members, friends);
        LinearLayout row = new LinearLayout(activity);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(theme.dp(20), theme.dp(9), theme.dp(8), theme.dp(9));
        row.setBackground(theme.buildRowRipple());

        FrameLayout faces = new FrameLayout(activity);
        int shown = Math.min(3, reach.size());
        int side = theme.dp(38);
        int step = theme.dp(22);
        for (int i = shown - 1; i >= 0; i--) {
            FrameLayout ring = new FrameLayout(activity);
            ring.setBackground(circle(SHEET));
            ring.setPadding(theme.dp(2), theme.dp(2), theme.dp(2), theme.dp(2));
            ring.addView(face(friend(reach.get(i))), new FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
            FrameLayout.LayoutParams at = new FrameLayout.LayoutParams(side, side);
            at.leftMargin = i * step;
            faces.addView(ring, at);
        }
        row.addView(faces, new LinearLayout.LayoutParams(side + 2 * step, side));

        LinearLayout words = new LinearLayout(activity);
        words.setOrientation(LinearLayout.VERTICAL);
        words.setPadding(theme.dp(12), 0, theme.dp(8), 0);
        boolean active = sending && !reach.isEmpty() && chosen.size() == reach.size() && chosen.containsAll(reach);
        words.addView(line(list.name, 16.5f, active ? LocketTheme.COLOR_GOLD : LocketTheme.COLOR_WHITE, theme.fontBold));
        String count = LocketI18n.tr(reach.size() + " người", reach.size() == 1 ? "1 friend" : reach.size() + " friends");
        int gone = list.members.size() - reach.size();
        if (gone > 0) {
            count += LocketI18n.tr(" · " + gone + " không còn là bạn", " · " + gone + " no longer a friend");
        }
        words.addView(line(count, 13f, GREY, theme.fontMedium));
        row.addView(words, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        TextView change = text(LocketI18n.tr("Sửa", "Edit"), 14.5f, GREY, theme.fontSemibold);
        change.setGravity(Gravity.CENTER);
        change.setMinWidth(theme.dp(56));
        change.setMinHeight(theme.dp(44));
        change.setContentDescription(LocketI18n.tr("Sửa " + list.name, "Edit " + list.name));
        change.setOnClickListener(v -> {
            tap(v);
            edit(list);
        });
        row.addView(change);
        row.setOnClickListener(v -> {
            tap(v);
            if (sending) {
                use(reach);
            } else {
                edit(list);
            }
        });
        return row;
    }

    private void use(List<String> members) {
        if (members.isEmpty()) {
            toast(LocketI18n.tr("Không còn ai trong danh sách này", "Nobody is left in this list"));
            return;
        }
        if (LocketSendLists.choose(members)) {
            dismiss();
        } else {
            toast(LocketI18n.tr("Locket chưa sẵn sàng, bạn thử lại nhé", "Locket is not ready, please try again"));
        }
    }

    // ----------------------------------------------------------------------------------------------- editor

    private void edit(LocketSendLists.SendList old) {
        if (friends.isEmpty()) {
            toast(LocketI18n.tr("Chưa tải được bạn bè, bạn thử lại sau nhé", "Your friends are not loaded yet, please try again"));
            return;
        }
        editing = true;
        // Saving also drops those who are no friends any more.
        Set<String> picked = new LinkedHashSet<>(old != null ? LocketSendLists.reachable(old.members, friends) : chosen);
        sheet.removeAllViews();
        sheet.setLayoutParams(place(true, 70));
        sheet.addView(grabber());

        LinearLayout header = new LinearLayout(activity);
        header.setGravity(Gravity.CENTER_VERTICAL);
        header.setPadding(theme.dp(20), theme.dp(16), theme.dp(12), theme.dp(10));
        TextView title = text(old == null ? LocketI18n.tr("Danh sách mới", "New list") : LocketI18n.tr("Sửa danh sách", "Edit list"),
                22f, LocketTheme.COLOR_WHITE, theme.fontBold);
        header.addView(title, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        TextView back = text(LocketI18n.tr("Quay lại", "Back"), 15f, GREY, theme.fontSemibold);
        back.setGravity(Gravity.CENTER);
        back.setMinHeight(theme.dp(44));
        back.setPadding(theme.dp(10), 0, theme.dp(10), 0);
        back.setOnClickListener(v -> showLists());
        header.addView(back);
        sheet.addView(header);

        EditText name = field(LocketI18n.tr("Tên danh sách", "List name"));
        name.setFilters(new InputFilter[]{new InputFilter.LengthFilter(40)});
        name.setText(old == null ? "" : old.name);
        sheet.addView(name, wide(48, 0));

        TextView save = button("", true);
        Runnable count = () -> {
            boolean any = !picked.isEmpty();
            String verb = old == null && sending ? LocketI18n.tr("Lưu & chọn", "Save & select") : LocketI18n.tr("Lưu", "Save");
            save.setText(any ? verb + " (" + picked.size() + ")" : LocketI18n.tr("Chọn ít nhất một người", "Pick at least one friend"));
            save.setEnabled(any);
            save.setAlpha(any ? 1f : 0.4f);
        };

        LinearLayout rows = new LinearLayout(activity);
        rows.setOrientation(LinearLayout.VERTICAL);
        fill(rows, "", picked, count);
        if (friends.size() >= SEARCH_FROM) {
            EditText search = field(LocketI18n.tr("Tìm bạn bè", "Search friends"));
            search.addTextChangedListener(new TextWatcher() {
                @Override
                public void beforeTextChanged(CharSequence s, int start, int before, int after) {
                }

                @Override
                public void onTextChanged(CharSequence s, int start, int before, int after) {
                }

                @Override
                public void afterTextChanged(Editable typed) {
                    fill(rows, typed.toString(), picked, count);
                }
            });
            sheet.addView(search, wide(48, 8));
        }
        ScrollView scroll = new ScrollView(activity);
        scroll.setVerticalScrollBarEnabled(false);
        scroll.setPadding(0, theme.dp(8), 0, theme.dp(8));
        scroll.setClipToPadding(false);
        scroll.addView(rows);
        sheet.addView(scroll, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        count.run();
        save.setOnClickListener(v -> {
            tap(v);
            store(old, new LocketSendLists.SendList(
                    LocketSendLists.nameFor(name.getText().toString(), picked, friends), picked));
            if (old == null && sending) {
                use(LocketSendLists.reachable(picked, friends));
            } else {
                showLists();
            }
        });
        sheet.addView(save, wide(52, 6));
        if (old != null) {
            TextView remove = text(LocketI18n.tr("Xóa danh sách", "Delete list"), 15f, LocketTheme.COLOR_DANGER, theme.fontSemibold);
            remove.setGravity(Gravity.CENTER);
            remove.setOnClickListener(v -> LocketSheetComponents.showDarkConfirmDialog(activity, theme,
                    LocketI18n.tr("Xóa \"" + old.name + "\"?", "Delete \"" + old.name + "\"?"),
                    LocketI18n.tr("Chỉ xóa danh sách. Bạn bè của bạn vẫn còn nguyên.", "Only the list goes away. Your friends stay."),
                    LocketI18n.tr("Giữ lại", "Keep"), LocketI18n.tr("Xóa", "Delete"), true, () -> {
                        store(old, null);
                        showLists();
                    }));
            sheet.addView(remove, wide(46, 2));
        }
    }

    /** Puts {@code next} in the place of {@code old}; a new list comes first. */
    private void store(LocketSendLists.SendList old, LocketSendLists.SendList next) {
        List<LocketSendLists.SendList> changed = new ArrayList<>(lists);
        int at = old == null ? -1 : changed.indexOf(old);
        if (at >= 0) {
            changed.remove(at);
        }
        if (next != null) {
            changed.add(Math.max(0, at), next);
        }
        lists = changed;
        LocketSendLists.save(activity, lists);
    }

    private void fill(LinearLayout rows, String search, Set<String> picked, Runnable changed) {
        rows.removeAllViews();
        String wanted = LocketSendLists.plain(search);
        // Friends of the list first, as they were when the editor opened or the search changed.
        Set<String> first = new HashSet<>(picked);
        for (int turn = 0; turn < 2; turn++) {
            for (LocketSendLists.Friend friend : friends) {
                if (first.contains(friend.uid) == (turn == 0) && LocketSendLists.plain(friend.name).contains(wanted)) {
                    rows.addView(friendRow(friend, picked, changed));
                }
            }
        }
        if (rows.getChildCount() == 0) {
            TextView none = text(LocketI18n.tr("Không tìm thấy ai", "Nobody found"), 14.5f, GREY, theme.fontMedium);
            none.setPadding(theme.dp(20), theme.dp(16), theme.dp(20), theme.dp(16));
            rows.addView(none);
        }
    }

    private View friendRow(LocketSendLists.Friend friend, Set<String> picked, Runnable changed) {
        LinearLayout row = new LinearLayout(activity);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(theme.dp(20), theme.dp(7), theme.dp(20), theme.dp(7));
        row.setBackground(theme.buildRowRipple());
        row.addView(face(friend), new LinearLayout.LayoutParams(theme.dp(42), theme.dp(42)));
        TextView label = line(friend.name, 16f, LocketTheme.COLOR_WHITE, theme.fontSemibold);
        label.setPadding(theme.dp(12), 0, theme.dp(12), 0);
        row.addView(label, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        TextView mark = text("", 14f, 0xFF1A1200, theme.fontBold);
        mark.setGravity(Gravity.CENTER);
        row.addView(mark, new LinearLayout.LayoutParams(theme.dp(26), theme.dp(26)));
        Runnable show = () -> {
            boolean on = picked.contains(friend.uid);
            mark.setText(on ? "✓" : "");
            GradientDrawable dot = circle(on ? LocketTheme.COLOR_GOLD : 0);
            dot.setStroke(theme.dp(2), on ? LocketTheme.COLOR_GOLD : 0xFF5A5A60);
            mark.setBackground(dot);
            row.setSelected(on);
            row.setContentDescription(friend.name + (on ? LocketI18n.tr(", đã chọn", ", selected") : ""));
        };
        show.run();
        row.setOnClickListener(v -> {
            tap(v);
            if (!picked.remove(friend.uid)) {
                picked.add(friend.uid);
            }
            show.run();
            changed.run();
        });
        return row;
    }

    // ----------------------------------------------------------------------------------------------- pieces

    private LocketSendLists.Friend friend(String uid) {
        for (LocketSendLists.Friend friend : friends) {
            if (friend.uid.equals(uid)) {
                return friend;
            }
        }
        return new LocketSendLists.Friend(uid, "", "");
    }

    /** Initials that the profile picture covers as soon as it is loaded. */
    private View face(LocketSendLists.Friend friend) {
        FrameLayout face = new FrameLayout(activity);
        face.setBackground(circle(PLACEHOLDER));
        TextView letters = text(friend.name.isEmpty() ? "?" : friend.name.substring(0, friend.name.offsetByCodePoints(0, 1))
                .toUpperCase(java.util.Locale.ROOT), 15f, LocketTheme.COLOR_WHITE, theme.fontBold);
        letters.setGravity(Gravity.CENTER);
        face.addView(letters, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        ImageView picture = new ImageView(activity);
        picture.setScaleType(ImageView.ScaleType.CENTER_CROP);
        picture.setOutlineProvider(new ViewOutlineProvider() {
            @Override
            public void getOutline(View view, Outline outline) {
                outline.setOval(0, 0, view.getWidth(), view.getHeight());
            }
        });
        picture.setClipToOutline(true);
        face.addView(picture, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        LocketFaces.into(picture, friend.picture);
        return face;
    }

    private View grabber() {
        View bar = new View(activity);
        bar.setBackground(rounded(GREY, 3));
        LinearLayout.LayoutParams place = new LinearLayout.LayoutParams(theme.dp(40), theme.dp(4));
        place.gravity = Gravity.CENTER_HORIZONTAL;
        bar.setLayoutParams(place);
        return bar;
    }

    private EditText field(String hint) {
        EditText field = new EditText(activity);
        field.setHint(hint);
        field.setHintTextColor(GREY);
        field.setTextColor(LocketTheme.COLOR_WHITE);
        field.setTextSize(TypedValue.COMPLEX_UNIT_SP, 16f);
        field.setTypeface(theme.fontSemibold);
        field.setSingleLine(true);
        field.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
        field.setImeOptions(EditorInfo.IME_ACTION_DONE);
        field.setBackground(rounded(FIELD, 16));
        field.setPadding(theme.dp(16), 0, theme.dp(16), 0);
        return field;
    }

    private TextView button(String label, boolean gold) {
        TextView button = text(label, 17f, gold ? 0xFF000000 : LocketTheme.COLOR_WHITE, theme.fontBold);
        button.setGravity(Gravity.CENTER);
        button.setBackground(rounded(gold ? LocketTheme.COLOR_GOLD : FIELD, 26));
        return button;
    }

    private TextView line(String value, float size, int color, android.graphics.Typeface font) {
        TextView line = text(value, size, color, font);
        line.setSingleLine(true);
        line.setEllipsize(TextUtils.TruncateAt.END);
        return line;
    }

    private TextView text(String value, float size, int color, android.graphics.Typeface font) {
        TextView view = new TextView(activity);
        view.setText(value);
        view.setTextSize(TypedValue.COMPLEX_UNIT_SP, size);
        view.setTextColor(color);
        view.setTypeface(font);
        return view;
    }

    private LinearLayout.LayoutParams wide(int height, int top) {
        LinearLayout.LayoutParams wide = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, theme.dp(height));
        wide.setMargins(theme.dp(20), theme.dp(top), theme.dp(20), 0);
        return wide;
    }

    private GradientDrawable rounded(int color, int radius) {
        GradientDrawable shape = new GradientDrawable();
        shape.setColor(color);
        shape.setCornerRadius(theme.dp(radius));
        return shape;
    }

    private static GradientDrawable circle(int color) {
        GradientDrawable shape = new GradientDrawable();
        shape.setShape(GradientDrawable.OVAL);
        shape.setColor(color);
        return shape;
    }

    private static void tap(View view) {
        LocketGridDrawable.performSafeHaptic(view, HapticFeedbackConstants.KEYBOARD_TAP);
    }

    private void toast(String message) {
        Toast.makeText(activity, message, Toast.LENGTH_SHORT).show();
    }

    private void hideKeyboard() {
        InputMethodManager keyboard = (InputMethodManager) activity.getSystemService(Context.INPUT_METHOD_SERVICE);
        if (keyboard != null && sheet != null) {
            keyboard.hideSoftInputFromWindow(sheet.getWindowToken(), 0);
        }
    }

    /** Grows with its content up to a height. */
    private static final class LimitedScroll extends ScrollView {
        private final int limit;

        LimitedScroll(Context context, int limit) {
            super(context);
            this.limit = limit;
        }

        @Override
        protected void onMeasure(int width, int height) {
            super.onMeasure(width, MeasureSpec.makeMeasureSpec(limit, MeasureSpec.AT_MOST));
        }
    }
}
