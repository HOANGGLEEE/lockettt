// extensions/locket/src/main/java/app/zaxor/extension/locket/LocketScenePicture.java
// Java / Android API 26+ / Small pictures of what the camera sees, without the filter on the viewfinder

package app.zaxor.extension.locket;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.os.Handler;
import android.os.Looper;
import android.view.PixelCopy;
import android.view.SurfaceView;
import android.view.TextureView;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewParent;

import java.util.function.Consumer;

/**
 * Takes square pictures of the scene in front of the camera, for {@link LocketFilterStrip} and {@link LocketBooth}.
 *
 * <p>Locket's viewfinder is a SurfaceView until a filter is used, then a TextureView. A TextureView draws the filter
 * itself, so a copy of it would show every filter on top of the one that is switched on;
 * {@link LocketPhotoProcessor#copyWithoutFilter} leaves it out. Main thread only.
 */
final class LocketScenePicture {

    private static final int MAX_COPY_SIDE = 1024;
    private static final Handler MAIN = new Handler(Looper.getMainLooper());

    private LocketScenePicture() {
    }

    /** A copy of the camera image; taking it again reuses its memory. */
    static final class Copy {
        Bitmap bitmap;
        /** Maps the copy to a square picture of the side that was asked for. */
        final Matrix toPicture = new Matrix();
    }

    /**
     * Passes a picture of {@code side} x {@code side} pixels to {@code use} on the main thread, for a TextureView
     * before this method returns. Without a camera image {@code use} is not called.
     */
    static void take(View preview, int side, Consumer<Bitmap> use) {
        copy(preview, side, MAX_COPY_SIDE, new Copy(), copy -> {
            if (copy != null) {
                Bitmap picture = cutOut(copy.bitmap, copy.toPicture, side);
                copy.bitmap.recycle();
                use.accept(picture);
            }
        });
    }

    /**
     * Copies the camera image, at most {@code maxCopySide} pixels long, as large as a picture of {@code side} pixels
     * needs it. {@code done} gets {@code into}, or {@code null} without a camera image; for a TextureView before
     * this method returns. Main thread.
     */
    static void copy(View preview, int side, int maxCopySide, Copy into, Consumer<Copy> done) {
        try {
            View surface = findSurface(preview);
            if (surface == null || surface.getWidth() <= 0 || surface.getHeight() <= 0) {
                done.accept(null);
                return;
            }
            Matrix toPicture = surfaceToPicture(preview, surface, side);
            float scale = toPicture.mapRadius(1f);
            int width = copySide(surface.getWidth() * scale, maxCopySide);
            int height = copySide(surface.getHeight() * scale, maxCopySide);
            Bitmap copy = into.bitmap;
            if (copy == null || copy.isRecycled() || copy.getWidth() != width || copy.getHeight() != height) {
                copy = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888);
                into.bitmap = copy;
            }
            into.toPicture.setScale(surface.getWidth() / (float) width, surface.getHeight() / (float) height);
            into.toPicture.postConcat(toPicture);
            if (surface instanceof TextureView) {
                copy.eraseColor(Color.TRANSPARENT);
                // A TextureView that has not received a camera image yet leaves the copy transparent.
                boolean taken = LocketPhotoProcessor.copyWithoutFilter((TextureView) surface, copy)
                        && Color.alpha(copy.getPixel(width / 2, height / 2)) != 0;
                done.accept(taken ? into : null);
            } else {
                PixelCopy.request((SurfaceView) surface, copy,
                        result -> done.accept(result == PixelCopy.SUCCESS ? into : null), MAIN);
            }
        } catch (RuntimeException | OutOfMemoryError e) {
            // A surface that is just being replaced is not valid; the next picture will work.
            LocketPatchesLogger.debug("FilterStrip", "No picture of the scene: " + e);
            done.accept(null);
        }
    }

    private static int copySide(float pixels, int max) {
        return Math.max(1, Math.min(max, Math.round(pixels)));
    }

    private static View findSurface(View view) {
        if (view instanceof TextureView || view instanceof SurfaceView) {
            return view;
        }
        if (view instanceof ViewGroup) {
            ViewGroup group = (ViewGroup) view;
            for (int i = 0; i < group.getChildCount(); i++) {
                View found = findSurface(group.getChildAt(i));
                if (found != null) {
                    return found;
                }
            }
        }
        return null;
    }

    /**
     * Maps the camera image, as large as its view, to the middle square of the viewfinder. CameraX enlarges and
     * moves the view until it covers the viewfinder, and turns the image inside a TextureView.
     */
    private static Matrix surfaceToPicture(View preview, View surface, int side) {
        Matrix matrix = new Matrix();
        if (surface instanceof TextureView) {
            ((TextureView) surface).getTransform(matrix);
        }
        View view = surface;
        while (view != preview) {
            matrix.postConcat(view.getMatrix());
            matrix.postTranslate(view.getLeft(), view.getTop());
            ViewParent parent = view.getParent();
            if (!(parent instanceof View)) {
                break;
            }
            view = (View) parent;
            matrix.postTranslate(-view.getScrollX(), -view.getScrollY());
        }
        float scale = side / (float) Math.max(1, Math.min(preview.getWidth(), preview.getHeight()));
        matrix.postTranslate(-preview.getWidth() * 0.5f, -preview.getHeight() * 0.5f);
        matrix.postScale(scale, scale);
        matrix.postTranslate(side * 0.5f, side * 0.5f);
        return matrix;
    }

    static Bitmap cutOut(Bitmap copy, Matrix copyToPicture, int side) {
        Bitmap picture = Bitmap.createBitmap(side, side, Bitmap.Config.ARGB_8888);
        new Canvas(picture).drawBitmap(copy, copyToPicture,
                new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG));
        return picture;
    }
}
