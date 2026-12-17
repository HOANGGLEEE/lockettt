// extensions/locket/src/main/java/app/zaxor/extension/locket/LocketWidgetFrames.java
// Java / Android API 26+ / Frames around the photo on the home widget

package app.zaxor.extension.locket;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.net.Uri;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;

/**
 * The picture around the widget's photo: one of a few drawn here, or the user's own. A picture that is see-through in
 * the middle lies over the photo; any other picture lies behind it and looks out on all sides.
 */
final class LocketWidgetFrames {

    static final String OFF = "";
    static final String OWN = "own";
    static final String[] DRAWN = {"cats", "blossom", "christmas", "bow"};

    private static final String PREF = "lp_widget_frame";
    private static final int SIDE = 640;

    private static Frame cached;
    private static String cachedId;

    private LocketWidgetFrames() {
    }

    static final class Frame {
        final Bitmap picture;
        final boolean seeThrough;

        Frame(Bitmap picture, boolean seeThrough) {
            this.picture = picture;
            this.seeThrough = seeThrough;
        }
    }

    static String currentId() {
        return LocketPatchesSettings.getExtraString(PREF, OFF);
    }

    static void choose(Context context, String id) {
        LocketPatchesSettings.setExtraString(context, PREF, id);
    }

    /** The chosen frame, or {@code null} for none. Any thread. */
    static Frame current(Context context) {
        return load(context, currentId());
    }

    static synchronized Frame load(Context context, String id) {
        if (id == null || id.isEmpty()) {
            return null;
        }
        if (id.equals(cachedId) && cached != null) {
            return cached;
        }
        Frame frame = null;
        if (OWN.equals(id)) {
            Bitmap picture = BitmapFactory.decodeFile(file(context).getPath());
            if (picture != null) {
                frame = new Frame(picture, isSeeThrough(picture));
            }
        } else {
            Bitmap picture = Bitmap.createBitmap(SIDE, SIDE, Bitmap.Config.ARGB_8888);
            draw(id, new LocketBoothArt(new Canvas(picture), SIDE));
            frame = new Frame(picture, true);
        }
        cached = frame;
        cachedId = id;
        return frame;
    }

    static boolean hasOwn(Context context) {
        return file(context).isFile();
    }

    /** Keeps a picture of the user as their frame. Worker thread. */
    static void importOwn(Context context, Uri uri) throws IOException {
        Bitmap source = LocketBitmapLoader.decodeOriented(context, uri, SIDE);
        if (source == null) {
            throw new IOException("picture not readable");
        }
        float scale = Math.min(1f, SIDE / (float) Math.max(source.getWidth(), source.getHeight()));
        int w = Math.max(1, Math.round(source.getWidth() * scale));
        int h = Math.max(1, Math.round(source.getHeight() * scale));
        Bitmap picture = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
        new Canvas(picture).drawBitmap(source, null, new RectF(0f, 0f, w, h),
                new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG));
        source.recycle();
        File target = file(context);
        File folder = target.getParentFile();
        if (folder != null && !folder.isDirectory() && !folder.mkdirs()) {
            throw new IOException("no folder for the frame");
        }
        File part = new File(folder, target.getName() + ".part");
        try (FileOutputStream out = new FileOutputStream(part)) {
            if (!picture.compress(Bitmap.CompressFormat.PNG, 100, out)) {
                throw new IOException("picture not saved");
            }
        }
        picture.recycle();
        if (!part.renameTo(target)) {
            throw new IOException("picture not stored");
        }
        synchronized (LocketWidgetFrames.class) {
            cached = null;
            cachedId = null;
        }
    }

    private static File file(Context context) {
        return new File(new File(context.getFilesDir(), "zaxor_widget"), "frame.png");
    }

    /** {@code true} when the middle of the picture lets the photo through. */
    private static boolean isSeeThrough(Bitmap picture) {
        int n = 40;
        Bitmap small = Bitmap.createScaledBitmap(picture, n, n, true);
        int[] argb = new int[n * n];
        small.getPixels(argb, 0, n, 0, 0, n, n);
        return isClearInside(argb, n);
    }

    static boolean isClearInside(int[] argb, int n) {
        int clear = 0;
        int all = 0;
        for (int y = n / 4; y < n - n / 4; y++) {
            for (int x = n / 4; x < n - n / 4; x++) {
                all++;
                if (argb[y * n + x] >>> 24 < 100) {
                    clear++;
                }
            }
        }
        return clear * 2 > all;
    }

    static String name(String id) {
        switch (id) {
            case "cats":
                return LocketI18n.tr("Mèo ló đầu", "Peeking cats");
            case "blossom":
                return LocketI18n.tr("Hoa đào", "Peach blossom");
            case "christmas":
                return LocketI18n.tr("Giáng sinh", "Christmas");
            case "bow":
                return LocketI18n.tr("Nơ hồng", "Pink bow");
            case OWN:
                return LocketI18n.tr("Ảnh của bạn", "Your picture");
            default:
                return LocketI18n.tr("Không khung", "No frame");
        }
    }

    // ---------------------------------------------------------------------------------------------- drawn frames

    /** Only the lower part and the edges, because the clock is at the top. */
    private static void draw(String id, LocketBoothArt a) {
        switch (id) {
            case "cats":
                a.sticker(0.800f, 0.855f, 0.300f, 0f, 0.016f, LocketBoothStickers::gingerCat);
                a.sticker(0.560f, 0.885f, 0.230f, 0f, 0.016f, LocketBoothStickers::greyCat);
                break;
            case "blossom":
                a.outline(a.smooth(false, 1.020f, 0.520f, 0.955f, 0.700f, 0.860f, 0.850f, 0.640f, 0.960f), 0.020f, 0xFF5A332C);
                for (float[] f : new float[][]{{0.890f, 0.830f, 0.095f, 12f}, {0.955f, 0.660f, 0.070f, -10f},
                        {0.750f, 0.915f, 0.068f, 50f}, {0.620f, 0.955f, 0.046f, 20f}, {0.970f, 0.540f, 0.044f, 30f}}) {
                    a.light(f[0] + 0.005f, f[1] + 0.010f, f[2] * 1.15f, 0x59702838);
                    a.blossom(f[0], f[1], f[2], f[3], 0xFFF79DB0, 0xFFB23A57);
                }
                break;
            case "christmas":
                a.sticker(0.835f, 0.820f, 0.270f, 10f, 0.016f, LocketBoothStickers::gingerbread);
                a.sticker(0.600f, 0.890f, 0.200f, -6f, 0.016f,
                        b -> LocketBoothStickers.gift(b, 0xFFF0605C, 0xFFB3242C, 0xFFFFE9A8, 0xFFE0A83C));
                a.sticker(0.930f, 0.590f, 0.150f, 14f, 0.016f, LocketBoothStickers::candyCane);
                break;
            default:
                a.sticker(0.815f, 0.850f, 0.300f, -8f, 0f,
                        b -> LocketBoothStickers.bow(b, 0.5f, 0.42f, 0.92f, 0xFFFFC2D6, 0xFFE96E9A));
                a.heart(0.610f, 0.920f, 0.052f, -14f, 0xFFF2709C);
                a.heart(0.945f, 0.650f, 0.044f, 16f, 0xFFF2709C);
                break;
        }
    }
}
