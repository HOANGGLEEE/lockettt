// extensions/locket/src/main/java/app/zaxor/extension/locket/LocketBoothFrames.java
// Java / Android API 26+ / The photobooth frames that come with the mod

package app.zaxor.extension.locket;

import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Date;
import java.util.List;
import java.util.Locale;

/**
 * The built-in frames; those in LocketBoothPictures are painted pictures, the others are drawn here. Locket rounds the corners of every picture with about 14 % of its side, so
 * nothing that matters lies closer than 5 % to a corner.
 */
final class LocketBoothFrames {

    static final class Group {
        final String titleVi;
        final String titleEn;
        final List<LocketBoothFrame> frames;

        Group(String titleVi, String titleEn, LocketBoothFrame... frames) {
            this.titleVi = titleVi;
            this.titleEn = titleEn;
            this.frames = Collections.unmodifiableList(Arrays.asList(frames));
        }

        String title() {
            return LocketI18n.tr(titleVi, titleEn);
        }
    }

    private static final Paint.Align LEFT = Paint.Align.LEFT;
    private static final Paint.Align CENTER = Paint.Align.CENTER;
    private static final Paint.Align RIGHT = Paint.Align.RIGHT;

    private static volatile List<Group> groups;

    private LocketBoothFrames() {
    }

    static List<Group> groups() {
        List<Group> made = groups;
        if (made == null) {
            made = Collections.unmodifiableList(Arrays.asList(
                    LocketBoothPictures.group(),
                    new Group("Theo mùa", "Seasonal", christmas(), snowNight(), tet(), peachBlossom()),
                    new Group("4 ảnh", "4 photos", classic(), darkroom(), film(), gold(), strawberry(), sweet(),
                            sky(), stars(), notebook(), strips()),
                    new Group("2–3 ảnh", "2–3 photos", polaroidPair(), comic(), three(), ticket()),
                    new Group("1 ảnh", "1 photo", polaroid(), newspaper(), wanted(), magazine(), camcorder(),
                            neon(), planeWindow())));
            groups = made;
        }
        return made;
    }

    static LocketBoothFrame find(String id) {
        for (Group group : groups()) {
            for (LocketBoothFrame frame : group.frames) {
                if (frame.id.equals(id)) {
                    return frame;
                }
            }
        }
        return null;
    }

    // ----------------------------------------------------------------------------------------------- layouts

    private static List<LocketBoothFrame.Cell> cells(LocketBoothFrame.Cell... cells) {
        return new ArrayList<>(Arrays.asList(cells));
    }

    /** Equal cells in rows and columns inside the given area. */
    static List<LocketBoothFrame.Cell> grid(int columns, int rows, float l, float t, float r, float b, float gap,
                                            float corner) {
        List<LocketBoothFrame.Cell> cells = new ArrayList<>(columns * rows);
        float w = (r - l - gap * (columns - 1)) / columns;
        float h = (b - t - gap * (rows - 1)) / rows;
        for (int y = 0; y < rows; y++) {
            for (int x = 0; x < columns; x++) {
                float left = l + x * (w + gap);
                float top = t + y * (h + gap);
                cells.add(LocketBoothFrame.Cell.rect(left, top, left + w, top + h, corner));
            }
        }
        return cells;
    }

    private static LocketBoothFrame frame(String id, String vi, String en, List<LocketBoothFrame.Cell> cells,
                                          LocketBoothArt.Draw background,
                                          LocketBoothArt.Draw decoration) {
        return new LocketBoothFrame(id, vi, en, cells, true, new LocketBoothFrame.Painter() {
            @Override
            public void background(LocketBoothArt art) {
                background.on(art);
            }

            @Override
            public void decoration(LocketBoothArt art) {
                if (decoration != null) {
                    decoration.on(art);
                }
            }
        });
    }

    private static String today(String pattern) {
        return new SimpleDateFormat(pattern, Locale.US).format(new Date());
    }

    // ---------------------------------------------------------------------------------------------- seasonal

    private static LocketBoothFrame christmas() {
        List<LocketBoothFrame.Cell> cells = grid(2, 2, 0.085f, 0.132f, 0.915f, 0.840f, 0.036f, 0.024f);
        return frame("noel", "Giáng sinh", "Christmas", cells, a -> {
            a.fade(0xFF2B7A58, 0xFF0F3B2A, 0f, 0f, 0.6f, 1f);
            a.gingham(14, 0x14F6EBD3);
            a.bokeh(26, 0.020f, 0.075f, 4L, 0x52FFE3A0, 0x3DFF9A80, 0x40FFFFFF);
            a.specks(90, 0.0036f, 0xB3FFFFFF, 19L);
            a.grain(16, 1L);
            a.vignette(0x8006170F);
            a.cellShadow(cells, 0.018f, 0.014f, 0x80061A10);
            a.behindCells(cells, 0.017f, 0xFFFFFFFF);
            for (LocketBoothFrame.Cell cell : cells) {
                a.dashed(LocketBoothFrame.path(cell, a.s, 0.011f * a.s), 0.012f, 0.017f, 0.017f, false, 0xFFD8343A);
            }
            a.behindCells(cells, 0.005f, 0xFFFFFBF2);
        }, a -> {
            a.sunken(cells, 0.006f, 0x4D000000);
            // A string of lights over the top row.
            Path wire = new Path();
            wire.moveTo(0f, 0.040f * a.s);
            int[] colors = {0xFFFFC23D, 0xFFFF5F57, 0xFF6FD39B, 0xFF7CC4FF, 0xFFFFE9B8};
            for (int i = 0; i < 4; i++) {
                wire.quadTo((i * 0.25f + 0.125f) * a.s, 0.118f * a.s, (i + 1) * 0.25f * a.s, 0.040f * a.s);
            }
            a.outline(wire, 0.0040f, 0xFF0B2419);
            for (int i = 0; i < 16; i++) {
                float part = (i % 4 + 0.5f) / 4f;
                LocketBoothStickers.bulb(a, (i / 4 + part) * 0.25f, 0.046f + 0.078f * 2f * part * (1f - part), 0.026f,
                        colors[i % colors.length]);
            }
            a.sticker(0.118f, 0.150f, 0.190f, -24f, 0f, LocketBoothStickers::santaHat);
            a.sticker(0.500f, 0.488f, 0.180f, 0f, 0f, LocketBoothStickers::holly);
            a.sticker(0.905f, 0.790f, 0.190f, 10f, 0.016f, LocketBoothStickers::gingerbread);
            a.sticker(0.085f, 0.800f, 0.160f, -8f, 0.016f,
                    b -> LocketBoothStickers.gift(b, 0xFFF0605C, 0xFFB3242C, 0xFFFFE9A8, 0xFFE0A83C));
            a.sticker(0.938f, 0.470f, 0.115f, 14f, 0.016f, LocketBoothStickers::candyCane);
            a.scriptWithRim("Giáng sinh an lành", 0.500f, 0.934f, 0.100f, 0xFFC1272F, 0xFFFFF8EA);
        });
    }

    private static LocketBoothFrame snowNight() {
        List<LocketBoothFrame.Cell> cells = grid(2, 2, 0.075f, 0.085f, 0.925f, 0.800f, 0.034f, 0.030f);
        return frame("dem_tuyet", "Đêm tuyết", "Snowy night", cells, a -> {
            a.fade(0xFF0F1B44, 0xFF5B7FC0, 0f, 0f, 0f, 1f);
            // Northern lights.
            for (int i = 0; i < 7; i++) {
                a.light(0.10f + i * 0.14f, 0.20f + (i % 2) * 0.10f, 0.26f, i % 2 == 0 ? 0x3D66E0C0 : 0x3D9A8CFF);
            }
            a.bokeh(22, 0.012f, 0.045f, 8L, 0x66FFFFFF, 0x4DBFD8FF);
            a.specks(170, 0.0040f, 0xD9FFFFFF, 7L);
            a.grain(12, 2L);
            a.cellShadow(cells, 0.010f, 0.016f, 0x80060F2C);
            a.behindCells(cells, 0.009f, 0xFFF3F8FF);
        }, a -> {
            a.sunken(cells, 0.006f, 0x4D0A1638);
            // Snow that settled on the cells and on the ground.
            for (LocketBoothFrame.Cell cell : cells) {
                float l = cell.left - 0.014f;
                float w = cell.width() + 0.028f;
                float t = cell.top;
                a.tint(a.smooth(true, l, t + 0.008f, l + w * 0.06f, t - 0.018f, l + w * 0.30f, t - 0.023f,
                        l + w * 0.62f, t - 0.020f, l + w * 0.94f, t - 0.018f, l + w, t + 0.008f, l + w * 0.92f, t + 0.022f,
                        l + w * 0.83f, t + 0.006f, l + w * 0.70f, t + 0.018f, l + w * 0.56f, t + 0.004f,
                        l + w * 0.42f, t + 0.024f, l + w * 0.28f, t + 0.006f, l + w * 0.14f, t + 0.020f),
                        0xFFFFFFFF, 0xFFD5E5F8);
            }
            a.tint(a.smooth(true, -0.10f, 0.875f, 0.16f, 0.826f, 0.42f, 0.856f, 0.66f, 0.834f, 0.88f, 0.822f,
                    1.10f, 0.860f, 1.10f, 1.10f, -0.10f, 1.10f), 0xFFFFFFFF, 0xFFC9DCF4);
            a.light(0.130f, 0.830f, 0.130f, 0x99FFC76A);
            a.sticker(0.060f, 0.775f, 0.150f, 0f, 0f, LocketBoothStickers::pine);
            a.sticker(0.150f, 0.818f, 0.200f, 0f, 0f, LocketBoothStickers::cabin);
            a.sticker(0.955f, 0.760f, 0.160f, 0f, 0f, LocketBoothStickers::pine);
            a.sticker(0.860f, 0.815f, 0.205f, 4f, 0f, LocketBoothStickers::snowman);
            a.scriptWithRim("Đêm đông ấm áp", 0.495f, 0.934f, 0.092f, 0xFF27488A, 0xFFFFFFFF);
            a.snowflake(0.500f, 0.4425f, 0.050f, 0.0060f, 0xFFFFFFFF);
            a.snowflake(0.038f, 0.350f, 0.026f, 0.0036f, 0xE6FFFFFF);
            a.snowflake(0.965f, 0.560f, 0.026f, 0.0036f, 0xE6FFFFFF);
            a.snowflake(0.500f, 0.040f, 0.022f, 0.0032f, 0xE6FFFFFF);
        });
    }

    private static LocketBoothFrame tet() {
        List<LocketBoothFrame.Cell> cells = grid(2, 2, 0.085f, 0.100f, 0.915f, 0.835f, 0.032f, 0.016f);
        return frame("tet", "Tết sum vầy", "Lunar New Year", cells, a -> {
            a.fade(0xFFE0322C, 0xFF9C0F17, 0f, 0f, 0.4f, 1f);
            // Rows of overlapping waves.
            for (int y = 0; y < 15; y++) {
                for (int x = -1; x < 11; x++) {
                    float cx = (x + (y % 2) * 0.5f + 0.5f) * 0.1f;
                    float cy = y * 0.072f + 0.036f;
                    a.ring(cx, cy, 0.047f, 0.0022f, 0x4DF9CF74);
                    a.ring(cx, cy, 0.031f, 0.0018f, 0x40F9CF74);
                    a.ring(cx, cy, 0.015f, 0.0016f, 0x33F9CF74);
                }
            }
            a.bokeh(18, 0.020f, 0.080f, 6L, 0x59FFD36A, 0x40FFB03A);
            a.grain(14, 3L);
            a.vignette(0x66500006);
            a.cellShadow(cells, 0.014f, 0.014f, 0x80400004);
            a.behindCells(cells, 0.013f, 0xFFF9D67C);
            a.behindCells(cells, 0.008f, 0xFFB3191F);
            a.behindCells(cells, 0.0045f, 0xFFFFEFC0);
        }, a -> {
            a.hand = LocketBoothArt.BRUSH;
            a.sunken(cells, 0.006f, 0x4D300004);
            a.light(0.100f, 0.130f, 0.130f, 0x80FFB03A);
            a.light(0.900f, 0.130f, 0.130f, 0x80FFB03A);
            a.sticker(0.092f, 0.120f, 0.190f, -4f, 0f, LocketBoothStickers::lantern);
            a.sticker(0.908f, 0.120f, 0.190f, 4f, 0f, LocketBoothStickers::lantern);
            branch(a, 0.965f, 0.690f, 0.800f, 0.880f);
            branch(a, 0.035f, 0.600f, 0.130f, 0.480f);
            a.blossom(0.905f, 0.800f, 0.052f, 25f, 0xFFFFD23A, 0xFFB4541A);
            a.blossom(0.958f, 0.715f, 0.036f, 0f, 0xFFFFDE66, 0xFFB4541A);
            a.blossom(0.850f, 0.850f, 0.032f, 50f, 0xFFFFDE66, 0xFFB4541A);
            a.blossom(0.962f, 0.860f, 0.030f, 12f, 0xFFFFD23A, 0xFFB4541A);
            a.blossom(0.055f, 0.560f, 0.036f, 8f, 0xFFFFD23A, 0xFFB4541A);
            a.blossom(0.112f, 0.492f, 0.027f, 30f, 0xFFFFDE66, 0xFFB4541A);
            a.sticker(0.500f, 0.467f, 0.120f, 8f, 0.018f, LocketBoothStickers::riceCake);
            a.sticker(0.080f, 0.808f, 0.170f, -14f, 0.014f, LocketBoothStickers::luckyEnvelope);
            a.sparkle(0.500f, 0.048f, 0.034f, 0xFFFFE9A8);
            a.sparkle(0.420f, 0.058f, 0.016f, 0xFFFFE9A8);
            a.sparkle(0.580f, 0.058f, 0.016f, 0xFFFFE9A8);
            a.scriptWithRim("Chúc mừng năm mới", 0.490f, 0.934f, 0.083f, 0xFFC1161E, 0xFFFFEDB8);
        });
    }

    private static void branch(LocketBoothArt a, float x0, float y0, float x1, float y1) {
        Path path = new Path();
        path.moveTo(x0 * a.s, y0 * a.s);
        path.quadTo(x0 * a.s + (x1 - x0) * 0.2f * a.s, y1 * a.s + (y0 - y1) * 0.3f * a.s, x1 * a.s, y1 * a.s);
        a.outline(path, 0.0105f, 0xFF4A210F);
        a.outline(path, 0.0050f, 0xFF7A4226);
    }

    private static LocketBoothFrame peachBlossom() {
        List<LocketBoothFrame.Cell> cells = cells(
                LocketBoothFrame.Cell.rect(0.080f, 0.085f, 0.920f, 0.450f, 0.034f),
                LocketBoothFrame.Cell.rect(0.080f, 0.484f, 0.483f, 0.830f, 0.034f),
                LocketBoothFrame.Cell.rect(0.517f, 0.484f, 0.920f, 0.830f, 0.034f));
        return frame("hoa_dao", "Hoa đào", "Peach blossom", cells, a -> {
            a.fade(0xFFFFF1EE, 0xFFF6B9C6, 0f, 0f, 1f, 1f);
            a.bokeh(30, 0.020f, 0.110f, 12L, 0x73FFFFFF, 0x52FFC2CF, 0x40FFE3C4);
            a.grain(12, 4L);
            a.cellShadow(cells, 0.012f, 0.016f, 0x66B05468);
            a.behindCells(cells, 0.013f, 0xFFFFFFFF);
            for (LocketBoothFrame.Cell cell : cells) {
                a.dashed(LocketBoothFrame.path(cell, a.s, 0.0075f * a.s), 0.0022f, 0.007f, 0.007f, true, 0xFFF2A0B2);
            }
        }, a -> {
            a.hand = LocketBoothArt.PEN;
            a.sunken(cells, 0.005f, 0x40602030);
            Path wood = a.smooth(false, 1.010f, 0.420f, 0.968f, 0.230f, 0.885f, 0.110f, 0.760f, 0.052f, 0.560f, 0.040f);
            a.outline(wood, 0.0140f, 0xFF5A332C);
            a.outline(wood, 0.0060f, 0xFF8C5A4C);
            a.outline(a.smooth(false, 0.880f, 0.107f, 0.830f, 0.150f, 0.760f, 0.165f), 0.0070f, 0xFF6B4036);
            a.outline(a.smooth(false, 0.968f, 0.235f, 0.925f, 0.285f, 0.905f, 0.330f), 0.0070f, 0xFF6B4036);
            a.outline(a.smooth(false, -0.010f, 0.800f, 0.045f, 0.850f, 0.130f, 0.868f, 0.205f, 0.860f), 0.0100f, 0xFF5A332C);
            float[][] flowers = {{0.905f, 0.125f, 0.066f, 12f}, {0.800f, 0.070f, 0.052f, 50f}, {0.695f, 0.050f, 0.038f, 20f},
                    {0.965f, 0.235f, 0.046f, -10f}, {0.755f, 0.165f, 0.036f, 5f}, {0.902f, 0.330f, 0.032f, 40f},
                    {0.600f, 0.036f, 0.026f, 0f}, {0.960f, 0.050f, 0.036f, 33f}, {0.055f, 0.845f, 0.048f, 15f},
                    {0.135f, 0.872f, 0.034f, 48f}, {0.200f, 0.858f, 0.022f, 10f}};
            int[] petals = {0xFFF58CA4, 0xFFFAB0BF, 0xFFF79DB0};
            for (int i = 0; i < flowers.length; i++) {
                float[] f = flowers[i];
                a.light(f[0] + 0.004f, f[1] + 0.008f, f[2] * 1.15f, 0x40702838);
                a.blossom(f[0], f[1], f[2], f[3], petals[i % petals.length], 0xFFB23A57);
            }
            for (float[] bud : new float[][]{{0.835f, 0.148f}, {0.925f, 0.288f}, {0.560f, 0.040f}, {0.085f, 0.866f}}) {
                a.ball(bud[0], bud[1], 0.0125f, 0xFFFFC2CE, 0xFFE0607E);
            }
            for (float[] petal : new float[][]{{0.135f, 0.468f, 35f}, {0.665f, 0.466f, 120f}, {0.870f, 0.905f, 25f},
                    {0.500f, 0.620f, 70f}, {0.045f, 0.300f, 100f}, {0.320f, 0.052f, 15f}, {0.955f, 0.640f, 50f}}) {
                a.leaf(petal[0], petal[1], 0.032f, petal[2], 0xE6F78FA6);
            }
            a.sticker(0.135f, 0.085f, 0.135f, -18f, 0f, b -> LocketBoothStickers.butterfly(b, 0xFFFFE0E6, 0xFFF48BA4));
            a.sticker(0.845f, 0.835f, 0.200f, 5f, 0.014f, LocketBoothStickers::bunny);
            a.scriptWithRim("Xuân về bên nhau", 0.462f, 0.930f, 0.083f, 0xFFB5395A, 0xFFFFFFFF);
        });
    }

    // ---------------------------------------------------------------------------------------------- 4 photos

    private static LocketBoothFrame classic() {
        List<LocketBoothFrame.Cell> cells = grid(2, 2, 0.075f, 0.075f, 0.925f, 0.835f, 0.024f, 0f);
        return frame("co_dien", "Trắng cổ điển", "Classic white", cells, a -> {
            a.fade(0xFFFFFEFB, 0xFFF1EADF, 0f, 0f, 1f, 1f);
            a.grain(12, 5L);
            a.frame(0.040f, 0.040f, 0.960f, 0.960f, 0.110f, 0.0022f, 0xFFCDAE7A);
            a.frame(0.048f, 0.048f, 0.952f, 0.952f, 0.102f, 0.0010f, 0xFFCDAE7A);
            a.cellShadow(cells, 0.002f, 0.012f, 0x66504030);
        }, a -> {
            a.hand = LocketBoothArt.PEN;
            a.sunken(cells, 0.004f, 0x33000000);
            LocketBoothArt.Draw rose = b -> LocketBoothStickers.rose(b, 0.5f, 0.5f, 0.42f, 0xFFFBE3DA, 0xFFE5B3A6);
            LocketBoothArt.Draw daisy = b -> LocketBoothStickers.daisy(b, 0.5f, 0.5f, 0.46f, 0xFFFFFFFF, 0xFFEFE6D8, 0xFFE5B04A);
            a.sticker(0.905f, 0.110f, 0.270f, 96f, 0f, b -> LocketBoothStickers.sprig(b, 0xFFC4D8BC, 0xFF7C9F82));
            a.sticker(0.810f, 0.070f, 0.190f, 140f, 0f, b -> LocketBoothStickers.sprig(b, 0xFFD6DFC2, 0xFF9DB08A));
            a.sticker(0.095f, 0.800f, 0.260f, -84f, 0f, b -> LocketBoothStickers.sprig(b, 0xFFC4D8BC, 0xFF7C9F82));
            a.sticker(0.885f, 0.085f, 0.150f, 0f, 0f, rose);
            a.sticker(0.955f, 0.185f, 0.085f, 0f, 0f, daisy);
            a.sticker(0.775f, 0.058f, 0.070f, 0f, 0f, daisy);
            a.sticker(0.085f, 0.850f, 0.130f, 0f, 0f, rose);
            a.sticker(0.165f, 0.868f, 0.070f, 0f, 0f, daisy);
            a.sticker(0.500f, 0.455f, 0.105f, -8f, 0f, b -> LocketBoothStickers.waxSeal(b, 0xFFD9A7A0, 0xFFA9665F));
            a.script("Khoảnh khắc nhỏ", 0.530f, 0.906f, 0.088f, 0xFF4A3B30);
        });
    }

    private static LocketBoothFrame darkroom() {
        List<LocketBoothFrame.Cell> cells = cells(
                LocketBoothFrame.Cell.tilted(0.095f, 0.115f, 0.475f, 0.425f, -1.6f),
                LocketBoothFrame.Cell.tilted(0.525f, 0.120f, 0.905f, 0.430f, 1.4f),
                LocketBoothFrame.Cell.tilted(0.095f, 0.500f, 0.475f, 0.810f, 1.2f),
                LocketBoothFrame.Cell.tilted(0.525f, 0.495f, 0.905f, 0.805f, -1.5f));
        return frame("phong_toi", "Phòng tối", "Darkroom", cells, a -> {
            a.fade(0xFF5A0D0C, 0xFF160405, 0f, 0f, 0f, 1f);
            a.light(0.500f, 0.020f, 0.700f, 0xB3FF3A22);
            a.light(0.500f, 0.020f, 0.260f, 0x99FF8A5A);
            a.grain(22, 6L);
            a.vignette(0xB3080102);
            a.cellShadow(cells, 0.018f, 0.018f, 0xB3000000);
            a.behindCells(cells, 0.016f, 0xFFF6EDE4);
            // The red light falls on the prints' white edges as well.
            a.behindCells(cells, 0.016f, 0x33FF5A3C);
        }, a -> {
            a.sunken(cells, 0.005f, 0x59200000);
            // Prints hung up to dry on two strings.
            for (float y : new float[]{0.078f, 0.463f}) {
                Path string = a.smooth(false, -0.02f, y - 0.012f, 0.250f, y + 0.010f, 0.500f, y + 0.014f, 0.750f, y + 0.010f,
                        1.020f, y - 0.012f);
                a.outline(string, 0.0055f, 0xFF2A0C0A);
                a.outline(string, 0.0026f, 0xFFD9A890);
                for (float x : new float[]{0.165f, 0.405f, 0.595f, 0.835f}) {
                    a.sticker(x, y + 0.016f, 0.078f, (x * 100f) % 7f - 3f, 0f, LocketBoothStickers::peg);
                }
            }
            a.box(0.478f, 0f, 0.522f, 0.020f, 0.004f, 0xFF1C1412);
            a.ball(0.500f, 0.036f, 0.026f, 0xFFFFE0C8, 0xFFFF3A22);
            a.sticker(0.125f, 0.878f, 0.150f, -10f, 0f, LocketBoothStickers::canister);
            a.sticker(0.880f, 0.872f, 0.160f, 8f, 0f, b -> LocketBoothStickers.camera(b, 0xFF8A7F7A, 0xFF4A403E));
            a.scriptWithRim("Dưới ánh đèn đỏ", 0.500f, 0.916f, 0.086f, 0xFFFFE9DC, 0xFF6A0F0C);
            // The date a film camera prints into the corner of the last photo.
            a.word(today("''yy MM dd"), 0.890f, 0.785f, 0.025f, LocketBoothArt.MONO, 0.02f, RIGHT, 0xFFFF9A3D);
        });
    }

    private static LocketBoothFrame film() {
        List<LocketBoothFrame.Cell> cells = grid(2, 2, 0.060f, 0.120f, 0.940f, 0.850f, 0.022f, 0.008f);
        return frame("cuon_phim", "Cuộn phim", "Film roll", cells, a -> {
            a.fade(0xFF2C2019, 0xFF120D0A, 0f, 0f, 1f, 1f);
            a.grain(20, 7L);
            // Light that got into the camera.
            a.light(0.020f, 0.520f, 0.420f, 0x99FF6A1F);
            a.light(0.000f, 0.600f, 0.220f, 0x99FFC24A);
            a.light(1.000f, 0.120f, 0.380f, 0x80F0402A);
            a.light(1.020f, 0.060f, 0.180f, 0x99FFB03A);
            for (int i = 0; i < 14; i++) {
                float x = (i + 0.5f) / 14f;
                for (float y : new float[]{0.034f, 0.966f}) {
                    a.box(x - 0.020f, y - 0.016f, x + 0.020f, y + 0.016f, 0.006f, 0x80000000);
                    a.panel(x - 0.019f, y - 0.015f, x + 0.019f, y + 0.015f, 0.006f, 0xFFFFF8EA, 0xFFE3D3B8);
                }
            }
            a.aroundCells(cells, 0.004f, 0.0020f, 0x59FFC98A);
        }, a -> {
            a.sunken(cells, 0.006f, 0x66200C00);
            for (LocketBoothFrame.Cell cell : cells.subList(2, 4)) {
                a.canvas.save();
                a.canvas.clipPath(LocketBoothFrame.path(cell, a.s, 0f));
                a.light(cell == cells.get(2) ? 0.060f : 0.940f, 0.620f, 0.170f, 0x59FF7A2A);
                a.canvas.restore();
            }
            int amber = 0xFFFFB347;
            a.word("LK 400", 0.120f, 0.100f, 0.028f, LocketBoothArt.CONDENSED, 0.10f, LEFT, amber);
            a.word("▸ 12", 0.440f, 0.100f, 0.028f, LocketBoothArt.CONDENSED, 0.06f, LEFT, amber);
            a.word("▸ 12A", 0.820f, 0.100f, 0.028f, LocketBoothArt.CONDENSED, 0.06f, LEFT, amber);
            a.sticker(0.500f, 0.485f, 0.150f, -10f, 0.016f, b -> LocketBoothStickers.camera(b, 0xFFF9C9B6, 0xFFE38C77));
            a.sticker(0.120f, 0.872f, 0.185f, -12f, 0.014f, LocketBoothStickers::canister);
            a.word("13A", 0.925f, 0.908f, 0.028f, LocketBoothArt.CONDENSED, 0.06f, RIGHT, amber);
            a.script("Thước phim của chúng mình", 0.540f, 0.918f, 0.067f, 0xFFFFF1DA);
        });
    }

    private static LocketBoothFrame gold() {
        List<LocketBoothFrame.Cell> cells = grid(2, 2, 0.105f, 0.105f, 0.895f, 0.820f, 0.034f, 0f);
        return frame("hoang_kim", "Hoàng kim", "Gilded", cells, a -> {
            a.fade(0xFF17423A, 0xFF061110, 0f, 0f, 1f, 1f);
            a.light(0.500f, 0.460f, 0.620f, 0x4DE9C46A);
            // Rays behind the cells.
            for (int i = 0; i < 72; i++) {
                double turn = Math.PI * 2 * i / 72;
                a.stroke(0.5f, 0.46f, 0.5f + (float) Math.cos(turn) * 0.80f, 0.46f + (float) Math.sin(turn) * 0.80f,
                        0.0016f, 0x47E9C46A);
            }
            a.bokeh(34, 0.008f, 0.050f, 15L, 0x80FFE3A0, 0x59FFC861, 0x66FFFFFF);
            a.grain(16, 8L);
            a.cellShadow(cells, 0.012f, 0.016f, 0xB3000000);
            a.behindCells(cells, 0.011f, 0xFFE2BC66);
            a.behindCells(cells, 0.0065f, 0xFF0B1916);
            a.behindCells(cells, 0.0030f, 0xFFFFE9B0);
        }, a -> {
            a.hand = LocketBoothArt.SCHOOL;
            a.sunken(cells, 0.006f, 0x59000000);
            int gold = 0xFFE2BC66;
            a.frame(0.048f, 0.048f, 0.952f, 0.952f, 0.095f, 0.0046f, gold);
            a.frame(0.062f, 0.062f, 0.938f, 0.938f, 0.083f, 0.0018f, 0xFFFFE9B0);
            // A fan on the middle of three sides and a gem where the cells meet.
            for (int turn : new int[]{0, 90, 270}) {
                a.turned(0.5f, 0.5f, turn, () -> {
                    for (int i = -4; i <= 4; i++) {
                        double angle = Math.toRadians(i * 20f);
                        float dx = (float) Math.sin(angle);
                        float dy = (float) Math.cos(angle);
                        a.stroke(0.5f, 0.096f, 0.5f + dx * 0.056f, 0.096f - dy * 0.056f, 0.0030f, 0xFFFFE9B0);
                        a.dot(0.5f + dx * 0.062f, 0.096f - dy * 0.062f, 0.0038f, gold);
                    }
                    a.ball(0.5f, 0.096f, 0.0120f, 0xFFFFF3CF, 0xFFC48B26);
                });
            }
            a.star(0.5f, 0.4625f, 0.052f, 4, 0.62f, 0f, 0xFF0B1916);
            a.star(0.5f, 0.4625f, 0.044f, 4, 0.60f, 0f, gold);
            a.star(0.5f, 0.4625f, 0.023f, 4, 0.60f, 0f, 0xFFFFF6DC);
            for (float[] spark : new float[][]{{0.094f, 0.094f, 0.026f}, {0.906f, 0.094f, 0.026f}, {0.085f, 0.840f, 0.030f}, {0.125f, 0.880f, 0.014f},
                    {0.030f, 0.330f, 0.014f}, {0.970f, 0.640f, 0.014f}}) {
                a.light(spark[0], spark[1], spark[2] * 1.3f, 0x80FFE3A0);
                a.sparkle(spark[0], spark[1], spark[2], 0xFFFFF3CF);
            }
            a.sticker(0.880f, 0.785f, 0.240f, 6f, 0f, LocketBoothStickers::champagne);
            a.script("Khoảnh khắc vàng", 0.455f, 0.893f, 0.072f, 0xFFFFE9B0);
        });
    }

    private static LocketBoothFrame strawberry() {
        List<LocketBoothFrame.Cell> cells = grid(2, 2, 0.085f, 0.090f, 0.915f, 0.825f, 0.044f, 0.045f);
        return frame("caro_dau", "Caro dâu", "Strawberry", cells, a -> {
            a.fade(0xFFFFFAF7, 0xFFFFE9EA, 0f, 0f, 0f, 1f);
            a.gingham(18, 0x47F26E86);
            a.grain(10, 9L);
            a.cellShadow(cells, 0.018f, 0.012f, 0x59B04058);
            for (LocketBoothFrame.Cell cell : cells) {
                a.scallops(LocketBoothFrame.path(cell, a.s, 0.012f * a.s), 0.0115f, 0xFFFFFFFF);
            }
            a.behindCells(cells, 0.012f, 0xFFFFFFFF);
            for (LocketBoothFrame.Cell cell : cells) {
                a.dashed(LocketBoothFrame.path(cell, a.s, 0.0085f * a.s), 0.0024f, 0.007f, 0.007f, true, 0xFFF0788C);
            }
        }, a -> {
            a.sunken(cells, 0.005f, 0x40602030);
            LocketBoothArt.Draw daisy = b -> LocketBoothStickers.daisy(b, 0.5f, 0.5f, 0.46f, 0xFFFFFFFF, 0xFFFBE7EA, 0xFFFFC23D);
            LocketBoothArt.Draw berry = b -> LocketBoothStickers.strawberry(b, false);
            a.sticker(0.500f, 0.455f, 0.155f, 6f, 0.020f, b -> LocketBoothStickers.strawberry(b, true));
            a.sticker(0.190f, 0.098f, 0.170f, -4f, 0.014f, LocketBoothStickers::bunny);
            a.sticker(0.925f, 0.470f, 0.135f, 10f, 0.018f, LocketBoothStickers::milk);
            a.sticker(0.895f, 0.800f, 0.185f, 5f, 0.016f, LocketBoothStickers::cakeSlice);
            a.sticker(0.070f, 0.470f, 0.085f, -20f, 0.020f, berry);
            a.sticker(0.075f, 0.835f, 0.110f, -16f, 0.020f, berry);
            a.sticker(0.900f, 0.080f, 0.095f, 0f, 0f, daisy);
            a.sticker(0.830f, 0.050f, 0.060f, 0f, 0f, daisy);
            a.sticker(0.160f, 0.862f, 0.065f, 0f, 0f, daisy);
            a.scriptWithRim("Ngọt như dâu", 0.470f, 0.934f, 0.112f, 0xFFD8324F, 0xFFFFFFFF);
        });
    }

    private static LocketBoothFrame sweet() {
        List<LocketBoothFrame.Cell> cells = cells(
                LocketBoothFrame.Cell.oval(0.100f, 0.085f, 0.475f, 0.445f),
                LocketBoothFrame.Cell.rect(0.525f, 0.085f, 0.900f, 0.445f, 0.070f),
                LocketBoothFrame.Cell.rect(0.100f, 0.485f, 0.475f, 0.840f, 0.070f),
                LocketBoothFrame.Cell.heart(0.512f, 0.485f, 0.908f, 0.855f));
        return frame("ngot_ngao", "Ngọt ngào", "Sweetheart", cells, a -> {
            a.fade(0xFFE6D6FF, 0xFFFFCFE2, 0f, 0f, 1f, 1f);
            a.bokeh(30, 0.020f, 0.100f, 18L, 0x80FFFFFF, 0x59FFD6F0, 0x4DD2C2FF);
            a.dots(16, 0.0060f, 0x8CFFFFFF);
            a.grain(10, 10L);
            a.cellShadow(cells, 0.020f, 0.014f, 0x5990508A);
            for (LocketBoothFrame.Cell cell : cells) {
                a.scallops(LocketBoothFrame.path(cell, a.s, 0.014f * a.s), 0.0125f, 0xFFFFFFFF);
            }
            a.behindCells(cells, 0.014f, 0xFFFFFFFF);
            a.aroundCells(cells, 0.0075f, 0.0024f, 0xFFF6B3D0);
        }, a -> {
            a.hand = LocketBoothArt.SCHOOL;
            a.sunken(cells, 0.005f, 0x40502050);
            a.sticker(0.500f, 0.478f, 0.175f, 0f, 0f,
                    b -> LocketBoothStickers.bow(b, 0.5f, 0.42f, 0.92f, 0xFFFFC2D6, 0xFFE96E9A));
            a.sticker(0.840f, 0.072f, 0.175f, 6f, 0.014f, LocketBoothStickers::bear);
            a.sticker(0.075f, 0.185f, 0.125f, -10f, 0.014f, b -> LocketBoothStickers.heartBalloon(b, 0xFFFF9DB5, 0xFFE0486F));
            a.sticker(0.052f, 0.300f, 0.090f, 8f, 0.014f, b -> LocketBoothStickers.heartBalloon(b, 0xFFD9C2FF, 0xFF9A78E0));
            a.sticker(0.935f, 0.790f, 0.165f, 12f, 0.014f, b -> LocketBoothStickers.lollipop(b, 0xFFFFC2D6, 0xFFE96E9A));
            a.sticker(0.070f, 0.810f, 0.130f, -12f, 0.016f,
                    b -> LocketBoothStickers.gift(b, 0xFFC9B0FF, 0xFF9A78E0, 0xFFFFD6E6, 0xFFF08CB0));
            for (float[] h : new float[][]{{0.955f, 0.470f, 0.036f, 16f}, {0.500f, 0.052f, 0.032f, -8f}, {0.420f, 0.048f, 0.018f, 12f},
                    {0.045f, 0.560f, 0.026f, -20f}, {0.500f, 0.835f, 0.026f, 10f}}) {
                a.heart(h[0] + 0.002f, h[1] + 0.003f, h[2], h[3], 0x40803060);
                a.heart(h[0], h[1], h[2], h[3], 0xFFF2709C);
                a.heart(h[0] - h[2] * 0.06f, h[1] - h[2] * 0.06f, h[2] * 0.55f, h[3], 0x59FFFFFF);
            }
            a.scriptWithRim("Ngọt ngào bên nhau", 0.500f, 0.936f, 0.084f, 0xFFD2457F, 0xFFFFFFFF);
        });
    }

    private static LocketBoothFrame sky() {
        List<LocketBoothFrame.Cell> cells = grid(2, 2, 0.085f, 0.100f, 0.915f, 0.830f, 0.036f, 0.055f);
        return frame("bau_troi", "Bầu trời", "Blue sky", cells, a -> {
            a.fade(0xFF5DAEE8, 0xFFE3F5FB, 0f, 0f, 0f, 1f);
            a.light(0.900f, 0.080f, 0.450f, 0x99FFF3C4);
            a.bokeh(16, 0.050f, 0.160f, 22L, 0x59FFFFFF);
            a.grain(10, 11L);
            a.cloud(0.300f, 0.055f, 0.170f, 0xFFD3EAF8);
            a.cloud(0.965f, 0.400f, 0.150f, 0xFFDDF0FA);
            a.cloud(0.020f, 0.560f, 0.170f, 0xFFE4F3FB);
            a.cellShadow(cells, 0.014f, 0.014f, 0x59205888);
            a.behindCells(cells, 0.013f, 0xFFFFFFFF);
        }, a -> {
            a.hand = LocketBoothArt.BRUSH;
            a.sunken(cells, 0.005f, 0x40103050);
            a.light(0.895f, 0.095f, 0.130f, 0x99FFE27A);
            a.sticker(0.895f, 0.095f, 0.190f, 8f, 0f, LocketBoothStickers::sun);
            a.sticker(0.080f, 0.150f, 0.210f, -5f, 0f, LocketBoothStickers::airBalloon);
            a.sticker(0.500f, 0.470f, 0.190f, 0f, 0f, b -> LocketBoothStickers.cloud(b, true));
            a.dashed(a.smooth(false, 0.520f, 0.052f, 0.600f, 0.030f, 0.660f, 0.062f, 0.625f, 0.085f, 0.610f, 0.050f,
                    0.690f, 0.038f), 0.0032f, 0.009f, 0.009f, true, 0xFFFFFFFF);
            a.sticker(0.728f, 0.040f, 0.072f, 0f, 0f, LocketBoothStickers::paperPlane);
            a.sticker(0.120f, 0.835f, 0.220f, 0f, 0f, LocketBoothStickers::rainbow);
            a.sticker(0.890f, 0.845f, 0.210f, 0f, 0f, b -> LocketBoothStickers.cloud(b, true));
            for (float[] bird : new float[][]{{0.955f, 0.600f}, {0.925f, 0.625f}, {0.968f, 0.640f}}) {
                float x = bird[0];
                float y = bird[1];
                a.outline(a.smooth(false, x - 0.012f, y - 0.004f, x - 0.005f, y - 0.007f, x, y, x + 0.005f, y - 0.007f,
                        x + 0.012f, y - 0.004f), 0.0028f, 0xFF4A7FA8);
            }
            a.scriptWithRim("Hôm nay trời đẹp", 0.500f, 0.934f, 0.088f, 0xFF2371AE, 0xFFFFFFFF);
        });
    }

    private static LocketBoothFrame stars() {
        List<LocketBoothFrame.Cell> cells = grid(2, 2, 0.085f, 0.095f, 0.915f, 0.830f, 0.034f, 0.034f);
        return frame("sao_bac", "Sao bạc", "Silver stars", cells, a -> {
            a.fade(0xFF2A2770, 0xFFB67FE0, 0f, 0f, 0.7f, 1f);
            a.light(0.150f, 0.750f, 0.450f, 0x66FF8AC8);
            a.light(0.900f, 0.250f, 0.450f, 0x665FA8FF);
            a.light(0.500f, 0.480f, 0.350f, 0x40FFFFFF);
            a.specks(230, 0.0022f, 0xD9FFFFFF, 31L);
            a.bokeh(26, 0.008f, 0.030f, 32L, 0xB3FFFFFF, 0x80FFE3F4);
            a.grain(14, 12L);
            a.cellShadow(cells, 0.014f, 0.016f, 0x80100A40);
            a.behindCells(cells, 0.013f, 0xFF9BA2D0);
            a.behindCells(cells, 0.011f, 0xFFFFFFFF);
            a.behindCells(cells, 0.004f, 0xFFC9CEEE);
        }, a -> {
            a.hand = LocketBoothArt.SCHOOL;
            a.sunken(cells, 0.005f, 0x59100A40);
            a.light(0.110f, 0.110f, 0.150f, 0x80FFF0B0);
            a.sticker(0.112f, 0.115f, 0.215f, -6f, 0f, LocketBoothStickers::moonCat);
            a.sticker(0.905f, 0.800f, 0.190f, 8f, 0f, b -> LocketBoothStickers.planet(b, 0xFFFFC2D0, 0xFFD9729A, 0xFFFFE3A0));
            a.sticker(0.945f, 0.365f, 0.105f, -14f, 0f, b -> LocketBoothStickers.planet(b, 0xFFB5E8F0, 0xFF5A9AC8, 0xFFE3D6FF));
            // A shooting star.
            for (int i = 0; i < 14; i++) {
                a.light(0.800f - i * 0.013f, 0.055f + i * 0.0035f, 0.015f - i * 0.0009f, 0xB3FFFFFF);
            }
            a.star(0.805f, 0.052f, 0.026f, 5, 0.48f, 14f, 0xFFFFF0B0);
            a.sparkle(0.500f, 0.4625f, 0.090f, 0xFF7F86C4);
            a.sparkle(0.500f, 0.4625f, 0.078f, 0xFFFFFFFF);
            for (float[] spark : new float[][]{{0.070f, 0.790f, 0.052f}, {0.115f, 0.850f, 0.026f}, {0.070f, 0.460f, 0.034f},
                    {0.930f, 0.560f, 0.030f}, {0.500f, 0.050f, 0.030f}, {0.400f, 0.062f, 0.014f}, {0.955f, 0.185f, 0.024f}}) {
                a.light(spark[0], spark[1], spark[2] * 1.1f, 0x66FFFFFF);
                a.sparkle(spark[0], spark[1], spark[2], 0xFFFFFFFF);
            }
            a.glowingScript("Lấp lánh như sao", 0.480f, 0.926f, 0.090f, 0xCC6F5BE0, 0xFFFFFFFF);
        });
    }

    private static LocketBoothFrame notebook() {
        List<LocketBoothFrame.Cell> cells = cells(
                LocketBoothFrame.Cell.tilted(0.090f, 0.100f, 0.470f, 0.460f, -2.6f),
                LocketBoothFrame.Cell.tilted(0.530f, 0.085f, 0.910f, 0.445f, 2.0f),
                LocketBoothFrame.Cell.tilted(0.095f, 0.500f, 0.475f, 0.840f, 1.8f),
                LocketBoothFrame.Cell.tilted(0.530f, 0.495f, 0.910f, 0.835f, -2.2f));
        return frame("giay_o_ly", "Giấy ô ly", "Notebook", cells, a -> {
            a.fade(0xFFFFFEF9, 0xFFF4EFE2, 0f, 0f, 1f, 1f);
            a.grid(30, 0.0011f, 0x4D7FA7D8);
            a.grid(6, 0.0018f, 0x666F9AD0);
            a.stroke(0.050f, 0f, 0.050f, 1f, 0.0024f, 0x80E8707A);
            a.grain(12, 13L);
            a.cellShadow(cells, 0.014f, 0.014f, 0x66404050);
            a.behindCells(cells, 0.015f, 0xFFFFFFFF);
        }, a -> {
            a.hand = LocketBoothArt.SCHOOL;
            a.sunken(cells, 0.004f, 0x33000000);
            patternedTape(a, 0.280f, 0.084f, 0.140f, -7f, 0xE6FBD86B, true);
            patternedTape(a, 0.720f, 0.070f, 0.140f, 5f, 0xE69AD8C0, false);
            patternedTape(a, 0.290f, 0.492f, 0.130f, 6f, 0xE6F7AAB8, false);
            patternedTape(a, 0.720f, 0.486f, 0.130f, -6f, 0xE6A9BDF2, true);
            int ink = 0xFF3B4A8C;
            int red = 0xFFE8596A;
            // Doodles as drawn with a pen: a crown, hearts, an arrow and rays around the photos.
            a.outline(a.through(0.140f, 0.098f, 0.128f, 0.050f, 0.160f, 0.074f, 0.180f, 0.040f, 0.200f, 0.072f, 0.232f, 0.046f,
                    0.222f, 0.094f), 0.0045f, 0xFFF0A92B);
            a.outline(heartLine(a, 0.500f, 0.120f, 0.040f), 0.0040f, red);
            a.outline(heartLine(a, 0.506f, 0.180f, 0.024f), 0.0034f, red);
            a.outline(a.smooth(false, 0.945f, 0.560f, 0.972f, 0.600f, 0.948f, 0.640f, 0.966f, 0.690f), 0.0036f, ink);
            a.outline(a.smooth(false, 0.950f, 0.672f, 0.966f, 0.692f, 0.976f, 0.668f), 0.0036f, ink);
            for (int i = 0; i < 5; i++) {
                double turn = Math.toRadians(-110 + i * 30);
                float dx = (float) Math.cos(turn);
                float dy = (float) Math.sin(turn);
                a.stroke(0.922f + dx * 0.016f, 0.085f + dy * 0.016f, 0.922f + dx * 0.034f, 0.085f + dy * 0.034f, 0.0036f, ink);
            }
            a.sticker(0.500f, 0.470f, 0.150f, -6f, 0.018f, LocketBoothStickers::gingerCat);
            a.sticker(0.905f, 0.870f, 0.160f, 10f, 0f, LocketBoothStickers::coffee);
            a.sticker(0.100f, 0.880f, 0.130f, -10f, 0f, b -> {
                LocketBoothStickers.daisy(b, 0.36f, 0.42f, 0.34f, 0xFFFFFFFF, 0xFFF0E6F4, 0xFFFFC23D);
                LocketBoothStickers.daisy(b, 0.70f, 0.64f, 0.26f, 0xFFFFD6DF, 0xFFF7AFC0, 0xFFFFC23D);
            });
            a.star(0.052f, 0.480f, 0.022f, 5, 0.46f, -12f, 0xFFFBC93F);
            a.star(0.085f, 0.452f, 0.013f, 5, 0.46f, 10f, 0xFFFBC93F);
            a.script("Bọn mình nè!", 0.500f, 0.926f, 0.084f, ink);
        });
    }

    private static Path heartLine(LocketBoothArt a, float x, float y, float size) {
        return LocketBoothArt.heart(new RectF((x - size * 0.5f) * a.s, (y - size * 0.46f) * a.s, (x + size * 0.5f) * a.s,
                (y + size * 0.46f) * a.s));
    }

    /** Paper tape with stripes or dots and torn ends. */
    static void patternedTape(LocketBoothArt a, float x, float y, float width, float angle, int color, boolean stripes) {
        a.turned(x, y, angle, () -> {
            float h = 0.020f;
            float l = x - width * 0.5f;
            float r = x + width * 0.5f;
            Path strip = a.through(l, y - h, r, y - h, r - 0.006f, y - h * 0.5f, r, y, r - 0.006f, y + h * 0.5f, r, y + h,
                    l, y + h, l + 0.006f, y + h * 0.5f, l, y, l + 0.006f, y - h * 0.5f);
            a.shadow(l + 0.003f, y - h + 0.004f, r - 0.003f, y + h + 0.003f, 0f, 0.004f, 0x33302020);
            a.shape(strip, color);
            a.canvas.save();
            a.canvas.clipPath(strip);
            for (int i = 0; i < 9; i++) {
                float at = l + (i + 0.5f) * width / 9f;
                if (stripes) {
                    a.stroke(at - 0.010f, y + h, at + 0.010f, y - h, 0.0040f, 0x99FFFFFF);
                } else {
                    a.dot(at, y + (i % 2 == 0 ? -0.008f : 0.008f), 0.0040f, 0xB3FFFFFF);
                }
            }
            a.canvas.restore();
        });
    }

    private static LocketBoothFrame strips() {
        List<LocketBoothFrame.Cell> cells = grid(4, 1, 0.080f, 0.175f, 0.920f, 0.835f, 0.020f, 0.012f);
        return frame("dai_bon", "Dải 4 ô", "Four strips", cells, a -> {
            // The inside of a photo booth: a striped wall behind a red curtain.
            a.paper(0xFFFFF3DD);
            for (int i = 0; i < 20; i += 2) {
                a.box(i / 20f, 0f, (i + 1) / 20f, 1f, 0f, 0xFFFBE0BE);
            }
            a.grain(14, 14L);
            a.vignette(0x40804020);
            a.cellShadow(cells, 0.012f, 0.014f, 0x66603018);
            a.behindCells(cells, 0.011f, 0xFFFFFFFF);
        }, a -> {
            a.hand = LocketBoothArt.BRUSH;
            a.sunken(cells, 0.005f, 0x40301008);
            a.shadow(0f, 0f, 1f, 0.112f, 0f, 0.016f, 0x66401008);
            for (int i = 0; i < 9; i++) {
                float l = i / 9f;
                float r = (i + 1) / 9f;
                float middle = (l + r) * 0.5f;
                a.tint(a.smooth(true, l - 0.004f, -0.04f, r + 0.004f, -0.04f, r + 0.002f, 0.080f, middle, 0.142f, l - 0.002f, 0.080f),
                        0xFF9E1C22, 0xFFEF4B48);
                a.stroke(middle, 0.010f, middle, 0.110f, 0.0060f, 0x33FFC0A0);
            }
            a.panel(0f, -0.020f, 1f, 0.048f, 0f, 0xFFFFE08A, 0xFFD79A2E);
            for (int i = 0; i < 13; i++) {
                float x = (i + 0.5f) / 13f;
                a.light(x, 0.024f, 0.036f, 0x99FFF6C8);
                a.ball(x, 0.024f, 0.0115f, 0xFFFFFFFF, 0xFFFFE9A0);
            }
            a.sticker(0.500f, 0.132f, 0.170f, -5f, 0.016f, b -> LocketBoothStickers.camera(b, 0xFFFFE0A0, 0xFFF0A94A));
            a.sticker(0.880f, 0.848f, 0.185f, 5f, 0.014f, LocketBoothStickers::pup);
            a.sticker(0.105f, 0.850f, 0.170f, -8f, 0.014f, LocketBoothStickers::greyCat);
            a.star(0.260f, 0.150f, 0.024f, 5, 0.48f, -10f, 0xFFFFC23D);
            a.star(0.745f, 0.150f, 0.024f, 5, 0.48f, 14f, 0xFFFFC23D);
            a.scriptWithRim("Một, hai, ba, cười!", 0.492f, 0.934f, 0.084f, 0xFFC1272F, 0xFFFFFFFF);
        });
    }

    // -------------------------------------------------------------------------------------------- 2-3 photos

    private static LocketBoothFrame polaroidPair() {
        List<LocketBoothFrame.Cell> cells = cells(
                LocketBoothFrame.Cell.tilted(0.085f, 0.185f, 0.455f, 0.575f, -5f),
                LocketBoothFrame.Cell.tilted(0.540f, 0.315f, 0.910f, 0.705f, 5f));
        return frame("polaroid_doi", "Polaroid đôi", "Polaroid duo", cells, a -> {
            // Boards of painted wood.
            for (int i = 0; i < 6; i++) {
                float t = i / 6f;
                a.panel(0f, t, 1f, t + 1f / 6f, 0f, i % 2 == 0 ? 0xFF4C8486 : 0xFF457A7D, i % 2 == 0 ? 0xFF356567 : 0xFF315E61);
                a.stroke(0f, t, 1f, t, 0.0040f, 0x66102A2C);
                a.stroke(0f, t + 0.004f, 1f, t + 0.004f, 0.0016f, 0x40FFFFFF);
                for (int k = 0; k < 5; k++) {
                    float y = t + 0.030f + k * 0.026f;
                    a.outline(a.smooth(false, 0f, y, 0.25f, y + 0.006f * ((i + k) % 3 - 1), 0.55f, y, 0.8f, y - 0.005f, 1f, y),
                            0.0013f, 0x26102A2C);
                }
            }
            a.grain(18, 15L);
            a.light(0.500f, 0.050f, 0.700f, 0x4DFFE0A0);
            a.vignette(0x80081C1E);
            for (LocketBoothFrame.Cell cell : cells) {
                float cx = (cell.left + cell.right) * 0.5f;
                float cy = (cell.top + cell.bottom) * 0.5f;
                a.turned(cx, cy, cell.angle, () -> {
                    a.shadow(cell.left - 0.020f, cell.top - 0.014f, cell.right + 0.036f, cell.bottom + 0.128f, 0f,
                            0.018f, 0x8C000000);
                    a.panel(cell.left - 0.028f, cell.top - 0.028f, cell.right + 0.028f, cell.bottom + 0.115f, 0.006f,
                            0xFFFFFEFA, 0xFFF1EBDF);
                });
            }
        }, a -> {
            a.sunken(cells, 0.005f, 0x4D000000);
            a.turned(0.270f, 0.380f, -5f, () -> a.script("Hai đứa", 0.270f, 0.665f, 0.084f, 0xFF2D3A3C));
            a.turned(0.725f, 0.510f, 5f, () -> a.script(today("dd.MM.yy"), 0.725f, 0.793f, 0.070f, 0xFF2D3A3C));
            // Fairy lights across the top.
            a.outline(a.smooth(false, -0.02f, 0.050f, 0.170f, 0.105f, 0.360f, 0.060f, 0.560f, 0.110f, 0.780f, 0.060f, 1.02f, 0.120f),
                    0.0034f, 0xFF24302E);
            for (float[] at : new float[][]{{0.060f, 0.078f}, {0.170f, 0.105f}, {0.275f, 0.080f}, {0.375f, 0.062f}, {0.470f, 0.090f},
                    {0.570f, 0.110f}, {0.680f, 0.083f}, {0.785f, 0.061f}, {0.890f, 0.085f}}) {
                LocketBoothStickers.bulb(a, at[0], at[1], 0.026f, 0xFFFFC95A);
            }
            a.sticker(0.262f, 0.150f, 0.062f, 0f, 0f, b -> LocketBoothStickers.pin(b, 0xFFFF8A80, 0xFFC1272F));
            a.sticker(0.742f, 0.282f, 0.062f, 0f, 0f, b -> LocketBoothStickers.pin(b, 0xFFFFE08A, 0xFFE09A22));
            a.sticker(0.145f, 0.855f, 0.250f, -14f, 0f, LocketBoothStickers::bouquet);
            a.sticker(0.885f, 0.225f, 0.130f, 12f, 0f, LocketBoothStickers::stamp);
            a.sticker(0.870f, 0.895f, 0.170f, 0f, 0f, LocketBoothStickers::coffee);
            for (float[] h : new float[][]{{0.498f, 0.250f, 0.046f, -14f}, {0.535f, 0.205f, 0.026f, 12f}, {0.455f, 0.770f, 0.036f, 10f}}) {
                a.heart(h[0] + 0.002f, h[1] + 0.004f, h[2], h[3], 0x66000000);
                a.heart(h[0], h[1], h[2], h[3], 0xFFF2706E);
            }
            a.script("Mãi bên nhau nhé", 0.495f, 0.928f, 0.082f, 0xFFFFF4DC);
        });
    }

    private static LocketBoothFrame comic() {
        List<LocketBoothFrame.Cell> cells = cells(
                LocketBoothFrame.Cell.polygon(0.060f, 0.060f, 0.590f, 0.060f, 0.470f, 0.500f, 0.060f, 0.500f),
                LocketBoothFrame.Cell.polygon(0.620f, 0.060f, 0.940f, 0.060f, 0.940f, 0.500f, 0.500f, 0.500f),
                LocketBoothFrame.Cell.polygon(0.060f, 0.530f, 0.940f, 0.530f, 0.940f, 0.940f, 0.060f, 0.940f));
        return frame("truyen_tranh", "Truyện tranh", "Comic", cells, a -> {
            a.fade(0xFFFFE14D, 0xFFFF8A3D, 0f, 0f, 1f, 1f);
            a.dots(46, 0.0052f, 0x66E8483A);
            a.aroundCells(cells, 0f, 0.030f, 0xFFFFFFFF);
        }, a -> {
            a.hand = LocketBoothArt.BRUSH;
            a.aroundCells(cells, 0f, 0.0110f, 0xFF111111);
            // Dots of print in the corners of the panels.
            for (LocketBoothFrame.Cell cell : cells) {
                a.canvas.save();
                a.canvas.clipPath(LocketBoothFrame.path(cell, a.s, 0f));
                for (int y = 0; y < 11; y++) {
                    for (int x = 0; x < 11 - y; x++) {
                        a.dot(cell.right - 0.012f - x * 0.014f - (y % 2) * 0.007f, cell.bottom - 0.012f - y * 0.012f,
                                0.0058f * (1f - (x + y) / 12f), 0xB3111111);
                    }
                }
                a.canvas.restore();
            }
            for (int i = 0; i < 11; i++) {
                float y = 0.545f + i * 0.037f;
                float length = 0.050f + (i % 3) * 0.028f;
                a.shape(a.through(0.066f, y, 0.066f + length, y + 0.004f, 0.066f, y + 0.009f), 0xFF111111);
            }
            a.star(0.768f, 0.513f, 0.150f, 13, 0.72f, 4f, 0xFF111111);
            a.star(0.760f, 0.505f, 0.148f, 13, 0.72f, 4f, 0xFF111111);
            a.star(0.760f, 0.505f, 0.134f, 13, 0.72f, 4f, 0xFFF0402E);
            a.star(0.760f, 0.505f, 0.108f, 13, 0.74f, 10f, 0xFFFFE14D);
            a.turned(0.760f, 0.505f, -9f, () -> {
                a.word("BÙM!", 0.760f, 0.530f, 0.072f, LocketBoothArt.HEAVY, -0.02f, CENTER, 0xFFE0281C);
            });
            a.box(0.088f, 0.086f, 0.358f, 0.154f, 0.012f, 0xFF111111);
            a.box(0.083f, 0.080f, 0.353f, 0.148f, 0.012f, 0xFFFFF3B0);
            a.frame(0.083f, 0.080f, 0.353f, 0.148f, 0.012f, 0.0044f, 0xFF111111);
            a.script("Một ngày nọ…", 0.218f, 0.126f, 0.040f, 0xFF111111);
            // A cat with something to say.
            Path bubble = a.smooth(true, 0.315f, 0.760f, 0.430f, 0.725f, 0.545f, 0.760f, 0.560f, 0.820f, 0.440f, 0.862f, 0.330f, 0.840f,
                    0.262f, 0.868f, 0.296f, 0.815f);
            a.outline(bubble, 0.0120f, 0xFF111111);
            a.shape(bubble, 0xFFFFFFFF);
            a.script("Đẹp quá trời!", 0.432f, 0.812f, 0.048f, 0xFFE0382C);
            a.sticker(0.165f, 0.870f, 0.215f, -4f, 0.018f, LocketBoothStickers::gingerCat);
            a.star(0.905f, 0.095f, 0.036f, 5, 0.48f, 12f, 0xFF111111);
            a.star(0.902f, 0.092f, 0.028f, 5, 0.48f, 12f, 0xFFFFE14D);
        });
    }

    private static LocketBoothFrame three() {
        List<LocketBoothFrame.Cell> cells = cells(
                LocketBoothFrame.Cell.tilted(0.080f, 0.090f, 0.540f, 0.825f, -0.8f),
                LocketBoothFrame.Cell.tilted(0.585f, 0.090f, 0.920f, 0.435f, 1.6f),
                LocketBoothFrame.Cell.tilted(0.585f, 0.480f, 0.920f, 0.825f, -1.4f));
        return frame("ba_o", "Những ngày vui", "Happy days", cells, a -> {
            // A page of a scrapbook: kraft paper with torn pieces on it.
            a.fade(0xFFE3C79E, 0xFFC79F6C, 0f, 0f, 1f, 1f);
            a.grain(24, 16L);
            a.shadow(0.030f, 0.590f, 1.020f, 1.020f, 0f, 0.010f, 0x59502810);
            a.tint(a.smooth(true, -0.05f, 0.600f, 0.12f, 0.585f, 0.30f, 0.606f, 0.52f, 0.582f, 0.74f, 0.600f, 0.90f, 0.572f,
                    1.06f, 0.588f, 1.06f, 1.06f, -0.05f, 1.06f), 0xFFFFF9EC, 0xFFF1E2C8);
            for (int i = 0; i < 12; i++) {
                a.stroke(0f, 0.640f + i * 0.032f, 1f, 0.636f + i * 0.032f, 0.0012f, 0x338A6A48);
            }
            a.turned(0.830f, 0.130f, 5f, () -> {
                a.shadow(0.604f, -0.080f, 1.100f, 0.326f, 0f, 0.008f, 0x59502810);
                a.box(0.600f, -0.080f, 1.100f, 0.320f, 0f, 0xFFF3B9AC);
                for (int y = 0; y < 8; y++) {
                    for (int x = 0; x < 10; x++) {
                        a.dot(0.620f + x * 0.050f + (y % 2) * 0.025f, -0.060f + y * 0.050f, 0.0062f, 0xB3FFFFFF);
                    }
                }
            });
            a.grain(10, 17L);
            a.cellShadow(cells, 0.014f, 0.014f, 0x73402410);
            a.behindCells(cells, 0.014f, 0xFFFFFEFA);
        }, a -> {
            a.hand = LocketBoothArt.PEN;
            a.sunken(cells, 0.004f, 0x40000000);
            patternedTape(a, 0.300f, 0.076f, 0.160f, -4f, 0xE6A9C9A0, true);
            patternedTape(a, 0.760f, 0.074f, 0.130f, 6f, 0xE6FBE3A0, false);
            a.sticker(0.555f, 0.455f, 0.200f, 12f, 0f, LocketBoothStickers::bouquet);
            a.sticker(0.915f, 0.455f, 0.120f, 10f, 0f, LocketBoothStickers::stamp);
            a.sticker(0.075f, 0.810f, 0.220f, -60f, 0f, b -> LocketBoothStickers.sprig(b, 0xFFC4CFA0, 0xFF7F9460));
            a.sticker(0.085f, 0.105f, 0.115f, -20f, 0f, b -> LocketBoothStickers.butterfly(b, 0xFFFFD0A0, 0xFFF08A5C));
            a.sticker(0.895f, 0.855f, 0.115f, 10f, 0f, b -> LocketBoothStickers.waxSeal(b, 0xFFD9735F, 0xFF96392A));
            a.script("Những ngày vui", 0.480f, 0.912f, 0.094f, 0xFF5A3A22);
        });
    }

    private static LocketBoothFrame ticket() {
        List<LocketBoothFrame.Cell> cells = cells(
                LocketBoothFrame.Cell.rect(0.110f, 0.262f, 0.485f, 0.735f, 0.018f),
                LocketBoothFrame.Cell.rect(0.515f, 0.262f, 0.890f, 0.735f, 0.018f));
        return frame("ve_doi", "Vé đôi", "Ticket for two", cells, a -> {
            // A cinema curtain with the ticket in the spotlight.
            for (int i = 0; i < 16; i++) {
                boolean even = i % 2 == 0;
                a.fadeBand(i / 16f, (i + 1) / 16f, even ? 0xFF6A0E16 : 0xFFB3222A, even ? 0xFFB3222A : 0xFF6A0E16);
            }
            a.light(0.500f, 0.480f, 0.700f, 0x66FFC070);
            a.grain(14, 18L);
            a.vignette(0x99200206);
            a.shadow(0.056f, 0.130f, 0.950f, 0.888f, 0f, 0.020f, 0x99000000);
            a.panel(0.050f, 0.120f, 0.950f, 0.870f, 0.024f, 0xFFFFF4DC, 0xFFF1D7A8);
            // The holes along which the stub is torn off.
            for (int i = 0; i < 9; i++) {
                float y = 0.182f + i * 0.0785f;
                a.dot(0.050f, y, 0.0165f, 0xFF8A1A22);
                a.dot(0.950f, y, 0.0165f, 0xFF8A1A22);
            }
            a.frame(0.084f, 0.146f, 0.916f, 0.844f, 0.010f, 0.0030f, 0xFFC0533E);
            a.frame(0.091f, 0.153f, 0.909f, 0.837f, 0.006f, 0.0012f, 0xFFC0533E);
            a.cellShadow(cells, 0.004f, 0.008f, 0x59502010);
            a.aroundCells(cells, 0.005f, 0.0030f, 0xFFC0533E);
        }, a -> {
            a.sunken(cells, 0.005f, 0x4D200404);
            int red = 0xFF9E2228;
            for (int i = 0; i < 12; i++) {
                float x = (i + 0.5f) / 12f;
                a.light(x, 0.055f, 0.050f, 0x99FFE08A);
                a.ball(x, 0.055f, 0.0130f, 0xFFFFFFFF, 0xFFFFD86A);
            }
            a.script("Vé dành cho hai người", 0.500f, 0.232f, 0.076f, red);
            a.script("Ngày " + today("dd.MM.yyyy"), 0.500f, 0.806f, 0.054f, red);
            a.sticker(0.115f, 0.810f, 0.225f, -10f, 0.014f, LocketBoothStickers::popcorn);
            a.sticker(0.880f, 0.815f, 0.205f, 9f, 0.014f, LocketBoothStickers::clapper);
            a.sticker(0.500f, 0.500f, 0.085f, -8f, 0.030f, b -> b.heart(0.5f, 0.5f, 0.86f, 0f, 0xFFE8404A));
            a.star(0.132f, 0.200f, 0.022f, 5, 0.46f, -8f, 0xFFE9A93A);
            a.star(0.868f, 0.200f, 0.022f, 5, 0.46f, 8f, 0xFFE9A93A);
            a.hand = LocketBoothArt.SCHOOL;
            a.glowingScript("Hẹn hò thôi!", 0.500f, 0.952f, 0.068f, 0xB3FF8A2A, 0xFFFFF0C8);
        });
    }

    // ----------------------------------------------------------------------------------------------- 1 photo

    private static LocketBoothFrame polaroid() {
        List<LocketBoothFrame.Cell> cells = cells(LocketBoothFrame.Cell.tilted(0.180f, 0.130f, 0.820f, 0.735f, -2.5f));
        return frame("polaroid", "Polaroid", "Polaroid", cells, a -> {
            // Linen on a table by the window.
            a.fade(0xFFF0DEC4, 0xFFC9A67C, 0f, 0f, 1f, 1f);
            for (int i = 0; i < 120; i++) {
                int thread = i % 2 == 0 ? 0x1FFFFFFF : 0x147A5030;
                a.stroke(i / 120f, 0f, i / 120f, 1f, 0.0012f, thread);
                a.stroke(0f, i / 120f, 1f, i / 120f, 0.0012f, thread);
            }
            a.grain(16, 19L);
            a.light(0.150f, 0.080f, 0.600f, 0x80FFF6DC);
            a.ring(0.905f, 0.880f, 0.085f, 0.0080f, 0x408A5530);
            a.ring(0.903f, 0.882f, 0.079f, 0.0030f, 0x338A5530);
            a.turned(0.500f, 0.435f, -2.5f, () -> {
                a.shadow(0.140f, 0.100f, 0.872f, 0.936f, 0f, 0.022f, 0x80402410);
                a.panel(0.134f, 0.084f, 0.866f, 0.916f, 0.006f, 0xFFFFFEFA, 0xFFF3ECDF);
            });
        }, a -> {
            a.sunken(cells, 0.006f, 0x4D000000);
            a.turned(0.500f, 0.435f, -2.5f, () -> {
                a.script("Một ngày đáng nhớ", 0.490f, 0.834f, 0.094f, 0xFF4A3626);
            });
            patternedTape(a, 0.490f, 0.085f, 0.190f, -5f, 0xE6F7C9B4, true);
            a.sticker(0.915f, 0.580f, 0.300f, 20f, 0f, LocketBoothStickers::bouquet);
            a.sticker(0.090f, 0.230f, 0.260f, 18f, 0f, b -> LocketBoothStickers.sprig(b, 0xFFC4CFA0, 0xFF7F9460));
            a.sticker(0.095f, 0.800f, 0.140f, -10f, 0f, LocketBoothStickers::stamp);
            a.sticker(0.885f, 0.145f, 0.110f, 18f, 0f, b -> LocketBoothStickers.butterfly(b, 0xFFFFE0C0, 0xFFF0A070));
            for (float[] petal : new float[][]{{0.060f, 0.560f, 20f}, {0.110f, 0.600f, 80f}, {0.700f, 0.945f, 10f}, {0.930f, 0.420f, 60f},
                    {0.300f, 0.955f, 150f}}) {
                a.leaf(petal[0], petal[1] + 0.003f, 0.034f, petal[2], 0x40402410);
                a.leaf(petal[0], petal[1], 0.034f, petal[2], 0xFFF0B0A0);
            }
        });
    }

    private static LocketBoothFrame newspaper() {
        List<LocketBoothFrame.Cell> cells = cells(LocketBoothFrame.Cell.rect(0.095f, 0.325f, 0.905f, 0.770f, 0f));
        return frame("bao_in", "Báo in", "Newspaper", cells, a -> {
            a.fade(0xFFF7F0E0, 0xFFE3D5B8, 0f, 0f, 1f, 1f);
            a.grain(26, 20L);
            a.light(0.900f, 0.900f, 0.350f, 0x338A6230);
            a.vignette(0x33704A1C);
        }, a -> {
            a.sunken(cells, 0.005f, 0x40000000);
            int ink = 0xFF1F1B16;
            int red = 0xFFB3342A;
            a.word("Số đặc biệt", 0.120f, 0.078f, 0.020f, LocketBoothArt.PRINT_ITALIC, 0f, LEFT, ink);
            a.word(today("dd.MM.yyyy"), 0.880f, 0.078f, 0.020f, LocketBoothArt.PRINT_ITALIC, 0f, RIGHT, ink);
            a.word("Nhật báo Vui Vẻ", 0.500f, 0.166f, 0.086f, LocketBoothArt.PRINT_BOLD, -0.01f, CENTER, ink);
            a.stroke(0.095f, 0.193f, 0.905f, 0.193f, 0.0052f, ink);
            a.stroke(0.095f, 0.202f, 0.905f, 0.202f, 0.0016f, ink);
            a.word("Tin nóng: người này hôm nay rất vui!", 0.500f, 0.258f, 0.0405f, LocketBoothArt.PRINT_BOLD, -0.01f, CENTER, ink);
            a.word("Ảnh do phóng viên có mặt tại hiện trường ghi lại", 0.500f, 0.300f, 0.0215f, LocketBoothArt.PRINT_ITALIC, 0f, CENTER,
                    0xFF5A5044);
            a.frame(0.095f, 0.325f, 0.905f, 0.770f, 0f, 0.0030f, ink);
            String[][] columns = {
                    {"Chuyện trong ngày", "Theo nguồn tin thân cận,", "nhân vật trong ảnh đã cười", "từ sáng đến tối mà chưa",
                            "có dấu hiệu dừng lại."},
                    {"Dự báo tâm trạng", "Trời nắng đẹp trong lòng,", "khả năng cao được ăn ngon.", "Buồn phiền tan dần về",
                            "chiều và tối cùng ngày."},
                    {"Rao vặt", "Cần tìm người đi chơi,", "không cần kinh nghiệm,", "chỉ cần biết cười và", "biết chụp ảnh đẹp."}};
            for (int column = 0; column < 3; column++) {
                float x = 0.110f + column * 0.270f;
                a.word(columns[column][0], x, 0.808f, 0.0215f, LocketBoothArt.PRINT_BOLD, 0f, LEFT, red);
                for (int row = 1; row < 5; row++) {
                    a.word(columns[column][row], x, 0.812f + row * 0.0235f, 0.0178f, LocketBoothArt.PRINT, 0f, LEFT, 0xFF3A332A);
                }
                if (column > 0) {
                    a.stroke(x - 0.013f, 0.790f, x - 0.013f, 0.912f, 0.0014f, 0x803A332A);
                }
            }
            a.turned(0.760f, 0.700f, -13f, () -> {
                a.box(0.615f, 0.662f, 0.905f, 0.742f, 0.014f, 0xD9FFF6E6);
                a.frame(0.615f, 0.662f, 0.905f, 0.742f, 0.014f, 0.0060f, 0xE6E0382C);
                a.frame(0.624f, 0.671f, 0.896f, 0.733f, 0.009f, 0.0020f, 0xE6E0382C);
                a.script("Đã kiểm chứng", 0.760f, 0.718f, 0.048f, 0xE6E0382C);
            });
            // Somebody read it with a pen in the hand.
            int pen = 0xFF2447B8;
            a.hand = LocketBoothArt.PEN;
            a.turned(0.815f, 0.395f, -6f, () -> a.scriptWithRim("xinh ghê!", 0.765f, 0.385f, 0.066f, pen, 0xE6FFFBF0));
            a.outline(a.smooth(false, 0.735f, 0.405f, 0.690f, 0.425f, 0.662f, 0.462f), 0.0110f, 0xE6FFFBF0);
            a.outline(a.smooth(false, 0.735f, 0.405f, 0.690f, 0.425f, 0.662f, 0.462f), 0.0046f, pen);
            a.outline(a.smooth(false, 0.662f, 0.432f, 0.661f, 0.463f, 0.692f, 0.456f), 0.0046f, pen);
            a.outline(a.smooth(false, 0.560f, 0.271f, 0.640f, 0.276f, 0.730f, 0.268f, 0.820f, 0.274f), 0.0040f, pen);
            a.sticker(0.120f, 0.345f, 0.140f, -8f, 0f, LocketBoothStickers::sun);
        });
    }

    private static LocketBoothFrame wanted() {
        List<LocketBoothFrame.Cell> cells = cells(LocketBoothFrame.Cell.rect(0.205f, 0.255f, 0.795f, 0.710f, 0f));
        return frame("truy_na", "Truy nã", "Wanted", cells, a -> {
            // A poster nailed to a wall of planks.
            for (int i = 0; i < 7; i++) {
                a.fadeBand(i / 7f, (i + 1) / 7f, i % 2 == 0 ? 0xFF7A4A28 : 0xFF6C3F20, i % 2 == 0 ? 0xFF5C3418 : 0xFF70431F);
                a.stroke(i / 7f, 0f, i / 7f, 1f, 0.0050f, 0x991E0E04);
                for (int k = 0; k < 4; k++) {
                    float x = i / 7f + 0.024f + k * 0.030f;
                    a.outline(a.smooth(false, x, 0f, x + 0.006f, 0.3f, x - 0.004f, 0.6f, x + 0.003f, 1f), 0.0014f, 0x401E0E04);
                }
            }
            a.grain(20, 21L);
            Path paper = a.smooth(true, 0.060f, 0.058f, 0.180f, 0.050f, 0.330f, 0.060f, 0.500f, 0.050f, 0.680f, 0.059f, 0.830f, 0.049f,
                    0.942f, 0.060f, 0.950f, 0.200f, 0.940f, 0.360f, 0.951f, 0.520f, 0.941f, 0.700f, 0.950f, 0.850f, 0.938f, 0.942f,
                    0.800f, 0.951f, 0.640f, 0.940f, 0.470f, 0.952f, 0.300f, 0.941f, 0.150f, 0.950f, 0.060f, 0.940f, 0.050f, 0.800f,
                    0.061f, 0.640f, 0.049f, 0.470f, 0.060f, 0.300f, 0.050f, 0.160f);
            a.glow(paper, 0.020f, 0.016f, 0xB3140802);
            a.tint(paper, 0xFFF7DFAE, 0xFFD9AE68);
            a.canvas.save();
            a.canvas.clipPath(paper);
            a.grain(26, 22L);
            a.glow(paper, 0.060f, 0.030f, 0x998A5216);
            for (float[] stain : new float[][]{{0.16f, 0.82f, 0.14f}, {0.88f, 0.24f, 0.12f}, {0.80f, 0.90f, 0.16f}}) {
                a.light(stain[0], stain[1], stain[2], 0x4D8A5216);
            }
            a.canvas.restore();
            a.frame(0.092f, 0.088f, 0.908f, 0.912f, 0.020f, 0.0040f, 0xB34A2E12);
            a.cellShadow(cells, 0.010f, 0.010f, 0x664A2408);
        }, a -> {
            a.hand = LocketBoothArt.BRUSH;
            int ink = 0xFF3A230D;
            a.sunken(cells, 0.006f, 0x59200C00);
            a.script("Truy Nã", 0.500f, 0.188f, 0.122f, ink);
            a.star(0.185f, 0.168f, 0.030f, 5, 0.42f, -10f, 0xFF8A4A1C);
            a.star(0.815f, 0.168f, 0.030f, 5, 0.42f, 10f, 0xFF8A4A1C);
            a.frame(0.205f, 0.255f, 0.795f, 0.710f, 0f, 0.0095f, ink);
            a.frame(0.192f, 0.242f, 0.808f, 0.723f, 0f, 0.0022f, ink);
            a.script("Tội danh: quá dễ thương", 0.455f, 0.776f, 0.053f, ink);
            a.script("Thưởng một ly trà sữa", 0.452f, 0.852f, 0.066f, 0xFF9E2218);
            for (float[] nail : new float[][]{{0.092f, 0.088f}, {0.908f, 0.088f}, {0.092f, 0.912f}, {0.908f, 0.912f}}) {
                a.light(nail[0] + 0.004f, nail[1] + 0.008f, 0.024f, 0x99200C00);
                a.ball(nail[0], nail[1], 0.0135f, 0xFFD9DDE2, 0xFF4A4C52);
            }
            // Holes with a torn, lighter rim.
            for (float[] hole : new float[][]{{0.150f, 0.520f}, {0.865f, 0.400f}, {0.164f, 0.330f}}) {
                a.light(hole[0], hole[1], 0.026f, 0x668A5216);
                a.star(hole[0], hole[1], 0.0165f, 9, 0.72f, hole[0] * 90f, 0xFFFBEBC6);
                a.ball(hole[0], hole[1], 0.0105f, 0xFF140802, 0xFF4A2810);
            }
            a.sticker(0.200f, 0.655f, 0.165f, -14f, 0f, LocketBoothStickers::sheriffStar);
            a.sticker(0.868f, 0.765f, 0.200f, 9f, 0.014f, LocketBoothStickers::bubbleTea);
        });
    }

    private static LocketBoothFrame magazine() {
        List<LocketBoothFrame.Cell> cells = cells(LocketBoothFrame.Cell.rect(0f, 0f, 1f, 1f, 0f));
        return frame("tap_chi", "Bìa tạp chí", "Magazine cover", cells, a -> {
        }, a -> {
            a.hand = LocketBoothArt.BRUSH;
            int white = 0xFFFFFFFF;
            int sun = 0xFFFFE08A;
            a.shade(0f, 0.360f, 0x8C1A0A20, 0x001A0A20);
            a.shade(0.560f, 1f, 0x001A0A20, 0xB31A0A20);
            a.frame(0.036f, 0.036f, 0.964f, 0.964f, 0.112f, 0.0030f, 0xB3FFFFFF);
            a.written("Số tháng " + today("M"), 0.130f, 0.088f, 0.036f, LEFT, sun);
            a.written("Phong cách sống", 0.870f, 0.088f, 0.036f, RIGHT, sun);
            a.script("Ngôi Sao", 0.500f, 0.248f, 0.188f, white);
            a.sparkle(0.878f, 0.168f, 0.040f, white);
            a.sparkle(0.925f, 0.215f, 0.018f, sun);
            a.sparkle(0.130f, 0.185f, 0.026f, white);
            a.written("Gương mặt của tháng " + today("M"), 0.085f, 0.765f, 0.059f, LEFT, white);
            a.written("Bí quyết cười tươi cả ngày", 0.088f, 0.820f, 0.042f, LEFT, sun);
            a.written("99 lý do để yêu đời ngay hôm nay", 0.092f, 0.868f, 0.036f, LEFT, white);
            // A round sticker on the cover.
            a.sticker(0.840f, 0.585f, 0.190f, 12f, 0f, b -> {
                b.star(0.5f, 0.5f, 0.480f, 18, 0.88f, 0f, 0xFFE0387A);
                b.ball(0.5f, 0.5f, 0.395f, 0xFFFF8AB4, 0xFFE0387A);
                b.ring(0.5f, 0.5f, 0.350f, 0.010f, 0xCCFFFFFF);
                b.script("Xinh", 0.5f, 0.500f, 0.290f, white);
                b.script("nhất năm", 0.5f, 0.690f, 0.180f, sun);
            });
            a.box(0.770f, 0.745f, 0.905f, 0.840f, 0f, white);
            float x = 0.781f;
            int[] bars = {2, 1, 1, 3, 1, 2, 2, 1, 3, 1, 1, 2, 2, 1, 1, 3, 1, 2, 1, 1, 2};
            for (int i = 0; i < bars.length; i++) {
                float width = bars[i] * 0.0027f;
                if (i % 2 == 0) {
                    a.box(x, 0.754f, x + width, 0.817f, 0f, 0xFF111111);
                }
                x += width + 0.0015f;
            }
            a.word("39.000 đ", 0.8375f, 0.835f, 0.016f, LocketBoothArt.SANS, 0.02f, CENTER, 0xFF111111);
        });
    }

    private static LocketBoothFrame camcorder() {
        List<LocketBoothFrame.Cell> cells = cells(LocketBoothFrame.Cell.rect(0f, 0f, 1f, 1f, 0f));
        return frame("may_quay", "Máy quay", "Camcorder", cells, a -> {
        }, a -> {
            int white = 0xF2FFFFFF;
            // The colors and the light of an old tape.
            a.fade(0x24FF9A4A, 0x243A6AFF, 0f, 0f, 1f, 1f);
            a.light(0.030f, 0.380f, 0.300f, 0x66FF8A3A);
            a.light(1.000f, 0.850f, 0.260f, 0x4DFF4A8A);
            a.vignette(0x99000000);
            a.grain(26, 23L);
            for (int i = 0; i < 90; i++) {
                a.box(0f, i / 90f, 1f, i / 90f + 0.0026f, 0f, 0x1A000000);
            }
            for (float y : new float[]{0.640f, 0.652f, 0.935f}) {
                a.box(0f, y, 1f, y + 0.0030f, 0f, 0x40FFFFFF);
                a.box(0.12f, y + 0.0040f, 0.80f, y + 0.0060f, 0f, 0x4D4AE0FF);
                a.box(0.30f, y - 0.0030f, 0.95f, y - 0.0012f, 0f, 0x4DFF4A6A);
            }
            float near = 0.095f;
            float far = 0.905f;
            float arm = 0.075f;
            for (float x : new float[]{near, far}) {
                for (float y : new float[]{near, far}) {
                    a.stroke(x, y, x + (x < 0.5f ? arm : -arm), y, 0.0060f, white);
                    a.stroke(x, y, x, y + (y < 0.5f ? arm : -arm), 0.0060f, white);
                }
            }
            a.stroke(0.475f, 0.500f, 0.525f, 0.500f, 0.0036f, white);
            a.stroke(0.500f, 0.475f, 0.500f, 0.525f, 0.0036f, white);
            a.light(0.140f, 0.150f, 0.036f, 0xB3FF3B30);
            a.dot(0.140f, 0.150f, 0.0125f, 0xFFFF3B30);
            retro(a, "REC", 0.163f, 0.1635f, 0.038f, LEFT);
            retro(a, "00:00:" + today("ss"), 0.140f, 0.210f, 0.028f, LEFT);
            retro(a, "SP", 0.765f, 0.1615f, 0.030f, RIGHT);
            a.frame(0.790f, 0.137f, 0.850f, 0.165f, 0.004f, 0.0034f, white);
            a.box(0.853f, 0.145f, 0.858f, 0.157f, 0f, white);
            a.box(0.795f, 0.142f, 0.830f, 0.160f, 0f, 0xFF7CF0A0);
            // The sound level.
            for (int i = 0; i < 12; i++) {
                a.box(0.142f + i * 0.0130f, 0.848f, 0.151f + i * 0.0130f, 0.866f, 0.001f,
                        i < 7 ? 0xFF7CF0A0 : i < 9 ? 0xFFFFD84A : 0x59FFFFFF);
            }
            retro(a, today("HH:mm"), 0.860f, 0.828f, 0.034f, RIGHT);
            retro(a, today("dd.MM.yyyy"), 0.860f, 0.868f, 0.034f, RIGHT);
            a.written("Kỷ niệm số 1", 0.140f, 0.825f, 0.058f, LEFT, white);
        });
    }

    /** Lettering with the color fringes of a tape. */
    private static void retro(LocketBoothArt a, String value, float x, float y, float size, Paint.Align align) {
        a.word(value, x - size * 0.07f, y, size, LocketBoothArt.MONO, 0f, align, 0x99FF3A5A);
        a.word(value, x + size * 0.07f, y, size, LocketBoothArt.MONO, 0f, align, 0x993AD8FF);
        a.word(value, x, y, size, LocketBoothArt.MONO, 0f, align, 0xF2FFFFFF);
    }

    private static LocketBoothFrame neon() {
        List<LocketBoothFrame.Cell> cells = cells(LocketBoothFrame.Cell.rect(0.105f, 0.105f, 0.895f, 0.815f, 0.085f));
        return frame("vien_neon", "Viền neon", "Neon edge", cells, a -> {
            // A brick wall at night, lit by the tubes.
            a.fade(0xFF2A1440, 0xFF10122E, 0f, 0f, 1f, 1f);
            for (int y = 0; y < 22; y++) {
                for (int x = -1; x < 11; x++) {
                    float l = (x + (y % 2) * 0.5f) * 0.1f;
                    float t = y / 22f;
                    float shade = ((x + 1) * 7 + y * 13) % 5 / 5f;
                    a.panel(l + 0.0025f, t + 0.0025f, l + 0.0975f, t + 1f / 22f - 0.0025f, 0.004f,
                            LocketBoothArt.mix(0xFF4A2A5E, 0xFF2E1C48, shade), LocketBoothArt.mix(0xFF33204C, 0xFF1E1436, shade));
                }
            }
            a.grain(22, 24L);
            a.light(0.100f, 0.200f, 0.450f, 0x66FF3DA5);
            a.light(0.900f, 0.700f, 0.450f, 0x6629C7FF);
            a.light(0.500f, 0.930f, 0.350f, 0x59FF3DA5);
        }, a -> {
            a.hand = LocketBoothArt.SCHOOL;
            Path pink = LocketBoothFrame.path(cells.get(0), a.s, 0.004f * a.s);
            Path blue = LocketBoothFrame.path(cells.get(0), a.s, 0.028f * a.s);
            tube(a, blue, 0.0060f, 0xFF29C7FF);
            tube(a, pink, 0.0090f, 0xFFFF3DA5);
            tube(a, heartLine(a, 0.885f, 0.135f, 0.130f), 0.0075f, 0xFFFF4A6A);
            // A cat made of tubes on the lower left corner.
            tube(a, a.smooth(true, 0.062f, 0.800f, 0.055f, 0.700f, 0.092f, 0.735f, 0.125f, 0.732f, 0.158f, 0.695f, 0.160f, 0.795f,
                    0.112f, 0.838f), 0.0065f, 0xFFFFC23D);
            for (int side = -1; side <= 1; side += 2) {
                tube(a, a.smooth(false, 0.110f + side * 0.022f, 0.775f, 0.110f + side * 0.0225f, 0.782f), 0.0070f, 0xFFFFC23D);
                tube(a, a.smooth(false, 0.110f + side * 0.034f, 0.800f, 0.110f + side * 0.064f, 0.796f), 0.0032f, 0xFFFFC23D);
            }
            tube(a, a.smooth(false, 0.098f, 0.800f, 0.105f, 0.807f, 0.111f, 0.800f, 0.117f, 0.807f, 0.124f, 0.800f), 0.0038f, 0xFFFF8AC8);
            tube(a, a.through(0.925f, 0.745f, 0.882f, 0.815f, 0.912f, 0.815f, 0.888f, 0.880f, 0.945f, 0.795f, 0.914f, 0.795f), 0.0060f,
                    0xFF7CF0FF);
            a.glowingScript("Yêu đời lắm!", 0.500f, 0.934f, 0.098f, 0xFFFF3DA5, 0xFFFFEAF5);
        });
    }

    /** A bent glass tube that glows. */
    private static void tube(LocketBoothArt a, Path path, float width, int color) {
        a.glow(path, width * 2.6f, width * 3.2f, (color & 0x00FFFFFF) | 0xB3000000);
        a.glow(path, width * 1.5f, width * 0.9f, color);
        a.outline(path, width * 0.62f, LocketBoothArt.mix(color, 0xFFFFFFFF, 0.82f));
    }

    private static LocketBoothFrame planeWindow() {
        List<LocketBoothFrame.Cell> cells = cells(LocketBoothFrame.Cell.rect(0.240f, 0.105f, 0.760f, 0.800f, 0.240f));
        return frame("cua_may_bay", "Cửa máy bay", "Plane window", cells, a -> {
            a.fade(0xFFFDF3E6, 0xFFC7D0DC, 0f, 0f, 1f, 1f);
            a.light(0.050f, 0.100f, 0.600f, 0x66FFD9A0);
            a.grain(12, 25L);
            for (float x : new float[]{0.030f, 0.970f}) {
                a.stroke(x, 0f, x, 1f, 0.0030f, 0x33505862);
                a.stroke(x + 0.004f, 0f, x + 0.004f, 1f, 0.0020f, 0x66FFFFFF);
            }
            RectF outer = new RectF(0.155f * a.s, 0.030f * a.s, 0.845f * a.s, 0.875f * a.s);
            Path rim = new Path();
            rim.addRoundRect(outer, 0.315f * a.s, 0.315f * a.s, Path.Direction.CW);
            a.glow(rim, 0.026f, 0.022f, 0x73303842);
            a.tint(rim, 0xFFFFFFFF, 0xFFC9CFD8);
            a.panel(0.187f, 0.060f, 0.813f, 0.845f, 0.285f, 0xFFA9B0BB, 0xFFDDE2E8);
            a.panel(0.197f, 0.068f, 0.803f, 0.837f, 0.277f, 0xFFFFFFFF, 0xFFE1E5EA);
        }, a -> {
            a.hand = LocketBoothArt.PEN;
            Path pane = LocketBoothFrame.path(cells.get(0), a.s, 0f);
            a.sunken(cells, 0.014f, 0x73203040);
            a.canvas.save();
            a.canvas.clipPath(pane);
            // Light on the glass, clouds below and the blind, pulled down a little.
            a.shape(a.through(0.300f, 0.105f, 0.430f, 0.105f, 0.250f, 0.560f, 0.190f, 0.560f), 0x1FFFFFFF);
            a.cloud(0.330f, 0.800f, 0.260f, 0xFFE9F2FA);
            a.cloud(0.740f, 0.790f, 0.220f, 0xFFE9F2FA);
            a.cloud(0.560f, 0.815f, 0.240f, 0xFFFFFFFF);
            a.box(0.225f, 0.085f, 0.775f, 0.180f, 0f, 0xFFF9FAFB);
            a.shade(0.178f, 0.203f, 0xFFF9FAFB, 0xFFB7BDC6);
            a.shade(0.203f, 0.230f, 0x59203040, 0x00203040);
            a.canvas.restore();
            a.outline(pane, 0.0090f, 0xFF8D949E);
            a.panel(0.450f, 0.172f, 0.550f, 0.188f, 0.008f, 0xFFFFFFFF, 0xFFA9B0BB);
            a.dashed(a.smooth(false, 0.030f, 0.470f, 0.080f, 0.400f, 0.130f, 0.330f, 0.085f, 0.270f, 0.060f, 0.330f, 0.115f, 0.300f,
                    0.140f, 0.190f), 0.0034f, 0.010f, 0.010f, true, 0xFF6F9AC8);
            a.sticker(0.145f, 0.140f, 0.120f, -14f, 0f, LocketBoothStickers::paperPlane);
            a.sticker(0.130f, 0.785f, 0.225f, -7f, 0.014f, LocketBoothStickers::suitcase);
            a.sticker(0.880f, 0.770f, 0.200f, 12f, 0.014f, LocketBoothStickers::passport);
            a.sticker(0.890f, 0.200f, 0.135f, 10f, 0f, LocketBoothStickers::stamp);
            a.sticker(0.500f, 0.795f, 0.190f, 0f, 0.014f, LocketBoothStickers::bear);
            a.scriptWithRim("Đi đâu cũng được, miễn là cùng nhau", 0.500f, 0.948f, 0.052f, 0xFF2F5F96, 0xFFFFFFFF);
        });
    }
}
