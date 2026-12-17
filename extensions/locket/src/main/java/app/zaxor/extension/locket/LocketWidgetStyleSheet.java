// extensions/locket/src/main/java/app/zaxor/extension/locket/LocketWidgetStyleSheet.java
// Java / Android API 26+ / Sheet with a live widget, its frames and the border color of each friend

package app.zaxor.extension.locket;

import android.app.Activity;
import android.app.Dialog;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.HapticFeedbackConstants;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowInsets;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.RemoteViews;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.util.ArrayList;
import java.util.List;

/** Shows the widget as the launcher will draw it, because both use the same views. */
final class LocketWidgetStyleSheet extends Dialog {

    private static final int PREVIEW_DP = 190;

    private final Activity activity;
    private final LocketTheme theme;
    private final LocketSheetComponents ui;
    private final Handler main = new Handler(Looper.getMainLooper());
    private FrameLayout preview;
    private LinearLayout frames;
    private LinearLayout friends;
    private ScrollView scroll;
    private Bitmap photo;
    /** Whose border the preview shows. */
    private String shown;
    /** Whose colors are unfolded. */
    private String open;
    private boolean gone;

    LocketWidgetStyleSheet(Activity activity) {
        super(activity, android.R.style.Theme_Translucent_NoTitleBar);
        this.activity = activity;
        this.theme = new LocketTheme(activity);
        this.ui = new LocketSheetComponents(theme);
        requestWindowFeature(Window.FEATURE_NO_TITLE);
        setCanceledOnTouchOutside(true);
        List<String> names = LocketWidgetFriends.names(activity);
        String current = LocketWidgetStyle.currentFriend(activity);
        shown = !current.isEmpty() ? current : names.isEmpty() ? "" : names.get(0);
        photo = LocketVipWidgetEngine.renderPreviewBitmap(activity, LocketVipWidgetEngine.MODE_VIP_LATEST,
                LocketVipWidgetEngine.FRAME_NONE, theme.dp(PREVIEW_DP));
        build();
    }

    @Override
    protected void onStart() {
        super.onStart();
        LocketSheetComponents.configureEdgeToEdgeWindow(this, false);
    }

    @Override
    public void dismiss() {
        gone = true;
        LocketPatchesEntry.unregisterDialog(this);
        super.dismiss();
        LocketCleanWidget.requestWidgetRefresh(activity);
    }

    private void build() {
        FrameLayout backdrop = new FrameLayout(activity);
        backdrop.setBackgroundColor(LocketTheme.COLOR_BACKDROP);
        backdrop.setOnClickListener(v -> dismiss());
        LinearLayout sheet = new LinearLayout(activity);
        sheet.setOrientation(LinearLayout.VERTICAL);
        sheet.setClickable(true);
        sheet.setBackground(theme.buildSheetBackground());
        FrameLayout.LayoutParams place = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT);
        place.topMargin = theme.dp(90);
        backdrop.addView(sheet, place);

        sheet.addView(ui.buildGrabber());
        LinearLayout header = new LinearLayout(activity);
        header.setGravity(Gravity.CENTER_VERTICAL);
        header.setPadding(theme.dp(20), theme.dp(6), theme.dp(16), theme.dp(8));
        TextView title = text(LocketI18n.tr("Khung & màu widget", "Widget frame & colors"), 20f, LocketTheme.COLOR_WHITE);
        title.setTypeface(theme.fontBold);
        header.addView(title, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        View close = ui.buildIconBadge("ic_close_v2", LocketTheme.COLOR_WHITE, LocketTheme.COLOR_WHITE_08,
                theme.dp(32), theme.dp(15));
        close.setContentDescription(LocketI18n.tr("Đóng", "Close"));
        close.setOnClickListener(v -> dismiss());
        header.addView(close);
        sheet.addView(header);

        preview = new FrameLayout(activity);
        LinearLayout.LayoutParams previewPlace = new LinearLayout.LayoutParams(theme.dp(PREVIEW_DP), theme.dp(PREVIEW_DP));
        previewPlace.gravity = Gravity.CENTER_HORIZONTAL;
        previewPlace.topMargin = theme.dp(4);
        previewPlace.bottomMargin = theme.dp(8);
        sheet.addView(preview, previewPlace);

        LinearLayout content = new LinearLayout(activity);
        content.setOrientation(LinearLayout.VERTICAL);
        content.addView(heading(LocketI18n.tr("Khung ảnh", "Frame")));
        HorizontalScrollView sideways = new HorizontalScrollView(activity);
        sideways.setHorizontalScrollBarEnabled(false);
        sideways.setClipToPadding(false);
        sideways.setPadding(theme.dp(16), 0, theme.dp(16), 0);
        frames = new LinearLayout(activity);
        sideways.addView(frames);
        content.addView(sideways);
        content.addView(hint(LocketI18n.tr(
                "Ảnh PNG khoét rỗng ở giữa sẽ nằm đè lên ảnh. Ảnh thường sẽ nằm phía sau, lộ ra thành viền.",
                "A PNG with a see-through middle lies over the photo. Any other picture lies behind it and shows as a border.")));
        content.addView(heading(LocketI18n.tr("Màu viền từng người", "Border color of each friend")));
        friends = new LinearLayout(activity);
        friends.setOrientation(LinearLayout.VERTICAL);
        content.addView(friends);
        scroll = new ScrollView(activity);
        scroll.setVerticalScrollBarEnabled(false);
        scroll.setClipToPadding(false);
        scroll.addView(content);
        sheet.addView(scroll, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
        backdrop.setOnApplyWindowInsetsListener((v, insets) -> {
            int bottom = Build.VERSION.SDK_INT >= Build.VERSION_CODES.R
                    ? insets.getInsets(WindowInsets.Type.systemBars()).bottom : insets.getSystemWindowInsetBottom();
            scroll.setPadding(0, 0, 0, theme.dp(24) + bottom);
            return insets;
        });
        setContentView(backdrop);
        showPreview();
        fillFrames();
        fillFriends();
    }

    // ---------------------------------------------------------------------------------------------- preview

    private void showPreview() {
        preview.removeAllViews();
        try {
            RemoteViews widget = LocketWidgetStyle.preview(activity, photo, shown);
            if (widget != null) {
                preview.addView(widget.apply(activity, preview));
                return;
            }
        } catch (RuntimeException e) {
            LocketPatchesLogger.warn("WidgetStyle", "No preview: " + e);
        }
        TextView missing = text(LocketI18n.tr("Không dựng được bản xem trước", "No preview"), 13f, LocketTheme.COLOR_WHITE_50);
        missing.setGravity(Gravity.CENTER);
        preview.addView(missing);
    }

    // ----------------------------------------------------------------------------------------------- frames

    private void fillFrames() {
        frames.removeAllViews();
        String current = LocketWidgetFrames.currentId();
        frames.addView(frameTile(LocketWidgetFrames.OFF, current));
        for (String id : LocketWidgetFrames.DRAWN) {
            frames.addView(frameTile(id, current));
        }
        if (LocketWidgetFrames.hasOwn(activity)) {
            frames.addView(frameTile(LocketWidgetFrames.OWN, current));
        }
        TextView plus = text("+", 28f, LocketTheme.COLOR_GOLD);
        plus.setGravity(Gravity.CENTER);
        LinearLayout add = tile(plus, LocketI18n.tr("Chọn ảnh", "Pick a picture"), false);
        add.setOnClickListener(v -> pick());
        frames.addView(add);
    }

    private View frameTile(String id, String current) {
        ImageView picture = new ImageView(activity);
        picture.setScaleType(ImageView.ScaleType.FIT_XY);
        int side = theme.dp(66);
        Bitmap small = Bitmap.createBitmap(side, side, Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(small);
        android.graphics.RectF all = new android.graphics.RectF(0f, 0f, side, side);
        android.graphics.Paint smooth = new android.graphics.Paint(android.graphics.Paint.FILTER_BITMAP_FLAG);
        LocketWidgetFrames.Frame frame = LocketWidgetFrames.load(activity, id);
        if (frame != null && !frame.seeThrough) {
            canvas.drawBitmap(frame.picture, null, all, smooth);
            all.inset(side * 0.09f, side * 0.09f);
        }
        canvas.drawBitmap(photo, null, all, smooth);
        if (frame != null && frame.seeThrough) {
            canvas.drawBitmap(frame.picture, null, all, smooth);
        }
        picture.setImageBitmap(small);
        LinearLayout tile = tile(picture, LocketWidgetFrames.name(id), id.equals(current));
        tile.setOnClickListener(v -> {
            LocketGridDrawable.performSafeHaptic(v, HapticFeedbackConstants.KEYBOARD_TAP);
            chooseFrame(id);
        });
        return tile;
    }

    private void chooseFrame(String id) {
        LocketWidgetFrames.choose(activity, id);
        fillFrames();
        showPreview();
    }

    private void pick() {
        Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        intent.addCategory(Intent.CATEGORY_OPENABLE);
        intent.setType("image/*");
        LocketResultActivity.launch(activity, intent, (result, data) -> {
            Uri uri = result == Activity.RESULT_OK && data != null ? data.getData() : null;
            if (uri == null) {
                return;
            }
            Thread worker = new Thread(() -> {
                boolean stored = false;
                try {
                    LocketWidgetFrames.importOwn(activity.getApplicationContext(), uri);
                    stored = true;
                } catch (Exception | OutOfMemoryError e) {
                    LocketPatchesLogger.warn("WidgetStyle", "Own frame not added: " + e);
                }
                boolean done = stored;
                main.post(() -> {
                    if (!done) {
                        Toast.makeText(activity, LocketI18n.tr("Không đọc được ảnh này", "This picture cannot be read"),
                                Toast.LENGTH_LONG).show();
                    } else if (!gone) {
                        chooseFrame(LocketWidgetFrames.OWN);
                    } else {
                        LocketWidgetFrames.choose(activity, LocketWidgetFrames.OWN);
                        LocketCleanWidget.requestWidgetRefresh(activity);
                    }
                });
            }, "LocketWidgetFrame");
            worker.setDaemon(true);
            worker.start();
        });
    }

    // ---------------------------------------------------------------------------------------------- friends

    private void fillFriends() {
        friends.removeAllViews();
        List<String> names = LocketWidgetFriends.names(activity);
        if (names.isEmpty()) {
            friends.addView(hint(LocketI18n.tr("Danh sách bạn bè sẽ hiện sau khi Locket tải xong.",
                    "Your friends appear here once Locket has loaded them.")));
            return;
        }
        for (String name : names) {
            friends.addView(friendRow(name));
            if (name.equals(open)) {
                friends.addView(colorRow(name));
            }
        }
    }

    private View friendRow(String name) {
        LinearLayout row = new LinearLayout(activity);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(theme.dp(20), theme.dp(11), theme.dp(20), theme.dp(11));
        Integer color = LocketWidgetFriends.chosen(name);
        row.addView(swatch(color == null ? LocketWidgetFriends.NONE : color, theme.dp(22), false));
        TextView label = text(name, 15f, LocketTheme.COLOR_WHITE);
        label.setSingleLine(true);
        label.setEllipsize(TextUtils.TruncateAt.END);
        label.setPadding(theme.dp(12), 0, theme.dp(8), 0);
        row.addView(label, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        String state = color == null ? LocketI18n.tr("Tự động", "Automatic")
                : color == LocketWidgetFriends.NONE ? LocketI18n.tr("Không viền", "No border") : "";
        row.addView(text(state, 12.5f, LocketTheme.COLOR_WHITE_50));
        row.setOnClickListener(v -> {
            open = name.equals(open) ? null : name;
            shown = name;
            fillFriends();
            showPreview();
        });
        return row;
    }

    private View colorRow(String name) {
        LinearLayout rows = new LinearLayout(activity);
        rows.setOrientation(LinearLayout.VERTICAL);
        rows.setPadding(theme.dp(48), 0, theme.dp(16), theme.dp(10));
        List<Integer> colors = new ArrayList<>();
        for (int color : LocketWidgetFriends.COLORS) {
            colors.add(color);
        }
        colors.add(LocketWidgetFriends.NONE);
        Integer current = LocketWidgetFriends.chosen(name);
        LinearLayout row = null;
        for (int i = 0; i < colors.size(); i++) {
            if (i % 7 == 0) {
                row = new LinearLayout(activity);
                rows.addView(row);
            }
            int color = colors.get(i);
            View dot = swatch(color, theme.dp(30), current != null && current == color);
            LinearLayout.LayoutParams place = (LinearLayout.LayoutParams) dot.getLayoutParams();
            place.setMargins(0, theme.dp(4), theme.dp(9), theme.dp(4));
            dot.setOnClickListener(v -> {
                LocketGridDrawable.performSafeHaptic(v, HapticFeedbackConstants.KEYBOARD_TAP);
                LocketWidgetFriends.setColor(activity, name, color);
                fillFriends();
                showPreview();
            });
            row.addView(dot);
        }
        return rows;
    }

    private View swatch(int color, int side, boolean active) {
        TextView dot = text(color == LocketWidgetFriends.NONE ? "–" : "", 13f, LocketTheme.COLOR_WHITE_50);
        dot.setGravity(Gravity.CENTER);
        dot.setIncludeFontPadding(false);
        GradientDrawable shape = new GradientDrawable();
        shape.setShape(GradientDrawable.OVAL);
        shape.setColor(color == LocketWidgetFriends.NONE ? LocketTheme.COLOR_WHITE_08 : color);
        if (active) {
            shape.setStroke(theme.dp(3), LocketTheme.COLOR_GOLD);
        }
        dot.setBackground(shape);
        dot.setLayoutParams(new LinearLayout.LayoutParams(side, side));
        return dot;
    }

    // ---------------------------------------------------------------------------------------------- pieces

    private LinearLayout tile(View picture, String name, boolean active) {
        LinearLayout tile = new LinearLayout(activity);
        tile.setOrientation(LinearLayout.VERTICAL);
        tile.setGravity(Gravity.CENTER_HORIZONTAL);
        tile.setPadding(theme.dp(4), theme.dp(4), theme.dp(4), theme.dp(4));
        FrameLayout holder = new FrameLayout(activity);
        int edge = theme.dp(4);
        holder.setPadding(edge, edge, edge, edge);
        GradientDrawable ring = new GradientDrawable();
        ring.setCornerRadius(theme.dp(16));
        ring.setColor(LocketTheme.COLOR_WHITE_08);
        if (active) {
            ring.setStroke(theme.dp(2), LocketTheme.COLOR_GOLD);
        }
        holder.setBackground(ring);
        GradientDrawable round = new GradientDrawable();
        round.setCornerRadius(theme.dp(12));
        round.setColor(0xFF2B2A2F);
        picture.setBackground(round);
        picture.setClipToOutline(true);
        holder.addView(picture, new FrameLayout.LayoutParams(theme.dp(66), theme.dp(66)));
        tile.addView(holder);
        TextView label = text(name, 11.5f, active ? LocketTheme.COLOR_GOLD : LocketTheme.COLOR_WHITE);
        label.setGravity(Gravity.CENTER_HORIZONTAL);
        label.setSingleLine(true);
        label.setPadding(0, theme.dp(3), 0, 0);
        tile.addView(label);
        return tile;
    }

    private TextView heading(String value) {
        TextView view = text(value, 16f, LocketTheme.COLOR_WHITE);
        view.setTypeface(theme.fontBold);
        view.setPadding(theme.dp(20), theme.dp(12), theme.dp(20), theme.dp(6));
        return view;
    }

    private TextView hint(String value) {
        TextView view = text(value, 12f, LocketTheme.COLOR_WHITE_50);
        view.setPadding(theme.dp(20), theme.dp(4), theme.dp(20), 0);
        return view;
    }

    private TextView text(String value, float size, int color) {
        TextView view = new TextView(activity);
        view.setText(value);
        view.setTextSize(TypedValue.COMPLEX_UNIT_SP, size);
        view.setTextColor(color);
        view.setTypeface(theme.fontMedium);
        return view;
    }
}
