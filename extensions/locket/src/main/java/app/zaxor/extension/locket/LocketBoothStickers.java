// extensions/locket/src/main/java/app/zaxor/extension/locket/LocketBoothStickers.java
// Java / Android API 26+ / Small illustrations for the photobooth frames

package app.zaxor.extension.locket;

import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;

/**
 * Illustrations that {@link LocketBoothArt#sticker} puts on a frame. Each one fills a canvas from 0 to 1. All animals
 * and things are made up for this mod.
 */
final class LocketBoothStickers {

    static final int CAT = 0;
    static final int BEAR = 1;
    static final int BUNNY = 2;
    static final int PUP = 3;

    private static final int INK = 0xFF4A2F2A;

    private LocketBoothStickers() {
    }

    // ------------------------------------------------------------------------------------------------- faces

    /** Two eyes, a small mouth and red cheeks. {@code w} is the distance between the eyes. */
    static void face(LocketBoothArt a, float x, float y, float w, int ink) {
        for (int side = -1; side <= 1; side += 2) {
            float ex = x + side * w * 0.5f;
            a.oval(ex + side * w * 0.24f, y + w * 0.30f, w * 0.19f, w * 0.12f, 0x80FF7C86, 0x80FF7C86);
            a.oval(ex, y, w * 0.105f, w * 0.135f, ink, ink);
            a.dot(ex - w * 0.03f, y - w * 0.05f, w * 0.042f, 0xFFFFFFFF);
        }
        smile(a, x, y + w * 0.16f, w * 0.15f, w * 0.055f, ink);
    }

    /** The same face asleep. */
    static void sleepyFace(LocketBoothArt a, float x, float y, float w, int ink) {
        for (int side = -1; side <= 1; side += 2) {
            float ex = x + side * w * 0.5f;
            a.oval(ex + side * w * 0.22f, y + w * 0.30f, w * 0.19f, w * 0.12f, 0x80FF7C86, 0x80FF7C86);
            smile(a, ex, y - w * 0.04f, w * 0.13f, w * 0.055f, ink);
        }
        smile(a, x, y + w * 0.18f, w * 0.10f, w * 0.05f, ink);
    }

    private static void smile(LocketBoothArt a, float x, float y, float r, float width, int ink) {
        Path path = new Path();
        path.addArc(new RectF((x - r) * a.s, (y - r) * a.s, (x + r) * a.s, (y + r) * a.s), 20f, 140f);
        a.outline(path, width, ink);
    }

    // ----------------------------------------------------------------------------------------------- animals

    /** An animal that looks over an edge and holds on to it with both paws. */
    static void peeking(LocketBoothArt a, int kind, int light, int dark, int inner) {
        int rim = LocketBoothArt.mix(dark, INK, 0.45f);
        for (int side = -1; side <= 1; side += 2) {
            final int to = side;
            if (kind == CAT) {
                Path ear = a.through(0.5f + to * 0.36f, 0.50f, 0.5f + to * 0.345f, 0.14f, 0.5f + to * 0.08f, 0.32f);
                a.outline(ear, 0.075f, rim);
                a.outline(ear, 0.050f, light);
                a.shape(ear, light);
                a.shape(a.through(0.5f + to * 0.315f, 0.42f, 0.5f + to * 0.315f, 0.21f, 0.5f + to * 0.16f, 0.32f), inner);
            } else if (kind == BEAR) {
                a.dot(0.5f + to * 0.275f, 0.295f, 0.128f, rim);
                a.ball(0.5f + to * 0.275f, 0.295f, 0.114f, light, dark);
                a.dot(0.5f + to * 0.270f, 0.305f, 0.064f, inner);
            } else if (kind == BUNNY) {
                a.turned(0.5f + to * 0.13f, 0.36f, to * 13f, () -> {
                    a.oval(0.5f + to * 0.13f, 0.185f, 0.094f, 0.190f, rim, rim);
                    a.oval(0.5f + to * 0.13f, 0.185f, 0.080f, 0.176f, light, dark);
                    a.oval(0.5f + to * 0.13f, 0.200f, 0.042f, 0.125f, inner, inner);
                });
            }
        }
        a.oval(0.5f, 0.575f, 0.404f, 0.304f, rim, rim);
        a.oval(0.5f, 0.575f, 0.390f, 0.290f, light, dark);
        a.light(0.40f, 0.470f, 0.165f, 0x59FFFFFF);
        if (kind == PUP) {
            for (int side = -1; side <= 1; side += 2) {
                final int to = side;
                a.turned(0.5f + to * 0.34f, 0.42f, -to * 16f, () -> {
                    a.oval(0.5f + to * 0.345f, 0.545f, 0.114f, 0.204f, rim, rim);
                    a.oval(0.5f + to * 0.345f, 0.545f, 0.100f, 0.190f, inner, LocketBoothArt.mix(inner, INK, 0.25f));
                });
            }
            a.oval(0.60f, 0.49f, 0.12f, 0.12f, inner, inner);
        }
        if (kind == CAT) {
            for (int i = -1; i <= 1; i++) {
                a.stroke(0.5f + i * 0.075f, 0.315f, 0.5f + i * 0.060f, 0.385f, 0.026f, inner);
            }
            for (int side = -1; side <= 1; side += 2) {
                a.stroke(0.5f + side * 0.27f, 0.625f, 0.5f + side * 0.43f, 0.600f, 0.009f, rim);
                a.stroke(0.5f + side * 0.27f, 0.655f, 0.5f + side * 0.43f, 0.665f, 0.009f, rim);
            }
        } else {
            a.oval(0.5f, 0.655f, 0.125f, 0.085f, 0xFFFFFAF2, 0xFFF6E7D8);
        }
        for (int side = -1; side <= 1; side += 2) {
            float ex = 0.5f + side * 0.155f;
            a.oval(ex, 0.560f, 0.037f, 0.047f, INK, INK);
            a.dot(ex - 0.012f, 0.543f, 0.014f, 0xFFFFFFFF);
            a.dot(ex + 0.012f, 0.575f, 0.007f, 0xCCFFFFFF);
            a.oval(0.5f + side * 0.245f, 0.655f, 0.058f, 0.036f, 0x80FF7C86, 0x80FF7C86);
        }
        a.oval(0.5f, 0.622f, 0.026f, 0.019f, kind == BEAR || kind == PUP ? INK : 0xFFEF7F86, kind == BEAR || kind == PUP ? INK : 0xFFE0656F);
        smile(a, 0.475f, 0.640f, 0.026f, 0.011f, INK);
        smile(a, 0.525f, 0.640f, 0.026f, 0.011f, INK);
        for (int side = -1; side <= 1; side += 2) {
            float px = 0.5f + side * 0.235f;
            a.oval(px, 0.865f, 0.104f, 0.079f, rim, rim);
            a.oval(px, 0.865f, 0.090f, 0.065f, light, dark);
            a.stroke(px - 0.030f, 0.885f, px - 0.030f, 0.918f, 0.011f, rim);
            a.stroke(px + 0.030f, 0.885f, px + 0.030f, 0.918f, 0.011f, rim);
        }
    }

    static void gingerCat(LocketBoothArt a) {
        peeking(a, CAT, 0xFFFFD9A0, 0xFFF3B063, 0xFFE58F45);
    }

    static void greyCat(LocketBoothArt a) {
        peeking(a, CAT, 0xFFE3E6EE, 0xFFB4BCCB, 0xFF8A95AA);
    }

    static void bear(LocketBoothArt a) {
        peeking(a, BEAR, 0xFFD9AA7C, 0xFFB98254, 0xFFF1CFA8);
    }

    static void bunny(LocketBoothArt a) {
        peeking(a, BUNNY, 0xFFFFFFFF, 0xFFF3E3E6, 0xFFFBC3CC);
    }

    static void pup(LocketBoothArt a) {
        peeking(a, PUP, 0xFFFFF3E0, 0xFFF0D9B8, 0xFFB07A4C);
    }

    /** A crescent moon with a cat asleep on it. */
    static void moonCat(LocketBoothArt a) {
        Path moon = new Path();
        moon.addCircle(0.50f * a.s, 0.50f * a.s, 0.44f * a.s, Path.Direction.CW);
        Path bite = new Path();
        bite.addCircle(0.665f * a.s, 0.345f * a.s, 0.375f * a.s, Path.Direction.CW);
        moon.op(bite, Path.Op.DIFFERENCE);
        a.tint(moon, 0xFFFFF4C2, 0xFFFFD166);
        a.outline(moon, 0.012f, 0xFFE0A83C);
        a.dot(0.20f, 0.56f, 0.030f, 0x40E0A83C);
        a.dot(0.28f, 0.72f, 0.042f, 0x40E0A83C);
        a.dot(0.44f, 0.84f, 0.024f, 0x40E0A83C);
        int light = 0xFF8D93B8;
        int dark = 0xFF5E648C;
        int rim = 0xFF3A3F66;
        a.outline(a.smooth(false, 0.82f, 0.62f, 0.90f, 0.70f, 0.86f, 0.82f, 0.78f, 0.82f), 0.064f, rim);
        a.outline(a.smooth(false, 0.82f, 0.62f, 0.90f, 0.70f, 0.86f, 0.82f, 0.78f, 0.82f), 0.044f, dark);
        a.oval(0.645f, 0.625f, 0.222f, 0.122f, rim, rim);
        a.oval(0.645f, 0.625f, 0.210f, 0.110f, light, dark);
        for (int side = -1; side <= 1; side += 2) {
            Path ear = a.through(0.45f + side * 0.105f, 0.570f, 0.45f + side * 0.105f, 0.445f, 0.45f + side * 0.015f, 0.515f);
            a.outline(ear, 0.030f, rim);
            a.shape(ear, light);
        }
        a.oval(0.45f, 0.605f, 0.142f, 0.112f, rim, rim);
        a.oval(0.45f, 0.605f, 0.130f, 0.100f, light, dark);
        sleepyFace(a, 0.45f, 0.600f, 0.115f, 0xFF23264A);
        a.written("z", 0.60f, 0.43f, 0.13f, Paint.Align.CENTER, 0xFF7C82B0);
        a.written("z", 0.70f, 0.31f, 0.17f, Paint.Align.CENTER, 0xFF7C82B0);
    }

    static void butterfly(LocketBoothArt a, int light, int dark) {
        int rim = LocketBoothArt.mix(dark, INK, 0.45f);
        for (int side = -1; side <= 1; side += 2) {
            Path low = a.smooth(true, 0.5f, 0.52f, 0.5f + side * 0.22f, 0.54f, 0.5f + side * 0.34f, 0.72f,
                    0.5f + side * 0.20f, 0.88f, 0.5f + side * 0.06f, 0.74f);
            a.tint(low, dark, LocketBoothArt.mix(dark, rim, 0.3f));
            a.outline(low, 0.016f, rim);
            Path high = a.smooth(true, 0.5f, 0.50f, 0.5f + side * 0.12f, 0.24f, 0.5f + side * 0.36f, 0.12f,
                    0.5f + side * 0.45f, 0.30f, 0.5f + side * 0.30f, 0.52f);
            a.tint(high, light, dark);
            a.outline(high, 0.016f, rim);
            a.oval(0.5f + side * 0.28f, 0.30f, 0.060f, 0.080f, 0xB3FFFFFF, 0x66FFFFFF);
            a.dot(0.5f + side * 0.19f, 0.70f, 0.034f, 0xB3FFFFFF);
            a.outline(a.smooth(false, 0.5f, 0.36f, 0.5f + side * 0.06f, 0.20f, 0.5f + side * 0.13f, 0.14f), 0.014f, rim);
        }
        a.oval(0.5f, 0.54f, 0.034f, 0.20f, rim, INK);
    }

    // --------------------------------------------------------------------------------------- winter and spring

    /** A satin bow around {@code x}, {@code y}. */
    static void bow(LocketBoothArt a, float x, float y, float size, int light, int dark) {
        int rim = LocketBoothArt.mix(dark, INK, 0.30f);
        for (int side = -1; side <= 1; side += 2) {
            Path tail = a.through(x, y, x + side * size * 0.15f, y + size * 0.10f, x + side * size * 0.36f, y + size * 0.54f,
                    x + side * size * 0.22f, y + size * 0.48f, x + side * size * 0.15f, y + size * 0.60f);
            a.tint(tail, dark, light);
            a.outline(tail, size * 0.018f, rim);
        }
        for (int side = -1; side <= 1; side += 2) {
            Path loop = a.smooth(true, x, y, x + side * size * 0.22f, y - size * 0.25f, x + side * size * 0.48f, y - size * 0.24f,
                    x + side * size * 0.52f, y + size * 0.02f, x + side * size * 0.40f, y + size * 0.20f,
                    x + side * size * 0.18f, y + size * 0.12f);
            a.tint(loop, light, dark);
            a.outline(loop, size * 0.018f, rim);
            Path hollow = a.smooth(true, x + side * size * 0.12f, y - size * 0.01f, x + side * size * 0.30f, y - size * 0.13f,
                    x + side * size * 0.41f, y - size * 0.05f, x + side * size * 0.30f, y + size * 0.07f);
            a.tint(hollow, rim, dark);
        }
        a.box(x - size * 0.088f, y - size * 0.108f, x + size * 0.088f, y + size * 0.108f, size * 0.06f, rim);
        a.panel(x - size * 0.075f, y - size * 0.095f, x + size * 0.075f, y + size * 0.095f, size * 0.05f, light, dark);
    }

    static void gift(LocketBoothArt a, int paper, int dark, int ribbon, int ribbonDark) {
        a.panel(0.13f, 0.44f, 0.87f, 0.95f, 0.03f, paper, dark);
        for (int i = 0; i < 12; i++) {
            a.dot(0.20f + (i % 4) * 0.20f + (i / 4 % 2) * 0.04f, 0.58f + (i / 4) * 0.13f, 0.018f, 0x66FFFFFF);
        }
        a.panel(0.43f, 0.44f, 0.57f, 0.95f, 0f, ribbon, ribbonDark);
        a.box(0.13f, 0.44f, 0.87f, 0.49f, 0f, 0x33000000);
        a.panel(0.07f, 0.32f, 0.93f, 0.47f, 0.03f, LocketBoothArt.mix(paper, 0xFFFFFFFF, 0.15f), paper);
        a.panel(0.43f, 0.32f, 0.57f, 0.47f, 0f, ribbon, ribbonDark);
        bow(a, 0.50f, 0.25f, 0.62f, ribbon, ribbonDark);
    }

    static void santaHat(LocketBoothArt a) {
        Path cone = new Path();
        cone.moveTo(0.13f * a.s, 0.72f * a.s);
        cone.cubicTo(0.18f * a.s, 0.38f * a.s, 0.38f * a.s, 0.10f * a.s, 0.66f * a.s, 0.12f * a.s);
        cone.cubicTo(0.86f * a.s, 0.14f * a.s, 0.95f * a.s, 0.32f * a.s, 0.92f * a.s, 0.48f * a.s);
        cone.cubicTo(0.86f * a.s, 0.38f * a.s, 0.80f * a.s, 0.36f * a.s, 0.74f * a.s, 0.38f * a.s);
        cone.cubicTo(0.82f * a.s, 0.50f * a.s, 0.85f * a.s, 0.62f * a.s, 0.85f * a.s, 0.72f * a.s);
        cone.close();
        a.tint(cone, 0xFFF0474B, 0xFFB31D27);
        a.outline(a.smooth(false, 0.74f, 0.38f, 0.62f, 0.34f, 0.52f, 0.40f), 0.014f, 0x66701018);
        a.outline(a.smooth(false, 0.40f, 0.62f, 0.44f, 0.46f, 0.54f, 0.34f), 0.014f, 0x40701018);
        a.ball(0.905f, 0.520f, 0.085f, 0xFFFFFFFF, 0xFFD5DEEA);
        a.panel(0.05f, 0.66f, 0.93f, 0.86f, 0.10f, 0xFFFFFFFF, 0xFFD9E1EC);
        for (int i = 0; i < 7; i++) {
            a.ball(0.11f + i * 0.126f, i % 2 == 0 ? 0.745f : 0.775f, 0.082f, 0xFFFFFFFF, 0xFFE4EAF2);
        }
    }

    static void gingerbread(LocketBoothArt a) {
        for (int pass = 0; pass < 2; pass++) {
            int color = pass == 0 ? 0xFF8A4F20 : 0xFFD08A4A;
            float more = pass == 0 ? 0.030f : 0f;
            a.stroke(0.21f, 0.49f, 0.79f, 0.49f, 0.165f + more, color);
            a.stroke(0.50f, 0.46f, 0.50f, 0.66f, 0.300f + more, color);
            a.stroke(0.45f, 0.68f, 0.31f, 0.87f, 0.180f + more, color);
            a.stroke(0.55f, 0.68f, 0.69f, 0.87f, 0.180f + more, color);
            a.dot(0.50f, 0.25f, 0.205f + more * 0.5f, color);
        }
        a.light(0.45f, 0.210f, 0.130f, 0x59FFE0B0);
        a.light(0.46f, 0.520f, 0.100f, 0x40FFE0B0);
        int icing = 0xFFFFFAF0;
        a.outline(a.smooth(false, 0.215f, 0.415f, 0.245f, 0.460f, 0.205f, 0.500f, 0.245f, 0.560f), 0.022f, icing);
        a.outline(a.smooth(false, 0.785f, 0.415f, 0.755f, 0.460f, 0.795f, 0.500f, 0.755f, 0.560f), 0.022f, icing);
        a.outline(a.smooth(false, 0.235f, 0.800f, 0.290f, 0.790f, 0.320f, 0.840f, 0.385f, 0.850f), 0.022f, icing);
        a.outline(a.smooth(false, 0.765f, 0.800f, 0.710f, 0.790f, 0.680f, 0.840f, 0.615f, 0.850f), 0.022f, icing);
        a.outline(a.smooth(false, 0.335f, 0.155f, 0.385f, 0.105f, 0.430f, 0.130f, 0.480f, 0.075f, 0.530f, 0.125f, 0.585f, 0.085f, 0.655f, 0.150f),
                0.022f, icing);
        face(a, 0.50f, 0.250f, 0.185f, INK);
        bow(a, 0.50f, 0.425f, 0.24f, 0xFFF0474B, 0xFFB31D27);
        a.ball(0.50f, 0.560f, 0.030f, 0xFF7ED29A, 0xFF2F8F58);
        a.ball(0.50f, 0.660f, 0.030f, 0xFF7ED29A, 0xFF2F8F58);
    }

    static void candyCane(LocketBoothArt a) {
        Path cane = new Path();
        cane.moveTo(0.36f * a.s, 0.92f * a.s);
        cane.lineTo(0.36f * a.s, 0.32f * a.s);
        cane.cubicTo(0.36f * a.s, 0.04f * a.s, 0.74f * a.s, 0.04f * a.s, 0.74f * a.s, 0.32f * a.s);
        cane.lineTo(0.74f * a.s, 0.38f * a.s);
        a.outline(cane, 0.165f, 0xFFB31D27);
        a.outline(cane, 0.140f, 0xFFFFFFFF);
        a.dashed(cane, 0.140f, 0.075f, 0.085f, false, 0xFFE23B42);
        a.outline(a.smooth(false, 0.33f, 0.90f, 0.33f, 0.34f, 0.38f, 0.18f, 0.52f, 0.10f), 0.022f, 0x8CFFFFFF);
        bow(a, 0.37f, 0.60f, 0.46f, 0xFF4FB477, 0xFF1F6B42);
    }

    static void bauble(LocketBoothArt a, int light, int dark) {
        a.ring(0.50f, 0.105f, 0.050f, 0.022f, 0xFFD9A93F);
        a.ball(0.50f, 0.580f, 0.370f, light, dark);
        a.outline(a.smooth(false, 0.145f, 0.540f, 0.260f, 0.610f, 0.380f, 0.560f, 0.500f, 0.630f, 0.620f, 0.560f, 0.740f, 0.610f, 0.855f, 0.540f),
                0.034f, 0xFFFFE7A6);
        for (int i = 0; i < 4; i++) {
            a.star(0.245f + i * 0.170f, 0.710f, 0.040f, 5, 0.45f, 0f, 0xFFFFE7A6);
        }
        a.panel(0.41f, 0.145f, 0.59f, 0.245f, 0.020f, 0xFFFFE08A, 0xFFC08A26);
        a.turned(0.36f, 0.40f, -32f, () -> a.oval(0.36f, 0.40f, 0.095f, 0.048f, 0xD9FFFFFF, 0x33FFFFFF));
    }

    static void holly(LocketBoothArt a) {
        for (int side = -1; side <= 1; side += 2) {
            Path leaf = new Path();
            float s = a.s;
            float x = 0.5f;
            leaf.moveTo(x * s, 0.56f * s);
            leaf.quadTo((x + side * 0.06f) * s, 0.36f * s, (x + side * 0.16f) * s, 0.38f * s);
            leaf.quadTo((x + side * 0.20f) * s, 0.26f * s, (x + side * 0.30f) * s, 0.31f * s);
            leaf.quadTo((x + side * 0.36f) * s, 0.23f * s, (x + side * 0.48f) * s, 0.28f * s);
            leaf.quadTo((x + side * 0.42f) * s, 0.38f * s, (x + side * 0.44f) * s, 0.47f * s);
            leaf.quadTo((x + side * 0.32f) * s, 0.48f * s, (x + side * 0.30f) * s, 0.58f * s);
            leaf.quadTo((x + side * 0.16f) * s, 0.54f * s, x * s, 0.56f * s);
            leaf.close();
            a.tint(leaf, 0xFF5DB87C, 0xFF1F6B42);
            a.outline(leaf, 0.012f, 0xFF154D2F);
            a.outline(a.smooth(false, x, 0.56f, x + side * 0.22f, 0.43f, x + side * 0.46f, 0.29f), 0.010f, 0xFF154D2F);
        }
        a.ball(0.415f, 0.600f, 0.092f, 0xFFFF7B78, 0xFFB31D27);
        a.ball(0.585f, 0.600f, 0.092f, 0xFFFF7B78, 0xFFB31D27);
        a.ball(0.500f, 0.700f, 0.098f, 0xFFFF8E88, 0xFFC1272F);
        for (float[] p : new float[][]{{0.385f, 0.565f}, {0.555f, 0.565f}, {0.465f, 0.660f}}) {
            a.dot(p[0], p[1], 0.020f, 0xD9FFFFFF);
        }
    }

    static void snowman(LocketBoothArt a) {
        a.stroke(0.27f, 0.58f, 0.08f, 0.42f, 0.024f, 0xFF6B4630);
        a.stroke(0.14f, 0.47f, 0.07f, 0.50f, 0.018f, 0xFF6B4630);
        a.stroke(0.73f, 0.58f, 0.92f, 0.42f, 0.024f, 0xFF6B4630);
        a.stroke(0.86f, 0.47f, 0.93f, 0.50f, 0.018f, 0xFF6B4630);
        a.dot(0.50f, 0.715f, 0.268f, 0xFF9FB6D6);
        a.ball(0.50f, 0.715f, 0.256f, 0xFFFFFFFF, 0xFFCBDCF0);
        a.dot(0.50f, 0.375f, 0.202f, 0xFF9FB6D6);
        a.ball(0.50f, 0.375f, 0.190f, 0xFFFFFFFF, 0xFFD6E4F4);
        a.panel(0.30f, 0.205f, 0.70f, 0.255f, 0.024f, 0xFF4A5A86, 0xFF2C3A62);
        a.panel(0.36f, 0.045f, 0.64f, 0.230f, 0.030f, 0xFF5A6C9C, 0xFF2C3A62);
        a.box(0.36f, 0.175f, 0.64f, 0.212f, 0f, 0xFFE24B46);
        Path scarf = a.smooth(true, 0.305f, 0.500f, 0.500f, 0.560f, 0.695f, 0.500f, 0.715f, 0.565f, 0.500f, 0.640f, 0.285f, 0.565f);
        a.tint(scarf, 0xFFF46A62, 0xFFC72F36);
        Path end = a.through(0.610f, 0.560f, 0.700f, 0.545f, 0.735f, 0.760f, 0.635f, 0.775f);
        a.tint(end, 0xFFE24B46, 0xFFB3242C);
        for (int i = 0; i < 4; i++) {
            a.stroke(0.645f + i * 0.028f, 0.775f - i * 0.004f, 0.648f + i * 0.028f, 0.805f - i * 0.004f, 0.012f, 0xFFB3242C);
        }
        face(a, 0.50f, 0.365f, 0.165f, 0xFF2A3350);
        a.shape(a.through(0.50f, 0.378f, 0.50f, 0.410f, 0.605f, 0.408f), 0xFFF28A2E);
        a.dot(0.50f, 0.715f, 0.022f, 0xFF2C3A62);
        a.dot(0.50f, 0.810f, 0.022f, 0xFF2C3A62);
    }

    /** A log cabin with light in the windows. */
    static void cabin(LocketBoothArt a) {
        a.panel(0.66f, 0.13f, 0.77f, 0.40f, 0.010f, 0xFF9A5B43, 0xFF6E3B2B);
        a.box(0.64f, 0.11f, 0.79f, 0.155f, 0.020f, 0xFFFFFFFF);
        a.panel(0.17f, 0.46f, 0.83f, 0.93f, 0.010f, 0xFFA8683F, 0xFF7A4627);
        for (int i = 1; i < 6; i++) {
            a.stroke(0.18f, 0.46f + i * 0.078f, 0.82f, 0.46f + i * 0.078f, 0.008f, 0x59401F0C);
        }
        a.box(0.42f, 0.62f, 0.58f, 0.93f, 0.020f, 0xFF4F2A17);
        a.panel(0.435f, 0.635f, 0.565f, 0.93f, 0.014f, 0xFFC0533E, 0xFF8E3427);
        a.dot(0.540f, 0.790f, 0.012f, 0xFFFFD98A);
        for (float x : new float[]{0.295f, 0.705f}) {
            a.light(x, 0.715f, 0.120f, 0x99FFD56A);
            a.box(x - 0.078f, 0.630f, x + 0.078f, 0.800f, 0.012f, 0xFF4F2A17);
            a.panel(x - 0.064f, 0.644f, x + 0.064f, 0.786f, 0.006f, 0xFFFFF0B0, 0xFFFFC24D);
            a.stroke(x, 0.644f, x, 0.786f, 0.010f, 0xFF4F2A17);
            a.stroke(x - 0.064f, 0.715f, x + 0.064f, 0.715f, 0.010f, 0xFF4F2A17);
        }
        Path roof = a.smooth(true, 0.50f, 0.160f, 0.72f, 0.335f, 0.95f, 0.500f, 0.885f, 0.560f, 0.780f, 0.520f, 0.690f, 0.555f, 0.590f, 0.500f,
                0.500f, 0.535f, 0.410f, 0.500f, 0.310f, 0.555f, 0.220f, 0.520f, 0.115f, 0.560f, 0.05f, 0.500f, 0.28f, 0.335f);
        a.tint(roof, 0xFFFFFFFF, 0xFFCFE0F3);
        a.outline(roof, 0.008f, 0xFF9FB9D8);
    }

    static void pine(LocketBoothArt a) {
        a.panel(0.455f, 0.82f, 0.545f, 0.97f, 0.010f, 0xFF7A4A2C, 0xFF4E2D19);
        for (int i = 2; i >= 0; i--) {
            float top = 0.05f + i * 0.20f;
            float half = 0.21f + i * 0.085f;
            float low = top + 0.40f;
            Path part = a.smooth(true, 0.5f, top, 0.5f + half * 0.55f, low - 0.15f, 0.5f + half, low, 0.5f + half * 0.45f, low - 0.025f,
                    0.5f, low + 0.030f, 0.5f - half * 0.45f, low - 0.025f, 0.5f - half, low, 0.5f - half * 0.55f, low - 0.15f);
            a.tint(part, 0xFF5C9C86, 0xFF1F4F4B);
            Path snow = a.smooth(true, 0.5f, top, 0.5f + half * 0.42f, top + 0.17f, 0.5f + half * 0.25f, top + 0.205f, 0.5f + half * 0.08f, top + 0.16f,
                    0.5f - half * 0.12f, top + 0.215f, 0.5f - half * 0.42f, top + 0.17f);
            a.tint(snow, 0xFFFFFFFF, 0xFFDCE9F7);
        }
    }

    static void lantern(LocketBoothArt a) {
        a.stroke(0.50f, 0f, 0.50f, 0.12f, 0.016f, 0xFFE9B949);
        a.oval(0.50f, 0.420f, 0.372f, 0.272f, 0xFF8E1016, 0xFF8E1016);
        a.oval(0.50f, 0.420f, 0.360f, 0.260f, 0xFFFF6A4D, 0xFFC7151D);
        a.light(0.46f, 0.42f, 0.24f, 0x8CFFD27A);
        for (float part : new float[]{0.14f, 0.26f}) {
            Path rib = new Path();
            rib.addOval(new RectF((0.5f - part) * a.s, 0.160f * a.s, (0.5f + part) * a.s, 0.680f * a.s), Path.Direction.CW);
            a.outline(rib, 0.011f, 0xB3F7C860);
        }
        a.stroke(0.50f, 0.165f, 0.50f, 0.675f, 0.011f, 0xB3F7C860);
        a.panel(0.365f, 0.110f, 0.635f, 0.185f, 0.020f, 0xFFFFE08A, 0xFFC98F22);
        a.panel(0.365f, 0.655f, 0.635f, 0.730f, 0.020f, 0xFFFFE08A, 0xFFC98F22);
        a.ball(0.50f, 0.770f, 0.034f, 0xFFFFE08A, 0xFFC98F22);
        for (int i = -3; i <= 3; i++) {
            a.stroke(0.50f + i * 0.010f, 0.80f, 0.50f + i * 0.022f, 0.975f - Math.abs(i) * 0.010f, 0.014f, i % 2 == 0 ? 0xFFE2382F : 0xFFFF7A52);
        }
    }

    static void luckyEnvelope(LocketBoothArt a) {
        a.panel(0.19f, 0.06f, 0.81f, 0.94f, 0.040f, 0xFFF0403A, 0xFFB5121A);
        a.frame(0.225f, 0.095f, 0.775f, 0.905f, 0.025f, 0.010f, 0xFFF7CF6B);
        Path flap = a.smooth(false, 0.19f, 0.10f, 0.34f, 0.27f, 0.50f, 0.32f, 0.66f, 0.27f, 0.81f, 0.10f);
        a.outline(flap, 0.014f, 0xFFF7CF6B);
        a.dot(0.50f, 0.56f, 0.205f, 0xFFB37A16);
        a.ball(0.50f, 0.56f, 0.192f, 0xFFFFEFB5, 0xFFE9B23B);
        a.written("Lộc", 0.50f, 0.615f, 0.200f, Paint.Align.CENTER, 0xFFB5121A);
        a.ball(0.50f, 0.315f, 0.040f, 0xFFFFEFB5, 0xFFD79A22);
    }

    /** A square rice cake in banana leaves. */
    static void riceCake(LocketBoothArt a) {
        a.panel(0.08f, 0.10f, 0.92f, 0.92f, 0.060f, 0xFF7FBF5C, 0xFF3F7D34);
        for (int i = 0; i < 9; i++) {
            a.stroke(0.12f + i * 0.095f, 0.12f, 0.10f + i * 0.095f, 0.90f, 0.008f, 0x332A5A22);
        }
        a.shape(a.through(0.10f, 0.17f, 0.50f, 0.115f, 0.87f, 0.115f, 0.90f, 0.30f), 0x26FFFFFF);
        for (float at : new float[]{0.36f, 0.64f}) {
            a.stroke(at, 0.10f, at, 0.92f, 0.030f, 0xFFB9822F);
            a.stroke(at, 0.10f, at, 0.92f, 0.018f, 0xFFF4DA8E);
            a.stroke(0.08f, at, 0.92f, at, 0.030f, 0xFFB9822F);
            a.stroke(0.08f, at, 0.92f, at, 0.018f, 0xFFF4DA8E);
        }
        a.panel(0.385f, 0.385f, 0.615f, 0.615f, 0.010f, 0xFFF0403A, 0xFFB5121A);
        a.written("Tết", 0.50f, 0.555f, 0.165f, Paint.Align.CENTER, 0xFFFFE9A8);
    }

    // ------------------------------------------------------------------------------------------ sweet things

    static void strawberry(LocketBoothArt a, boolean withFace) {
        Path body = a.smooth(true, 0.50f, 0.965f, 0.22f, 0.740f, 0.095f, 0.440f, 0.230f, 0.260f, 0.50f, 0.275f, 0.770f, 0.260f, 0.905f, 0.440f,
                0.78f, 0.740f);
        a.tint(body, 0xFFFF7F86, 0xFFD2263F);
        a.outline(body, 0.016f, 0xFF9E1A30);
        a.light(0.33f, 0.42f, 0.17f, 0x8CFFFFFF);
        float[][] seeds = {{0.24f, 0.52f}, {0.40f, 0.42f}, {0.62f, 0.42f}, {0.78f, 0.52f}, {0.34f, 0.74f}, {0.50f, 0.84f}, {0.67f, 0.74f}};
        for (float[] seed : seeds) {
            a.oval(seed[0], seed[1], 0.016f, 0.024f, 0xFFFFE7A6, 0xFFF5C24D);
        }
        for (int i = -2; i <= 2; i++) {
            final int turn = i;
            a.turned(0.50f, 0.235f, turn * 34f, () -> {
                Path leaf = a.smooth(true, 0.50f, 0.195f, 0.565f, 0.300f, 0.50f, 0.445f, 0.435f, 0.300f);
                a.tint(leaf, 0xFF8CCB6B, 0xFF3F8B45);
                a.outline(leaf, 0.010f, 0xFF2E6B36);
            });
        }
        a.outline(a.smooth(false, 0.50f, 0.23f, 0.52f, 0.13f, 0.58f, 0.06f), 0.040f, 0xFF3F8B45);
        if (withFace) {
            face(a, 0.50f, 0.580f, 0.250f, INK);
        }
    }

    static void milk(LocketBoothArt a) {
        a.stroke(0.62f, 0.26f, 0.74f, 0.03f, 0.040f, 0xFFF28CA6);
        Path roof = a.through(0.24f, 0.36f, 0.33f, 0.16f, 0.67f, 0.16f, 0.76f, 0.36f);
        a.tint(roof, 0xFFFFC2CF, 0xFFF08CA4);
        a.panel(0.33f, 0.095f, 0.67f, 0.175f, 0.010f, 0xFFFFD6DF, 0xFFF39FB4);
        a.panel(0.24f, 0.35f, 0.76f, 0.95f, 0.020f, 0xFFFFFFFF, 0xFFF4E4E8);
        Path wave = a.smooth(false, 0.24f, 0.53f, 0.33f, 0.48f, 0.42f, 0.54f, 0.50f, 0.48f, 0.58f, 0.54f, 0.67f, 0.48f, 0.76f, 0.53f);
        wave.lineTo(0.76f * a.s, 0.35f * a.s);
        wave.lineTo(0.24f * a.s, 0.35f * a.s);
        wave.close();
        a.tint(wave, 0xFFF9A6B9, 0xFFF9A6B9);
        a.written("Sữa dâu", 0.50f, 0.460f, 0.125f, Paint.Align.CENTER, 0xFFFFFFFF);
        face(a, 0.50f, 0.700f, 0.200f, INK);
        a.box(0.70f, 0.35f, 0.76f, 0.95f, 0.010f, 0x14A0405A);
        a.frame(0.24f, 0.35f, 0.76f, 0.95f, 0.020f, 0.010f, 0xFFD97F95);
    }

    static void cakeSlice(LocketBoothArt a) {
        Path side = a.through(0.08f, 0.49f, 0.90f, 0.42f, 0.90f, 0.82f, 0.08f, 0.90f);
        a.tint(side, 0xFFFFE9C9, 0xFFF1C78C);
        Path cream = a.through(0.08f, 0.645f, 0.90f, 0.570f, 0.90f, 0.645f, 0.08f, 0.725f);
        a.shape(cream, 0xFFFFF9F2);
        for (int i = 0; i < 4; i++) {
            float x = 0.20f + i * 0.20f;
            a.oval(x, 0.690f - i * 0.018f, 0.060f, 0.036f, 0xFFF0566B, 0xFFD2263F);
            a.oval(x, 0.690f - i * 0.018f, 0.028f, 0.018f, 0xFFFFC2C6, 0xFFFFC2C6);
        }
        Path top = a.through(0.08f, 0.49f, 0.55f, 0.28f, 0.90f, 0.42f);
        a.tint(top, 0xFFFFFFFF, 0xFFFDEAEA);
        Path drip = a.smooth(true, 0.08f, 0.47f, 0.50f, 0.430f, 0.90f, 0.40f, 0.905f, 0.500f, 0.82f, 0.470f, 0.74f, 0.530f, 0.64f, 0.480f, 0.53f, 0.550f,
                0.42f, 0.500f, 0.32f, 0.575f, 0.22f, 0.520f, 0.12f, 0.590f, 0.07f, 0.530f);
        a.tint(drip, 0xFFFFFFFF, 0xFFFCE3E7);
        a.outline(a.through(0.08f, 0.49f, 0.55f, 0.28f, 0.90f, 0.42f, 0.90f, 0.82f, 0.08f, 0.90f), 0.010f, 0x66B97A4A);
        a.canvas.save();
        a.canvas.translate(0.36f * a.s, 0.02f * a.s);
        a.canvas.scale(0.40f, 0.40f);
        strawberry(a, false);
        a.canvas.restore();
    }

    static void lollipop(LocketBoothArt a, int light, int dark) {
        a.stroke(0.50f, 0.55f, 0.50f, 0.96f, 0.040f, 0xFFE9DCCB);
        a.stroke(0.50f, 0.55f, 0.50f, 0.96f, 0.024f, 0xFFFFFFFF);
        a.dot(0.50f, 0.33f, 0.300f, LocketBoothArt.mix(dark, INK, 0.2f));
        a.ball(0.50f, 0.33f, 0.286f, 0xFFFFFFFF, light);
        Path swirl = new Path();
        for (int i = 0; i <= 90; i++) {
            double turn = i * Math.PI / 15d;
            float r = 0.262f * i / 90f;
            float x = (0.50f + (float) Math.cos(turn) * r) * a.s;
            float y = (0.33f + (float) Math.sin(turn) * r) * a.s;
            if (i == 0) {
                swirl.moveTo(x, y);
            } else {
                swirl.lineTo(x, y);
            }
        }
        a.outline(swirl, 0.044f, dark);
        a.turned(0.40f, 0.20f, -35f, () -> a.oval(0.40f, 0.20f, 0.080f, 0.034f, 0xB3FFFFFF, 0x40FFFFFF));
        bow(a, 0.50f, 0.680f, 0.34f, light, dark);
    }

    static void heartBalloon(LocketBoothArt a, int light, int dark) {
        a.outline(a.smooth(false, 0.50f, 0.72f, 0.47f, 0.82f, 0.54f, 0.90f, 0.50f, 0.99f), 0.012f, 0xFF8A6A5A);
        a.shape(a.through(0.50f, 0.665f, 0.455f, 0.735f, 0.545f, 0.735f), dark);
        Path heart = LocketBoothArt.heart(new RectF(0.08f * a.s, 0.04f * a.s, 0.92f * a.s, 0.70f * a.s));
        a.tint(heart, light, dark);
        a.outline(heart, 0.012f, LocketBoothArt.mix(dark, INK, 0.25f));
        a.turned(0.27f, 0.22f, -38f, () -> a.oval(0.27f, 0.22f, 0.110f, 0.050f, 0xD9FFFFFF, 0x4DFFFFFF));
        a.dot(0.175f, 0.345f, 0.024f, 0x99FFFFFF);
    }

    /** A cup of milk tea with pearls. */
    static void bubbleTea(LocketBoothArt a) {
        a.stroke(0.56f, 0.30f, 0.66f, 0.02f, 0.070f, 0xFFB5443C);
        a.stroke(0.56f, 0.30f, 0.66f, 0.02f, 0.048f, 0xFFF07A6A);
        Path cup = a.through(0.20f, 0.27f, 0.80f, 0.27f, 0.71f, 0.94f, 0.29f, 0.94f);
        a.tint(cup, 0xFFF1D3AC, 0xFFC98E58);
        a.shape(a.through(0.20f, 0.27f, 0.80f, 0.27f, 0.785f, 0.38f, 0.215f, 0.38f), 0x73FFFFFF);
        float[][] pearls = {{0.34f, 0.885f}, {0.44f, 0.895f}, {0.55f, 0.890f}, {0.65f, 0.880f}, {0.38f, 0.805f}, {0.50f, 0.815f}, {0.61f, 0.800f}};
        for (float[] pearl : pearls) {
            a.ball(pearl[0], pearl[1], 0.042f, 0xFF7A4A34, 0xFF2E1810);
        }
        a.outline(cup, 0.016f, 0xFF8A5A34);
        a.panel(0.155f, 0.195f, 0.845f, 0.285f, 0.030f, 0xFFFFFFFF, 0xFFDCE3EA);
        face(a, 0.50f, 0.560f, 0.215f, INK);
    }

    static void popcorn(LocketBoothArt a) {
        float[][] puffs = {{0.24f, 0.36f}, {0.36f, 0.27f}, {0.50f, 0.22f}, {0.64f, 0.27f}, {0.76f, 0.36f}, {0.32f, 0.40f}, {0.46f, 0.34f}, {0.59f, 0.37f},
                {0.69f, 0.42f}, {0.42f, 0.14f}, {0.60f, 0.13f}};
        for (float[] puff : puffs) {
            for (int i = 0; i < 4; i++) {
                double turn = Math.PI * 0.5d * i + puff[0] * 9d;
                a.dot(puff[0] + (float) Math.cos(turn) * 0.042f, puff[1] + (float) Math.sin(turn) * 0.042f, 0.060f, 0xFFE0A94A);
            }
            for (int i = 0; i < 4; i++) {
                double turn = Math.PI * 0.5d * i + puff[0] * 9d;
                a.ball(puff[0] + (float) Math.cos(turn) * 0.042f, puff[1] + (float) Math.sin(turn) * 0.042f, 0.051f, 0xFFFFFDF2, 0xFFFFE3A0);
            }
            a.dot(puff[0], puff[1], 0.018f, 0xFFF0B84F);
        }
        Path tub = a.through(0.16f, 0.42f, 0.84f, 0.42f, 0.73f, 0.95f, 0.27f, 0.95f);
        a.tint(tub, 0xFFFFFFFF, 0xFFF1E4DA);
        for (int i = 0; i < 4; i++) {
            float top = 0.16f + i * 0.194f;
            float low = 0.27f + i * 0.1314f;
            a.shape(a.through(top, 0.42f, top + 0.097f, 0.42f, low + 0.0657f, 0.95f, low, 0.95f), 0xFFDE3B3F);
        }
        a.oval(0.50f, 0.680f, 0.175f, 0.125f, 0xFFFFFFFF, 0xFFFFF3E6);
        face(a, 0.50f, 0.660f, 0.165f, INK);
        a.outline(tub, 0.012f, 0xFF96262A);
    }

    static void coffee(LocketBoothArt a) {
        a.ball(0.46f, 0.52f, 0.44f, 0xFFFFFFFF, 0xFFDDD3C6);
        a.ring(0.46f, 0.52f, 0.385f, 0.008f, 0x40806A52);
        a.panel(0.70f, 0.455f, 0.965f, 0.585f, 0.060f, 0xFFFFFFFF, 0xFFD6CABB);
        a.dot(0.46f, 0.52f, 0.305f, 0x40402A18);
        a.ball(0.46f, 0.51f, 0.292f, 0xFFFFFFFF, 0xFFE4DACD);
        a.ball(0.46f, 0.51f, 0.248f, 0xFFC68A55, 0xFF8A5530);
        a.ring(0.46f, 0.51f, 0.205f, 0.016f, 0x66F3D9B4);
        a.heart(0.46f, 0.520f, 0.245f, 0f, 0xFFFFF1DC);
        a.heart(0.46f, 0.510f, 0.150f, 0f, 0xFFD3A068);
        a.heart(0.46f, 0.505f, 0.085f, 0f, 0xFFFFF1DC);
    }

    // ------------------------------------------------------------------------------------------ plants, paper

    /** A twig with pairs of round leaves. */
    static void sprig(LocketBoothArt a, int light, int dark) {
        a.outline(a.smooth(false, 0.10f, 0.95f, 0.30f, 0.68f, 0.52f, 0.42f, 0.86f, 0.08f), 0.012f, LocketBoothArt.mix(dark, INK, 0.35f));
        for (int i = 0; i < 7; i++) {
            float part = (i + 0.6f) / 7f;
            float x = 0.10f + part * 0.76f;
            float y = 0.95f - part * 0.87f + (float) Math.sin(part * Math.PI) * -0.02f;
            float r = 0.165f - i * 0.014f;
            for (int side = -1; side <= 1; side += 2) {
                final int to = side;
                a.turned(x, y, -48f + to * 62f, () -> {
                    Path leaf = a.smooth(true, x, y, x + r * 0.55f, y - r * 0.42f, x + r * 1.25f, y - r * 0.10f, x + r * 1.18f, y + r * 0.14f,
                            x + r * 0.55f, y + r * 0.42f);
                    a.tint(leaf, to > 0 ? light : LocketBoothArt.mix(light, dark, 0.35f), dark);
                    a.stroke(x, y, x + r * 1.02f, y, 0.005f, 0x59FFFFFF);
                });
            }
        }
    }

    static void daisy(LocketBoothArt a, float x, float y, float r, int petal, int shade, int middle) {
        for (int i = 0; i < 13; i++) {
            a.turned(x, y, i * 360f / 13f, () -> {
                a.oval(x, y - r * 0.62f, r * 0.185f, r * 0.40f, petal, shade);
            });
        }
        a.ball(x, y, r * 0.285f, LocketBoothArt.mix(middle, 0xFFFFFFFF, 0.35f), LocketBoothArt.mix(middle, INK, 0.18f));
    }

    static void rose(LocketBoothArt a, float x, float y, float r, int light, int dark) {
        for (int i = 0; i < 6; i++) {
            double turn = Math.PI * 2d * i / 6d + 0.3d;
            a.ball(x + (float) Math.cos(turn) * r * 0.48f, y + (float) Math.sin(turn) * r * 0.48f, r * 0.54f, light, dark);
        }
        a.ball(x, y, r * 0.62f, light, dark);
        int line = LocketBoothArt.mix(dark, INK, 0.28f);
        Path swirl = new Path();
        for (int i = 0; i <= 44; i++) {
            double turn = i * 0.30d;
            float at = r * 0.50f * i / 44f;
            float px = (x + (float) Math.cos(turn) * at) * a.s;
            float py = (y + (float) Math.sin(turn) * at) * a.s;
            if (i == 0) {
                swirl.moveTo(px, py);
            } else {
                swirl.lineTo(px, py);
            }
        }
        a.outline(swirl, r * 0.055f, line);
    }

    /** Dried flowers tied with a thread. */
    static void bouquet(LocketBoothArt a) {
        float[][] tips = {{0.16f, 0.20f}, {0.32f, 0.09f}, {0.50f, 0.05f}, {0.68f, 0.09f}, {0.84f, 0.20f}, {0.25f, 0.31f}, {0.75f, 0.31f}};
        for (float[] tip : tips) {
            a.outline(a.smooth(false, 0.50f + (0.50f - tip[0]) * 0.35f, 0.96f, 0.50f, 0.70f, tip[0], tip[1]), 0.012f, 0xFF7F8A55);
        }
        for (int i = 0; i < 4; i++) {
            float y = 0.46f + i * 0.055f;
            a.leaf(0.50f, y + 0.10f, 0.22f, -150f + i * 8f, 0xFF97A56A);
            a.leaf(0.50f, y + 0.10f, 0.22f, -30f - i * 8f, 0xFF869659);
        }
        for (int i = 0; i < 9; i++) {
            a.dot(0.11f + (i % 3) * 0.045f, 0.12f + (i / 3) * 0.042f, 0.019f, 0xFFF3E2C2);
            a.dot(0.80f + (i % 3) * 0.045f, 0.12f + (i / 3) * 0.042f, 0.019f, 0xFFF3E2C2);
        }
        daisy(a, 0.33f, 0.16f, 0.125f, 0xFFFFFFFF, 0xFFF0E4D2, 0xFFE9A93A);
        daisy(a, 0.69f, 0.17f, 0.120f, 0xFFFFFFFF, 0xFFF0E4D2, 0xFFE9A93A);
        rose(a, 0.50f, 0.185f, 0.145f, 0xFFF6C3B5, 0xFFD98C7E);
        rose(a, 0.32f, 0.375f, 0.110f, 0xFFF3D5A8, 0xFFD9A663);
        rose(a, 0.67f, 0.385f, 0.115f, 0xFFEFB0A6, 0xFFC97568);
        daisy(a, 0.50f, 0.395f, 0.100f, 0xFFFFFFFF, 0xFFF0E4D2, 0xFFE9A93A);
        bow(a, 0.50f, 0.700f, 0.36f, 0xFFF7EBD6, 0xFFD2B48C);
    }

    static void waxSeal(LocketBoothArt a, int light, int dark) {
        Path blob = a.smooth(true, 0.50f, 0.05f, 0.75f, 0.09f, 0.93f, 0.28f, 0.91f, 0.53f, 0.95f, 0.72f, 0.74f, 0.90f, 0.50f, 0.94f, 0.28f, 0.91f,
                0.08f, 0.74f, 0.08f, 0.50f, 0.06f, 0.28f, 0.26f, 0.10f);
        a.tint(blob, light, dark);
        a.ring(0.50f, 0.50f, 0.300f, 0.030f, LocketBoothArt.mix(dark, INK, 0.25f));
        a.ring(0.495f, 0.490f, 0.300f, 0.016f, LocketBoothArt.mix(light, 0xFFFFFFFF, 0.30f));
        a.heart(0.505f, 0.530f, 0.310f, 0f, LocketBoothArt.mix(dark, INK, 0.25f));
        a.heart(0.495f, 0.515f, 0.290f, 0f, LocketBoothArt.mix(light, 0xFFFFFFFF, 0.14f));
    }

    /** A postage stamp with mountains and a postmark. */
    static void stamp(LocketBoothArt a) {
        a.box(0.12f, 0.07f, 0.88f, 0.93f, 0f, 0xFFFFFDF6);
        Paint hole = new Paint(Paint.ANTI_ALIAS_FLAG);
        hole.setXfermode(new android.graphics.PorterDuffXfermode(android.graphics.PorterDuff.Mode.CLEAR));
        for (int i = 0; i <= 10; i++) {
            float x = 0.12f + i * 0.076f;
            a.canvas.drawCircle(x * a.s, 0.07f * a.s, 0.022f * a.s, hole);
            a.canvas.drawCircle(x * a.s, 0.93f * a.s, 0.022f * a.s, hole);
        }
        for (int i = 0; i <= 11; i++) {
            float y = 0.07f + i * 0.0782f;
            a.canvas.drawCircle(0.12f * a.s, y * a.s, 0.022f * a.s, hole);
            a.canvas.drawCircle(0.88f * a.s, y * a.s, 0.022f * a.s, hole);
        }
        a.panel(0.19f, 0.14f, 0.81f, 0.86f, 0.010f, 0xFFFFD9A8, 0xFFF39B7F);
        a.ball(0.62f, 0.34f, 0.085f, 0xFFFFF3C4, 0xFFFFC861);
        a.canvas.save();
        a.canvas.clipRect(0.19f * a.s, 0.14f * a.s, 0.81f * a.s, 0.86f * a.s);
        a.tint(a.through(0.15f, 0.80f, 0.36f, 0.42f, 0.52f, 0.66f, 0.66f, 0.48f, 0.88f, 0.80f), 0xFF7A8FB8, 0xFF4D6390);
        a.tint(a.smooth(true, 0.10f, 0.72f, 0.36f, 0.66f, 0.60f, 0.73f, 0.90f, 0.67f, 0.90f, 0.92f, 0.10f, 0.92f), 0xFF5FA58C, 0xFF2F6F63);
        a.canvas.restore();
        a.written("Việt Nam", 0.50f, 0.830f, 0.120f, Paint.Align.CENTER, 0xFFFFFFFF);
        a.ring(0.26f, 0.26f, 0.170f, 0.010f, 0x8C3A3550);
        a.ring(0.26f, 0.26f, 0.125f, 0.007f, 0x8C3A3550);
        for (int i = 0; i < 4; i++) {
            float y = 0.17f + i * 0.055f;
            a.outline(a.smooth(false, 0.43f, y, 0.53f, y - 0.018f, 0.63f, y, 0.73f, y - 0.018f, 0.82f, y), 0.009f, 0x8C3A3550);
        }
    }

    static void peg(LocketBoothArt a) {
        a.panel(0.36f, 0.06f, 0.64f, 0.94f, 0.050f, 0xFFF0CE97, 0xFFC79450);
        a.stroke(0.50f, 0.08f, 0.50f, 0.92f, 0.016f, 0x66704214);
        a.panel(0.32f, 0.36f, 0.68f, 0.46f, 0.030f, 0xFFD6DCE4, 0xFF8A94A2);
    }

    static void pin(LocketBoothArt a, int light, int dark) {
        a.oval(0.56f, 0.64f, 0.22f, 0.13f, 0x40201010, 0x40201010);
        a.ball(0.50f, 0.46f, 0.270f, light, dark);
        a.dot(0.41f, 0.36f, 0.060f, 0xCCFFFFFF);
    }

    // ------------------------------------------------------------------------------------------ sky and travel

    static void sun(LocketBoothArt a) {
        for (int i = 0; i < 12; i++) {
            a.turned(0.50f, 0.50f, i * 30f, () -> {
                a.tint(a.smooth(true, 0.50f, 0.045f, 0.545f, 0.145f, 0.50f, 0.205f, 0.455f, 0.145f), 0xFFFFC23D, 0xFFFFA62B);
            });
        }
        a.dot(0.50f, 0.50f, 0.275f, 0xFFF29A1F);
        a.ball(0.50f, 0.50f, 0.262f, 0xFFFFF0A0, 0xFFFFC233);
        face(a, 0.50f, 0.480f, 0.220f, 0xFF7A3E12);
    }

    static void cloud(LocketBoothArt a, boolean withFace) {
        int low = 0xFFCFE4F5;
        a.ball(0.22f, 0.600f, 0.150f, 0xFFFFFFFF, low);
        a.ball(0.80f, 0.600f, 0.150f, 0xFFFFFFFF, low);
        a.ball(0.38f, 0.470f, 0.200f, 0xFFFFFFFF, low);
        a.ball(0.62f, 0.480f, 0.185f, 0xFFFFFFFF, low);
        a.panel(0.18f, 0.500f, 0.84f, 0.750f, 0.125f, 0xFFFFFFFF, low);
        if (withFace) {
            face(a, 0.50f, 0.580f, 0.200f, 0xFF46607E);
        }
    }

    static void airBalloon(LocketBoothArt a) {
        int[] colors = {0xFFF2785C, 0xFFFFD36B, 0xFF5FB8B0, 0xFFFFF4DC};
        Path bag = a.smooth(true, 0.50f, 0.030f, 0.74f, 0.090f, 0.86f, 0.300f, 0.76f, 0.500f, 0.60f, 0.670f, 0.40f, 0.670f, 0.24f, 0.500f, 0.14f, 0.300f,
                0.26f, 0.090f);
        a.canvas.save();
        a.canvas.clipPath(bag);
        a.box(0f, 0f, 1f, 0.72f, 0f, colors[0]);
        for (int i = 0; i < 4; i++) {
            float half = 0.38f - i * 0.10f;
            a.oval(0.50f, 0.340f, half, 0.400f, colors[i], LocketBoothArt.mix(colors[i], 0xFF7A3E2A, 0.22f));
        }
        a.light(0.34f, 0.22f, 0.20f, 0x80FFFFFF);
        a.canvas.restore();
        a.outline(bag, 0.012f, 0xFFA04A38);
        for (float x : new float[]{0.42f, 0.50f, 0.58f}) {
            a.stroke(x, 0.670f, 0.5f + (x - 0.5f) * 0.9f, 0.800f, 0.008f, 0xFF7A5236);
        }
        a.ball(0.50f, 0.770f, 0.066f, 0xFFFFD9A0, 0xFFF0B063);
        a.dot(0.452f, 0.715f, 0.024f, 0xFFF0B063);
        a.dot(0.548f, 0.715f, 0.024f, 0xFFF0B063);
        face(a, 0.50f, 0.762f, 0.055f, INK);
        a.panel(0.405f, 0.805f, 0.595f, 0.960f, 0.030f, 0xFFD79E5E, 0xFF8E5A2C);
        a.stroke(0.41f, 0.860f, 0.59f, 0.860f, 0.010f, 0x66502A10);
        a.stroke(0.41f, 0.910f, 0.59f, 0.910f, 0.010f, 0x66502A10);
        a.panel(0.390f, 0.790f, 0.610f, 0.828f, 0.018f, 0xFFE9BB80, 0xFFB27A42);
    }

    static void paperPlane(LocketBoothArt a) {
        a.tint(a.through(0.05f, 0.46f, 0.96f, 0.10f, 0.40f, 0.60f), 0xFFFFFFFF, 0xFFE3EDF7);
        a.tint(a.through(0.40f, 0.60f, 0.96f, 0.10f, 0.72f, 0.86f), 0xFFFDFEFF, 0xFFC9DAEA);
        a.shape(a.through(0.40f, 0.60f, 0.96f, 0.10f, 0.42f, 0.88f), 0xFF9DB6CE);
        a.shape(a.through(0.42f, 0.88f, 0.50f, 0.680f, 0.555f, 0.735f), 0xFF7F9BB6);
    }

    static void rainbow(LocketBoothArt a) {
        int[] colors = {0xFFF58A8A, 0xFFFFC078, 0xFFFFE38A, 0xFF9ADBA6, 0xFF8EC5F2, 0xFFC0A8F0};
        for (int i = 0; i < colors.length; i++) {
            Path arc = new Path();
            float r = 0.40f - i * 0.045f;
            arc.addArc(new RectF((0.5f - r) * a.s, (0.62f - r) * a.s, (0.5f + r) * a.s, (0.62f + r) * a.s), 180f, 180f);
            a.outline(arc, 0.047f, colors[i]);
        }
        for (float x : new float[]{0.21f, 0.79f}) {
            a.ball(x - 0.085f, 0.665f, 0.078f, 0xFFFFFFFF, 0xFFD5E7F6);
            a.ball(x + 0.085f, 0.665f, 0.078f, 0xFFFFFFFF, 0xFFD5E7F6);
            a.ball(x, 0.630f, 0.105f, 0xFFFFFFFF, 0xFFD5E7F6);
            a.panel(x - 0.150f, 0.660f, x + 0.150f, 0.745f, 0.042f, 0xFFFFFFFF, 0xFFD5E7F6);
        }
    }

    static void planet(LocketBoothArt a, int light, int dark, int ring) {
        Path back = new Path();
        back.addArc(new RectF(0.03f * a.s, 0.375f * a.s, 0.97f * a.s, 0.625f * a.s), 180f, 180f);
        a.turned(0.5f, 0.5f, -18f, () -> a.outline(back, 0.050f, LocketBoothArt.mix(ring, INK, 0.25f)));
        a.ball(0.50f, 0.50f, 0.290f, light, dark);
        a.turned(0.5f, 0.5f, -18f, () -> {
            a.stroke(0.270f, 0.42f, 0.60f, 0.42f, 0.030f, 0x40FFFFFF);
            a.stroke(0.330f, 0.62f, 0.72f, 0.62f, 0.030f, 0x33FFFFFF);
            Path front = new Path();
            front.addArc(new RectF(0.03f * a.s, 0.375f * a.s, 0.97f * a.s, 0.625f * a.s), 0f, 180f);
            a.outline(front, 0.050f, ring);
        });
        face(a, 0.50f, 0.455f, 0.180f, INK);
    }

    static void suitcase(LocketBoothArt a) {
        a.frame(0.38f, 0.14f, 0.62f, 0.34f, 0.040f, 0.040f, 0xFF6E4128);
        a.panel(0.08f, 0.27f, 0.92f, 0.90f, 0.060f, 0xFFE8A265, 0xFFB86B34);
        a.frame(0.08f, 0.27f, 0.92f, 0.90f, 0.060f, 0.016f, 0xFF7A4220);
        for (float x : new float[]{0.24f, 0.76f}) {
            a.panel(x - 0.045f, 0.27f, x + 0.045f, 0.90f, 0f, 0xFF8E5530, 0xFF5E3319);
            a.panel(x - 0.030f, 0.50f, x + 0.030f, 0.57f, 0.010f, 0xFFFFE6A0, 0xFFD0A03C);
        }
        a.heart(0.50f, 0.46f, 0.16f, -8f, 0xFFEF5A68);
        a.star(0.40f, 0.72f, 0.065f, 5, 0.46f, 12f, 0xFFFFE27A);
        a.dot(0.60f, 0.71f, 0.065f, 0xFF67B7C9);
        a.dot(0.60f, 0.71f, 0.042f, 0xFFFFFFFF);
    }

    static void passport(LocketBoothArt a) {
        a.box(0.22f, 0.07f, 0.86f, 0.93f, 0.040f, 0xFFF3EBDD);
        a.panel(0.17f, 0.07f, 0.81f, 0.93f, 0.040f, 0xFF34568F, 0xFF1B2F58);
        a.frame(0.205f, 0.105f, 0.775f, 0.895f, 0.025f, 0.006f, 0x80F3D27A);
        a.ring(0.49f, 0.49f, 0.150f, 0.014f, 0xFFF3D27A);
        Path oval = new Path();
        oval.addOval(new RectF(0.425f * a.s, 0.34f * a.s, 0.555f * a.s, 0.64f * a.s), Path.Direction.CW);
        a.outline(oval, 0.010f, 0xFFF3D27A);
        a.stroke(0.34f, 0.49f, 0.64f, 0.49f, 0.010f, 0xFFF3D27A);
        a.written("Hộ chiếu", 0.49f, 0.255f, 0.130f, Paint.Align.CENTER, 0xFFF3D27A);
        a.written("đi chơi", 0.49f, 0.800f, 0.130f, Paint.Align.CENTER, 0xFFF3D27A);
    }

    // -------------------------------------------------------------------------------------- cameras and cinema

    static void camera(LocketBoothArt a, int light, int dark) {
        int rim = LocketBoothArt.mix(dark, INK, 0.5f);
        a.panel(0.18f, 0.195f, 0.34f, 0.31f, 0.030f, 0xFFEDE6DA, 0xFFB6AA98);
        a.panel(0.36f, 0.130f, 0.66f, 0.36f, 0.050f, light, dark);
        a.panel(0.05f, 0.270f, 0.95f, 0.860f, 0.085f, light, dark);
        a.panel(0.05f, 0.420f, 0.95f, 0.720f, 0f, 0xFF5B4A44, 0xFF3A2D29);
        a.frame(0.05f, 0.270f, 0.95f, 0.860f, 0.085f, 0.016f, rim);
        a.panel(0.72f, 0.315f, 0.87f, 0.390f, 0.020f, 0xFFFFF8D6, 0xFFE8D79A);
        a.dot(0.50f, 0.570f, 0.262f, rim);
        a.ball(0.50f, 0.570f, 0.246f, 0xFFF4EFE6, 0xFFB9AD9B);
        a.dot(0.50f, 0.570f, 0.196f, 0xFF2B2526);
        a.ball(0.50f, 0.570f, 0.160f, 0xFF7FA6D8, 0xFF1B2A4A);
        a.ball(0.50f, 0.570f, 0.090f, 0xFF45639A, 0xFF0D1428);
        a.dot(0.445f, 0.505f, 0.036f, 0xE6FFFFFF);
        a.dot(0.550f, 0.630f, 0.016f, 0xB3FFFFFF);
        a.heart(0.165f, 0.350f, 0.085f, -8f, 0xFFEF5A68);
    }

    static void canister(LocketBoothArt a) {
        Path tongue = a.smooth(true, 0.56f, 0.30f, 0.80f, 0.32f, 0.97f, 0.42f, 0.96f, 0.78f, 0.80f, 0.72f, 0.56f, 0.76f);
        a.tint(tongue, 0xFF6A4632, 0xFF3A2318);
        for (int i = 0; i < 4; i++) {
            a.box(0.62f + i * 0.085f, 0.345f + i * 0.016f, 0.655f + i * 0.085f, 0.385f + i * 0.016f, 0.008f, 0xFFF6E9D2);
            a.box(0.62f + i * 0.085f, 0.665f + i * 0.004f, 0.655f + i * 0.085f, 0.705f + i * 0.004f, 0.008f, 0xFFF6E9D2);
        }
        a.panel(0.27f, 0.045f, 0.39f, 0.16f, 0.020f, 0xFF55504E, 0xFF1E1B1A);
        a.panel(0.08f, 0.180f, 0.58f, 0.860f, 0.030f, 0xFFFFD257, 0xFFE89220);
        a.panel(0.08f, 0.420f, 0.58f, 0.660f, 0f, 0xFFE24B3C, 0xFFB92E26);
        a.written("Phim", 0.33f, 0.590f, 0.180f, Paint.Align.CENTER, 0xFFFFF6DC);
        a.word("400", 0.33f, 0.350f, 0.120f, LocketBoothArt.CONDENSED, 0.04f, Paint.Align.CENTER, 0xFF5A2E0C);
        a.box(0.13f, 0.180f, 0.175f, 0.860f, 0f, 0x66FFFFFF);
        a.panel(0.055f, 0.130f, 0.605f, 0.215f, 0.030f, 0xFF55504E, 0xFF1E1B1A);
        a.panel(0.055f, 0.825f, 0.605f, 0.910f, 0.030f, 0xFF55504E, 0xFF1E1B1A);
    }

    static void clapper(LocketBoothArt a) {
        a.panel(0.09f, 0.38f, 0.91f, 0.92f, 0.035f, 0xFF4A4650, 0xFF23202A);
        stripes(a, 0.09f, 0.38f, 0.91f, 0.50f);
        a.turned(0.11f, 0.36f, -14f, () -> {
            a.panel(0.09f, 0.24f, 0.91f, 0.36f, 0.015f, 0xFF4A4650, 0xFF23202A);
            stripes(a, 0.09f, 0.24f, 0.91f, 0.36f);
        });
        a.ball(0.13f, 0.375f, 0.030f, 0xFFFFFFFF, 0xFF9AA0AA);
        a.written("Cảnh 1", 0.31f, 0.680f, 0.145f, Paint.Align.CENTER, 0xFFFFFFFF);
        a.written("Diễn!", 0.69f, 0.680f, 0.145f, Paint.Align.CENTER, 0xFFFFE27A);
        a.stroke(0.15f, 0.735f, 0.85f, 0.735f, 0.007f, 0x80FFFFFF);
        a.written("Đạo diễn: bạn", 0.50f, 0.855f, 0.110f, Paint.Align.CENTER, 0xFFE4E0EC);
    }

    private static void stripes(LocketBoothArt a, float l, float t, float r, float b) {
        a.canvas.save();
        a.canvas.clipRect(l * a.s, t * a.s, r * a.s, b * a.s);
        for (int i = -1; i < 7; i++) {
            float x = l + i * 0.15f;
            a.shape(a.through(x + 0.06f, t, x + 0.135f, t, x + 0.075f, b, x, b), 0xFFFFFFFF);
        }
        a.canvas.restore();
    }

    static void champagne(LocketBoothArt a) {
        for (int side = -1; side <= 1; side += 2) {
            final int to = side;
            a.turned(0.5f + to * 0.18f, 0.60f, to * 15f, () -> {
                float x = 0.5f + to * 0.18f;
                a.stroke(x, 0.60f, x, 0.900f, 0.018f, 0xFFF7E7BC);
                a.oval(x, 0.915f, 0.105f, 0.022f, 0xFFFFF6DA, 0xFFD9B364);
                Path glass = a.smooth(true, x - 0.095f, 0.19f, x + 0.095f, 0.19f, x + 0.115f, 0.38f, x + 0.060f, 0.57f, x, 0.625f, x - 0.060f, 0.57f, x - 0.115f, 0.38f);
                a.tint(glass, 0x73FFFFFF, 0x59FFF3D0);
                Path wine = a.smooth(true, x - 0.108f, 0.335f, x, 0.318f, x + 0.108f, 0.335f, x + 0.104f, 0.435f, x + 0.055f, 0.560f, x, 0.605f, x - 0.055f, 0.560f, x - 0.104f, 0.435f);
                a.tint(wine, 0xFFFFE79A, 0xFFE6A93A);
                for (int i = 0; i < 7; i++) {
                    a.dot(x + ((i * 37) % 11 - 5) * 0.013f, 0.365f + i * 0.030f, 0.0085f, 0xE6FFFFFF);
                }
                a.outline(glass, 0.011f, 0xFFFFF3CF);
                a.stroke(x - 0.070f, 0.25f, x - 0.072f, 0.43f, 0.014f, 0x99FFFFFF);
            });
        }
        a.sparkle(0.50f, 0.10f, 0.095f, 0xFFFFF3C4);
        a.sparkle(0.36f, 0.06f, 0.045f, 0xFFFFE08A);
        a.sparkle(0.65f, 0.05f, 0.050f, 0xFFFFE08A);
    }

    static void sheriffStar(LocketBoothArt a) {
        for (int i = 0; i < 5; i++) {
            double turn = -Math.PI / 2d + Math.PI * 2d * i / 5d;
            a.ball(0.5f + (float) Math.cos(turn) * 0.405f, 0.52f + (float) Math.sin(turn) * 0.405f, 0.058f, 0xFFFFE9A8, 0xFFA8741C);
        }
        a.star(0.50f, 0.52f, 0.410f, 5, 0.50f, 0f, 0xFF8A5A12);
        a.star(0.50f, 0.52f, 0.375f, 5, 0.50f, 0f, 0xFFE2AE3E);
        a.ball(0.50f, 0.52f, 0.185f, 0xFFFFEDB4, 0xFFC48B26);
        a.ring(0.50f, 0.52f, 0.160f, 0.010f, 0xFF8A5A12);
        a.written("Cute", 0.50f, 0.565f, 0.150f, Paint.Align.CENTER, 0xFF5E3A0C);
    }

    /** A light bulb on a string, switched on. */
    static void bulb(LocketBoothArt a, float x, float y, float size, int color) {
        a.light(x, y + size * 0.55f, size * 1.9f, (color & 0x00FFFFFF) | 0x8C000000);
        a.box(x - size * 0.20f, y - size * 0.20f, x + size * 0.20f, y + size * 0.16f, size * 0.06f, 0xFF3A3330);
        Path glass = a.smooth(true, x, y + size * 0.05f, x + size * 0.36f, y + size * 0.42f, x + size * 0.22f, y + size * 0.86f, x, y + size * 1.04f,
                x - size * 0.22f, y + size * 0.86f, x - size * 0.36f, y + size * 0.42f);
        a.tint(glass, LocketBoothArt.mix(color, 0xFFFFFFFF, 0.65f), color);
        a.dot(x - size * 0.10f, y + size * 0.42f, size * 0.10f, 0xE6FFFFFF);
    }
}
