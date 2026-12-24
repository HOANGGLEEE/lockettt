// extensions/locket/src/main/java/app/zaxor/extension/locket/LocketChatCamera.java
// Java / Android API 26+ / The mod's own camera for a direct chat: a full-screen layer inside Locket's activity

package app.zaxor.extension.locket;

import android.Manifest;
import android.app.Activity;
import android.content.Context;
import android.content.pm.PackageManager;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.ImageFormat;
import android.graphics.Matrix;
import android.graphics.Outline;
import android.graphics.Paint;
import android.graphics.SurfaceTexture;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.hardware.camera2.CameraAccessException;
import android.hardware.camera2.CameraCaptureSession;
import android.hardware.camera2.CameraCharacteristics;
import android.hardware.camera2.CameraDevice;
import android.hardware.camera2.CameraManager;
import android.hardware.camera2.CaptureRequest;
import android.hardware.camera2.params.StreamConfigurationMap;
import android.media.ExifInterface;
import android.media.Image;
import android.media.ImageReader;
import android.os.Handler;
import android.os.HandlerThread;
import android.os.Looper;
import android.util.Size;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.Surface;
import android.view.TextureView;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewOutlineProvider;
import android.view.WindowInsets;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.io.ByteArrayInputStream;
import java.nio.ByteBuffer;
import java.util.Arrays;

/**
 * The camera that the button of a direct chat opens: a square viewfinder, a shutter, the other camera. It is the
 * camera of the 2.6.2 line of this project, where it is a screen of its own; here it is a layer inside Locket's
 * activity, so that Locket's JavaScript keeps running underneath (another activity on top would pause its timers
 * and animations, and the send that follows needs them).
 *
 * <p>The layer covers the chat while the photo is taken, and stays, with the photo and a line of text, while
 * {@link LocketChatButton} hands the photo to Locket and has it sent. It only makes the picture: a square of
 * {@link #PICTURE_SIDE} pixels, as the viewfinder showed it (a selfie stays the way it was seen).
 *
 * <p>Locket's own camera is not running while a chat is open, so the camera is free. If it cannot be opened the
 * owner is told and falls back to Locket's camera page. Main thread, except where a method says otherwise.
 */
final class LocketChatCamera {

    /** Told what happened; always on the main thread. */
    interface Owner {
        /** A photo was taken. The camera is closed, the layer stays until {@link #close()}. */
        void onPicture(Bitmap square);

        /** The user asked for Locket's own camera page, or this camera could not be used. The layer is gone. */
        void onLocketCamera(boolean failed);

        /** The user closed the camera without a photo. The layer is gone. */
        void onClosed();
    }

    static final int PICTURE_SIDE = 1440;
    static final String TAG_LAYER = "hl_chat_camera";

    private static final String TAG = "ChatCamera";
    private static final int ACCENT = 0xFFFFC233;
    private static final int SOFT = 0x26FFFFFF;
    private static final float FINDER_TOP_DP = 92f;

    private static LocketChatCamera current;

    private final Activity activity;
    private final Owner owner;
    private final CameraManager manager;
    private FrameLayout layer;
    private FrameLayout finder;
    private TextureView preview;
    private ImageView still;
    private View shutter;
    private View library;
    private View turn;
    private View close;
    private TextView note;
    private CameraDevice device;
    private CameraCaptureSession session;
    private ImageReader reader;
    private HandlerThread thread;
    private Handler background;
    private int sensorOrientation = 90;
    private boolean front;
    private boolean busy;
    private boolean taken;
    private boolean gone;
    /** An {@code android.window.OnBackInvokedCallback} on Android 13 and later, where Back may come that way. */
    private Object backCallback;

    private LocketChatCamera(Activity activity, Owner owner) {
        this.activity = activity;
        this.owner = owner;
        this.manager = (CameraManager) activity.getSystemService(Context.CAMERA_SERVICE);
    }

    // ------------------------------------------------------------------------------------------------ the numbers

    /**
     * The size to use out of what a camera offers: the largest one of the wanted shape whose longer side is at most
     * {@code maxLong}; without one of that shape, the largest within the limit; without any, the smallest offered.
     */
    static Size choose(Size[] offered, int ratioLong, int ratioShort, int maxLong) {
        if (offered == null || offered.length == 0) {
            return null;
        }
        Size shaped = null;
        Size within = null;
        Size smallest = null;
        for (Size size : offered) {
            int longer = Math.max(size.getWidth(), size.getHeight());
            int shorter = Math.min(size.getWidth(), size.getHeight());
            long area = (long) longer * shorter;
            if (smallest == null || area < (long) smallest.getWidth() * smallest.getHeight()) {
                smallest = size;
            }
            if (longer > maxLong) {
                continue;
            }
            if (within == null || area > (long) within.getWidth() * within.getHeight()) {
                within = size;
            }
            if (longer * ratioShort == shorter * ratioLong
                    && (shaped == null || area > (long) shaped.getWidth() * shaped.getHeight())) {
                shaped = size;
            }
        }
        return shaped != null ? shaped : within != null ? within : smallest;
    }

    /** The height a preview of the given camera size takes when shown upright at {@code width}. */
    static int uprightHeight(int width, int cameraWidth, int cameraHeight) {
        int longer = Math.max(cameraWidth, cameraHeight);
        int shorter = Math.min(cameraWidth, cameraHeight);
        return shorter <= 0 ? width : Math.round(width * (longer / (float) shorter));
    }

    /** By how much a picture is shrunk while it is read, so that its shorter side still covers {@code side}. */
    static int sampleFor(int width, int height, int side) {
        int shorter = Math.min(width, height);
        int sample = 1;
        while (side > 0 && shorter / (sample * 2) >= side) {
            sample *= 2;
        }
        return sample;
    }

    /** The clockwise turn, in degrees, that a JPEG's orientation tag asks for. */
    static int turnOf(int exifOrientation) {
        switch (exifOrientation) {
            case ExifInterface.ORIENTATION_ROTATE_90:
            case ExifInterface.ORIENTATION_TRANSPOSE:
                return 90;
            case ExifInterface.ORIENTATION_ROTATE_180:
            case ExifInterface.ORIENTATION_FLIP_VERTICAL:
                return 180;
            case ExifInterface.ORIENTATION_ROTATE_270:
            case ExifInterface.ORIENTATION_TRANSVERSE:
                return 270;
            default:
                return 0;
        }
    }

    /** The middle square of a picture, turned upright, mirrored for a selfie, at {@code side} pixels. */
    static Bitmap square(Bitmap source, int degrees, boolean mirror, int side) {
        int edge = Math.min(source.getWidth(), source.getHeight());
        Bitmap out = Bitmap.createBitmap(side, side, Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(out);
        Matrix matrix = new Matrix();
        matrix.postTranslate(-source.getWidth() / 2f, -source.getHeight() / 2f);
        matrix.postRotate(degrees);
        if (mirror) {
            matrix.postScale(-1f, 1f);
        }
        float scale = side / (float) edge;
        matrix.postScale(scale, scale);
        matrix.postTranslate(side / 2f, side / 2f);
        canvas.drawBitmap(source, matrix, new Paint(Paint.FILTER_BITMAP_FLAG | Paint.ANTI_ALIAS_FLAG));
        return out;
    }

    // ------------------------------------------------------------------------------------------------- the entry

    static boolean isOpen() {
        return current != null;
    }

    /** True once a photo was taken and the layer only waits for it to be sent. */
    static boolean hasPicture() {
        return current != null && current.taken;
    }

    static boolean mayUse(Activity activity) {
        try {
            return activity != null
                    && activity.checkSelfPermission(Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED;
        } catch (RuntimeException e) {
            return false;
        }
    }

    /**
     * Shows the camera over Locket. False when it cannot even be shown (no permission, no place to put it); the
     * owner is not called then.
     */
    static boolean open(Activity activity, String friendName, Owner owner) {
        if (current != null || !mayUse(activity)) {
            return false;
        }
        View content;
        try {
            content = activity.findViewById(android.R.id.content);
        } catch (RuntimeException e) {
            return false;
        }
        if (!(content instanceof FrameLayout)) {
            return false;
        }
        LocketChatCamera camera = new LocketChatCamera(activity, owner);
        try {
            camera.build((FrameLayout) content, friendName);
        } catch (RuntimeException e) {
            LocketPatchesLogger.warn(TAG, "Camera layer not built: " + e);
            camera.remove();
            return false;
        }
        current = camera;
        camera.startThread();
        LocketPatchesLogger.info(TAG, "The chat's own camera is open");
        return true;
    }

    /** After a photo: the controls go, the photo and this line of text stay until {@link #close()}. */
    static void showSending(String text) {
        LocketChatCamera camera = current;
        if (camera == null) {
            return;
        }
        for (View view : new View[] {camera.shutter, camera.library, camera.turn}) {
            if (view != null) {
                view.setVisibility(View.INVISIBLE);
            }
        }
        if (camera.note != null) {
            camera.note.setText(text);
            camera.note.setTextColor(Color.WHITE);
        }
    }

    /** Takes the layer away and lets go of the camera. Nobody is told. */
    static void close() {
        LocketChatCamera camera = current;
        current = null;
        if (camera != null) {
            camera.remove();
        }
    }

    /** Locket went to the background: an open viewfinder is closed, a photo that is being sent stays. */
    static void onPaused() {
        LocketChatCamera camera = current;
        if (camera != null && !camera.taken) {
            close();
            camera.owner.onClosed();
        }
    }

    // ------------------------------------------------------------------------------------------------ the screen

    private int dp(float value) {
        return Math.round(TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, value,
                activity.getResources().getDisplayMetrics()));
    }

    /** How far the layer's content has to stay below its top edge: the status bar, where the layer lies under it. */
    private int topInset(FrameLayout root) {
        WindowInsets insets = root.getRootWindowInsets();
        if (insets == null) {
            return 0;
        }
        int[] at = new int[2];
        root.getLocationOnScreen(at);
        return Math.max(0, insets.getSystemWindowInsetTop() - at[1]);
    }

    private void build(FrameLayout root, String friendName) {
        layer = new FrameLayout(activity);
        layer.setTag(TAG_LAYER);
        layer.setBackgroundColor(Color.BLACK);
        // Nothing below may be touched while the camera is up, and Back closes the camera, not the chat.
        layer.setClickable(true);
        layer.setFocusable(true);
        layer.setFocusableInTouchMode(true);
        layer.setOnKeyListener(new View.OnKeyListener() {
            @Override
            public boolean onKey(View view, int code, KeyEvent event) {
                if (code != KeyEvent.KEYCODE_BACK) {
                    return false;
                }
                if (event.getAction() == KeyEvent.ACTION_UP && !taken) {
                    closedByUser();
                }
                return true;
            }
        });

        int top = topInset(root);
        int side = root.getWidth() > 0 ? root.getWidth() - 2 * dp(10)
                : activity.getResources().getDisplayMetrics().widthPixels - 2 * dp(10);
        int finderTop = top + dp(FINDER_TOP_DP);

        // The top row: close on the left, and in the middle what this camera is for.
        close = iconButton(LocketGlyph.CLOSE, 11);
        close.setContentDescription(LocketI18n.tr("Đóng", "Close"));
        FrameLayout.LayoutParams closeParams = new FrameLayout.LayoutParams(dp(40), dp(40));
        closeParams.gravity = Gravity.START | Gravity.TOP;
        closeParams.leftMargin = dp(16);
        closeParams.topMargin = top + dp(26);
        layer.addView(close, closeParams);
        close.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View view) {
                if (!taken) {
                    closedByUser();
                }
            }
        });

        LinearLayout target = new LinearLayout(activity);
        target.setOrientation(LinearLayout.HORIZONTAL);
        target.setGravity(Gravity.CENTER_VERTICAL);
        target.setPadding(dp(14), 0, dp(16), 0);
        GradientDrawable targetShape = new GradientDrawable();
        targetShape.setCornerRadius(dp(20));
        targetShape.setColor(SOFT);
        target.setBackground(targetShape);
        ImageView targetIcon = new ImageView(activity);
        targetIcon.setImageDrawable(new LocketGlyph(LocketGlyph.CAMERA, ACCENT, 2f));
        target.addView(targetIcon, new LinearLayout.LayoutParams(dp(18), dp(18)));
        TextView title = new TextView(activity);
        title.setText(friendName == null || friendName.isEmpty()
                ? LocketI18n.tr("Gửi vào đoạn chat", "For this chat")
                : LocketI18n.tr("Gửi cho " + friendName, "For " + friendName));
        title.setTextColor(Color.WHITE);
        title.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        title.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f);
        title.setIncludeFontPadding(false);
        title.setSingleLine(true);
        title.setMaxWidth(dp(190));
        title.setEllipsize(android.text.TextUtils.TruncateAt.END);
        LinearLayout.LayoutParams titleParams = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        titleParams.leftMargin = dp(8);
        target.addView(title, titleParams);
        FrameLayout.LayoutParams targetParams = new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.WRAP_CONTENT, dp(40));
        targetParams.gravity = Gravity.CENTER_HORIZONTAL | Gravity.TOP;
        targetParams.topMargin = top + dp(26);
        layer.addView(target, targetParams);

        // The viewfinder: a square with Locket's generous corners, showing the middle of the camera's picture.
        finder = new FrameLayout(activity);
        finder.setBackgroundColor(0xFF161616);
        final int corner = dp(46);
        finder.setOutlineProvider(new ViewOutlineProvider() {
            @Override
            public void getOutline(View view, Outline outline) {
                outline.setRoundRect(0, 0, view.getWidth(), view.getHeight(), corner);
            }
        });
        finder.setClipToOutline(true);
        FrameLayout.LayoutParams finderParams = new FrameLayout.LayoutParams(side, side);
        finderParams.gravity = Gravity.CENTER_HORIZONTAL | Gravity.TOP;
        finderParams.topMargin = finderTop;
        layer.addView(finder, finderParams);

        preview = new TextureView(activity);
        FrameLayout.LayoutParams previewParams = new FrameLayout.LayoutParams(side, uprightHeight(side, 4, 3));
        previewParams.gravity = Gravity.CENTER;
        finder.addView(preview, previewParams);

        still = new ImageView(activity);
        still.setScaleType(ImageView.ScaleType.CENTER_CROP);
        still.setVisibility(View.GONE);
        finder.addView(still, new FrameLayout.LayoutParams(side, side));

        note = new TextView(activity);
        note.setText(LocketI18n.tr("Bấm chụp là gửi luôn", "The shutter sends it at once"));
        note.setTextColor(0x99FFFFFF);
        note.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f);
        note.setGravity(Gravity.CENTER);
        note.setIncludeFontPadding(false);
        FrameLayout.LayoutParams noteParams = new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.WRAP_CONTENT, FrameLayout.LayoutParams.WRAP_CONTENT);
        noteParams.gravity = Gravity.CENTER_HORIZONTAL | Gravity.TOP;
        noteParams.topMargin = finderTop + side + dp(20);
        layer.addView(note, noteParams);

        // The bottom row, as on Locket's own camera: on the left the way to it, the shutter, the other camera.
        int rowTop = finderTop + side + dp(62);
        FrameLayout shutterBox = new FrameLayout(activity);
        GradientDrawable ring = new GradientDrawable();
        ring.setShape(GradientDrawable.OVAL);
        ring.setColor(Color.TRANSPARENT);
        ring.setStroke(dp(4), ACCENT);
        shutterBox.setBackground(ring);
        final View disc = new View(activity);
        GradientDrawable white = new GradientDrawable();
        white.setShape(GradientDrawable.OVAL);
        white.setColor(Color.WHITE);
        disc.setBackground(white);
        FrameLayout.LayoutParams discParams = new FrameLayout.LayoutParams(dp(64), dp(64));
        discParams.gravity = Gravity.CENTER;
        shutterBox.addView(disc, discParams);
        shutterBox.setContentDescription(LocketI18n.tr("Chụp và gửi", "Take and send"));
        shutterBox.setOnTouchListener(new View.OnTouchListener() {
            @Override
            public boolean onTouch(View view, MotionEvent event) {
                int action = event.getActionMasked();
                if (action == MotionEvent.ACTION_DOWN) {
                    disc.animate().scaleX(0.88f).scaleY(0.88f).setDuration(70L).start();
                } else if (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL) {
                    disc.animate().scaleX(1f).scaleY(1f).setDuration(110L).start();
                }
                return false;
            }
        });
        shutter = shutterBox;
        FrameLayout.LayoutParams shutterParams = new FrameLayout.LayoutParams(dp(84), dp(84));
        shutterParams.gravity = Gravity.CENTER_HORIZONTAL | Gravity.TOP;
        shutterParams.topMargin = rowTop;
        layer.addView(shutterBox, shutterParams);
        shutterBox.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View view) {
                take();
            }
        });

        library = iconButton(LocketGlyph.PICTURE, 14);
        library.setContentDescription(LocketI18n.tr("Camera của Locket: thư viện, quay video",
                "Locket's camera: library, video"));
        FrameLayout.LayoutParams libraryParams = new FrameLayout.LayoutParams(dp(52), dp(52));
        libraryParams.gravity = Gravity.START | Gravity.TOP;
        libraryParams.leftMargin = dp(48);
        libraryParams.topMargin = rowTop + dp(16);
        layer.addView(library, libraryParams);
        library.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View view) {
                if (busy || taken) {
                    return;
                }
                close();
                owner.onLocketCamera(false);
            }
        });

        turn = iconButton(LocketGlyph.TURN, 14);
        turn.setContentDescription(LocketI18n.tr("Đổi camera", "Other camera"));
        FrameLayout.LayoutParams turnParams = new FrameLayout.LayoutParams(dp(52), dp(52));
        turnParams.gravity = Gravity.END | Gravity.TOP;
        turnParams.rightMargin = dp(48);
        turnParams.topMargin = rowTop + dp(16);
        layer.addView(turn, turnParams);
        turn.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View view) {
                if (busy || taken) {
                    return;
                }
                front = !front;
                view.animate().rotationBy(180f).setDuration(220L).start();
                closeCamera();
                openWhenReady();
            }
        });

        root.addView(layer, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        layer.requestFocus();
        watchBack();
        preview.setSurfaceTextureListener(new TextureView.SurfaceTextureListener() {
            @Override
            public void onSurfaceTextureAvailable(SurfaceTexture texture, int width, int height) {
                openWhenReady();
            }

            @Override
            public void onSurfaceTextureSizeChanged(SurfaceTexture texture, int width, int height) {
            }

            @Override
            public boolean onSurfaceTextureDestroyed(SurfaceTexture texture) {
                closeCamera();
                return true;
            }

            @Override
            public void onSurfaceTextureUpdated(SurfaceTexture texture) {
            }
        });
    }

    /** A round button of Locket's quiet kind: a soft disc with a white line icon. */
    private ImageView iconButton(int glyph, int paddingDp) {
        ImageView view = new ImageView(activity);
        view.setImageDrawable(new LocketGlyph(glyph, Color.WHITE, 1.8f));
        view.setScaleType(ImageView.ScaleType.FIT_CENTER);
        int padding = dp(paddingDp);
        view.setPadding(padding, padding, padding, padding);
        GradientDrawable disc = new GradientDrawable();
        disc.setShape(GradientDrawable.OVAL);
        disc.setColor(SOFT);
        view.setBackground(disc);
        return view;
    }

    private void closedByUser() {
        close();
        owner.onClosed();
    }

    /**
     * Back closes the camera and not what lies under it. An app that uses Android's newer way of handling Back
     * gets no key for it, so the camera also asks to be told that way; the key listener serves the older way.
     * While a photo is being sent, Back does nothing.
     */
    private void watchBack() {
        if (android.os.Build.VERSION.SDK_INT < 33) {
            return;
        }
        try {
            android.window.OnBackInvokedCallback callback = new android.window.OnBackInvokedCallback() {
                @Override
                public void onBackInvoked() {
                    if (!taken && !gone) {
                        closedByUser();
                    }
                }
            };
            activity.getOnBackInvokedDispatcher().registerOnBackInvokedCallback(
                    android.window.OnBackInvokedDispatcher.PRIORITY_OVERLAY, callback);
            backCallback = callback;
        } catch (RuntimeException e) {
            LocketPatchesLogger.debug(TAG, "Back not watched: " + e);
        }
    }

    private void unwatchBack() {
        Object callback = backCallback;
        backCallback = null;
        if (callback == null || android.os.Build.VERSION.SDK_INT < 33) {
            return;
        }
        try {
            activity.getOnBackInvokedDispatcher().unregisterOnBackInvokedCallback(
                    (android.window.OnBackInvokedCallback) callback);
        } catch (RuntimeException e) {
            LocketPatchesLogger.debug(TAG, "Back still watched: " + e);
        }
    }

    private void remove() {
        gone = true;
        unwatchBack();
        closeCamera();
        HandlerThread ending = thread;
        thread = null;
        background = null;
        if (ending != null) {
            ending.quitSafely();
        }
        View view = layer;
        layer = null;
        if (view != null && view.getParent() instanceof ViewGroup) {
            ((ViewGroup) view.getParent()).removeView(view);
        }
    }

    // ------------------------------------------------------------------------------------------------ the camera

    private void startThread() {
        thread = new HandlerThread("LocketChatCamera");
        thread.start();
        background = new Handler(thread.getLooper());
        openWhenReady();
    }

    private void openWhenReady() {
        if (gone || taken || device != null || background == null || preview == null || !preview.isAvailable()) {
            return;
        }
        try {
            String id = cameraId(front);
            if (id == null) {
                id = cameraId(!front);
            }
            if (id == null) {
                throw new IllegalStateException("no camera");
            }
            CameraCharacteristics facts = manager.getCameraCharacteristics(id);
            StreamConfigurationMap map = facts.get(CameraCharacteristics.SCALER_STREAM_CONFIGURATION_MAP);
            if (map == null) {
                throw new IllegalStateException("no camera sizes");
            }
            Integer orientation = facts.get(CameraCharacteristics.SENSOR_ORIENTATION);
            sensorOrientation = orientation == null ? 90 : orientation;
            Integer facing = facts.get(CameraCharacteristics.LENS_FACING);
            front = facing != null && facing == CameraCharacteristics.LENS_FACING_FRONT;
            final Size previewSize = choose(map.getOutputSizes(SurfaceTexture.class), 4, 3, 1920);
            Size pictureSize = choose(map.getOutputSizes(ImageFormat.JPEG), 4, 3, 4096);
            if (previewSize == null || pictureSize == null) {
                throw new IllegalStateException("no camera sizes");
            }
            int side = finder.getLayoutParams().width;
            FrameLayout.LayoutParams params = (FrameLayout.LayoutParams) preview.getLayoutParams();
            params.height = uprightHeight(side, previewSize.getWidth(), previewSize.getHeight());
            preview.setLayoutParams(params);
            reader = ImageReader.newInstance(pictureSize.getWidth(), pictureSize.getHeight(), ImageFormat.JPEG, 2);
            reader.setOnImageAvailableListener(new ImageReader.OnImageAvailableListener() {
                @Override
                public void onImageAvailable(ImageReader source) {
                    pictureTaken(source);
                }
            }, background);
            manager.openCamera(id, new CameraDevice.StateCallback() {
                @Override
                public void onOpened(CameraDevice camera) {
                    if (gone || taken) {
                        camera.close();
                        return;
                    }
                    device = camera;
                    startPreview(previewSize);
                }

                @Override
                public void onDisconnected(CameraDevice camera) {
                    camera.close();
                    if (device == camera) {
                        device = null;
                    }
                }

                @Override
                public void onError(CameraDevice camera, int error) {
                    camera.close();
                    if (device == camera) {
                        device = null;
                    }
                    LocketPatchesLogger.warn(TAG, "Camera error " + error);
                    failOnMain("camera error " + error);
                }
            }, background);
        } catch (CameraAccessException | SecurityException | IllegalArgumentException | IllegalStateException e) {
            LocketPatchesLogger.warn(TAG, "Camera not opened: " + e);
            failOnMain(String.valueOf(e));
        }
    }

    private String cameraId(boolean wantFront) throws CameraAccessException {
        int wanted = wantFront ? CameraCharacteristics.LENS_FACING_FRONT : CameraCharacteristics.LENS_FACING_BACK;
        for (String id : manager.getCameraIdList()) {
            Integer facing = manager.getCameraCharacteristics(id).get(CameraCharacteristics.LENS_FACING);
            if (facing != null && facing == wanted) {
                return id;
            }
        }
        return null;
    }

    /** On the camera's thread or the main one. */
    private void startPreview(Size size) {
        try {
            CameraDevice camera = device;
            SurfaceTexture texture = preview.getSurfaceTexture();
            ImageReader target = reader;
            Handler handler = background;
            if (camera == null || texture == null || target == null || handler == null) {
                return;
            }
            texture.setDefaultBufferSize(size.getWidth(), size.getHeight());
            final Surface surface = new Surface(texture);
            final CaptureRequest.Builder request = camera.createCaptureRequest(CameraDevice.TEMPLATE_PREVIEW);
            request.addTarget(surface);
            request.set(CaptureRequest.CONTROL_AF_MODE, CaptureRequest.CONTROL_AF_MODE_CONTINUOUS_PICTURE);
            camera.createCaptureSession(Arrays.asList(surface, target.getSurface()),
                    new CameraCaptureSession.StateCallback() {
                        @Override
                        public void onConfigured(CameraCaptureSession configured) {
                            session = configured;
                            try {
                                configured.setRepeatingRequest(request.build(), null, background);
                            } catch (CameraAccessException | RuntimeException e) {
                                LocketPatchesLogger.warn(TAG, "Preview not started: " + e);
                            }
                        }

                        @Override
                        public void onConfigureFailed(CameraCaptureSession failed) {
                            LocketPatchesLogger.warn(TAG, "Camera session not configured");
                            failOnMain("session not configured");
                        }
                    }, handler);
        } catch (CameraAccessException | RuntimeException e) {
            LocketPatchesLogger.warn(TAG, "Preview not started: " + e);
            failOnMain(String.valueOf(e));
        }
    }

    private void closeCamera() {
        CameraCaptureSession endingSession = session;
        session = null;
        CameraDevice endingDevice = device;
        device = null;
        ImageReader endingReader = reader;
        reader = null;
        try {
            if (endingSession != null) {
                endingSession.close();
            }
        } catch (RuntimeException ignored) {
            // closing is all that matters
        }
        try {
            if (endingDevice != null) {
                endingDevice.close();
            }
        } catch (RuntimeException ignored) {
            // as above
        }
        try {
            if (endingReader != null) {
                endingReader.close();
            }
        } catch (RuntimeException ignored) {
            // as above
        }
    }

    /** This camera cannot be used: the layer goes and the owner carries on with Locket's own camera. */
    private void failOnMain(final String why) {
        new Handler(Looper.getMainLooper()).post(new Runnable() {
            @Override
            public void run() {
                if (gone || taken || current != LocketChatCamera.this) {
                    return;
                }
                LocketPatchesLogger.warn(TAG, "The chat's own camera gave up: " + why);
                close();
                owner.onLocketCamera(true);
            }
        });
    }

    // ----------------------------------------------------------------------------------------------- the shutter

    private void take() {
        CameraDevice camera = device;
        CameraCaptureSession running = session;
        ImageReader target = reader;
        Handler handler = background;
        if (busy || taken || camera == null || running == null || target == null || handler == null) {
            return;
        }
        busy = true;
        shutter.setAlpha(0.4f);
        try {
            CaptureRequest.Builder request = camera.createCaptureRequest(CameraDevice.TEMPLATE_STILL_CAPTURE);
            request.addTarget(target.getSurface());
            request.set(CaptureRequest.CONTROL_AF_MODE, CaptureRequest.CONTROL_AF_MODE_CONTINUOUS_PICTURE);
            // The phone is held upright: the picture is turned by as much as the sensor sits turned in the phone.
            request.set(CaptureRequest.JPEG_ORIENTATION, sensorOrientation);
            request.set(CaptureRequest.JPEG_QUALITY, (byte) 95);
            running.capture(request.build(), null, handler);
        } catch (CameraAccessException | RuntimeException e) {
            LocketPatchesLogger.warn(TAG, "Picture not taken: " + e);
            busy = false;
            shutter.setAlpha(1f);
        }
    }

    /** On the camera's thread: makes the square picture and hands it over on the main thread. */
    private void pictureTaken(ImageReader source) {
        Bitmap made = null;
        Image image = null;
        try {
            image = source.acquireLatestImage();
            if (image != null) {
                ByteBuffer buffer = image.getPlanes()[0].getBuffer();
                byte[] bytes = new byte[buffer.remaining()];
                buffer.get(bytes);
                made = decode(bytes, front);
            }
        } catch (RuntimeException | OutOfMemoryError e) {
            LocketPatchesLogger.warn(TAG, "Picture not kept: " + e);
        } finally {
            if (image != null) {
                image.close();
            }
        }
        final Bitmap picture = made;
        new Handler(Looper.getMainLooper()).post(new Runnable() {
            @Override
            public void run() {
                if (gone || current != LocketChatCamera.this) {
                    if (picture != null) {
                        picture.recycle();
                    }
                    return;
                }
                if (picture == null) {
                    busy = false;
                    if (shutter != null) {
                        shutter.setAlpha(1f);
                    }
                    if (note != null) {
                        note.setText(LocketI18n.tr("Không chụp được ảnh, thử lại nhé", "The picture could not be taken, try again"));
                    }
                    return;
                }
                taken = true;
                closeCamera();
                if (close != null) {
                    close.setVisibility(View.INVISIBLE);
                }
                if (still != null) {
                    still.setImageBitmap(picture.copy(Bitmap.Config.ARGB_8888, false));
                    still.setVisibility(View.VISIBLE);
                }
                LocketPatchesLogger.info(TAG, "Photo taken with the chat's own camera: " + picture.getWidth() + " px");
                owner.onPicture(picture);
            }
        });
    }

    /** The JPEG the camera made as the square the viewfinder showed. */
    static Bitmap decode(byte[] jpeg, boolean selfie) {
        BitmapFactory.Options bounds = new BitmapFactory.Options();
        bounds.inJustDecodeBounds = true;
        BitmapFactory.decodeByteArray(jpeg, 0, jpeg.length, bounds);
        BitmapFactory.Options options = new BitmapFactory.Options();
        options.inSampleSize = sampleFor(bounds.outWidth, bounds.outHeight, PICTURE_SIDE);
        Bitmap raw = BitmapFactory.decodeByteArray(jpeg, 0, jpeg.length, options);
        if (raw == null) {
            return null;
        }
        int degrees = 0;
        try {
            degrees = turnOf(new ExifInterface(new ByteArrayInputStream(jpeg))
                    .getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL));
        } catch (java.io.IOException | RuntimeException e) {
            LocketPatchesLogger.debug(TAG, "No orientation read: " + e);
        }
        Bitmap out = square(raw, degrees, selfie, PICTURE_SIDE);
        raw.recycle();
        return out;
    }
}
