// extensions/locket/src/main/java/app/zaxor/extension/locket/LocketFaces.java
// Java / Android API 26+ / Small profile pictures for the sheets, from memory, the cache folder or Locket's server

package app.zaxor.extension.locket;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.os.Handler;
import android.os.Looper;
import android.util.LruCache;
import android.widget.ImageView;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.util.UUID;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

final class LocketFaces {

    private static final int SIDE = 168;
    private static final int MAX_BYTES = 6 * 1024 * 1024;
    private static final LruCache<String, Bitmap> MEMORY = new LruCache<>(120);
    private static final Handler MAIN = new Handler(Looper.getMainLooper());
    private static ExecutorService workers;

    private LocketFaces() {
    }

    /** Puts the picture into the view as soon as it is there; until then the view stays as it is. */
    static void into(ImageView view, String url) {
        view.setTag(url);
        if (url == null || !url.startsWith("https://")) {
            return;
        }
        Bitmap known = MEMORY.get(url);
        if (known != null) {
            view.setImageBitmap(known);
            return;
        }
        Context app = view.getContext().getApplicationContext();
        workers().execute(() -> {
            Bitmap face = MEMORY.get(url);
            try {
                if (face == null) {
                    face = load(app, url);
                }
            } catch (IOException | RuntimeException | OutOfMemoryError e) {
                LocketPatchesLogger.debug("Faces", "No picture: " + e.getClass().getSimpleName());
            }
            if (face == null) {
                return;
            }
            MEMORY.put(url, face);
            Bitmap ready = face;
            MAIN.post(() -> {
                if (url.equals(view.getTag())) {
                    view.setImageBitmap(ready);
                }
            });
        });
    }

    private static synchronized ExecutorService workers() {
        if (workers == null) {
            workers = Executors.newFixedThreadPool(3, task -> {
                Thread thread = new Thread(task, "LocketFaces");
                thread.setDaemon(true);
                thread.setPriority(Thread.MIN_PRIORITY + 2);
                return thread;
            });
        }
        return workers;
    }

    private static Bitmap load(Context context, String url) throws IOException {
        File folder = new File(context.getCacheDir(), "locket_faces");
        File file = new File(folder, UUID.nameUUIDFromBytes(url.getBytes("UTF-8")) + ".jpg");
        if (file.length() > 0) {
            Bitmap kept = BitmapFactory.decodeFile(file.getPath());
            if (kept != null) {
                return kept;
            }
        }
        byte[] data = fetch(url);
        BitmapFactory.Options options = new BitmapFactory.Options();
        options.inJustDecodeBounds = true;
        BitmapFactory.decodeByteArray(data, 0, data.length, options);
        int small = Math.min(options.outWidth, options.outHeight);
        if (small <= 0) {
            return null;
        }
        options.inJustDecodeBounds = false;
        options.inSampleSize = 1;
        while (small / (options.inSampleSize * 2) >= SIDE) {
            options.inSampleSize *= 2;
        }
        Bitmap whole = BitmapFactory.decodeByteArray(data, 0, data.length, options);
        if (whole == null) {
            return null;
        }
        int side = Math.min(whole.getWidth(), whole.getHeight());
        Bitmap square = Bitmap.createBitmap(whole, (whole.getWidth() - side) / 2, (whole.getHeight() - side) / 2, side, side);
        Bitmap face = side > SIDE ? Bitmap.createScaledBitmap(square, SIDE, SIDE, true) : square;
        if (folder.isDirectory() || folder.mkdirs()) {
            File part = File.createTempFile("face", null, folder);
            try (FileOutputStream out = new FileOutputStream(part)) {
                face.compress(Bitmap.CompressFormat.JPEG, 88, out);
            }
            if (!part.renameTo(file)) {
                part.delete();
            }
        }
        return face;
    }

    private static byte[] fetch(String url) throws IOException {
        HttpURLConnection connection = LocketVipStore.openSafeHttpsGet(url, "LocketAndroid", "image/*", 8000, 12000, 3);
        try {
            int code = connection.getResponseCode();
            if (code < 200 || code >= 300) {
                throw new IOException("HTTP " + code);
            }
            ByteArrayOutputStream data = new ByteArrayOutputStream(48 * 1024);
            try (InputStream in = connection.getInputStream()) {
                byte[] block = new byte[16 * 1024];
                for (int n; (n = in.read(block)) >= 0; ) {
                    data.write(block, 0, n);
                    if (data.size() > MAX_BYTES) {
                        throw new IOException("too large");
                    }
                }
            }
            return data.toByteArray();
        } finally {
            connection.disconnect();
        }
    }
}
