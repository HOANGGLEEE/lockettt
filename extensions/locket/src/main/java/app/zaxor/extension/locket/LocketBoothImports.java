// extensions/locket/src/main/java/app/zaxor/extension/locket/LocketBoothImports.java
// Java / Android API 26+ / Photobooth frames the user adds as pictures with see-through cells

package app.zaxor.extension.locket;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.RectF;
import android.net.Uri;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Locale;

/**
 * Keeps the user's own frames. The see-through areas of the picture become the cells; their places are stored next
 * to the picture so that they are searched for only once.
 */
final class LocketBoothImports {

    private static final String FOLDER = "zaxor_booth";
    private static final String PREFIX = "own_";
    private static final int SIDE = LocketBooth.PHOTO_SIDE;
    /** Cells are searched for on a coarse grid; a point of it is see-through below this opacity. */
    private static final int GRID = 180;
    private static final int CLEAR_BELOW = 100;
    private static final float MIN_AREA = 0.02f;
    private static final int MAX_CELLS = 9;

    private LocketBoothImports() {
    }

    private static File folder(Context context) {
        return new File(context.getFilesDir(), FOLDER);
    }

    /** The user's frames, oldest first. Any thread. */
    static List<LocketBoothFrame> load(Context context) {
        List<LocketBoothFrame> frames = new ArrayList<>();
        File[] pictures = folder(context).listFiles((dir, name) -> name.startsWith(PREFIX) && name.endsWith(".png"));
        if (pictures == null) {
            return frames;
        }
        Arrays.sort(pictures);
        for (File picture : pictures) {
            if (!cellsFile(picture).isFile()) {
                continue;
            }
            try {
                List<LocketBoothFrame.Cell> cells = parse(new String(
                        Files.readAllBytes(cellsFile(picture).toPath()), StandardCharsets.US_ASCII));
                if (!cells.isEmpty()) {
                    frames.add(frame(picture, cells, frames.size() + 1));
                }
            } catch (IOException | RuntimeException e) {
                LocketPatchesLogger.warn("Booth", "Own frame " + picture.getName() + " not readable: " + e);
            }
        }
        return frames;
    }

    /** Adds a picture. Returns {@code null} when it has no see-through area for a photo. Worker thread. */
    static String add(Context context, Uri uri) throws IOException {
        Bitmap source = LocketBitmapLoader.decodeOriented(context, uri, SIDE);
        if (source == null) {
            throw new IOException("picture not readable");
        }
        Bitmap square = toSquare(source);
        source.recycle();
        List<LocketBoothFrame.Cell> cells = findCells(clearPoints(square), GRID);
        if (cells.isEmpty()) {
            square.recycle();
            return null;
        }
        File folder = folder(context);
        if (!folder.isDirectory() && !folder.mkdirs()) {
            throw new IOException("no folder for frames");
        }
        String id = PREFIX + System.currentTimeMillis();
        File picture = new File(folder, id + ".png");
        try (FileOutputStream out = new FileOutputStream(picture)) {
            if (!square.compress(Bitmap.CompressFormat.PNG, 100, out)) {
                throw new IOException("picture not saved");
            }
        }
        square.recycle();
        Files.write(cellsFile(picture).toPath(), format(cells).getBytes(StandardCharsets.US_ASCII));
        LocketPatchesLogger.info("Booth", "Own frame added with " + cells.size() + " cells");
        return id;
    }

    static boolean isOwn(LocketBoothFrame frame) {
        return frame.id.startsWith(PREFIX);
    }

    static void remove(Context context, LocketBoothFrame frame) {
        if (!isOwn(frame)) {
            return;
        }
        File picture = new File(folder(context), frame.id + ".png");
        try {
            // Without its cells a picture is no frame any more, so they go first.
            Files.deleteIfExists(cellsFile(picture).toPath());
            Files.deleteIfExists(picture.toPath());
        } catch (IOException e) {
            LocketPatchesLogger.warn("Booth", "Own frame " + frame.id + " not fully deleted: " + e);
        }
    }

    private static File cellsFile(File picture) {
        String name = picture.getName();
        return new File(picture.getParentFile(), name.substring(0, name.length() - 4) + ".txt");
    }

    private static LocketBoothFrame frame(File picture, List<LocketBoothFrame.Cell> cells, int number) {
        String id = picture.getName().substring(0, picture.getName().length() - 4);
        return new LocketBoothFrame(id, "Khung của bạn " + number, "Your frame " + number, cells, false,
                new LocketBoothFrame.Painter() {
                    @Override
                    public void background(LocketBoothArt art) {
                        Bitmap bitmap = BitmapFactory.decodeFile(picture.getPath());
                        if (bitmap == null) {
                            throw new IllegalStateException("picture is gone");
                        }
                        art.canvas.drawBitmap(bitmap, null, new RectF(0f, 0f, art.s, art.s),
                                new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG));
                        bitmap.recycle();
                    }

                    @Override
                    public void decoration(LocketBoothArt art) {
                        // Everything is in the picture.
                    }
                });
    }

    /** The whole picture on a square; what a picture that is not square leaves empty becomes white. */
    private static Bitmap toSquare(Bitmap source) {
        Bitmap square = Bitmap.createBitmap(SIDE, SIDE, Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(square);
        float scale = SIDE / (float) Math.max(source.getWidth(), source.getHeight());
        float w = source.getWidth() * scale;
        float h = source.getHeight() * scale;
        RectF place = new RectF((SIDE - w) * 0.5f, (SIDE - h) * 0.5f, (SIDE + w) * 0.5f, (SIDE + h) * 0.5f);
        Paint white = new Paint();
        white.setColor(Color.WHITE);
        if (SIDE - w > 1f) {
            canvas.drawRect(0f, 0f, place.left, SIDE, white);
            canvas.drawRect(place.right, 0f, SIDE, SIDE, white);
        }
        if (SIDE - h > 1f) {
            canvas.drawRect(0f, 0f, SIDE, place.top, white);
            canvas.drawRect(0f, place.bottom, SIDE, SIDE, white);
        }
        canvas.drawBitmap(source, null, place, new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG));
        return square;
    }

    private static boolean[] clearPoints(Bitmap square) {
        Bitmap small = Bitmap.createScaledBitmap(square, GRID, GRID, true);
        int[] argb = new int[GRID * GRID];
        small.getPixels(argb, 0, GRID, 0, 0, GRID, GRID);
        if (small != square) {
            small.recycle();
        }
        boolean[] clear = new boolean[argb.length];
        for (int i = 0; i < argb.length; i++) {
            clear[i] = (argb[i] >>> 24) < CLEAR_BELOW;
        }
        return clear;
    }

    // ------------------------------------------------------------------------------------- plain functions

    /**
     * The see-through areas of an {@code n} x {@code n} grid as cells, row by row. Small gaps are ornaments. An area
     * that runs around everything is the outside of a frame with its own outline, unless it is the only one.
     */
    static List<LocketBoothFrame.Cell> findCells(boolean[] clear, int n) {
        List<int[]> areas = new ArrayList<>();
        boolean[] seen = new boolean[clear.length];
        int[] queue = new int[clear.length];
        for (int start = 0; start < clear.length; start++) {
            if (!clear[start] || seen[start]) {
                continue;
            }
            int head = 0;
            int tail = 0;
            queue[tail++] = start;
            seen[start] = true;
            int left = n;
            int top = n;
            int right = -1;
            int bottom = -1;
            while (head < tail) {
                int at = queue[head++];
                int x = at % n;
                int y = at / n;
                left = Math.min(left, x);
                right = Math.max(right, x);
                top = Math.min(top, y);
                bottom = Math.max(bottom, y);
                for (int step = 0; step < 4; step++) {
                    int nx = x + (step == 0 ? 1 : step == 1 ? -1 : 0);
                    int ny = y + (step == 2 ? 1 : step == 3 ? -1 : 0);
                    int next = ny * n + nx;
                    if (nx >= 0 && nx < n && ny >= 0 && ny < n && clear[next] && !seen[next]) {
                        seen[next] = true;
                        queue[tail++] = next;
                    }
                }
            }
            if (tail >= MIN_AREA * n * n) {
                areas.add(new int[]{left, top, right + 1, bottom + 1});
            }
        }
        if (areas.size() > 1) {
            areas.removeIf(a -> a[0] == 0 && a[1] == 0 && a[2] == n && a[3] == n);
        }
        List<LocketBoothFrame.Cell> cells = new ArrayList<>();
        for (int[] a : inReadingOrder(areas)) {
            if (cells.size() < MAX_CELLS) {
                // Half a grid step more on each side, because the picture is drawn over the photos anyway.
                cells.add(LocketBoothFrame.Cell.rect(Math.max(0f, (a[0] - 0.5f) / n), Math.max(0f, (a[1] - 0.5f) / n),
                        Math.min(1f, (a[2] + 0.5f) / n), Math.min(1f, (a[3] + 0.5f) / n), 0f));
            }
        }
        return cells;
    }

    private static List<int[]> inReadingOrder(List<int[]> areas) {
        List<int[]> left = new ArrayList<>(areas);
        List<int[]> ordered = new ArrayList<>(areas.size());
        while (!left.isEmpty()) {
            int[] first = Collections.min(left, (a, b) -> Integer.compare(a[1] + a[3], b[1] + b[3]));
            List<int[]> row = new ArrayList<>();
            for (int[] a : left) {
                // Same row when the middle of one lies within the height of the other.
                int middle = (a[1] + a[3]) / 2;
                if (middle >= first[1] && middle < first[3]) {
                    row.add(a);
                }
            }
            row.sort((a, b) -> Integer.compare(a[0], b[0]));
            ordered.addAll(row);
            left.removeAll(row);
        }
        return ordered;
    }

    static String format(List<LocketBoothFrame.Cell> cells) {
        StringBuilder text = new StringBuilder();
        for (LocketBoothFrame.Cell cell : cells) {
            text.append(String.format(Locale.US, "%.4f %.4f %.4f %.4f\n", cell.left, cell.top, cell.right, cell.bottom));
        }
        return text.toString();
    }

    static List<LocketBoothFrame.Cell> parse(String text) {
        List<LocketBoothFrame.Cell> cells = new ArrayList<>();
        for (String line : text.split("\n")) {
            String[] v = line.trim().split(" ");
            if (v.length == 4) {
                cells.add(LocketBoothFrame.Cell.rect(Float.parseFloat(v[0]), Float.parseFloat(v[1]),
                        Float.parseFloat(v[2]), Float.parseFloat(v[3]), 0f));
            }
        }
        return cells;
    }
}
