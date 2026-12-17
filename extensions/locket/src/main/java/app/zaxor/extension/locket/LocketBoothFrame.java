// extensions/locket/src/main/java/app/zaxor/extension/locket/LocketBoothFrame.java
// Java / Android API 26+ / One photobooth frame: its cells and the picture that lies over the photos

package app.zaxor.extension.locket;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffXfermode;
import android.graphics.RectF;

import java.util.Collections;
import java.util.List;

/**
 * A square frame with one or more cells for photos. The art is a picture with see-through holes where the cells
 * are, so the live viewfinder, the finished photo and the thumbnails all draw the photos first and the art on top.
 */
final class LocketBoothFrame {

    /** Draws the frame on a square canvas of {@code size} pixels. */
    interface Painter {
        /** Everything below the photos' edges; the cells are cut out of it afterwards. */
        void background(LocketBoothArt art);

        /** What may lie over the photos, such as a corner decoration. */
        void decoration(LocketBoothArt art);
    }

    /** A place for one photo, in shares of the frame's side. */
    static final class Cell {
        static final int RECT = 0;
        static final int OVAL = 1;
        static final int HEART = 2;
        static final int POLYGON = 3;

        final float left;
        final float top;
        final float right;
        final float bottom;
        final int shape;
        /** Corner radius of a {@link #RECT}. */
        final float corner;
        /** Degrees clockwise around the middle of the cell. */
        final float angle;
        /** x and y of each corner of a {@link #POLYGON}. */
        final float[] points;

        private Cell(float left, float top, float right, float bottom, int shape, float corner, float angle,
                     float[] points) {
            this.left = left;
            this.top = top;
            this.right = right;
            this.bottom = bottom;
            this.shape = shape;
            this.corner = corner;
            this.angle = angle;
            this.points = points;
        }

        static Cell rect(float left, float top, float right, float bottom, float corner) {
            return new Cell(left, top, right, bottom, RECT, corner, 0f, null);
        }

        static Cell tilted(float left, float top, float right, float bottom, float angle) {
            return new Cell(left, top, right, bottom, RECT, 0f, angle, null);
        }

        static Cell oval(float left, float top, float right, float bottom) {
            return new Cell(left, top, right, bottom, OVAL, 0f, 0f, null);
        }

        static Cell heart(float left, float top, float right, float bottom) {
            return new Cell(left, top, right, bottom, HEART, 0f, 0f, null);
        }

        static Cell polygon(float... points) {
            float left = 1f;
            float top = 1f;
            float right = 0f;
            float bottom = 0f;
            for (int i = 0; i + 1 < points.length; i += 2) {
                left = Math.min(left, points[i]);
                right = Math.max(right, points[i]);
                top = Math.min(top, points[i + 1]);
                bottom = Math.max(bottom, points[i + 1]);
            }
            return new Cell(left, top, right, bottom, POLYGON, 0f, 0f, points);
        }

        float width() {
            return right - left;
        }

        float height() {
            return bottom - top;
        }

        /** The whole frame is this cell, so the real viewfinder can be seen through it. */
        boolean isFullBleed() {
            return shape == RECT && angle == 0f && left <= 0.001f && top <= 0.001f && right >= 0.999f && bottom >= 0.999f;
        }

        /** {@code true} when the point, in shares of the frame, lies in the cell's bounds. */
        boolean contains(float x, float y) {
            float[] p = unrotate(x, y);
            return p[0] >= left && p[0] <= right && p[1] >= top && p[1] <= bottom;
        }

        /**
         * Where a point of this cell lies in the square viewfinder, in shares of the viewfinder. The cell shows the
         * middle of the viewfinder, as large as it fits without a gap.
         */
        float[] toViewfinder(float x, float y) {
            float[] p = unrotate(x, y);
            float side = Math.max(width(), height());
            return new float[]{
                    0.5f + (p[0] - (left + right) * 0.5f) / side,
                    0.5f + (p[1] - (top + bottom) * 0.5f) / side
            };
        }

        private float[] unrotate(float x, float y) {
            if (angle == 0f) {
                return new float[]{x, y};
            }
            double radians = Math.toRadians(-angle);
            float cx = (left + right) * 0.5f;
            float cy = (top + bottom) * 0.5f;
            float dx = x - cx;
            float dy = y - cy;
            return new float[]{
                    (float) (cx + dx * Math.cos(radians) - dy * Math.sin(radians)),
                    (float) (cy + dx * Math.sin(radians) + dy * Math.cos(radians))
            };
        }
    }

    final String id;
    final String nameVi;
    final String nameEn;
    final List<Cell> cells;
    private final Painter painter;
    /** {@code false} for a picture that already has see-through cells. */
    private final boolean cutCells;

    LocketBoothFrame(String id, String nameVi, String nameEn, List<Cell> cells, boolean cutCells, Painter painter) {
        this.id = id;
        this.nameVi = nameVi;
        this.nameEn = nameEn;
        this.cells = Collections.unmodifiableList(cells);
        this.cutCells = cutCells;
        this.painter = painter;
    }

    String name() {
        return LocketI18n.tr(nameVi, nameEn);
    }

    /** The frame as a picture of {@code side} x {@code side} pixels, see-through where the photos go. Any thread. */
    Bitmap render(int side) {
        Bitmap picture = Bitmap.createBitmap(side, side, Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(picture);
        LocketBoothArt art = new LocketBoothArt(canvas, side);
        painter.background(art);
        Paint hole = new Paint(Paint.ANTI_ALIAS_FLAG);
        hole.setXfermode(new PorterDuffXfermode(PorterDuff.Mode.CLEAR));
        for (Cell cell : cells) {
            if (cutCells && !cell.isFullBleed()) {
                canvas.drawPath(path(cell, side, 0f), hole);
            }
        }
        painter.decoration(art);
        return picture;
    }

    /** The photos in their cells with the frame on top: what is sent. Any thread. */
    Bitmap compose(Bitmap[] photos, Bitmap art, int side) {
        Bitmap picture = Bitmap.createBitmap(side, side, Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(picture);
        canvas.drawColor(Color.WHITE);
        Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
        for (int i = 0; i < cells.size() && i < photos.length; i++) {
            if (photos[i] != null) {
                drawPhoto(canvas, cells.get(i), side, photos[i], paint);
            }
        }
        canvas.drawBitmap(art, null, new RectF(0f, 0f, side, side), paint);
        return picture;
    }

    /** Draws a square photo so that it covers the cell, slightly past its edge because the art lies over that. */
    static void drawPhoto(Canvas canvas, Cell cell, float side, Bitmap photo, Paint paint) {
        canvas.save();
        enterCell(canvas, cell, side);
        float photoSide = Math.max(cell.width(), cell.height()) * side + 2f;
        float cx = (cell.left + cell.right) * 0.5f * side;
        float cy = (cell.top + cell.bottom) * 0.5f * side;
        canvas.drawBitmap(photo, null, new RectF(cx - photoSide * 0.5f, cy - photoSide * 0.5f,
                cx + photoSide * 0.5f, cy + photoSide * 0.5f), paint);
        canvas.restore();
    }

    /** Turns the canvas with the cell and keeps drawing inside its bounds. */
    static void enterCell(Canvas canvas, Cell cell, float side) {
        if (cell.angle != 0f) {
            canvas.rotate(cell.angle, (cell.left + cell.right) * 0.5f * side, (cell.top + cell.bottom) * 0.5f * side);
        }
        if (cell.shape == Cell.POLYGON) {
            // Slanted neighbours share part of their bounds; the art's thick outline hides the hard edge.
            canvas.clipPath(path(cell, side, 0f));
        } else {
            canvas.clipRect(cell.left * side - 1f, cell.top * side - 1f,
                    cell.right * side + 1f, cell.bottom * side + 1f);
        }
    }

    /** The outline of a cell, {@code grow} pixels larger on every side. */
    static Path path(Cell cell, float side, float grow) {
        Path path = new Path();
        RectF bounds = new RectF(cell.left * side - grow, cell.top * side - grow,
                cell.right * side + grow, cell.bottom * side + grow);
        switch (cell.shape) {
            case Cell.OVAL:
                path.addOval(bounds, Path.Direction.CW);
                break;
            case Cell.HEART:
                path = LocketBoothArt.heart(bounds);
                break;
            case Cell.POLYGON:
                for (int i = 0; i + 1 < cell.points.length; i += 2) {
                    float x = cell.points[i] * side;
                    float y = cell.points[i + 1] * side;
                    if (i == 0) {
                        path.moveTo(x, y);
                    } else {
                        path.lineTo(x, y);
                    }
                }
                path.close();
                break;
            default:
                float corner = cell.corner * side + (cell.corner > 0f ? grow : 0f);
                path.addRoundRect(bounds, corner, corner, Path.Direction.CW);
                break;
        }
        if (cell.angle != 0f) {
            android.graphics.Matrix turn = new android.graphics.Matrix();
            turn.setRotate(cell.angle, bounds.centerX(), bounds.centerY());
            path.transform(turn);
        }
        return path;
    }
}
