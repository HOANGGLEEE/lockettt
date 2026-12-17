// extensions/locket/src/main/java/app/zaxor/extension/locket/LocketBoothSheet.java
// Java / Android API 26+ / Sheet to choose a photobooth frame from, opened on the viewfinder

package app.zaxor.extension.locket;

import android.app.Activity;
import android.app.AlertDialog;
import android.app.Dialog;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.Outline;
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
import android.view.ViewOutlineProvider;
import android.view.Window;
import android.view.WindowInsets;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** The frames in groups, each group a row that scrolls sideways, with the countdown setting above. */
final class LocketBoothSheet extends Dialog {

    private static final int TILE_DP = 82;
    private static final int PICTURE_DP = 74;
    private static final int[] SECONDS = {0, 3, 5, 10};

    private final Activity activity;
    private final LocketTheme theme;
    private final LocketSheetComponents ui;
    private final Handler main = new Handler(Looper.getMainLooper());
    private final ExecutorService painter = Executors.newSingleThreadExecutor(task -> {
        Thread thread = new Thread(task, "LocketBoothTiles");
        thread.setDaemon(true);
        return thread;
    });
    private LinearLayout content;
    private TextView countdownPill;
    private volatile boolean gone;

    LocketBoothSheet(Activity activity) {
        super(activity, android.R.style.Theme_Translucent_NoTitleBar);
        this.activity = activity;
        this.theme = new LocketTheme(activity);
        this.ui = new LocketSheetComponents(theme);
        requestWindowFeature(Window.FEATURE_NO_TITLE);
        setCanceledOnTouchOutside(true);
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
        painter.shutdownNow();
        LocketPatchesEntry.unregisterDialog(this);
        super.dismiss();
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
        place.topMargin = theme.dp(150);
        backdrop.addView(sheet, place);
        backdrop.setOnApplyWindowInsetsListener((v, insets) -> {
            int bottom = Build.VERSION.SDK_INT >= Build.VERSION_CODES.R
                    ? insets.getInsets(WindowInsets.Type.systemBars()).bottom : insets.getSystemWindowInsetBottom();
            content.setPadding(0, theme.dp(4), 0, theme.dp(24) + bottom);
            return insets;
        });

        sheet.addView(ui.buildGrabber());
        LinearLayout header = new LinearLayout(activity);
        header.setGravity(Gravity.CENTER_VERTICAL);
        header.setPadding(theme.dp(20), theme.dp(6), theme.dp(16), theme.dp(8));
        TextView title = text("Photobooth", 20f, LocketTheme.COLOR_WHITE);
        title.setTypeface(theme.fontBold);
        header.addView(title, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        View close = ui.buildIconBadge("ic_close_v2", LocketTheme.COLOR_WHITE, LocketTheme.COLOR_WHITE_08,
                theme.dp(32), theme.dp(15));
        close.setContentDescription(LocketI18n.tr("Đóng", "Close"));
        close.setOnClickListener(v -> dismiss());
        header.addView(close);
        sheet.addView(header);

        LinearLayout pills = new LinearLayout(activity);
        pills.setPadding(theme.dp(20), 0, theme.dp(16), theme.dp(6));
        countdownPill = pill("", LocketTheme.COLOR_WHITE, LocketTheme.COLOR_WHITE_08);
        showCountdown();
        countdownPill.setOnClickListener(v -> {
            int now = LocketBooth.countdownSeconds();
            LocketPatchesSettings.setOptionInt(activity, LocketPatchOption.BOOTH_TIMER_SEC, nextSeconds(now));
            LocketGridDrawable.performSafeHaptic(v, HapticFeedbackConstants.KEYBOARD_TAP);
            showCountdown();
        });
        pills.addView(countdownPill);
        if (LocketBooth.isOn()) {
            TextView off = pill(LocketI18n.tr("Tắt khung", "Frame off"), LocketTheme.COLOR_DANGER,
                    LocketTheme.COLOR_DANGER_TINT);
            off.setOnClickListener(v -> {
                dismiss();
                LocketBooth.close();
            });
            LinearLayout.LayoutParams offPlace = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            offPlace.leftMargin = theme.dp(8);
            pills.addView(off, offPlace);
        }
        sheet.addView(pills);

        ScrollView scroll = new ScrollView(activity);
        scroll.setVerticalScrollBarEnabled(false);
        scroll.setClipToPadding(false);
        content = new LinearLayout(activity);
        content.setOrientation(LinearLayout.VERTICAL);
        content.setPadding(0, theme.dp(4), 0, theme.dp(24));
        scroll.addView(content);
        sheet.addView(scroll, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
        setContentView(backdrop);
        fill();
    }

    private void fill() {
        content.removeAllViews();
        List<LocketBoothFrame> own = LocketBoothImports.load(activity);
        if (!own.isEmpty()) {
            addOwn(own);
        }
        for (LocketBoothFrames.Group group : LocketBoothFrames.groups()) {
            LinearLayout row = addRow(group.title());
            for (LocketBoothFrame frame : group.frames) {
                row.addView(tile(frame));
            }
        }
        if (own.isEmpty()) {
            addOwn(own);
        }
    }

    private void addOwn(List<LocketBoothFrame> own) {
        LinearLayout row = addRow(LocketI18n.tr("Khung của bạn", "Your frames"));
        row.addView(addTile());
        // The newest one first, right beside the button that added it.
        for (int i = own.size() - 1; i >= 0; i--) {
            row.addView(tile(own.get(i)));
        }
        TextView hint = text(LocketI18n.tr(
                "Thêm ảnh PNG có ô trong suốt, các ô tự được nhận ra. Giữ một khung để xoá.",
                "Add a PNG with see-through areas; they become the cells. Hold a frame to delete it."),
                12f, LocketTheme.COLOR_WHITE_50);
        hint.setPadding(theme.dp(20), theme.dp(2), theme.dp(20), 0);
        content.addView(hint);
    }

    private LinearLayout addRow(String titleText) {
        TextView title = text(titleText, 16f, LocketTheme.COLOR_WHITE);
        title.setTypeface(theme.fontBold);
        title.setPadding(theme.dp(20), theme.dp(14), theme.dp(20), theme.dp(8));
        content.addView(title);
        HorizontalScrollView scroll = new HorizontalScrollView(activity);
        scroll.setHorizontalScrollBarEnabled(false);
        scroll.setClipToPadding(false);
        scroll.setPadding(theme.dp(14), 0, theme.dp(14), 0);
        LinearLayout row = new LinearLayout(activity);
        scroll.addView(row);
        content.addView(scroll);
        return row;
    }

    private View tile(LocketBoothFrame frame) {
        LocketBoothFrame current = LocketBooth.currentFrame();
        boolean active = LocketBooth.isOn() && current != null && current.id.equals(frame.id);
        ImageView picture = new ImageView(activity);
        picture.setScaleType(ImageView.ScaleType.FIT_XY);
        LinearLayout tile = tile(picture, frame.name(), active);
        tile.setOnClickListener(v -> {
            LocketGridDrawable.performSafeHaptic(v, HapticFeedbackConstants.KEYBOARD_TAP);
            dismiss();
            LocketBooth.open(activity, frame);
        });
        if (LocketBoothImports.isOwn(frame)) {
            tile.setOnLongClickListener(v -> {
                confirmRemove(frame);
                return true;
            });
        }
        int side = theme.dp(PICTURE_DP);
        painter.execute(() -> {
            try {
                Bitmap art = frame.render(side);
                main.post(() -> {
                    if (!gone) {
                        picture.setImageBitmap(art);
                    }
                });
            } catch (RuntimeException | OutOfMemoryError e) {
                LocketPatchesLogger.warn("Booth", "No thumbnail for " + frame.id + ": " + e);
            }
        });
        return tile;
    }

    private View addTile() {
        TextView plus = text("+", 30f, LocketTheme.COLOR_GOLD);
        plus.setGravity(Gravity.CENTER);
        LinearLayout tile = tile(plus, LocketI18n.tr("Thêm khung", "Add a frame"), false);
        tile.setOnClickListener(v -> pickFrame());
        return tile;
    }

    private LinearLayout tile(View picture, String name, boolean active) {
        LinearLayout tile = new LinearLayout(activity);
        tile.setOrientation(LinearLayout.VERTICAL);
        tile.setGravity(Gravity.CENTER_HORIZONTAL);
        tile.setPadding(0, theme.dp(4), 0, theme.dp(4));
        tile.setLayoutParams(new LinearLayout.LayoutParams(theme.dp(TILE_DP + 6), ViewGroup.LayoutParams.WRAP_CONTENT));

        FrameLayout holder = new FrameLayout(activity);
        int corner = theme.dp(13);
        int edge = theme.dp(4);
        if (active) {
            GradientDrawable ring = new GradientDrawable();
            ring.setCornerRadius(corner + edge);
            ring.setStroke(theme.dp(2), LocketTheme.COLOR_GOLD);
            holder.setBackground(ring);
        }
        GradientDrawable dark = new GradientDrawable();
        dark.setColor(0xFF2B2A2F);
        picture.setBackground(dark);
        picture.setOutlineProvider(new ViewOutlineProvider() {
            @Override
            public void getOutline(View view, Outline outline) {
                outline.setRoundRect(0, 0, view.getWidth(), view.getHeight(), corner);
            }
        });
        picture.setClipToOutline(true);
        int side = theme.dp(PICTURE_DP);
        FrameLayout.LayoutParams inside = new FrameLayout.LayoutParams(side, side, Gravity.CENTER);
        inside.setMargins(edge, edge, edge, edge);
        holder.addView(picture, inside);
        tile.addView(holder);

        TextView label = text(name, 11.5f, active ? LocketTheme.COLOR_GOLD : LocketTheme.COLOR_WHITE);
        label.setTypeface(theme.fontSemibold);
        label.setGravity(Gravity.CENTER_HORIZONTAL);
        label.setMaxLines(2);
        label.setEllipsize(TextUtils.TruncateAt.END);
        label.setPadding(theme.dp(2), theme.dp(2), theme.dp(2), 0);
        tile.addView(label);
        return tile;
    }

    // ----------------------------------------------------------------------------------------- own frames

    private void pickFrame() {
        Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        intent.addCategory(Intent.CATEGORY_OPENABLE);
        intent.setType("image/*");
        intent.putExtra(Intent.EXTRA_MIME_TYPES, new String[]{"image/png", "image/webp"});
        LocketResultActivity.launch(activity, intent, (result, data) -> {
            Uri uri = result == Activity.RESULT_OK && data != null ? data.getData() : null;
            if (uri != null) {
                addFrame(uri);
            }
        });
    }

    private void addFrame(Uri uri) {
        Thread worker = new Thread(() -> {
            String id = null;
            boolean readable = true;
            try {
                id = LocketBoothImports.add(activity.getApplicationContext(), uri);
            } catch (Exception | OutOfMemoryError e) {
                readable = false;
                LocketPatchesLogger.warn("Booth", "Own frame not added: " + e);
            }
            boolean added = id != null;
            boolean opened = readable;
            main.post(() -> {
                if (added && !gone) {
                    fill();
                }
                toast(added ? LocketI18n.tr("Đã thêm khung", "Frame added")
                        : opened ? LocketI18n.tr("Ảnh này không có ô trong suốt nào. Hãy chọn ảnh PNG đã khoét ô",
                        "This picture has no see-through area. Pick a PNG with cut-out cells")
                        : LocketI18n.tr("Không đọc được ảnh này", "This picture cannot be read"));
            });
        }, "LocketBoothAdd");
        worker.setDaemon(true);
        worker.start();
    }

    private void confirmRemove(LocketBoothFrame frame) {
        new AlertDialog.Builder(activity, android.R.style.Theme_DeviceDefault_Dialog_Alert)
                .setMessage(LocketI18n.tr("Xoá \"" + frame.name() + "\"?", "Delete \"" + frame.name() + "\"?"))
                .setNegativeButton(LocketI18n.tr("Giữ lại", "Keep"), null)
                .setPositiveButton(LocketI18n.tr("Xoá", "Delete"), (dialog, which) -> {
                    LocketBoothFrame current = LocketBooth.currentFrame();
                    if (current != null && current.id.equals(frame.id)) {
                        LocketBooth.close();
                    }
                    LocketBoothImports.remove(activity, frame);
                    if (!gone) {
                        fill();
                    }
                })
                .show();
    }

    // ---------------------------------------------------------------------------------------------- pieces

    private void toast(String message) {
        android.widget.Toast.makeText(activity, message, android.widget.Toast.LENGTH_LONG).show();
    }

    private void showCountdown() {
        int seconds = LocketBooth.countdownSeconds();
        countdownPill.setText(seconds > 0
                ? LocketI18n.tr("Hẹn giờ mỗi ô: " + seconds + " giây", "Countdown: " + seconds + " s each")
                : LocketI18n.tr("Hẹn giờ: Tắt, bấm từng ô", "Countdown off, press for each"));
    }

    static int nextSeconds(int now) {
        for (int seconds : SECONDS) {
            if (seconds > now) {
                return seconds;
            }
        }
        return SECONDS[0];
    }

    private TextView pill(String label, int color, int background) {
        TextView pill = text(label, 13f, color);
        pill.setTypeface(theme.fontSemibold);
        pill.setPadding(theme.dp(14), theme.dp(9), theme.dp(14), theme.dp(9));
        GradientDrawable shape = new GradientDrawable();
        shape.setColor(background);
        shape.setCornerRadius(theme.dp(18));
        pill.setBackground(shape);
        return pill;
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
