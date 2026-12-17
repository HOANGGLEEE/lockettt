// extensions/locket/src/main/java/app/zaxor/extension/locket/LocketBoothPictures.java
// Java / Android API 26+ / Photobooth frames that come with the mod as painted pictures

package app.zaxor.extension.locket;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;

import java.io.IOException;
import java.io.InputStream;
import java.util.Arrays;
import java.util.List;

/**
 * Painted frames for special days. The patch puts the pictures, with see-through cells, into the app's assets
 * (BurstPhotoboothPatch, BOOTH_PICTURES); the cells here are the see-through areas of those files.
 */
final class LocketBoothPictures {

    static final String FOLDER = "zaxor/booth/";

    private LocketBoothPictures() {
    }

    static LocketBoothFrames.Group group() {
        return new LocketBoothFrames.Group("Ngày đặc biệt", "Special days",
                frame("sinh_nhat", "Sinh nhật", "Birthday", LocketBoothPictures::birthday, four()),
                frame("tot_nghiep", "Tốt nghiệp", "Graduation", LocketBoothPictures::graduation, four()),
                frame("ban_than", "Hội bạn thân", "Best friends", LocketBoothPictures::friends, four()),
                frame("thu_cung", "Cưng xỉu", "Pets", LocketBoothPictures::pets,
                        cell(0.0700f, 0.0700f, 0.4875f, 0.8500f),
                        cell(0.5125f, 0.0700f, 0.9300f, 0.4475f),
                        cell(0.5125f, 0.4725f, 0.9300f, 0.8500f)),
                frame("di_bien", "Mùa hè rực rỡ", "Summer by the sea", LocketBoothPictures::beach,
                        cell(0.0700f, 0.0700f, 0.9300f, 0.8500f)));
    }

    private static LocketBoothFrame.Cell[] four() {
        return new LocketBoothFrame.Cell[]{
                cell(0.0700f, 0.0700f, 0.4875f, 0.4475f), cell(0.5125f, 0.0700f, 0.9300f, 0.4475f),
                cell(0.0700f, 0.4725f, 0.4875f, 0.8500f), cell(0.5125f, 0.4725f, 0.9300f, 0.8500f)};
    }

    /** A little larger than the see-through area, because the picture lies over the photos anyway. */
    private static LocketBoothFrame.Cell cell(float left, float top, float right, float bottom) {
        return LocketBoothFrame.Cell.rect(left - 0.002f, top - 0.002f, right + 0.002f, bottom + 0.002f, 0f);
    }

    private static LocketBoothFrame frame(String id, String vi, String en, LocketBoothArt.Draw stickers,
                                          LocketBoothFrame.Cell... cells) {
        List<LocketBoothFrame.Cell> places = Arrays.asList(cells);
        return new LocketBoothFrame(id, vi, en, places, false, new LocketBoothFrame.Painter() {
            @Override
            public void background(LocketBoothArt art) {
                // First the shadow on the photos, so that the picture lies over it.
                art.sunken(places, 0.009f, 0x66201410);
                Bitmap picture = read(id, art.s);
                art.canvas.drawBitmap(picture, null, new RectF(0f, 0f, art.s, art.s),
                        new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG));
                picture.recycle();
            }

            @Override
            public void decoration(LocketBoothArt art) {
                stickers.on(art);
            }
        });
    }

    // ---------------------------------------------------------------------------------- signs and stickers

    private static void birthday(LocketBoothArt a) {
        // A cloth ribbon with folded ends.
        for (int side = -1; side <= 1; side += 2) {
            float in = 0.5f + side * 0.255f;
            float out = 0.5f + side * 0.375f;
            Path tail = a.through(in, 0.898f, out, 0.892f, 0.5f + side * 0.345f, 0.938f, out, 0.984f, in, 0.988f);
            a.glow(tail, 0.004f, 0.006f, 0x40602030);
            a.tint(tail, 0xFFF08AA4, 0xFFC94A6E);
            a.shape(a.through(0.5f + side * 0.300f, 0.968f, in, 0.968f, in, 0.988f), 0xFF8E2A4A);
        }
        Path band = new Path();
        band.moveTo(0.200f * a.s, 0.884f * a.s);
        band.quadTo(0.500f * a.s, 0.852f * a.s, 0.800f * a.s, 0.884f * a.s);
        band.lineTo(0.800f * a.s, 0.970f * a.s);
        band.quadTo(0.500f * a.s, 0.938f * a.s, 0.200f * a.s, 0.970f * a.s);
        band.close();
        a.glow(band, 0.006f, 0.008f, 0x66602030);
        a.tint(band, 0xFFFFFDF8, 0xFFFBE3DC);
        for (float y : new float[]{0.892f, 0.962f}) {
            Path seam = new Path();
            seam.moveTo(0.210f * a.s, y * a.s);
            seam.quadTo(0.500f * a.s, (y - 0.031f) * a.s, 0.790f * a.s, y * a.s);
            a.dashed(seam, 0.0024f, 0.007f, 0.007f, true, 0xFFE8809C);
        }
        a.script("Mừng sinh nhật", 0.500f, 0.935f, 0.098f, 0xFFB82E52);
        a.sticker(0.500f, 0.452f, 0.200f, 0f, 0.016f, LocketBoothDayStickers::birthdayCake);
        a.sticker(0.155f, 0.404f, 0.185f, -6f, 0.014f, LocketBoothDayStickers::partyBear);
        a.sticker(0.850f, 0.404f, 0.180f, 6f, 0.014f, LocketBoothDayStickers::partyCat);
        a.sticker(0.110f, 0.795f, 0.165f, -9f, 0.016f,
                b -> LocketBoothStickers.gift(b, 0xFF9ED8F0, 0xFF4C9CCB, 0xFFFFE9A8, 0xFFE0A83C));
        a.sticker(0.895f, 0.795f, 0.155f, 8f, 0.016f, LocketBoothDayStickers::cupcake);
    }

    private static void graduation(LocketBoothArt a) {
        // A small blackboard with a wooden edge.
        a.turned(0.5f, 0.925f, -1f, () -> {
            a.shadow(0.206f, 0.872f, 0.800f, 0.990f, 0f, 0.008f, 0xB3000000);
            a.panel(0.200f, 0.864f, 0.800f, 0.984f, 0.010f, 0xFFD9A066, 0xFF95602F);
            a.stroke(0.206f, 0.869f, 0.794f, 0.869f, 0.0016f, 0x80FFE3B8);
            a.panel(0.214f, 0.878f, 0.786f, 0.970f, 0.004f, 0xFF3A6B58, 0xFF234538);
            a.light(0.320f, 0.930f, 0.110f, 0x1FFFFFFF);
            a.light(0.640f, 0.905f, 0.140f, 0x1AFFFFFF);
            a.stroke(0.690f, 0.976f, 0.725f, 0.976f, 0.0070f, 0xFFFFFFFF);
            a.stroke(0.735f, 0.976f, 0.755f, 0.976f, 0.0070f, 0xFFFFD98A);
            a.hand = LocketBoothArt.SCHOOL;
            a.script("Tốt nghiệp rồi!", 0.500f, 0.934f, 0.077f, 0xFFF6F4E8);
        });
        a.sticker(0.500f, 0.425f, 0.225f, 0f, 0.014f, LocketBoothDayStickers::graduateBear);
        a.sticker(0.118f, 0.782f, 0.185f, -5f, 0.014f, LocketBoothDayStickers::books);
        a.sticker(0.890f, 0.785f, 0.165f, 7f, 0.014f, LocketBoothDayStickers::medal);
        for (float[] spark : new float[][]{{0.395f, 0.345f, 0.022f}, {0.612f, 0.335f, 0.030f}, {0.640f, 0.395f, 0.014f}, {0.085f, 0.095f, 0.026f},
                {0.915f, 0.095f, 0.026f}}) {
            a.light(spark[0], spark[1], spark[2] * 1.2f, 0x80FFE3A0);
            a.sparkle(spark[0], spark[1], spark[2], 0xFFFFF0B8);
        }
    }

    private static void friends(LocketBoothArt a) {
        // A strip torn out of a school notebook, held by tape.
        a.turned(0.5f, 0.925f, 1.2f, () -> {
            float[] edge = new float[2 * 34];
            for (int i = 0; i < 17; i++) {
                edge[i * 2] = 0.205f + i * 0.0369f;
                edge[i * 2 + 1] = 0.870f + (i * 7 % 5) * 0.0011f;
                edge[34 + i * 2] = 0.795f - i * 0.0369f;
                edge[34 + i * 2 + 1] = 0.982f + (i * 5 % 4) * 0.0022f;
            }
            Path paper = a.through(edge);
            a.glow(paper, 0.006f, 0.008f, 0x66301850);
            a.tint(paper, 0xFFFFFFFF, 0xFFF6F2E6);
            a.canvas.save();
            a.canvas.clipPath(paper);
            for (int i = 0; i < 16; i++) {
                a.stroke(0.19f, 0.874f + i * 0.0075f, 0.81f, 0.874f + i * 0.0075f, i % 4 == 0 ? 0.0011f : 0.0006f, i % 4 == 0 ? 0x806FA0DC : 0x596FA0DC);
            }
            for (int i = 0; i < 84; i++) {
                a.stroke(0.19f + i * 0.0075f, 0.86f, 0.19f + i * 0.0075f, 1f, i % 4 == 0 ? 0.0011f : 0.0006f, i % 4 == 0 ? 0x806FA0DC : 0x596FA0DC);
            }
            a.stroke(0.250f, 0.86f, 0.250f, 1f, 0.0020f, 0xCCEE6A74);
            a.canvas.restore();
            a.hand = LocketBoothArt.BRUSH;
            a.script("Hội bạn thân", 0.520f, 0.952f, 0.096f, 0xFF2C3F93);
        });
        LocketBoothFrames.patternedTape(a, 0.212f, 0.885f, 0.085f, -38f, 0xE6FBD86B, true);
        LocketBoothFrames.patternedTape(a, 0.790f, 0.888f, 0.085f, 40f, 0xE6FF9DC2, false);
        a.sticker(0.500f, 0.420f, 0.300f, 0f, 0.012f, LocketBoothDayStickers::friends);
        a.sticker(0.112f, 0.785f, 0.180f, -9f, 0.014f, b -> LocketBoothStickers.camera(b, 0xFFB5E8F0, 0xFF5FB0CC));
        a.sticker(0.892f, 0.775f, 0.190f, 8f, 0.014f, LocketBoothStickers::bubbleTea);
        a.sticker(0.888f, 0.112f, 0.130f, 14f, 0.018f, b -> LocketBoothDayStickers.shinyStar(b, 0xFFFFE98A, 0xFFFFB02E));
    }

    private static void pets(LocketBoothArt a) {
        // The lettering stands on a big bone.
        a.turned(0.5f, 0.925f, -1.5f, () -> {
            for (int pass = 0; pass < 3; pass++) {
                float more = pass == 0 ? 0.0040f : 0f;
                int color = pass == 0 ? 0xFF9A6236 : 0xFFFFF8E8;
                if (pass == 2) {
                    a.light(0.270f, 0.898f, 0.060f, 0xFFFFFFFF);
                    break;
                }
                if (pass == 0) {
                    a.shadow(0.235f, 0.892f, 0.775f, 0.976f, 0f, 0.010f, 0x80603818);
                }
                a.box(0.225f - more, 0.880f - more, 0.775f + more, 0.968f + more, 0.018f, color);
                for (float x : new float[]{0.212f, 0.788f}) {
                    a.dot(x, 0.893f, 0.0330f + more, color);
                    a.dot(x, 0.955f, 0.0330f + more, color);
                }
            }
            a.hand = LocketBoothArt.PEN;
            a.script("Cưng xỉu", 0.500f, 0.950f, 0.108f, 0xFF8A4B22);
        });
        a.sticker(0.845f, 0.418f, 0.190f, 4f, 0.014f, LocketBoothStickers::greyCat);
        a.sticker(0.140f, 0.790f, 0.195f, -5f, 0.014f, LocketBoothStickers::bunny);
        a.sticker(0.500f, 0.470f, 0.135f, -10f, 0.016f, LocketBoothDayStickers::fish);
        a.sticker(0.885f, 0.795f, 0.175f, 4f, 0.014f, LocketBoothDayStickers::foodBowl);
    }

    private static void beach(LocketBoothArt a) {
        // A wooden sign.
        a.turned(0.5f, 0.922f, -1.4f, () -> {
            Path wood = a.smooth(true, 0.205f, 0.872f, 0.350f, 0.866f, 0.500f, 0.871f, 0.660f, 0.865f, 0.795f, 0.871f, 0.806f, 0.900f, 0.797f, 0.925f,
                    0.808f, 0.955f, 0.796f, 0.979f, 0.650f, 0.984f, 0.500f, 0.979f, 0.340f, 0.985f, 0.204f, 0.979f, 0.194f, 0.950f, 0.204f, 0.925f,
                    0.192f, 0.898f);
            a.glow(wood, 0.008f, 0.009f, 0x80402410);
            a.tint(wood, 0xFFE0B078, 0xFFB0743C);
            a.canvas.save();
            a.canvas.clipPath(wood);
            for (int i = 0; i < 9; i++) {
                float y = 0.874f + i * 0.0130f;
                a.outline(a.smooth(false, 0.19f, y, 0.34f, y + 0.003f * (i % 3 - 1), 0.52f, y + 0.002f, 0.68f, y - 0.003f, 0.81f, y + 0.001f), 0.0013f, 0x668A4E1E);
            }
            a.outline(a.smooth(false, 0.19f, 0.869f, 0.50f, 0.874f, 0.81f, 0.868f), 0.0040f, 0x66FFE8C4);
            a.canvas.restore();
            for (float x : new float[]{0.222f, 0.778f}) {
                a.ball(x, 0.925f, 0.0075f, 0xFFE8ECF0, 0xFF6A6E76);
            }
            a.script("Mùa hè rực rỡ", 0.502f, 0.953f, 0.098f, 0x80502810);
            a.script("Mùa hè rực rỡ", 0.500f, 0.950f, 0.098f, 0xFFFFF9EC);
        });
        a.light(0.860f, 0.125f, 0.160f, 0x66FFE27A);
        a.sticker(0.860f, 0.125f, 0.230f, 8f, 0.012f, LocketBoothDayStickers::coolSun);
        a.sticker(0.165f, 0.775f, 0.230f, -5f, 0.012f, LocketBoothDayStickers::swimmer);
        a.sticker(0.868f, 0.760f, 0.225f, 6f, 0.012f, LocketBoothDayStickers::coconut);
        a.sticker(0.660f, 0.815f, 0.145f, 6f, 0.014f, LocketBoothDayStickers::crab);
        a.sticker(0.345f, 0.822f, 0.110f, 0f, 0.016f, LocketBoothDayStickers::beachBall);
        a.sticker(0.105f, 0.470f, 0.130f, -14f, 0.016f, LocketBoothDayStickers::iceCream);
        a.sticker(0.908f, 0.500f, 0.130f, 14f, 0.016f, LocketBoothDayStickers::watermelon);
    }

    /** The picture, for a thumbnail only as large as it needs to be. */
    private static Bitmap read(String id, float side) {
        Context context = LocketPatchesSettings.getAppContext();
        if (context == null) {
            throw new IllegalStateException("no context for " + id);
        }
        BitmapFactory.Options options = new BitmapFactory.Options();
        options.inSampleSize = side <= LocketBooth.PHOTO_SIDE / 2f ? 2 : 1;
        options.inScaled = false;
        try (InputStream in = context.getAssets().open(FOLDER + id + ".webp")) {
            Bitmap picture = BitmapFactory.decodeStream(in, null, options);
            if (picture == null) {
                throw new IllegalStateException("picture not readable: " + id);
            }
            return picture;
        } catch (IOException e) {
            throw new IllegalStateException("picture missing: " + id, e);
        }
    }
}
