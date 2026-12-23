/*
 * Copyright (C) 2026 HoangLe (https://github.com/HOANGGLEEE)
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
// extensions/locket/src/main/java/app/zaxor/extension/locket/LocketGlyph.java
// Java / Android API 26+ / Small line icons drawn in code, in the manner of Locket's own
package app.zaxor.extension.locket;

import android.graphics.Canvas;
import android.graphics.ColorFilter;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.drawable.Drawable;

/**
 * The mod's screens used emoji for their buttons, which come in the phone's own colours and never match Locket.
 * These are plain line icons instead: one colour, round ends, drawn on a 24 by 24 grid and scaled to wherever they
 * are put.
 */
final class LocketGlyph extends Drawable {

    static final int CAMERA = 0;
    static final int PICTURE = 1;
    static final int TURN = 2;
    static final int CLOSE = 3;
    static final int FILTERS = 4;
    static final int PEOPLE = 5;
    static final int BOOTH = 6;

    private static final float GRID = 24f;

    private final int kind;
    private final Paint line = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint solid = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path path = new Path();
    private final RectF box = new RectF();

    /** @param weight the line's width on the 24 grid; 1.8 reads like Locket's icons */
    LocketGlyph(int kind, int color, float weight) {
        this.kind = kind;
        line.setStyle(Paint.Style.STROKE);
        line.setStrokeCap(Paint.Cap.ROUND);
        line.setStrokeJoin(Paint.Join.ROUND);
        line.setStrokeWidth(weight);
        line.setColor(color);
        solid.setStyle(Paint.Style.FILL);
        solid.setColor(color);
    }

    @Override
    public void draw(Canvas canvas) {
        Rect bounds = getBounds();
        float side = Math.min(bounds.width(), bounds.height());
        if (side <= 0) return;
        int save = canvas.save();
        canvas.translate(bounds.left + (bounds.width() - side) / 2f, bounds.top + (bounds.height() - side) / 2f);
        canvas.scale(side / GRID, side / GRID);
        switch (kind) {
            case CAMERA:
                camera(canvas);
                break;
            case PICTURE:
                picture(canvas);
                break;
            case TURN:
                turn(canvas);
                break;
            case FILTERS:
                // Three overlapping rings, as colour filters are drawn everywhere.
                canvas.drawCircle(12f, 8.6f, 4.9f, line);
                canvas.drawCircle(8.3f, 14.6f, 4.9f, line);
                canvas.drawCircle(15.7f, 14.6f, 4.9f, line);
                break;
            case PEOPLE:
                people(canvas);
                break;
            case BOOTH:
                // Four small pictures in a frame.
                box.set(3.6f, 3.6f, 20.4f, 20.4f);
                canvas.drawRoundRect(box, 3.4f, 3.4f, line);
                canvas.drawLine(12f, 3.6f, 12f, 20.4f, line);
                canvas.drawLine(3.6f, 12f, 20.4f, 12f, line);
                break;
            default:
                canvas.drawLine(6.5f, 6.5f, 17.5f, 17.5f, line);
                canvas.drawLine(17.5f, 6.5f, 6.5f, 17.5f, line);
                break;
        }
        canvas.restoreToCount(save);
    }

    /** A body with a raised top over the lens, and the lens. */
    private void camera(Canvas canvas) {
        path.rewind();
        path.moveTo(5.2f, 7.6f);
        path.lineTo(8.1f, 7.6f);
        path.lineTo(9.5f, 5.3f);
        path.lineTo(14.5f, 5.3f);
        path.lineTo(15.9f, 7.6f);
        path.lineTo(18.8f, 7.6f);
        box.set(16.6f, 7.6f, 21f, 12f);
        path.arcTo(box, 270f, 90f);
        path.lineTo(21f, 16.8f);
        box.set(16.6f, 14.6f, 21f, 19f);
        path.arcTo(box, 0f, 90f);
        path.lineTo(5.2f, 19f);
        box.set(3f, 14.6f, 7.4f, 19f);
        path.arcTo(box, 90f, 90f);
        path.lineTo(3f, 9.8f);
        box.set(3f, 7.6f, 7.4f, 12f);
        path.arcTo(box, 180f, 90f);
        path.close();
        canvas.drawPath(path, line);
        canvas.drawCircle(12f, 13.2f, 3.3f, line);
    }

    /** A frame with two hills and a sun. */
    private void picture(Canvas canvas) {
        box.set(3.5f, 4.5f, 20.5f, 19.5f);
        canvas.drawRoundRect(box, 3.2f, 3.2f, line);
        path.rewind();
        path.moveTo(5.4f, 17f);
        path.lineTo(9.6f, 12.2f);
        path.lineTo(12.6f, 15.4f);
        path.lineTo(14.8f, 13.2f);
        path.lineTo(18.6f, 17f);
        canvas.drawPath(path, line);
        canvas.drawCircle(15.6f, 8.9f, 1.3f, solid);
    }

    /** Two people: one in front, one half behind. */
    private void people(Canvas canvas) {
        canvas.drawCircle(9.2f, 8.8f, 3.1f, line);
        box.set(3.4f, 14f, 15f, 24.6f);
        path.rewind();
        path.addArc(box, 180f, 180f);
        canvas.drawPath(path, line);
        box.set(13.4f, 5.9f, 19f, 11.5f);
        path.rewind();
        path.addArc(box, 250f, 220f);
        canvas.drawPath(path, line);
        box.set(12.6f, 14.2f, 21.4f, 23.4f);
        path.rewind();
        path.addArc(box, 262f, 98f);
        canvas.drawPath(path, line);
    }

    /** Two arrows chasing each other round a circle. */
    private void turn(Canvas canvas) {
        box.set(5f, 5f, 19f, 19f);
        path.rewind();
        path.addArc(box, 200f, 130f);
        canvas.drawPath(path, line);
        path.rewind();
        path.addArc(box, 20f, 130f);
        canvas.drawPath(path, line);
        // The arrow heads sit where each arc ends: upper right pointing down, lower left pointing up.
        path.rewind();
        path.moveTo(18.9f, 6.2f);
        path.lineTo(18.9f, 10.2f);
        path.lineTo(15f, 10.2f);
        canvas.drawPath(path, line);
        path.rewind();
        path.moveTo(5.1f, 17.8f);
        path.lineTo(5.1f, 13.8f);
        path.lineTo(9f, 13.8f);
        canvas.drawPath(path, line);
    }

    @Override
    public void setAlpha(int alpha) {
        line.setAlpha(alpha);
        solid.setAlpha(alpha);
        invalidateSelf();
    }

    @Override
    public void setColorFilter(ColorFilter filter) {
        line.setColorFilter(filter);
        solid.setColorFilter(filter);
        invalidateSelf();
    }

    @Override
    public int getOpacity() {
        return PixelFormat.TRANSLUCENT;
    }

    @Override
    public int getIntrinsicWidth() {
        return -1;
    }

    @Override
    public int getIntrinsicHeight() {
        return -1;
    }
}
