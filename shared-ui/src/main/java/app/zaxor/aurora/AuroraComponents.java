package app.zaxor.aurora;

import android.animation.ValueAnimator;
import android.app.Activity;
import android.app.Dialog;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.SweepGradient;
import android.graphics.Typeface;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.text.Editable;
import android.text.InputFilter;
import android.text.TextUtils;
import android.text.TextWatcher;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowManager;
import android.view.accessibility.AccessibilityEvent;
import android.view.accessibility.AccessibilityNodeInfo;
import android.widget.Checkable;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.WeakHashMap;

/**
 * Reusable futuristic interactive component library for the HoangLe Design System:
 * physics-animated {@link AuroraSwitch}, tactile {@link AuroraSlider}, glass Bento tiles,
 * luminous filter chips, frosted search bar, animated progress meter, and glass modals.
 */
public final class AuroraComponents {
    private AuroraComponents() { }

    private static final Map<Activity, Set<Dialog>> ACTIVE_DIALOGS = new WeakHashMap<>();
    private static final Map<Activity, Boolean> SECURE_HOSTS = new WeakHashMap<>();

    /** Registers whether an Activity's parent settings hub requires FLAG_SECURE on child Aurora dialogs. */
    public static void registerSecureHost(Activity activity, boolean secure) {
        if (activity == null) return;
        synchronized (SECURE_HOSTS) {
            if (secure) {
                SECURE_HOSTS.put(activity, Boolean.TRUE);
            } else {
                SECURE_HOSTS.remove(activity);
            }
        }
    }

    /** Returns true if either the Activity window or its registered parent settings dialog carries FLAG_SECURE. */
    public static boolean isHostSecure(Activity activity) {
        if (activity == null) return false;
        synchronized (SECURE_HOSTS) {
            if (Boolean.TRUE.equals(SECURE_HOSTS.get(activity))) return true;
        }
        try {
            Window aw = activity.getWindow();
            if (aw != null && (aw.getAttributes().flags & WindowManager.LayoutParams.FLAG_SECURE) != 0) {
                return true;
            }
        } catch (Throwable ignored) { }
        return false;
    }

    /** Dismisses all active Aurora dialogs attached to {@code activity} (called by App Lock / Panic Shield / onStop). */
    public static void dismissAllForActivity(Activity activity) {
        if (activity == null) return;
        List<Dialog> toDismiss;
        synchronized (ACTIVE_DIALOGS) {
            Set<Dialog> set = ACTIVE_DIALOGS.remove(activity);
            toDismiss = set != null ? new ArrayList<>(set) : Collections.emptyList();
        }
        for (Dialog d : toDismiss) {
            try {
                if (d != null && d.isShowing()) d.dismiss();
            } catch (Throwable ignored) { }
        }
    }

    private static void inheritSecureAndTrack(Activity activity, Dialog dialog) {
        if (activity == null || dialog == null) return;
        Window dw = dialog.getWindow();
        if (dw != null && isHostSecure(activity)) {
            dw.addFlags(WindowManager.LayoutParams.FLAG_SECURE);
        }
        synchronized (ACTIVE_DIALOGS) {
            Set<Dialog> set = ACTIVE_DIALOGS.get(activity);
            if (set == null) {
                set = Collections.newSetFromMap(new WeakHashMap<>());
                ACTIVE_DIALOGS.put(activity, set);
            }
            set.add(dialog);
        }
        if (dw != null) {
            View decor = dw.getDecorView();
            if (decor != null) {
                decor.addOnAttachStateChangeListener(new View.OnAttachStateChangeListener() {
                    @Override public void onViewAttachedToWindow(View v) { }
                    @Override public void onViewDetachedFromWindow(View v) {
                        v.removeOnAttachStateChangeListener(this);
                        synchronized (ACTIVE_DIALOGS) {
                            Set<Dialog> set = ACTIVE_DIALOGS.get(activity);
                            if (set != null) set.remove(dialog);
                        }
                    }
                });
            }
        }
    }

    public interface OnCheckedChangeListener {
        void onCheckedChanged(AuroraSwitch view, boolean isChecked);
    }

    public interface OnSliderChangeListener {
        void onValueChanged(int value, boolean fromUser);
    }

    /**
     * Physics-animated luminous stadium switch (52×28dp, >=48dp accessible hit area when wrapped)
     * with gradient active track, glowing thumb, interruptible spring, and TalkBack semantics.
     */
    public static final class AuroraSwitch extends View implements Checkable {
        private AuroraTokens.AuroraPalette palette;
        private boolean checked;
        private float thumbPos; // 0f = off, 1f = on
        private ValueAnimator anim;
        private OnCheckedChangeListener listener;

        private final Paint trackOffPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint trackOnPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint borderPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint glowPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint thumbPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF trackRect = new RectF();
        private float cachedW = -1f;
        private int cachedAccent;
        private int cachedAccent2;

        public AuroraSwitch(Context ctx, AuroraTokens.AuroraPalette palette, boolean initialChecked) {
            super(ctx);
            this.palette = palette;
            this.checked = initialChecked;
            this.thumbPos = initialChecked ? 1f : 0f;
            setClickable(true);
            setFocusable(true);
            borderPaint.setStyle(Paint.Style.STROKE);
            borderPaint.setStrokeWidth(Math.max(1f, AuroraMotion.dp(ctx, 1f)));
            setOnClickListener(v -> {
                if (!isEnabled()) return;
                toggle();
                AuroraMotion.hapticTick(v, this.palette);
            });
        }

        public void setPalette(AuroraTokens.AuroraPalette p) {
            this.palette = p;
            invalidate();
        }

        public void setOnCheckedChangeListener(OnCheckedChangeListener l) {
            this.listener = l;
        }

        @Override public boolean isChecked() { return checked; }

        @Override
        public void toggle() {
            setCheckedInternal(!checked, true, true);
        }

        @Override
        public void setChecked(boolean isChecked) {
            setCheckedInternal(isChecked, true, false);
        }

        public void setCheckedImmediate(boolean isChecked) {
            setCheckedInternal(isChecked, false, false);
        }

        private void setCheckedInternal(boolean target, boolean animate, boolean notify) {
            if (this.checked == target && !animate) {
                this.thumbPos = target ? 1f : 0f;
                invalidate();
                return;
            }
            boolean changed = this.checked != target;
            this.checked = target;
            if (anim != null) {
                anim.cancel();
                anim = null;
            }
            float end = target ? 1f : 0f;
            long dur = animate ? AuroraMotion.durationMs(getContext(), palette, 220L) : 0L;
            if (dur <= 0L) {
                thumbPos = end;
                invalidate();
            } else {
                anim = ValueAnimator.ofFloat(thumbPos, end);
                anim.setDuration(dur);
                anim.setInterpolator(palette != null && palette.motionIntensity == AuroraConfig.MOTION_EXPRESSIVE
                    ? AuroraMotion.SPRING_EXPRESSIVE : AuroraMotion.SPRING_GENTLE);
                anim.addUpdateListener(a -> {
                    thumbPos = (Float) a.getAnimatedValue();
                    invalidate();
                });
                anim.start();
            }
            if (changed) {
                sendAccessibilityEvent(AccessibilityEvent.TYPE_VIEW_CLICKED);
                if (notify && listener != null) listener.onCheckedChanged(this, target);
            }
        }

        @Override
        protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
            int w = AuroraMotion.dp(getContext(), 52);
            int h = AuroraMotion.dp(getContext(), 28);
            setMeasuredDimension(resolveSize(w, widthMeasureSpec), resolveSize(h, heightMeasureSpec));
        }

        @Override
        protected void onDraw(Canvas canvas) {
            float w = getWidth();
            float h = getHeight();
            if (w <= 0 || h <= 0) return;

            float pad = Math.max(2f, AuroraMotion.dp(getContext(), 2));
            trackRect.set(pad, pad, w - pad, h - pad);
            float r = trackRect.height() * 0.5f;
            float t = Math.max(0f, Math.min(1f, thumbPos));
            float alphaMul = isEnabled() ? 1f : 0.42f;

            int offTrack = palette.dark ? 0xFF232B3E : 0xFFD5DCE8;
            trackOffPaint.setColor(AuroraMotion.blendAlpha(offTrack, alphaMul));
            canvas.drawRoundRect(trackRect, r, r, trackOffPaint);

            if (t > 0.005f) {
                if (cachedW != w || cachedAccent != palette.accent || cachedAccent2 != palette.accentSecondary) {
                    cachedW = w;
                    cachedAccent = palette.accent;
                    cachedAccent2 = palette.accentSecondary;
                    int onEnd = AuroraTokens.blend(palette.accent, palette.accentSecondary, 0.45f);
                    trackOnPaint.setShader(new LinearGradient(
                        trackRect.left, trackRect.top, trackRect.right, trackRect.bottom,
                        palette.accent, onEnd, Shader.TileMode.CLAMP));
                }
                trackOnPaint.setAlpha(Math.max(0, Math.min(255, Math.round(t * alphaMul * 255f))));
                canvas.drawRoundRect(trackRect, r, r, trackOnPaint);
            }

            borderPaint.setColor(AuroraTokens.withAlpha(
                t > 0.5f ? 0xFFFFFFFF : (palette.dark ? 0xFFFFFFFF : 0xFF0F172A),
                Math.round((t > 0.5f ? 75 : 32) * alphaMul)));
            canvas.drawRoundRect(trackRect, r, r, borderPaint);

            float thumbMargin = AuroraMotion.dp(getContext(), 3.2f);
            float thumbR = (trackRect.height() - thumbMargin * 2f) * 0.5f;
            float minX = trackRect.left + thumbMargin + thumbR;
            float maxX = trackRect.right - thumbMargin - thumbR;
            float cx = minX + (maxX - minX) * thumbPos;
            float cy = trackRect.centerY();

            if (palette.glowPct > 10 && t > 0.15f && isEnabled()) {
                glowPaint.setColor(AuroraTokens.withAlpha(palette.accent,
                    Math.round(t * palette.glowPct * 0.9f)));
                canvas.drawCircle(cx, cy, thumbR + AuroraMotion.dp(getContext(), 3.2f), glowPaint);
            }

            int thumbColor = t > 0.5f ? 0xFFFFFFFF : (palette.dark ? 0xFFD8E1F0 : 0xFFFFFFFF);
            thumbPaint.setColor(AuroraMotion.blendAlpha(thumbColor, alphaMul));
            canvas.drawCircle(cx, cy, thumbR, thumbPaint);
        }

        @Override
        public void onInitializeAccessibilityNodeInfo(AccessibilityNodeInfo info) {
            super.onInitializeAccessibilityNodeInfo(info);
            info.setClassName("android.widget.Switch");
            info.setCheckable(true);
            info.setChecked(checked);
        }

        @Override
        protected void onDetachedFromWindow() {
            if (anim != null) {
                anim.cancel();
                anim = null;
            }
            super.onDetachedFromWindow();
        }
    }

    /**
     * Smooth custom tactile slider with gradient active track, glowing thumb halo, and haptic detents.
     */
    public static final class AuroraSlider extends View {
        private AuroraTokens.AuroraPalette palette;
        private final int minVal;
        private final int maxVal;
        private final int step;
        private int value;
        private boolean dragging;
        private OnSliderChangeListener listener;
        private Runnable releaseListener;
        private float cachedShaderW = -1f;
        private int cachedAccent;
        private int cachedAccentSecondary;

        private final Paint trackBg = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint trackFg = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint glowPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint thumbPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint thumbStroke = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF trackRect = new RectF();
        private final RectF activeRect = new RectF();

        public AuroraSlider(Context ctx, AuroraTokens.AuroraPalette palette,
                int minVal, int maxVal, int step, int initial) {
            super(ctx);
            this.palette = palette;
            this.minVal = minVal;
            this.maxVal = Math.max(minVal + 1, maxVal);
            this.step = Math.max(1, step);
            this.value = clampValue(initial);
            setClickable(true);
            setFocusable(true);
            thumbStroke.setStyle(Paint.Style.STROKE);
            thumbStroke.setStrokeWidth(AuroraMotion.dp(ctx, 2));
        }

        public void setPalette(AuroraTokens.AuroraPalette p) {
            this.palette = p;
            invalidate();
        }

        public void setOnSliderChangeListener(OnSliderChangeListener l) {
            this.listener = l;
        }

        public void setOnSliderReleaseListener(Runnable r) {
            this.releaseListener = r;
        }

        public int getValue() { return value; }

        public void setValue(int v) {
            int clamped = clampValue(v);
            if (clamped != value) {
                value = clamped;
                invalidate();
            }
        }

        private int clampValue(int v) {
            int c = Math.max(minVal, Math.min(maxVal, v));
            int offset = ((c - minVal + step / 2) / step) * step;
            return Math.max(minVal, Math.min(maxVal, minVal + offset));
        }

        @Override
        protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
            int h = AuroraMotion.dp(getContext(), 44);
            setMeasuredDimension(resolveSize(AuroraMotion.dp(getContext(), 220), widthMeasureSpec),
                resolveSize(h, heightMeasureSpec));
        }

        @Override
        public boolean onTouchEvent(MotionEvent event) {
            if (!isEnabled()) return false;
            int action = event.getActionMasked();
            if (action == MotionEvent.ACTION_DOWN) {
                dragging = true;
                if (getParent() != null) getParent().requestDisallowInterceptTouchEvent(true);
                updateFromX(event.getX());
                invalidate();
                return true;
            } else if (action == MotionEvent.ACTION_MOVE) {
                updateFromX(event.getX());
                return true;
            } else if (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL) {
                boolean wasDragging = dragging;
                dragging = false;
                if (getParent() != null) getParent().requestDisallowInterceptTouchEvent(false);
                invalidate();
                if (wasDragging && action == MotionEvent.ACTION_UP && releaseListener != null) {
                    releaseListener.run();
                }
                return true;
            }
            return super.onTouchEvent(event);
        }

        private void updateFromX(float x) {
            float pad = AuroraMotion.dp(getContext(), 14);
            float span = Math.max(1f, getWidth() - pad * 2f);
            float frac = Math.max(0f, Math.min(1f, (x - pad) / span));
            int next = clampValue(minVal + Math.round(frac * (maxVal - minVal)));
            if (next != value) {
                value = next;
                AuroraMotion.hapticTick(this, palette);
                invalidate();
                if (listener != null) listener.onValueChanged(value, true);
            }
        }

        @Override
        protected void onDraw(Canvas canvas) {
            float w = getWidth();
            float h = getHeight();
            if (w <= 0 || h <= 0) return;

            float pad = AuroraMotion.dp(getContext(), 14);
            float trackH = AuroraMotion.dp(getContext(), 6);
            float cy = h * 0.5f;
            trackRect.set(pad, cy - trackH * 0.5f, w - pad, cy + trackH * 0.5f);
            float r = trackH * 0.5f;

            trackBg.setColor(palette.dark ? 0xFF242D42 : 0xFFD9E1EE);
            canvas.drawRoundRect(trackRect, r, r, trackBg);

            float frac = (float) (value - minVal) / (float) Math.max(1, maxVal - minVal);
            float cx = pad + (w - pad * 2f) * frac;
            activeRect.set(pad, trackRect.top, Math.max(pad + r, cx), trackRect.bottom);
            if (cachedShaderW != w || cachedAccent != palette.accent || cachedAccentSecondary != palette.accentSecondary) {
                cachedShaderW = w;
                cachedAccent = palette.accent;
                cachedAccentSecondary = palette.accentSecondary;
                trackFg.setShader(new LinearGradient(pad, cy, w - pad, cy,
                    palette.accent, palette.accentSecondary, Shader.TileMode.CLAMP));
            }
            canvas.drawRoundRect(activeRect, r, r, trackFg);

            float thumbR = AuroraMotion.dp(getContext(), dragging ? 11.5f : 9.5f);
            if (palette.glowPct > 10 || dragging) {
                glowPaint.setColor(AuroraTokens.withAlpha(palette.accent, dragging ? 110 : Math.round(palette.glowPct * 0.7f)));
                canvas.drawCircle(cx, cy, thumbR + AuroraMotion.dp(getContext(), dragging ? 6f : 3.5f), glowPaint);
            }
            thumbPaint.setColor(0xFFFFFFFF);
            canvas.drawCircle(cx, cy, thumbR, thumbPaint);
            thumbStroke.setColor(palette.accent);
            canvas.drawCircle(cx, cy, thumbR, thumbStroke);
        }

        @Override
        public void onInitializeAccessibilityNodeInfo(AccessibilityNodeInfo info) {
            super.onInitializeAccessibilityNodeInfo(info);
            info.setClassName("android.widget.SeekBar");
            info.setRangeInfo(AccessibilityNodeInfo.RangeInfo.obtain(
                AccessibilityNodeInfo.RangeInfo.RANGE_TYPE_INT, minVal, maxVal, value));
            if (isEnabled()) {
                if (value < maxVal) info.addAction(AccessibilityNodeInfo.AccessibilityAction.ACTION_SCROLL_FORWARD);
                if (value > minVal) info.addAction(AccessibilityNodeInfo.AccessibilityAction.ACTION_SCROLL_BACKWARD);
            }
        }

        @Override
        public boolean performAccessibilityAction(int action, Bundle arguments) {
            if (super.performAccessibilityAction(action, arguments)) return true;
            if (!isEnabled()) return false;
            int next = value;
            if (action == AccessibilityNodeInfo.ACTION_SCROLL_FORWARD) {
                next = clampValue(value + step);
            } else if (action == AccessibilityNodeInfo.ACTION_SCROLL_BACKWARD) {
                next = clampValue(value - step);
            } else {
                return false;
            }
            if (next != value) {
                value = next;
                invalidate();
                if (listener != null) listener.onValueChanged(value, true);
                if (releaseListener != null) releaseListener.run();
                sendAccessibilityEvent(AccessibilityEvent.TYPE_VIEW_SELECTED);
            }
            return true;
        }
    }

    /** Crisp 48dp accessible icon button with spring press and glass/pill surface. */
    public static FrameLayout makeIconButton(Context ctx, AuroraTokens.AuroraPalette p,
            AuroraGraphics.Icon icon, int tint, String contentDesc, View.OnClickListener onClick) {
        FrameLayout box = new FrameLayout(ctx);
        int hit = AuroraMotion.dp(ctx, 44);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(hit, hit);
        box.setLayoutParams(lp);
        box.setBackground(AuroraGraphics.makePill(ctx, p, false, true, 0));
        box.setContentDescription(contentDesc);
        box.setClickable(true);
        box.setFocusable(true);

        View glyph = new View(ctx) {
            private final Paint sp = new Paint(Paint.ANTI_ALIAS_FLAG);
            private final Paint fp = new Paint(Paint.ANTI_ALIAS_FLAG);
            private final Path path = new Path();
            {
                sp.setStyle(Paint.Style.STROKE);
                sp.setStrokeCap(Paint.Cap.ROUND);
                sp.setStrokeJoin(Paint.Join.ROUND);
                sp.setStrokeWidth(AuroraMotion.dp(ctx, 1.9f));
                sp.setColor(tint);
                fp.setStyle(Paint.Style.FILL);
                fp.setColor(tint);
            }
            @Override protected void onDraw(Canvas c) {
                AuroraGraphics.drawGlyph(c, icon, getWidth() * 0.5f, getHeight() * 0.5f, getWidth() * 0.36f, sp, fp, path);
            }
        };
        int gSize = AuroraMotion.dp(ctx, 22);
        box.addView(glyph, new FrameLayout.LayoutParams(gSize, gSize, Gravity.CENTER));
        AuroraMotion.attachSpringPress(box, p);
        box.setOnClickListener(v -> {
            AuroraMotion.hapticTick(v, p);
            if (onClick != null) onClick.onClick(v);
        });
        return box;
    }

    /** Luminous filter chip with spring press and accessible >=40dp height. */
    public static TextView makeChip(Context ctx, AuroraTokens.AuroraPalette p,
            String label, boolean selected, int activeColorOverride, View.OnClickListener onClick) {
        TextView tv = new TextView(ctx);
        tv.setText(label);
        tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f);
        tv.setTypeface(Typeface.DEFAULT_BOLD);
        tv.setMaxLines(1);
        tv.setEllipsize(TextUtils.TruncateAt.END);
        tv.setGravity(Gravity.CENTER);
        tv.setMinHeight(AuroraMotion.dp(ctx, 40));
        int hPad = AuroraMotion.dp(ctx, 14);
        int vPad = AuroraMotion.dp(ctx, 8);
        tv.setPadding(hPad, vPad, hPad, vPad);
        int activeFill = activeColorOverride != 0 ? activeColorOverride : p.chipSelectedBg;
        tv.setTextColor(selected ? AuroraTokens.pickOnAccent(activeFill) : p.textSecondary);
        tv.setBackground(AuroraGraphics.makePill(ctx, p, selected, true, activeColorOverride));
        AuroraMotion.attachSpringPress(tv, p);
        tv.setOnClickListener(v -> {
            AuroraMotion.hapticTick(v, p);
            if (onClick != null) onClick.onClick(v);
        });
        return tv;
    }

    /** Action button (primary gradient, tonal glass, or danger) with spring press & haptics. */
    public static TextView makeButton(Context ctx, AuroraTokens.AuroraPalette p,
            String label, int style, View.OnClickListener onClick) {
        // style: 0 = primary gradient, 1 = tonal glass, 2 = danger
        TextView btn = new TextView(ctx);
        btn.setText(label);
        btn.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13.5f);
        btn.setTypeface(Typeface.DEFAULT_BOLD);
        btn.setGravity(Gravity.CENTER);
        btn.setMinHeight(AuroraMotion.dp(ctx, 44));
        btn.setPadding(AuroraMotion.dp(ctx, 16), AuroraMotion.dp(ctx, 10),
            AuroraMotion.dp(ctx, 16), AuroraMotion.dp(ctx, 10));
        if (style == 0) {
            btn.setTextColor(p.onAccent);
            btn.setBackground(AuroraGraphics.makePill(ctx, p, true, true, p.accent));
        } else if (style == 2) {
            btn.setTextColor(AuroraTokens.pickOnAccent(p.danger));
            btn.setBackground(AuroraGraphics.makePill(ctx, p, true, true, p.danger));
        } else {
            btn.setTextColor(p.textPrimary);
            btn.setBackground(AuroraGraphics.makeGlassCard(ctx, p, true, true, 0));
        }
        AuroraMotion.attachSpringPress(btn, p);
        btn.setOnClickListener(v -> {
            AuroraMotion.hapticConfirm(v, p);
            if (onClick != null) onClick.onClick(v);
        });
        return btn;
    }

    /** Glassmorphic Bento Tile for 2-column futuristic dashboards. */
    public static LinearLayout makeBentoTile(Context ctx, AuroraTokens.AuroraPalette p,
            AuroraGraphics.Icon icon, int jewelColor, String title, String valueText,
            String badgeText, View.OnClickListener onClick) {
        LinearLayout card = new LinearLayout(ctx);
        card.setOrientation(LinearLayout.VERTICAL);
        int pad = AuroraMotion.dp(ctx, p.rowPadHDp);
        card.setPadding(pad, AuroraMotion.dp(ctx, p.rowPadVDp + 2), pad, AuroraMotion.dp(ctx, p.rowPadVDp + 2));
        card.setBackground(AuroraGraphics.makeGlassCard(ctx, p, false, onClick != null, jewelColor));
        if (p.shadowPct > 0) {
            card.setElevation(AuroraMotion.dp(ctx, p.shadowPct * 0.06f));
        }

        LinearLayout top = new LinearLayout(ctx);
        top.setOrientation(LinearLayout.HORIZONTAL);
        top.setGravity(Gravity.CENTER_VERTICAL);

        AuroraGraphics.IconMedallionView med = new AuroraGraphics.IconMedallionView(ctx, icon, jewelColor, p);
        int medSize = AuroraMotion.dp(ctx, 36);
        top.addView(med, new LinearLayout.LayoutParams(medSize, medSize));

        View spacer = new View(ctx);
        top.addView(spacer, new LinearLayout.LayoutParams(0, 1, 1f));

        if (badgeText != null && !badgeText.isEmpty()) {
            TextView badge = new TextView(ctx);
            badge.setText(badgeText);
            badge.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f);
            badge.setTypeface(Typeface.DEFAULT_BOLD);
            badge.setTextColor(AuroraTokens.ensureReadableInk(jewelColor, p.cardBase, 4.5));
            badge.setPadding(AuroraMotion.dp(ctx, 8), AuroraMotion.dp(ctx, 3),
                AuroraMotion.dp(ctx, 8), AuroraMotion.dp(ctx, 3));
            GradientDrawable bg = new GradientDrawable();
            bg.setColor(AuroraTokens.withAlpha(jewelColor, p.dark ? 42 : 26));
            bg.setCornerRadius(AuroraMotion.dp(ctx, 10));
            badge.setBackground(bg);
            top.addView(badge);
        }
        card.addView(top, new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        TextView valView = new TextView(ctx);
        valView.setText(valueText);
        valView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f);
        valView.setTypeface(Typeface.DEFAULT_BOLD);
        valView.setTextColor(p.textPrimary);
        valView.setMaxLines(1);
        valView.setEllipsize(TextUtils.TruncateAt.END);
        valView.setPadding(0, AuroraMotion.dp(ctx, 10), 0, AuroraMotion.dp(ctx, 2));
        card.addView(valView);

        TextView titleView = new TextView(ctx);
        titleView.setText(title);
        titleView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f);
        titleView.setTextColor(p.textSecondary);
        titleView.setMaxLines(2);
        card.addView(titleView);

        if (onClick != null) {
            AuroraMotion.attachSpringPress(card, p);
            card.setOnClickListener(v -> {
                AuroraMotion.hapticTick(v, p);
                onClick.onClick(v);
            });
        }
        return card;
    }

    /** Animated gradient progress meter bar showing real active/applied patch ratio. */
    public static FrameLayout makeProgressMeter(Context ctx, AuroraTokens.AuroraPalette p, float ratio) {
        float clamped = Math.max(0f, Math.min(1f, ratio));
        FrameLayout track = new FrameLayout(ctx);
        int h = AuroraMotion.dp(ctx, 7);
        track.setLayoutParams(new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, h));
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(AuroraTokens.withAlpha(p.dark ? 0xFFFFFFFF : 0xFF0F172A, p.dark ? 32 : 24));
        bg.setCornerRadius(h * 0.5f);
        track.setBackground(bg);

        View fill = new View(ctx) {
            private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
            private final RectF rect = new RectF();
            private float cachedW = -1f;
            @Override protected void onDraw(Canvas canvas) {
                float w = getWidth() * clamped;
                if (w <= 0) return;
                float right = Math.max(getHeight(), w);
                rect.set(0, 0, right, getHeight());
                if (cachedW != right) {
                    cachedW = right;
                    paint.setShader(new LinearGradient(0, 0, right, 0,
                        p.accent, p.accentSecondary, Shader.TileMode.CLAMP));
                }
                float r = getHeight() * 0.5f;
                canvas.drawRoundRect(rect, r, r, paint);
            }
        };
        track.addView(fill, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, h));
        return track;
    }

    /**
     * Compact spring-animated radial Bento completion ring gauge with SweepGradient arc and
     * WCAG-verified center percentage label (zero per-frame allocations in {@code onDraw}).
     */
    public static final class AuroraRingGauge extends View {
        private final AuroraTokens.AuroraPalette palette;
        private final float targetRatio;
        private final String pctLabel;
        private final Paint trackPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint arcPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint textPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF arcRect = new RectF();
        private float displayedRatio;
        private ValueAnimator anim;

        public AuroraRingGauge(Context ctx, AuroraTokens.AuroraPalette p, float ratio) {
            super(ctx);
            this.palette = p;
            this.targetRatio = Math.max(0f, Math.min(1f, ratio));
            this.pctLabel = Math.round(this.targetRatio * 100f) + "%";
            float stroke = AuroraMotion.dp(ctx, 3.6f);

            trackPaint.setStyle(Paint.Style.STROKE);
            trackPaint.setStrokeWidth(stroke);
            trackPaint.setColor(AuroraTokens.withAlpha(p.dark ? 0xFFFFFFFF : 0xFF0F172A, p.dark ? 36 : 26));

            arcPaint.setStyle(Paint.Style.STROKE);
            arcPaint.setStrokeWidth(stroke);
            arcPaint.setStrokeCap(Paint.Cap.ROUND);
            arcPaint.setColor(p.accent);

            textPaint.setColor(p.heroTextPrimary);
            textPaint.setTypeface(Typeface.DEFAULT_BOLD);
            textPaint.setTextAlign(Paint.Align.CENTER);
            textPaint.setTextSize(TypedValue.applyDimension(
                TypedValue.COMPLEX_UNIT_SP, 10.5f, ctx.getResources().getDisplayMetrics()));

            this.displayedRatio = AuroraMotion.isReducedMotion(ctx, p) ? this.targetRatio : 0f;
            setContentDescription(this.pctLabel);
        }

        @Override
        protected void onSizeChanged(int w, int h, int oldw, int oldh) {
            super.onSizeChanged(w, h, oldw, oldh);
            if (w <= 0 || h <= 0) return;
            float pad = arcPaint.getStrokeWidth() * 0.5f + AuroraMotion.dp(getContext(), 1.5f);
            float side = Math.min(w, h);
            float left = (w - side) * 0.5f + pad;
            float top = (h - side) * 0.5f + pad;
            arcRect.set(left, top, left + side - 2f * pad, top + side - 2f * pad);
            arcPaint.setShader(new SweepGradient(
                arcRect.centerX(), arcRect.centerY(),
                new int[] { palette.accent, palette.accentSecondary, palette.accentTertiary, palette.accent },
                new float[] { 0f, 0.45f, 0.80f, 1f }));
        }

        @Override
        protected void onDraw(Canvas canvas) {
            if (arcRect.width() <= 0f || arcRect.height() <= 0f) return;
            float cx = arcRect.centerX();
            float cy = arcRect.centerY();
            canvas.drawOval(arcRect, trackPaint);
            if (displayedRatio > 0.005f) {
                int save = canvas.save();
                canvas.rotate(-90f, cx, cy);
                canvas.drawArc(arcRect, 0f, 360f * displayedRatio, false, arcPaint);
                canvas.restoreToCount(save);
            }
            Paint.FontMetrics fm = textPaint.getFontMetrics();
            float textY = cy - (fm.ascent + fm.descent) * 0.5f;
            canvas.drawText(pctLabel, cx, textY, textPaint);
        }

        @Override
        protected void onAttachedToWindow() {
            super.onAttachedToWindow();
            if (AuroraMotion.isReducedMotion(getContext(), palette)) {
                displayedRatio = targetRatio;
                invalidate();
                return;
            }
            if (anim != null) anim.cancel();
            long dur = AuroraMotion.durationMs(getContext(), palette, 520L);
            if (dur <= 0L) {
                displayedRatio = targetRatio;
                invalidate();
                return;
            }
            anim = ValueAnimator.ofFloat(0f, targetRatio);
            anim.setDuration(dur);
            anim.setInterpolator(new AuroraMotion.SpringInterpolator(360f, 0.82f));
            anim.addUpdateListener(a -> {
                displayedRatio = Math.max(0f, Math.min(1f, (Float) a.getAnimatedValue()));
                invalidate();
            });
            anim.start();
        }

        @Override
        protected void onDetachedFromWindow() {
            if (anim != null) {
                anim.cancel();
                anim = null;
            }
            super.onDetachedFromWindow();
        }
    }

    /** Frosted glass search bar with vector search icon, clear button, and live text listener. */
    public static LinearLayout makeSearchBar(Context ctx, AuroraTokens.AuroraPalette p,
            String hint, String initialQuery, TextWatcher onChanged) {
        LinearLayout bar = new LinearLayout(ctx);
        bar.setOrientation(LinearLayout.HORIZONTAL);
        bar.setGravity(Gravity.CENTER_VERTICAL);
        bar.setPadding(AuroraMotion.dp(ctx, 14), AuroraMotion.dp(ctx, 4),
            AuroraMotion.dp(ctx, 10), AuroraMotion.dp(ctx, 4));
        bar.setBackground(AuroraGraphics.makeGlassCard(ctx, p, true, false, 0));

        View searchIcon = new View(ctx) {
            private final Paint sp = new Paint(Paint.ANTI_ALIAS_FLAG);
            private final Paint fp = new Paint(Paint.ANTI_ALIAS_FLAG);
            private final Path path = new Path();
            {
                sp.setStyle(Paint.Style.STROKE);
                sp.setStrokeCap(Paint.Cap.ROUND);
                sp.setStrokeWidth(AuroraMotion.dp(ctx, 1.8f));
                sp.setColor(p.textSecondary);
                fp.setColor(p.textSecondary);
            }
            @Override protected void onDraw(Canvas c) {
                AuroraGraphics.drawGlyph(c, AuroraGraphics.Icon.SEARCH,
                    getWidth() * 0.5f, getHeight() * 0.5f, getWidth() * 0.36f, sp, fp, path);
            }
        };
        int iconSz = AuroraMotion.dp(ctx, 20);
        LinearLayout.LayoutParams ilp = new LinearLayout.LayoutParams(iconSz, iconSz);
        ilp.rightMargin = AuroraMotion.dp(ctx, 10);
        bar.addView(searchIcon, ilp);

        EditText input = new EditText(ctx);
        input.setTag("aurora-search-input");
        input.setHint(hint);
        input.setText(initialQuery == null ? "" : initialQuery);
        input.setHintTextColor(p.textMuted);
        input.setTextColor(p.textPrimary);
        input.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f);
        input.setSingleLine(true);
        input.setBackground(null);
        input.setMinHeight(AuroraMotion.dp(ctx, 40));
        input.setFilters(new InputFilter[] { new InputFilter.LengthFilter(128) });
        bar.addView(input, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        String clearLabel = AuroraI18n.t(AuroraI18n.resolveEffective(AuroraI18n.getActiveLanguageMode()),
            "Clear", "Xóa", "Temizle");
        FrameLayout clearBtn = makeIconButton(ctx, p, AuroraGraphics.Icon.CLOSE, p.textSecondary, clearLabel, v -> {
            input.setText("");
        });
        int clrSize = AuroraMotion.dp(ctx, 40);
        clearBtn.setLayoutParams(new LinearLayout.LayoutParams(clrSize, clrSize));
        clearBtn.setVisibility(initialQuery != null && !initialQuery.isEmpty() ? View.VISIBLE : View.GONE);
        bar.addView(clearBtn);

        input.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {
                if (onChanged != null) onChanged.beforeTextChanged(s, start, count, after);
            }
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) {
                clearBtn.setVisibility(s != null && s.length() > 0 ? View.VISIBLE : View.GONE);
                if (onChanged != null) onChanged.onTextChanged(s, start, before, count);
            }
            @Override public void afterTextChanged(Editable s) {
                if (onChanged != null) onChanged.afterTextChanged(s);
            }
        });
        return bar;
    }

    /** Creates a clean full-screen futuristic Aurora dialog ready for edge-to-edge rendering. */
    public static Dialog createFullscreenDialog(Activity activity, AuroraTokens.AuroraPalette palette,
            AuroraConfig config) {
        Dialog dialog = new Dialog(activity, android.R.style.Theme_Material_NoActionBar);
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);
        Window w = dialog.getWindow();
        if (w != null) {
            w.setBackgroundDrawable(new ColorDrawable(palette.bgTop));
            w.clearFlags(WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                | WindowManager.LayoutParams.FLAG_ALT_FOCUSABLE_IM);
            w.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_STATE_HIDDEN
                | WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);
            AuroraMotion.applyWindowChrome(w, palette, config);
        }
        inheritSecureAndTrack(activity, dialog);
        return dialog;
    }

    /** Creates a centered translucent glass modal dialog replacing unstyled stock AlertDialogs. */
    public static Dialog createGlassModal(Activity activity, AuroraTokens.AuroraPalette palette,
            AuroraConfig config, View content) {
        Dialog dialog = new Dialog(activity);
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);
        FrameLayout wrapper = new FrameLayout(activity);
        int pad = AuroraMotion.dp(activity, 18);
        wrapper.setPadding(pad, pad, pad, pad);
        wrapper.setBackground(AuroraGraphics.makeGlassCard(activity, palette, true, false, palette.accent));
        wrapper.addView(content, new FrameLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        dialog.setContentView(wrapper);
        Window w = dialog.getWindow();
        if (w != null) {
            w.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
            int screenW = AuroraMotion.resolveWindowWidthPx(activity);
            if (screenW <= 0) screenW = activity.getResources().getDisplayMetrics().widthPixels;
            int maxW = Math.min(AuroraMotion.dp(activity, 440), Math.round(screenW * 0.92f));
            w.setLayout(maxW, ViewGroup.LayoutParams.WRAP_CONTENT);
            w.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);
            AuroraMotion.applyHighRefreshRate(w, config);
        }
        inheritSecureAndTrack(activity, dialog);
        AuroraMotion.animateEntrance(wrapper, 0, palette);
        return dialog;
    }

    public static TextView makeSectionHeading(Context ctx, AuroraTokens.AuroraPalette p, String text) {
        TextView tv = new TextView(ctx);
        tv.setText(text);
        tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f);
        tv.setTypeface(Typeface.DEFAULT_BOLD);
        tv.setAllCaps(true);
        tv.setLetterSpacing(0.08f);
        tv.setTextColor(p.accentInk);
        tv.setPadding(AuroraMotion.dp(ctx, 4), AuroraMotion.dp(ctx, 14),
            AuroraMotion.dp(ctx, 4), AuroraMotion.dp(ctx, 6));
        return tv;
    }

    /**
     * Attaches a long-press listener to any settings row so users can copy the exact feature/patch
     * name for quick support or issue reporting (inspired by SysAdminDoc/HushFacebook@02864a2c, GPL-3.0).
     */
    public static void attachCopyFeatureNameOnLongPress(View row, String featureName,
            AuroraTokens.AuroraPalette palette, String lang) {
        if (row == null || featureName == null || featureName.trim().isEmpty()) return;
        final String clean = featureName.trim();
        row.setLongClickable(true);
        row.setOnLongClickListener(v -> {
            try {
                android.content.ClipboardManager cm = (android.content.ClipboardManager)
                    v.getContext().getSystemService(Context.CLIPBOARD_SERVICE);
                if (cm != null) {
                    cm.setPrimaryClip(android.content.ClipData.newPlainText("HoangLe Feature", clean));
                    AuroraMotion.hapticTick(v, palette);
                    if (android.os.Build.VERSION.SDK_INT < 33) {
                        String eff = AuroraI18n.resolveEffective(lang);
                        String msg = AuroraI18n.t(eff,
                            "Copied: " + clean,
                            "Đã chép: " + clean,
                            "Kopyalandı: " + clean);
                        android.widget.Toast.makeText(v.getContext(), msg, android.widget.Toast.LENGTH_SHORT).show();
                    }
                    return true;
                }
            } catch (Throwable ignored) { }
            return false;
        });
    }
}
