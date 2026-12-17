// extensions/locket/src/main/java/app/zaxor/extension/locket/LocketBoothDayStickers.java
// Java / Android API 26+ / Illustrations for the photobooth frames of special days

package app.zaxor.extension.locket;

import android.graphics.Path;
import android.graphics.RectF;

/**
 * More illustrations like {@link LocketBoothStickers}, for birthdays, graduation, friends, pets and the beach. Each
 * one fills a canvas from 0 to 1.
 */
final class LocketBoothDayStickers {

    private static final int INK = 0xFF4A2F2A;

    private LocketBoothDayStickers() {
    }

    /** Draws something smaller, with its upper left corner at {@code x}, {@code y}. */
    private static void placed(LocketBoothArt a, float x, float y, float scale, LocketBoothArt.Draw draw) {
        a.canvas.save();
        a.canvas.translate(x * a.s, y * a.s);
        a.canvas.scale(scale, scale);
        draw.on(a);
        a.canvas.restore();
    }

    // ---------------------------------------------------------------------------------------------- birthday

    static void birthdayCake(LocketBoothArt a) {
        a.oval(0.50f, 0.900f, 0.460f, 0.062f, 0xFFFFFFFF, 0xFFD3C6CE);
        a.panel(0.12f, 0.560f, 0.88f, 0.895f, 0.045f, 0xFFFFE9C9, 0xFFF3C48E);
        a.panel(0.12f, 0.840f, 0.88f, 0.875f, 0f, 0xFFF58CA4, 0xFFE8607F);
        Path low = a.smooth(true, 0.110f, 0.590f, 0.200f, 0.535f, 0.500f, 0.525f, 0.800f, 0.535f, 0.890f, 0.590f,
                0.885f, 0.690f, 0.815f, 0.635f, 0.735f, 0.715f, 0.650f, 0.640f, 0.570f, 0.695f, 0.485f, 0.640f,
                0.400f, 0.720f, 0.320f, 0.640f, 0.240f, 0.695f, 0.175f, 0.635f, 0.115f, 0.690f);
        a.tint(low, 0xFFFFFFFF, 0xFFFBE0E6);
        a.panel(0.265f, 0.335f, 0.735f, 0.575f, 0.040f, 0xFFFFB4C6, 0xFFEE7C9A);
        Path high = a.smooth(true, 0.255f, 0.360f, 0.330f, 0.318f, 0.500f, 0.312f, 0.670f, 0.318f, 0.745f, 0.360f,
                0.740f, 0.440f, 0.680f, 0.395f, 0.610f, 0.465f, 0.535f, 0.400f, 0.460f, 0.450f, 0.385f, 0.395f,
                0.320f, 0.460f, 0.262f, 0.430f);
        a.tint(high, 0xFFFFFFFF, 0xFFFFEDF1);
        int[] wax = {0xFF8EC5F2, 0xFFFFD76A, 0xFF9ADBA6};
        for (int i = 0; i < 3; i++) {
            float x = 0.375f + i * 0.125f;
            float y = i == 1 ? 0.165f : 0.195f;
            a.panel(x - 0.019f, y, x + 0.019f, 0.345f, 0.010f, LocketBoothArt.mix(wax[i], 0xFFFFFFFF, 0.35f), wax[i]);
            for (float at = y + 0.030f; at < 0.320f; at += 0.045f) {
                a.stroke(x - 0.014f, at + 0.012f, x + 0.014f, at - 0.006f, 0.011f, 0xE6FFFFFF);
            }
            a.tint(a.smooth(true, x, y - 0.125f, x + 0.030f, y - 0.050f, x, y - 0.008f, x - 0.030f, y - 0.050f),
                    0xFFFFE27A, 0xFFFF8A2B);
            a.oval(x, y - 0.040f, 0.011f, 0.022f, 0xFFFFFFFF, 0xFFFFF3B0);
        }
        for (float x : new float[]{0.200f, 0.800f}) {
            a.ball(x, 0.530f, 0.052f, 0xFFFF8E88, 0xFFC1272F);
            a.dot(x - 0.016f, 0.512f, 0.012f, 0xD9FFFFFF);
        }
        LocketBoothStickers.face(a, 0.50f, 0.755f, 0.170f, INK);
    }

    private static void partyHat(LocketBoothArt a, float x, float y, float size, int light, int dark) {
        Path cone = a.through(x - size * 0.46f, y, x, y - size * 1.12f, x + size * 0.46f, y);
        a.tint(cone, light, dark);
        a.canvas.save();
        a.canvas.clipPath(cone);
        for (int i = 0; i < 5; i++) {
            float at = y - size * (0.02f + i * 0.26f);
            a.stroke(x - size * 0.6f, at + size * 0.10f, x + size * 0.6f, at - size * 0.16f, size * 0.075f, 0xD9FFFFFF);
        }
        a.canvas.restore();
        a.outline(cone, size * 0.030f, LocketBoothArt.mix(dark, INK, 0.35f));
        for (int i = 0; i < 7; i++) {
            a.ball(x - size * 0.42f + i * size * 0.14f, y + size * 0.010f, size * 0.090f, 0xFFFFFFFF, 0xFFF0DCE4);
        }
        a.ball(x, y - size * 1.14f, size * 0.140f, 0xFFFFF0A0, 0xFFFFB92B);
    }

    static void partyBear(LocketBoothArt a) {
        placed(a, 0.080f, 0.150f, 0.84f, LocketBoothStickers::bear);
        a.turned(0.50f, 0.39f, -7f, () -> partyHat(a, 0.50f, 0.405f, 0.300f, 0xFF8EC5F2, 0xFF4C8FD6));
    }

    static void partyCat(LocketBoothArt a) {
        placed(a, 0.080f, 0.150f, 0.84f, LocketBoothStickers::greyCat);
        a.turned(0.50f, 0.39f, 8f, () -> partyHat(a, 0.50f, 0.415f, 0.300f, 0xFFFFC2D6, 0xFFE96E9A));
    }

    static void cupcake(LocketBoothArt a) {
        Path cup = a.through(0.20f, 0.560f, 0.80f, 0.560f, 0.71f, 0.950f, 0.29f, 0.950f);
        a.tint(cup, 0xFF9BD8E8, 0xFF4FA5C4);
        for (int i = 0; i < 6; i++) {
            a.stroke(0.265f + i * 0.094f, 0.580f, 0.325f + i * 0.070f, 0.940f, 0.013f, 0x73FFFFFF);
        }
        a.outline(cup, 0.014f, 0xFF2F7590);
        for (int i = 0; i < 3; i++) {
            float y = 0.545f - i * 0.135f;
            float half = 0.365f - i * 0.095f;
            a.oval(0.50f, y, half + 0.012f, 0.112f, 0xFFD97F95, 0xFFD97F95);
            a.oval(0.50f, y, half, 0.100f, 0xFFFFDCE6, 0xFFF79CB6);
        }
        a.ball(0.50f, 0.165f, 0.074f, 0xFFFF8E88, 0xFFC1272F);
        a.dot(0.475f, 0.140f, 0.017f, 0xE6FFFFFF);
        int[] colors = {0xFFFFD76A, 0xFF8EC5F2, 0xFF9ADBA6, 0xFFFFFFFF};
        float[][] sprinkles = {{0.28f, 0.53f, 30f}, {0.40f, 0.47f, -20f}, {0.58f, 0.50f, 60f}, {0.72f, 0.54f, 10f},
                {0.38f, 0.36f, 45f}, {0.60f, 0.38f, -35f}, {0.50f, 0.58f, 0f}};
        for (int i = 0; i < sprinkles.length; i++) {
            float x = sprinkles[i][0];
            float y = sprinkles[i][1];
            int color = colors[i % colors.length];
            a.turned(x, y, sprinkles[i][2], () -> a.box(x - 0.026f, y - 0.008f, x + 0.026f, y + 0.008f, 0.008f, color));
        }
        LocketBoothStickers.face(a, 0.50f, 0.735f, 0.180f, INK);
    }

    // -------------------------------------------------------------------------------------------- graduation

    private static void cap(LocketBoothArt a, float x, float y, float w) {
        a.panel(x - w * 0.270f, y - w * 0.020f, x + w * 0.270f, y + w * 0.200f, w * 0.060f, 0xFF3B4576, 0xFF1C2348);
        Path board = a.through(x - w * 0.520f, y - w * 0.030f, x, y - w * 0.230f, x + w * 0.520f, y - w * 0.030f,
                x, y + w * 0.170f);
        a.tint(board, 0xFF55639E, 0xFF252E5C);
        a.outline(board, w * 0.022f, 0xFFEBC469);
        a.outline(a.smooth(false, x, y - w * 0.030f, x + w * 0.200f, y - w * 0.010f, x + w * 0.385f, y + w * 0.050f,
                x + w * 0.400f, y + w * 0.200f), w * 0.026f, 0xFFEBC469);
        a.ball(x, y - w * 0.030f, w * 0.036f, 0xFFFFF0BE, 0xFFC98F22);
        a.tint(a.through(x + w * 0.370f, y + w * 0.190f, x + w * 0.430f, y + w * 0.190f, x + w * 0.455f, y + w * 0.360f,
                x + w * 0.345f, y + w * 0.360f), 0xFFFFE08A, 0xFFC98F22);
    }

    static void graduateBear(LocketBoothArt a) {
        placed(a, 0.070f, 0.130f, 0.86f, LocketBoothStickers::bear);
        a.turned(0.50f, 0.34f, -5f, () -> cap(a, 0.50f, 0.300f, 0.640f));
    }

    /** Books with an apple on top. */
    static void books(LocketBoothArt a) {
        int[][] covers = {{0xFF8EC5F2, 0xFF3F7FC0}, {0xFFF6B65C, 0xFFD9822B}, {0xFFF0787C, 0xFFB93440}};
        float[][] places = {{0.12f, 0.93f}, {0.06f, 0.88f}, {0.17f, 0.90f}};
        for (int i = 0; i < 3; i++) {
            float low = 0.950f - i * 0.155f;
            float l = places[i][0];
            float r = places[i][1];
            a.panel(l, low - 0.150f, r, low, 0.030f, covers[i][0], covers[i][1]);
            a.panel(l + 0.075f, low - 0.122f, r + 0.004f, low - 0.028f, 0.012f, 0xFFFFFDF4, 0xFFE9DDC4);
            a.stroke(l + 0.090f, low - 0.090f, r - 0.010f, low - 0.090f, 0.006f, 0x59806A48);
            a.stroke(l + 0.090f, low - 0.060f, r - 0.010f, low - 0.060f, 0.006f, 0x59806A48);
            a.frame(l, low - 0.150f, r, low, 0.030f, 0.012f, LocketBoothArt.mix(covers[i][1], INK, 0.45f));
        }
        Path apple = a.smooth(true, 0.500f, 0.215f, 0.640f, 0.160f, 0.755f, 0.275f, 0.700f, 0.440f, 0.580f, 0.500f,
                0.500f, 0.482f, 0.420f, 0.500f, 0.300f, 0.440f, 0.245f, 0.275f, 0.360f, 0.160f);
        a.tint(apple, 0xFFFF8E88, 0xFFC1272F);
        a.outline(apple, 0.014f, 0xFF8E1A26);
        a.light(0.365f, 0.265f, 0.070f, 0xB3FFFFFF);
        a.outline(a.smooth(false, 0.500f, 0.220f, 0.505f, 0.130f, 0.545f, 0.070f), 0.026f, 0xFF6B4630);
        a.leaf(0.515f, 0.135f, 0.190f, -22f, 0xFF63B463);
        LocketBoothStickers.face(a, 0.500f, 0.335f, 0.190f, INK);
    }

    static void medal(LocketBoothArt a) {
        for (int side = -1; side <= 1; side += 2) {
            Path band = a.through(0.50f + side * 0.02f, 0.480f, 0.50f + side * 0.320f, 0.020f, 0.50f + side * 0.120f, 0.020f,
                    0.50f - side * 0.10f, 0.400f);
            a.tint(band, side < 0 ? 0xFFF0605C : 0xFF6FA8F0, side < 0 ? 0xFFB3242C : 0xFF2F62B8);
            a.stroke(0.50f + side * 0.220f, 0.030f, 0.50f - side * 0.02f, 0.420f, 0.022f, 0xCCFFFFFF);
        }
        a.star(0.50f, 0.640f, 0.345f, 16, 0.90f, 0f, 0xFFA8701A);
        a.star(0.50f, 0.640f, 0.325f, 16, 0.90f, 0f, 0xFFF3C65B);
        a.ball(0.50f, 0.640f, 0.262f, 0xFFFFF6D0, 0xFFE0A22E);
        a.ring(0.50f, 0.640f, 0.232f, 0.012f, 0xFFA8701A);
        a.star(0.50f, 0.645f, 0.165f, 5, 0.48f, 0f, 0xFFB87A1C);
        a.star(0.50f, 0.637f, 0.150f, 5, 0.48f, 0f, 0xFFFFF0B8);
    }

    // ------------------------------------------------------------------------------------------------ friends

    /** Three friends side by side. */
    static void friends(LocketBoothArt a) {
        placed(a, -0.010f, 0.240f, 0.500f, LocketBoothStickers::pup);
        placed(a, 0.510f, 0.240f, 0.500f, LocketBoothStickers::bunny);
        placed(a, 0.225f, 0.300f, 0.550f, LocketBoothStickers::gingerCat);
        a.heart(0.500f, 0.235f, 0.130f, -8f, 0xFFB3243F);
        a.heart(0.500f, 0.230f, 0.110f, -8f, 0xFFFF6F8C);
        a.heart(0.300f, 0.190f, 0.070f, -20f, 0xFFFFB02E);
        a.heart(0.690f, 0.175f, 0.070f, 18f, 0xFF8E7BEF);
    }

    static void shinyStar(LocketBoothArt a, int light, int dark) {
        Path star = a.smooth(true, 0.500f, 0.060f, 0.625f, 0.340f, 0.930f, 0.380f, 0.710f, 0.590f, 0.770f, 0.900f,
                0.500f, 0.750f, 0.230f, 0.900f, 0.290f, 0.590f, 0.070f, 0.380f, 0.375f, 0.340f);
        a.tint(star, light, dark);
        a.outline(star, 0.018f, LocketBoothArt.mix(dark, INK, 0.35f));
        a.light(0.400f, 0.410f, 0.090f, 0xB3FFFFFF);
        LocketBoothStickers.face(a, 0.500f, 0.510f, 0.220f, INK);
    }

    // --------------------------------------------------------------------------------------------------- pets

    private static void paw(LocketBoothArt a, float x, float y, float size, int color) {
        a.shape(a.smooth(true, x, y - size * 0.06f, x + size * 0.24f, y + size * 0.14f, x + size * 0.22f, y + size * 0.38f,
                x, y + size * 0.32f, x - size * 0.22f, y + size * 0.38f, x - size * 0.24f, y + size * 0.14f), color);
        for (int side = -1; side <= 1; side += 2) {
            a.oval(x + side * size * 0.34f, y - size * 0.02f, size * 0.095f, size * 0.130f, color, color);
            a.oval(x + side * size * 0.13f, y - size * 0.24f, size * 0.100f, size * 0.140f, color, color);
        }
    }

    static void foodBowl(LocketBoothArt a) {
        for (int i = 0; i < 16; i++) {
            float x = 0.235f + (i % 8) * 0.076f;
            float y = 0.430f - (float) Math.sin((i % 8 + 0.5f) / 8f * Math.PI) * 0.120f + (i / 8) * 0.060f;
            a.ball(x, y, 0.058f, 0xFFE0A468, 0xFF9A5C2C);
        }
        a.star(0.43f, 0.330f, 0.062f, 5, 0.55f, 10f, 0xFFF6C777);
        a.heart(0.590f, 0.345f, 0.110f, 12f, 0xFFD9694F);
        Path bowl = a.through(0.090f, 0.460f, 0.910f, 0.460f, 0.800f, 0.860f, 0.200f, 0.860f);
        a.tint(bowl, 0xFF8FD0E0, 0xFF3F8FB0);
        a.outline(bowl, 0.014f, 0xFF2A6580);
        a.panel(0.060f, 0.420f, 0.940f, 0.500f, 0.040f, 0xFFB8E6F0, 0xFF62B0CC);
        a.panel(0.170f, 0.835f, 0.830f, 0.890f, 0.027f, 0xFF4F9CBC, 0xFF2F7390);
        paw(a, 0.500f, 0.655f, 0.250f, 0xFFFFFFFF);
    }

    static void fish(LocketBoothArt a) {
        Path tail = a.smooth(true, 0.720f, 0.500f, 0.930f, 0.300f, 0.890f, 0.500f, 0.930f, 0.700f);
        a.tint(tail, 0xFFFFB86A, 0xFFE8742E);
        a.outline(tail, 0.014f, 0xFFA84A16);
        a.tint(a.smooth(true, 0.350f, 0.330f, 0.480f, 0.170f, 0.620f, 0.330f), 0xFFFFB86A, 0xFFE8742E);
        Path body = a.smooth(true, 0.070f, 0.510f, 0.230f, 0.320f, 0.470f, 0.270f, 0.680f, 0.380f, 0.790f, 0.500f,
                0.680f, 0.630f, 0.470f, 0.740f, 0.230f, 0.690f);
        a.tint(body, 0xFFFFD08A, 0xFFF28A3A);
        a.canvas.save();
        a.canvas.clipPath(body);
        a.stroke(0.520f, 0.250f, 0.500f, 0.760f, 0.070f, 0xCCFFFFFF);
        a.stroke(0.670f, 0.330f, 0.660f, 0.700f, 0.045f, 0xCCFFFFFF);
        a.light(0.330f, 0.390f, 0.150f, 0x99FFFFFF);
        a.canvas.restore();
        a.outline(body, 0.016f, 0xFFA84A16);
        LocketBoothStickers.face(a, 0.285f, 0.500f, 0.190f, INK);
    }

    // -------------------------------------------------------------------------------------------------- beach

    private static void sunglasses(LocketBoothArt a, float x, float y, float w) {
        a.stroke(x - w * 0.08f, y - w * 0.06f, x + w * 0.08f, y - w * 0.06f, w * 0.055f, 0xFF2A2430);
        for (int side = -1; side <= 1; side += 2) {
            float cx = x + side * w * 0.27f;
            Path lens = a.smooth(true, cx - w * 0.21f, y - w * 0.11f, cx, y - w * 0.145f, cx + w * 0.21f, y - w * 0.11f,
                    cx + w * 0.17f, y + w * 0.09f, cx, y + w * 0.15f, cx - w * 0.17f, y + w * 0.09f);
            a.tint(lens, 0xFF5B4A78, 0xFF1E1826);
            a.outline(lens, w * 0.030f, 0xFF2A2430);
            a.stroke(cx - w * 0.09f, y + w * 0.02f, cx - w * 0.01f, y - w * 0.07f, w * 0.032f, 0xB3FFFFFF);
        }
    }

    static void coolSun(LocketBoothArt a) {
        LocketBoothStickers.sun(a);
        sunglasses(a, 0.500f, 0.465f, 0.430f);
    }

    static void crab(LocketBoothArt a) {
        int rim = 0xFF96281C;
        for (int side = -1; side <= 1; side += 2) {
            for (int i = 0; i < 3; i++) {
                a.outline(a.smooth(false, 0.50f + side * 0.250f, 0.640f + i * 0.055f, 0.50f + side * 0.380f, 0.640f + i * 0.080f,
                        0.50f + side * 0.430f, 0.730f + i * 0.080f), 0.034f, rim);
            }
            a.outline(a.smooth(false, 0.50f + side * 0.250f, 0.560f, 0.50f + side * 0.370f, 0.500f, 0.50f + side * 0.370f, 0.380f),
                    0.058f, rim);
            Path claw = a.smooth(true, 0.50f + side * 0.300f, 0.370f, 0.50f + side * 0.240f, 0.240f, 0.50f + side * 0.310f, 0.120f,
                    0.50f + side * 0.350f, 0.220f, 0.50f + side * 0.440f, 0.130f, 0.50f + side * 0.470f, 0.270f,
                    0.50f + side * 0.410f, 0.380f);
            a.tint(claw, 0xFFFF8A66, 0xFFD9432E);
            a.outline(claw, 0.014f, rim);
            a.stroke(0.50f + side * 0.085f, 0.480f, 0.50f + side * 0.100f, 0.340f, 0.026f, rim);
        }
        a.oval(0.50f, 0.640f, 0.312f, 0.212f, rim, rim);
        a.oval(0.50f, 0.640f, 0.298f, 0.198f, 0xFFFF9472, 0xFFDD4630);
        a.light(0.400f, 0.560f, 0.100f, 0x80FFFFFF);
        for (int side = -1; side <= 1; side += 2) {
            a.dot(0.50f + side * 0.100f, 0.330f, 0.074f, rim);
            a.dot(0.50f + side * 0.100f, 0.330f, 0.062f, 0xFFFFFFFF);
            a.dot(0.50f + side * 0.092f, 0.338f, 0.036f, INK);
            a.dot(0.488f + side * 0.092f, 0.322f, 0.013f, 0xFFFFFFFF);
            a.oval(0.50f + side * 0.170f, 0.660f, 0.050f, 0.030f, 0x99FFC2B0, 0x99FFC2B0);
        }
        Path mouth = new Path();
        mouth.addArc(new RectF(0.430f * a.s, 0.570f * a.s, 0.570f * a.s, 0.710f * a.s), 10f, 160f);
        mouth.close();
        a.shape(mouth, 0xFF7A1C14);
        a.oval(0.50f, 0.690f, 0.036f, 0.018f, 0xFFFF9AA8, 0xFFFF9AA8);
    }

    /** A drink in a coconut. */
    static void coconut(LocketBoothArt a) {
        Path straw = a.smooth(false, 0.560f, 0.510f, 0.600f, 0.270f, 0.740f, 0.140f);
        a.outline(straw, 0.054f, 0xFFB5443C);
        a.outline(straw, 0.034f, 0xFFFFF0E6);
        a.stroke(0.370f, 0.500f, 0.270f, 0.120f, 0.018f, 0xFFB98A5C);
        Path umbrella = a.smooth(true, 0.270f, 0.070f, 0.440f, 0.130f, 0.530f, 0.280f, 0.400f, 0.262f, 0.300f, 0.300f,
                0.200f, 0.330f, 0.060f, 0.400f, 0.090f, 0.200f);
        a.tint(umbrella, 0xFFFF9DB5, 0xFFE0486F);
        a.outline(umbrella, 0.012f, 0xFFA82A50);
        a.stroke(0.270f, 0.075f, 0.300f, 0.300f, 0.012f, 0xCCFFFFFF);
        a.stroke(0.270f, 0.075f, 0.180f, 0.335f, 0.012f, 0xCCFFFFFF);
        a.stroke(0.270f, 0.075f, 0.415f, 0.262f, 0.012f, 0xCCFFFFFF);
        a.dot(0.50f, 0.690f, 0.300f, 0xFF3E2213);
        a.ball(0.50f, 0.690f, 0.286f, 0xFFA8703F, 0xFF5A331C);
        for (int i = 0; i < 9; i++) {
            float x = 0.290f + i * 0.052f;
            float y = 0.820f + (i % 3) * 0.020f;
            a.stroke(x, y, x + 0.018f, y + 0.045f, 0.008f, 0x66301808);
        }
        a.oval(0.50f, 0.490f, 0.285f, 0.092f, 0xFFFFFFFF, 0xFFE9DDCB);
        a.oval(0.50f, 0.498f, 0.225f, 0.062f, 0xFFDDF2F2, 0xFFA8DCE4);
        a.outline(a.smooth(false, 0.560f, 0.505f, 0.574f, 0.400f, 0.600f, 0.300f), 0.034f, 0xFFFFF0E6);
        LocketBoothStickers.face(a, 0.500f, 0.700f, 0.230f, 0xFF2E1810);
        a.blossom(0.790f, 0.520f, 0.130f, 12f, 0xFFFFB04A, 0xFFC1441A);
    }

    /** A dog with sunglasses in a swimming ring. */
    static void swimmer(LocketBoothArt a) {
        RectF ring = new RectF(0.100f * a.s, 0.620f * a.s, 0.900f * a.s, 0.900f * a.s);
        Path back = new Path();
        back.addArc(ring, 180f, 180f);
        a.outline(back, 0.150f, 0xFFD9586A);
        placed(a, 0.130f, 0.030f, 0.740f, LocketBoothStickers::pup);
        sunglasses(a, 0.500f, 0.440f, 0.400f);
        Path front = new Path();
        front.addArc(ring, -4f, 188f);
        a.outline(front, 0.176f, 0xFFA83248);
        a.outline(front, 0.150f, 0xFFFFFFFF);
        a.dashed(front, 0.150f, 0.125f, 0.125f, false, 0xFFF2647A);
        a.outline(a.smooth(false, 0.190f, 0.830f, 0.330f, 0.870f, 0.500f, 0.880f), 0.018f, 0x80FFFFFF);
    }

    static void iceCream(LocketBoothArt a) {
        Path cone = a.through(0.285f, 0.540f, 0.715f, 0.540f, 0.500f, 0.980f);
        a.tint(cone, 0xFFF6C988, 0xFFC98544);
        a.canvas.save();
        a.canvas.clipPath(cone);
        for (int i = -4; i < 8; i++) {
            a.stroke(0.20f + i * 0.090f, 0.520f, 0.45f + i * 0.090f, 1.000f, 0.011f, 0x80995A24);
            a.stroke(0.80f - i * 0.090f, 0.520f, 0.55f - i * 0.090f, 1.000f, 0.011f, 0x80995A24);
        }
        a.canvas.restore();
        a.outline(cone, 0.014f, 0xFF8E5522);
        a.dot(0.500f, 0.415f, 0.250f, 0xFFC25A7A);
        a.ball(0.500f, 0.415f, 0.237f, 0xFFFFD6E2, 0xFFF28AA8);
        a.tint(a.smooth(true, 0.250f, 0.500f, 0.500f, 0.530f, 0.750f, 0.500f, 0.735f, 0.590f, 0.660f, 0.570f, 0.590f, 0.640f,
                0.520f, 0.575f, 0.440f, 0.625f, 0.360f, 0.570f, 0.270f, 0.595f), 0xFFF9A9C0, 0xFFF28AA8);
        a.ball(0.500f, 0.185f, 0.165f, 0xFFE9FBEF, 0xFF93D8B4);
        a.ball(0.560f, 0.045f, 0.052f, 0xFFFF8E88, 0xFFC1272F);
        a.light(0.400f, 0.320f, 0.080f, 0xB3FFFFFF);
        LocketBoothStickers.face(a, 0.500f, 0.420f, 0.195f, INK);
    }

    static void watermelon(LocketBoothArt a) {
        slice(a, 0.060f, 0.800f, 0xFF6FC46A, 0xFF2F8B45);
        slice(a, 0.110f, 0.735f, 0xFFF6FCE4, 0xFFE4F3C4);
        slice(a, 0.145f, 0.695f, 0xFFFF8A8A, 0xFFEE4A5C);
        for (float[] seed : new float[][]{{0.240f, 0.400f}, {0.330f, 0.540f}, {0.500f, 0.620f}, {0.670f, 0.540f}, {0.760f, 0.400f}}) {
            a.oval(seed[0], seed[1], 0.015f, 0.026f, 0xFF4A2020, 0xFF2A1010);
        }
        LocketBoothStickers.face(a, 0.500f, 0.440f, 0.200f, INK);
    }

    private static void slice(LocketBoothArt a, float left, float bottom, int top, int low) {
        Path path = new Path();
        path.addArc(new RectF(left * a.s, -0.180f * a.s, (1f - left) * a.s, bottom * a.s), 8f, 164f);
        path.close();
        a.tint(path, top, low);
    }

    static void beachBall(LocketBoothArt a) {
        Path ball = new Path();
        ball.addCircle(0.50f * a.s, 0.50f * a.s, 0.42f * a.s, Path.Direction.CW);
        a.ball(0.50f, 0.50f, 0.42f, 0xFFFFFFFF, 0xFFE6E0D8);
        a.canvas.save();
        a.canvas.clipPath(ball);
        int[] colors = {0xFFF2647A, 0xFFFFC23D, 0xFF4FB0E0};
        for (int i = 0; i < 3; i++) {
            final int color = colors[i];
            a.turned(0.42f, 0.38f, i * 120f + 20f, () -> a.tint(a.smooth(true, 0.42f, 0.38f, 0.66f, 0.28f, 0.98f, 0.36f,
                    1.00f, 0.66f, 0.70f, 0.52f), LocketBoothArt.mix(color, 0xFFFFFFFF, 0.18f), color));
        }
        a.light(0.34f, 0.28f, 0.16f, 0x99FFFFFF);
        a.canvas.restore();
        a.dot(0.42f, 0.38f, 0.048f, 0xFFFFFFFF);
        a.outline(ball, 0.014f, 0xFF8A6A5A);
    }
}
