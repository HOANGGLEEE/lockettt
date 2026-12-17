// extensions/locket/src/main/java/app/zaxor/extension/locket/LocketCameraButtons.java
// Java / Android API 26+ / Finds Locket's camera roll button on the camera page

package app.zaxor.extension.locket;

import android.graphics.Rect;
import android.view.View;
import android.widget.ImageView;

import java.lang.ref.WeakReference;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;

/**
 * Locket draws the icons of its camera buttons with {@code VectorDrawableManager}, an {@link ImageView} per icon.
 * The hook on its {@code setResourceName} reports every icon, so the camera roll button can be found by its icon
 * name without guessing positions. Main thread.
 */
public final class LocketCameraButtons {

    static final String CAMERA_ROLL = "ic_camera_roll";

    private static final List<WeakReference<ImageView>> CAMERA_ROLL_VIEWS = new ArrayList<>();

    private LocketCameraButtons() {
    }

    /** Hooked at the start of {@code VectorDrawableManager.setResourceName(ImageView, String)}. */
    public static void onIconSet(ImageView view, String name) {
        List<WeakReference<ImageView>> views = CAMERA_ROLL.equals(name) ? CAMERA_ROLL_VIEWS : null;
        if (view == null || views == null) {
            return;
        }
        synchronized (views) {
            for (Iterator<WeakReference<ImageView>> it = views.iterator(); it.hasNext(); ) {
                ImageView known = it.next().get();
                if (known == null) {
                    it.remove();
                } else if (known == view) {
                    return;
                }
            }
            views.add(new WeakReference<>(view));
        }
    }

    /** The visible icon with this name, or {@code null}. */
    static ImageView find(String name) {
        List<WeakReference<ImageView>> views = CAMERA_ROLL_VIEWS;
        Rect visible = new Rect();
        synchronized (views) {
            for (WeakReference<ImageView> ref : views) {
                ImageView view = ref.get();
                if (view != null && view.isAttachedToWindow() && view.isShown() && view.getWidth() > 0
                        && view.getGlobalVisibleRect(visible) && !visible.isEmpty()) {
                    return view;
                }
            }
        }
        return null;
    }

    /** {@code true} when the screen point lies on the icon, widened by {@code padPx} on every side. */
    static boolean isOn(String name, float rawX, float rawY, float padPx) {
        View view = find(name);
        if (view == null) {
            return false;
        }
        int[] at = new int[2];
        view.getLocationOnScreen(at);
        return rawX >= at[0] - padPx && rawX <= at[0] + view.getWidth() + padPx
                && rawY >= at[1] - padPx && rawY <= at[1] + view.getHeight() + padPx;
    }
}
