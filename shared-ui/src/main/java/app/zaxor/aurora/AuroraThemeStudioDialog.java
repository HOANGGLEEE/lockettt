package app.zaxor.aurora;

import android.app.Activity;
import android.app.Dialog;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Build;
import android.text.InputFilter;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.util.Locale;

/**
 * Full-screen interactive Aurora X0R Appearance, Dynamic Theme & Adaptive Visual Performance Studio.
 *
 * <p>Every single control genuinely updates the live interactive preview card at the top of the
 * Studio and persists to {@link AuroraConfig} so every host app hub updates immediately on apply.
 */
public final class AuroraThemeStudioDialog {
    private AuroraThemeStudioDialog() { }

    public static Dialog show(Activity activity, AuroraTokens.BrandSpec brand, boolean vi, Runnable onApplied) {
        if (activity == null || activity.isFinishing() || activity.isDestroyed()) return null;
        final String lang = AuroraI18n.resolveForAurora(vi);
        AuroraConfig draft = AuroraConfig.load(activity);
        AuroraTokens.AuroraPalette initialPalette = AuroraTokens.resolve(activity, draft, brand);
        Dialog dialog = AuroraComponents.createFullscreenDialog(activity, initialPalette, draft);

        FrameLayout host = new FrameLayout(activity);
        dialog.setContentView(host);

        final int[] savedScrollY = { 0 };
        final int[] targetSlot = { 0 }; // Hoisted across re-renders: 0=accent, 1=secondary, 2=bg, 3=surface
        final FrameLayout[] previewHostRef = new FrameLayout[1];
        final Runnable updatePreviewOnly = () -> {
            FrameLayout ph = previewHostRef[0];
            if (ph == null) return;
            AuroraTokens.AuroraPalette liveP = AuroraTokens.resolve(activity, draft, brand);
            ph.removeAllViews();
            ph.addView(buildLivePreview(activity, draft, liveP, brand, lang));
        };
        final Runnable[] render = new Runnable[1];
        render[0] = () -> {
            AuroraTokens.AuroraPalette p = AuroraTokens.resolve(activity, draft, brand);
            Window w = dialog.getWindow();
            if (w != null) {
                AuroraMotion.applyWindowChrome(w, p, draft);
                if (AuroraComponents.isHostSecure(activity)) {
                    w.addFlags(android.view.WindowManager.LayoutParams.FLAG_SECURE);
                }
            }
            host.setBackground(AuroraGraphics.makeCanvasBackground(p));

            View prevScroll = host.findViewWithTag("studio-scroll");
            if (prevScroll instanceof ScrollView) {
                savedScrollY[0] = prevScroll.getScrollY();
            }
            host.removeAllViews();

            LinearLayout root = new LinearLayout(activity);
            root.setOrientation(LinearLayout.VERTICAL);
            AuroraMotion.applySafeSystemBarInsets(root, 16, 10, 10, 720);
            int padH = AuroraMotion.dp(activity, 4);

            // --- Top Navigation Bar ---
            LinearLayout topBar = new LinearLayout(activity);
            topBar.setOrientation(LinearLayout.HORIZONTAL);
            topBar.setGravity(Gravity.CENTER_VERTICAL);
            topBar.setPadding(padH, AuroraMotion.dp(activity, 4), padH, AuroraMotion.dp(activity, 10));

            AuroraGraphics.IconMedallionView logo = new AuroraGraphics.IconMedallionView(
                activity, AuroraGraphics.Icon.PALETTE, p.accent, p);
            int logoSz = AuroraMotion.dp(activity, 36);
            LinearLayout.LayoutParams logoLp = new LinearLayout.LayoutParams(logoSz, logoSz);
            logoLp.rightMargin = AuroraMotion.dp(activity, 10);
            topBar.addView(logo, logoLp);

            LinearLayout titleCol = new LinearLayout(activity);
            titleCol.setOrientation(LinearLayout.VERTICAL);
            TextView title = new TextView(activity);
            title.setText(AuroraI18n.t(lang, "Aurora X0R Theme Studio", "Aurora X0R Studio", "Aurora X0R Tema Stüdyosu"));
            title.setTextSize(TypedValue.COMPLEX_UNIT_SP, 18f);
            title.setTypeface(Typeface.DEFAULT_BOLD);
            title.setTextColor(p.textPrimary);
            titleCol.addView(title);

            float hz = AuroraMotion.detectRefreshRate(activity);
            TextView sub = new TextView(activity);
            sub.setText(AuroraConfig.themePresetName(draft.themePreset, lang)
                + " • " + AuroraConfig.perfModeLabel(draft.perfMode, lang)
                + String.format(Locale.US, " • %.0fHz", hz));
            sub.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f);
            sub.setTextColor(p.textSecondary);
            titleCol.addView(sub);
            topBar.addView(titleCol, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

            FrameLayout closeBtn = AuroraComponents.makeIconButton(
                activity, p, AuroraGraphics.Icon.CLOSE, p.textPrimary,
                AuroraI18n.t(lang, "Close", "Đóng", "Kapat"), v -> dialog.dismiss());
            topBar.addView(closeBtn);
            root.addView(topBar);

            // --- Pinned Live Interactive Preview (updated in-place during slider drags!) ---
            FrameLayout previewHost = new FrameLayout(activity);
            previewHost.setPadding(padH, 0, padH, AuroraMotion.dp(activity, 10));
            previewHost.addView(buildLivePreview(activity, draft, p, brand, lang));
            previewHostRef[0] = previewHost;
            root.addView(previewHost);

            // --- Scrollable Studio Controls ---
            ScrollView scroll = new ScrollView(activity);
            scroll.setTag("studio-scroll");
            scroll.setOverScrollMode(View.OVER_SCROLL_IF_CONTENT_SCROLLS);
            LinearLayout content = new LinearLayout(activity);
            content.setOrientation(LinearLayout.VERTICAL);
            content.setPadding(padH, AuroraMotion.dp(activity, 4), padH, AuroraMotion.dp(activity, 24));

            // 1. Adaptive Visual Performance Engine (§8)
            content.addView(AuroraComponents.makeSectionHeading(activity, p,
                AuroraI18n.t(lang, "1. Adaptive Visual Performance Mode",
                    "1. Chế độ hiệu năng đồ họa thích ứng",
                    "1. Uyarlanabilir Görsel Performans Modu")));
            content.addView(buildPerfModeSelector(activity, draft, p, lang, () -> render[0].run()));

            // 2. Futuristic Theme Presets (§5)
            content.addView(AuroraComponents.makeSectionHeading(activity, p,
                AuroraI18n.t(lang,
                    "2. Futuristic Theme Gallery (" + AuroraConfig.THEME_COUNT + " Presets)",
                    "2. Bộ giao diện tương lai (" + AuroraConfig.THEME_COUNT + " chủ đề)",
                    "2. Fütüristik Tema Galerisi (" + AuroraConfig.THEME_COUNT + " Tema)")));
            content.addView(buildThemeGallery(activity, draft, p, brand, lang, () -> render[0].run()));

            // 3. Surface Mode + Material You
            content.addView(AuroraComponents.makeSectionHeading(activity, p,
                AuroraI18n.t(lang, "3. Surface Mode & Material You",
                    "3. Nền bề mặt & Material You",
                    "3. Yüzey Modu ve Material You")));
            content.addView(buildSurfaceAndMaterialYouCard(activity, draft, p, lang, () -> render[0].run()));

            // 4. Custom Accent / Gradient / Background / Surface Swatches + Hex
            content.addView(AuroraComponents.makeSectionHeading(activity, p,
                AuroraI18n.t(lang, "4. Custom Colors (Accent, Gradient, Surface)",
                    "4. Bảng màu tùy biến (Màu nhấn, Gradient, Nền)",
                    "4. Özel Renkler (Vurgu, Gradyan, Yüzey)")));
            content.addView(buildCustomColorCard(activity, draft, p, lang, targetSlot, () -> render[0].run()));

            // 5. Independent Visual Effects Sliders (§5)
            content.addView(AuroraComponents.makeSectionHeading(activity, p,
                AuroraI18n.t(lang, "5. Glass, Blur, Glow, Shadow & Radius Controls",
                    "5. Tinh chỉnh hiệu ứng Kính, Mờ, Phát sáng & Bo góc",
                    "5. Cam, Bulanıklık, Parıltı, Gölge ve Köşe")));
            content.addView(buildEffectsSlidersCard(activity, draft, p, lang, updatePreviewOnly, () -> render[0].run()));

            // 6. Density & Icon Style
            content.addView(AuroraComponents.makeSectionHeading(activity, p,
                AuroraI18n.t(lang, "6. Interface Density & Icon Style",
                    "6. Mật độ hiển thị & Kiểu biểu tượng",
                    "6. Arayüz Yoğunluğu ve Simge Stili")));
            content.addView(buildLayoutAndIconsCard(activity, draft, p, lang, () -> render[0].run()));

            // 7. Motion Physics, Ambient Aurora, Haptics & High Refresh Rate (§6, §7)
            content.addView(AuroraComponents.makeSectionHeading(activity, p,
                AuroraI18n.t(lang, "7. Spring Motion, Ambient Effects & Refresh Rate",
                    "7. Động cơ chuyển động, Haptics & Tần số quét cao",
                    "7. Yay Animasyonu, Ortam Efektleri ve Yenileme Hızı")));
            content.addView(buildMotionAndDisplayCard(activity, draft, p, lang, () -> render[0].run()));

            // 8. Export / Import / Reset Appearance (kept strictly in-memory on draft until Apply!)
            content.addView(AuroraComponents.makeSectionHeading(activity, p,
                AuroraI18n.t(lang, "8. Backup, Restore & Reset Appearance",
                    "8. Sao lưu & Khôi phục giao diện",
                    "8. Görünümü Yedekle, Geri Yükle ve Sıfırla")));
            content.addView(buildBackupResetCard(activity, draft, p, lang, () -> render[0].run()));

            scroll.addView(content);
            root.addView(scroll, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

            // --- Bottom Apply Action Bar ---
            LinearLayout footer = new LinearLayout(activity);
            footer.setOrientation(LinearLayout.HORIZONTAL);
            footer.setPadding(padH, AuroraMotion.dp(activity, 10), padH, AuroraMotion.dp(activity, 14));
            footer.setBackgroundColor(p.dockBg);

            TextView applyBtn = AuroraComponents.makeButton(activity, p,
                AuroraI18n.t(lang, "Apply Aurora Theme", "Áp dụng giao diện ngay", "Aurora Temasını Uygula"), 0, v -> {
                    draft.save(activity);
                    dialog.dismiss();
                    if (onApplied != null) onApplied.run();
                });
            footer.addView(applyBtn, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
            root.addView(footer);

            host.addView(root, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

            if (savedScrollY[0] > 0) {
                scroll.post(() -> scroll.scrollTo(0, savedScrollY[0]));
            }
        };

        render[0].run();
        dialog.show();
        Window w = dialog.getWindow();
        if (w != null) {
            w.setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT);
        }
        return dialog;
    }

    private static View buildLivePreview(Activity activity, AuroraConfig cfg, AuroraTokens.AuroraPalette p,
            AuroraTokens.BrandSpec brand, String lang) {
        AuroraGraphics.AuroraHeroContainer hero = new AuroraGraphics.AuroraHeroContainer(activity, p);
        LinearLayout inner = new LinearLayout(activity);
        inner.setOrientation(LinearLayout.VERTICAL);
        int pad = AuroraMotion.dp(activity, 14);
        inner.setPadding(pad, pad, pad, pad);

        LinearLayout top = new LinearLayout(activity);
        top.setOrientation(LinearLayout.HORIZONTAL);
        top.setGravity(Gravity.CENTER_VERTICAL);

        AuroraGraphics.IconMedallionView med = new AuroraGraphics.IconMedallionView(
            activity, AuroraGraphics.Icon.SPARKLE, p.accent, p);
        int mSz = AuroraMotion.dp(activity, 34);
        LinearLayout.LayoutParams mlp = new LinearLayout.LayoutParams(mSz, mSz);
        mlp.rightMargin = AuroraMotion.dp(activity, 10);
        top.addView(med, mlp);

        LinearLayout col = new LinearLayout(activity);
        col.setOrientation(LinearLayout.VERTICAL);
        TextView hdr = new TextView(activity);
        hdr.setText(brand.appName + AuroraI18n.t(lang, " • Live Preview", " • Xem trước trực tiếp", " • Canlı Önizleme"));
        hdr.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14.5f);
        hdr.setTypeface(Typeface.DEFAULT_BOLD);
        hdr.setTextColor(p.heroTextPrimary);
        col.addView(hdr);

        double ratio = AuroraTokens.contrastRatio(p.textPrimary, p.cardBase);
        TextView meta = new TextView(activity);
        meta.setText(String.format(Locale.US, "WCAG %.1f:1 %s • R%ddp • Blur %ddp • Shadow %d%%",
            ratio, ratio >= 7.0 ? "AAA" : "AA", p.cornerRadiusDp, p.blurDp, p.shadowPct));
        meta.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f);
        meta.setTextColor(p.heroTextSecondary);
        col.addView(meta);
        top.addView(col, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        AuroraComponents.AuroraSwitch demoSw = new AuroraComponents.AuroraSwitch(activity, p, true);
        top.addView(demoSw);
        inner.addView(top);

        // Mini glass sub-card inside live hero preview.
        LinearLayout miniCard = new LinearLayout(activity);
        miniCard.setOrientation(LinearLayout.HORIZONTAL);
        miniCard.setGravity(Gravity.CENTER_VERTICAL);
        miniCard.setPadding(AuroraMotion.dp(activity, 12), AuroraMotion.dp(activity, 8),
            AuroraMotion.dp(activity, 12), AuroraMotion.dp(activity, 8));
        miniCard.setBackground(AuroraGraphics.makeGlassCard(activity, p, false, false, 0));
        LinearLayout.LayoutParams mclp = new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        mclp.topMargin = AuroraMotion.dp(activity, 10);

        TextView chipOn = AuroraComponents.makeChip(activity, p,
            AuroraI18n.t(lang, "Active", "Đang bật", "Etkin"), true, p.accent, null);
        TextView chipOff = AuroraComponents.makeChip(activity, p,
            hero.isAgslActive() ? "AGSL GPU" : (p.blurDp > 0 ? ("Blur " + p.blurDp + "dp") : AuroraI18n.t(lang, "Clean", "Sạch", "Temiz")),
            false, 0, null);
        LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        clp.rightMargin = AuroraMotion.dp(activity, 8);
        miniCard.addView(chipOn, clp);
        miniCard.addView(chipOff);

        View sp = new View(activity);
        miniCard.addView(sp, new LinearLayout.LayoutParams(0, 1, 1f));
        TextView accentTag = new TextView(activity);
        accentTag.setText(AuroraConfig.formatHexRgb(p.accent));
        accentTag.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f);
        accentTag.setTypeface(Typeface.MONOSPACE);
        accentTag.setTextColor(p.accentInk);
        miniCard.addView(accentTag);

        inner.addView(miniCard, mclp);
        hero.addView(inner);
        return hero;
    }

    private static View buildPerfModeSelector(Activity activity, AuroraConfig cfg,
            AuroraTokens.AuroraPalette p, String lang, Runnable onChange) {
        LinearLayout card = new LinearLayout(activity);
        card.setOrientation(LinearLayout.VERTICAL);
        int pad = AuroraMotion.dp(activity, 12);
        card.setPadding(pad, pad, pad, pad);
        card.setBackground(AuroraGraphics.makeGlassCard(activity, p, false, false, 0));

        HorizontalScrollView hsv = new HorizontalScrollView(activity);
        hsv.setHorizontalScrollBarEnabled(false);
        hsv.setHorizontalFadingEdgeEnabled(true);
        hsv.setFadingEdgeLength(AuroraMotion.dp(activity, 20));
        LinearLayout row = new LinearLayout(activity);
        row.setOrientation(LinearLayout.HORIZONTAL);
        int[] modes = {
            AuroraConfig.PERF_ULTRA, AuroraConfig.PERF_BALANCED,
            AuroraConfig.PERF_PERFORMANCE, AuroraConfig.PERF_MINIMAL, AuroraConfig.PERF_CUSTOM
        };
        for (int m : modes) {
            TextView chip = AuroraComponents.makeChip(activity, p,
                AuroraConfig.perfModeLabel(m, lang), cfg.perfMode == m, p.accent, v -> {
                    cfg.perfMode = m;
                    onChange.run();
                });
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            lp.rightMargin = AuroraMotion.dp(activity, 8);
            row.addView(chip, lp);
        }
        hsv.addView(row);
        card.addView(hsv);

        String desc;
        switch (cfg.perfMode) {
            case AuroraConfig.PERF_ULTRA:
                desc = AuroraI18n.t(lang,
                    "Maximum fidelity: AGSL shader (API 33+), GPU blur, glow, expressive springs.",
                    "Đồ họa tối đa: AGSL Shader (Android 13+), kính mờ GPU, phát sáng, lò xo biểu cảm.",
                    "Maksimum kalite: AGSL shader (API 33+), GPU bulanıklık, parıltı, canlı yaylar.");
                break;
            case AuroraConfig.PERF_PERFORMANCE:
                desc = AuroraI18n.t(lang,
                    "Low overhead: disables blur/ambient loops, crisp 150% fast transitions.",
                    "Tối ưu tốc độ khung hình: giảm hiệu ứng nặng, chuyển cảnh siêu nhanh 150%.",
                    "Düşük yük: bulanıklık/ortam döngülerini kapatır, %150 hızlı geçişler.");
                break;
            case AuroraConfig.PERF_MINIMAL:
                desc = AuroraI18n.t(lang,
                    "Clean & distraction-free: zero decorative glow, blur, or ambient motion.",
                    "Tối giản sạch sẽ: tắt toàn bộ hiệu ứng trang trí & chuyển động nền.",
                    "Temiz ve sade: dekoratif parıltı, bulanıklık veya ortam hareketi yok.");
                break;
            case AuroraConfig.PERF_CUSTOM:
                desc = AuroraI18n.t(lang,
                    "Full independent control over every visual & motion slider below.",
                    "Toàn quyền tự tinh chỉnh từng thanh trượt hiệu ứng bên dưới.",
                    "Aşağıdaki tüm görsel ve hareket kaydırıcıları üzerinde tam kontrol.");
                break;
            default:
                desc = AuroraI18n.t(lang,
                    "Premium glass surfaces and fluid springs with balanced GPU usage.",
                    "Cân bằng cao cấp: kính mờ mượt mà, hiệu ứng nhẹ nhàng, tiết kiệm pin.",
                    "Dengeli GPU kullanımıyla akıcı yaylar ve şık cam yüzeyler.");
                break;
        }
        TextView note = new TextView(activity);
        note.setText(desc);
        note.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f);
        note.setTextColor(p.textSecondary);
        note.setPadding(AuroraMotion.dp(activity, 2), AuroraMotion.dp(activity, 8), 0, 0);
        card.addView(note);
        return card;
    }

    private static View buildThemeGallery(Activity activity, AuroraConfig cfg,
            AuroraTokens.AuroraPalette p, AuroraTokens.BrandSpec brand, String lang, Runnable onChange) {
        LinearLayout grid = new LinearLayout(activity);
        grid.setOrientation(LinearLayout.VERTICAL);
        int gap = AuroraMotion.dp(activity, 8);
        for (int i = 0; i < AuroraConfig.THEME_COUNT; i += 2) {
            LinearLayout row = new LinearLayout(activity);
            row.setOrientation(LinearLayout.HORIZONTAL);
            LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            rlp.bottomMargin = gap;

            for (int col = 0; col < 2; col++) {
                int idx = i + col;
                if (idx >= AuroraConfig.THEME_COUNT) break;
                AuroraConfig probe = new AuroraConfig();
                probe.themePreset = idx;
                probe.surfaceMode = AuroraConfig.SURFACE_AUTO;
                AuroraTokens.AuroraPalette previewP = AuroraTokens.resolve(activity, probe, brand);
                boolean selected = cfg.themePreset == idx;

                LinearLayout tile = new LinearLayout(activity);
                tile.setOrientation(LinearLayout.VERTICAL);
                tile.setPadding(AuroraMotion.dp(activity, 12), AuroraMotion.dp(activity, 10),
                    AuroraMotion.dp(activity, 12), AuroraMotion.dp(activity, 10));
                GradientDrawable bg = new GradientDrawable(
                    GradientDrawable.Orientation.TL_BR,
                    new int[] { previewP.bgTop, previewP.cardBase });
                bg.setCornerRadius(AuroraMotion.dp(activity, 16));
                bg.setStroke(AuroraMotion.dp(activity, selected ? 2f : 1f),
                    selected ? p.accent : previewP.cardBorder);
                tile.setBackground(bg);

                // 3 color swatch dots showing preset's actual palette.
                LinearLayout dots = new LinearLayout(activity);
                dots.setOrientation(LinearLayout.HORIZONTAL);
                dots.setGravity(Gravity.CENTER_VERTICAL);
                int[] sw = { previewP.accent, previewP.accentSecondary, previewP.accentTertiary };
                for (int c : sw) {
                    View dot = new View(activity);
                    GradientDrawable d = new GradientDrawable();
                    d.setShape(GradientDrawable.OVAL);
                    d.setColor(c);
                    dot.setBackground(d);
                    int ds = AuroraMotion.dp(activity, 12);
                    LinearLayout.LayoutParams dlp = new LinearLayout.LayoutParams(ds, ds);
                    dlp.rightMargin = AuroraMotion.dp(activity, 5);
                    dots.addView(dot, dlp);
                }
                if (selected) {
                    View sp = new View(activity);
                    dots.addView(sp, new LinearLayout.LayoutParams(0, 1, 1f));
                    TextView tick = new TextView(activity);
                    tick.setText("✓");
                    tick.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f);
                    tick.setTypeface(Typeface.DEFAULT_BOLD);
                    tick.setTextColor(previewP.accentInk);
                    dots.addView(tick);
                }
                tile.addView(dots);

                TextView name = new TextView(activity);
                name.setText(AuroraConfig.themePresetName(idx, lang));
                name.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f);
                name.setTypeface(Typeface.DEFAULT_BOLD);
                name.setTextColor(previewP.textPrimary);
                name.setSingleLine(true);
                name.setPadding(0, AuroraMotion.dp(activity, 8), 0, 0);
                tile.addView(name);

                AuroraMotion.attachSpringPress(tile, p);
                final int presetIdx = idx;
                tile.setOnClickListener(v -> {
                    AuroraMotion.hapticTick(v, p);
                    cfg.themePreset = presetIdx;
                    cfg.surfaceMode = AuroraConfig.SURFACE_AUTO;
                    cfg.materialYou = false;
                    cfg.customAccent = 0;
                    cfg.customSecondary = 0;
                    cfg.customBg = 0;
                    cfg.customSurface = 0;
                    onChange.run();
                });

                LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
                if (col == 0) tlp.rightMargin = gap;
                row.addView(tile, tlp);
            }
            grid.addView(row, rlp);
        }
        return grid;
    }

    private static View buildSurfaceAndMaterialYouCard(Activity activity, AuroraConfig cfg,
            AuroraTokens.AuroraPalette p, String lang, Runnable onChange) {
        LinearLayout card = new LinearLayout(activity);
        card.setOrientation(LinearLayout.VERTICAL);
        int pad = AuroraMotion.dp(activity, 14);
        card.setPadding(pad, pad, pad, pad);
        card.setBackground(AuroraGraphics.makeGlassCard(activity, p, false, false, 0));

        LinearLayout chipRow = new LinearLayout(activity);
        chipRow.setOrientation(LinearLayout.HORIZONTAL);
        String[] labels = new String[] {
            AuroraI18n.t(lang, "Auto", "Tự động", "Oto"),
            AuroraI18n.t(lang, "Dark", "Tối", "Koyu"),
            AuroraI18n.t(lang, "Light", "Sáng", "Açık"),
            "AMOLED"
        };
        for (int i = 0; i < 4; i++) {
            final int mode = i;
            TextView ch = AuroraComponents.makeChip(activity, p, labels[i], cfg.surfaceMode == mode, p.accent, v -> {
                cfg.surfaceMode = mode;
                onChange.run();
            });
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
            if (i < 3) lp.rightMargin = AuroraMotion.dp(activity, 6);
            chipRow.addView(ch, lp);
        }
        card.addView(chipRow);

        if (Build.VERSION.SDK_INT >= 31) {
            card.addView(makeSwitchRow(activity, p,
                AuroraI18n.t(lang, "Material You Dynamic Colors (API 31+)",
                    "Màu động Material You (Android 12+)",
                    "Material You Dinamik Renkler (Android 12+)"),
                AuroraI18n.t(lang, "Sync accents automatically with system wallpaper",
                    "Tự lấy màu nhấn từ hình nền hệ thống",
                    "Vurgu renklerini sistem duvar kağıdıyla otomatik eşitle"),
                cfg.materialYou, checked -> {
                    cfg.materialYou = checked;
                    if (checked) cfg.customAccent = 0;
                    onChange.run();
                }));
        }
        return card;
    }

    private static View buildCustomColorCard(Activity activity, AuroraConfig cfg,
            AuroraTokens.AuroraPalette p, String lang, int[] targetSlot, Runnable onChange) {
        LinearLayout card = new LinearLayout(activity);
        card.setOrientation(LinearLayout.VERTICAL);
        int pad = AuroraMotion.dp(activity, 14);
        card.setPadding(pad, pad, pad, pad);
        card.setBackground(AuroraGraphics.makeGlassCard(activity, p, false, false, 0));

        LinearLayout tabs = new LinearLayout(activity);
        tabs.setOrientation(LinearLayout.HORIZONTAL);
        String[] tabNames = new String[] {
            AuroraI18n.t(lang, "Accent", "Màu nhấn", "Vurgu"),
            AuroraI18n.t(lang, "Gradient 2", "Gradient 2", "Gradyan 2"),
            AuroraI18n.t(lang, "Canvas", "Nền", "Arka Plan"),
            AuroraI18n.t(lang, "Card", "Thẻ", "Kart")
        };
        TextView[] tabViews = new TextView[4];

        HorizontalScrollView swatchScroll = new HorizontalScrollView(activity);
        swatchScroll.setHorizontalScrollBarEnabled(false);
        LinearLayout swatchRow = new LinearLayout(activity);
        swatchRow.setOrientation(LinearLayout.HORIZONTAL);
        swatchRow.setPadding(0, AuroraMotion.dp(activity, 10), 0, AuroraMotion.dp(activity, 10));

        Runnable rebuildSwatches = () -> {
            swatchRow.removeAllViews();
            int curColor = getColorSlot(cfg, targetSlot[0]);
            // First chip: Reset this slot to default
            TextView autoChip = AuroraComponents.makeChip(activity, p,
                AuroraI18n.t(lang, "Default", "Mặc định", "Varsayılan"), curColor == 0, p.accent, v -> {
                    setColorSlot(cfg, targetSlot[0], 0);
                    onChange.run();
                });
            LinearLayout.LayoutParams alp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            alp.rightMargin = AuroraMotion.dp(activity, 8);
            swatchRow.addView(autoChip, alp);

            for (int col : AuroraTokens.CURATED_SWATCHES) {
                View sw = new View(activity);
                GradientDrawable gd = new GradientDrawable();
                gd.setShape(GradientDrawable.OVAL);
                gd.setColor(col);
                boolean picked = (curColor & 0xFFFFFF) == (col & 0xFFFFFF) && curColor != 0;
                gd.setStroke(AuroraMotion.dp(activity, picked ? 3f : 1f),
                    picked ? 0xFFFFFFFF : AuroraTokens.withAlpha(0xFFFFFFFF, 70));
                sw.setBackground(gd);
                int sz = AuroraMotion.dp(activity, 36);
                LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(sz, sz);
                slp.rightMargin = AuroraMotion.dp(activity, 8);
                AuroraMotion.attachSpringPress(sw, p);
                sw.setOnClickListener(v -> {
                    AuroraMotion.hapticTick(v, p);
                    setColorSlot(cfg, targetSlot[0], col);
                    onChange.run();
                });
                swatchRow.addView(sw, slp);
            }
        };

        for (int i = 0; i < 4; i++) {
            final int slot = i;
            tabViews[i] = AuroraComponents.makeChip(activity, p, tabNames[i], slot == targetSlot[0], p.accent, v -> {
                targetSlot[0] = slot;
                for (int k = 0; k < 4; k++) {
                    boolean sel = (k == slot);
                    tabViews[k].setBackground(AuroraGraphics.makePill(activity, p, sel, true, p.accent));
                    tabViews[k].setTextColor(sel ? p.onAccent : p.textSecondary);
                }
                rebuildSwatches.run();
            });
            LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
            if (i < 3) tlp.rightMargin = AuroraMotion.dp(activity, 6);
            tabs.addView(tabViews[i], tlp);
        }
        card.addView(tabs);
        rebuildSwatches.run();
        swatchScroll.addView(swatchRow);
        card.addView(swatchScroll);

        // Hex input row
        LinearLayout hexRow = new LinearLayout(activity);
        hexRow.setOrientation(LinearLayout.HORIZONTAL);
        hexRow.setGravity(Gravity.CENTER_VERTICAL);
        EditText hexInput = new EditText(activity);
        hexInput.setHint("#RRGGBB (vd: #00F0FF)");
        hexInput.setHintTextColor(p.textMuted);
        hexInput.setTextColor(p.textPrimary);
        hexInput.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13.5f);
        hexInput.setSingleLine(true);
        hexInput.setFilters(new InputFilter[] { new InputFilter.LengthFilter(16) });
        hexInput.setBackground(AuroraGraphics.makePill(activity, p, false, false, 0));
        hexInput.setPadding(AuroraMotion.dp(activity, 12), AuroraMotion.dp(activity, 8),
            AuroraMotion.dp(activity, 12), AuroraMotion.dp(activity, 8));
        LinearLayout.LayoutParams hlp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        hlp.rightMargin = AuroraMotion.dp(activity, 8);
        hexRow.addView(hexInput, hlp);

        TextView setBtn = AuroraComponents.makeButton(activity, p,
            AuroraI18n.t(lang, "Set Hex", "Đặt màu", "Uygula"), 1, v -> {
            int parsed = AuroraConfig.parseHexColorOrZero(hexInput.getText().toString());
            if (parsed == 0) {
                Toast.makeText(activity,
                    AuroraI18n.t(lang, "Invalid hex (#RRGGBB)", "Mã màu không hợp lệ (cần #RRGGBB)", "Geçersiz hex kodu (#RRGGBB)"),
                    Toast.LENGTH_SHORT).show();
                return;
            }
            setColorSlot(cfg, targetSlot[0], parsed);
            onChange.run();
        });
        hexRow.addView(setBtn);
        card.addView(hexRow);
        return card;
    }

    private static View buildEffectsSlidersCard(Activity activity, AuroraConfig cfg,
            AuroraTokens.AuroraPalette p, String lang, Runnable onLivePreview, Runnable onReleaseCommit) {
        LinearLayout card = new LinearLayout(activity);
        card.setOrientation(LinearLayout.VERTICAL);
        int pad = AuroraMotion.dp(activity, 14);
        card.setPadding(pad, pad, pad, pad);
        card.setBackground(AuroraGraphics.makeGlassCard(activity, p, false, false, 0));

        card.addView(makeSliderRow(activity, p,
            AuroraI18n.t(lang, "Surface Transparency", "Độ trong suốt nền thẻ", "Yüzey Şeffaflığı"),
            0, 40, 2, cfg.effectiveTransparencyPct(), "%", val -> {
                cfg.snapshotEffectiveToCustom();
                cfg.transparencyPct = val;
                onLivePreview.run();
            }, onReleaseCommit));
        card.addView(makeSliderRow(activity, p,
            AuroraI18n.t(lang, "Glass & Specular Intensity", "Cường độ kính mờ & viền sáng", "Cam ve Parlaklık Yoğunluğu"),
            0, 100, 5, cfg.effectiveGlassPct(), "%", val -> {
                cfg.snapshotEffectiveToCustom();
                cfg.glassPct = val;
                onLivePreview.run();
            }, onReleaseCommit));
        card.addView(makeSliderRow(activity, p,
            AuroraI18n.t(lang, "Blur Intensity", "Bán kính làm mờ GPU (Blur)", "GPU Bulanıklık Yoğunluğu"),
            0, 24, 2, cfg.effectiveBlurDp(), "dp", val -> {
                cfg.snapshotEffectiveToCustom();
                cfg.blurDp = val;
                onLivePreview.run();
            }, onReleaseCommit));
        card.addView(makeSliderRow(activity, p,
            AuroraI18n.t(lang, "Glow Intensity", "Hào quang phát sáng (Glow)", "Parıltı Yoğunluğu"),
            0, 100, 5, cfg.effectiveGlowPct(), "%", val -> {
                cfg.snapshotEffectiveToCustom();
                cfg.glowPct = val;
                onLivePreview.run();
            }, onReleaseCommit));
        card.addView(makeSliderRow(activity, p,
            AuroraI18n.t(lang, "Shadow Depth", "Độ sâu đổ bóng (Shadow)", "Gölge Derinliği"),
            0, 100, 5, cfg.effectiveShadowPct(), "%", val -> {
                cfg.snapshotEffectiveToCustom();
                cfg.shadowPct = val;
                onLivePreview.run();
            }, onReleaseCommit));
        card.addView(makeSliderRow(activity, p,
            AuroraI18n.t(lang, "Corner Radius", "Độ bo góc thẻ (Corner Radius)", "Köşe Yuvarlaklığı"),
            8, 28, 2, cfg.cornerRadiusDp, "dp", val -> {
                cfg.cornerRadiusDp = val;
                onLivePreview.run();
            }, onReleaseCommit));
        return card;
    }

    private static View buildLayoutAndIconsCard(Activity activity, AuroraConfig cfg,
            AuroraTokens.AuroraPalette p, String lang, Runnable onChange) {
        LinearLayout card = new LinearLayout(activity);
        card.setOrientation(LinearLayout.VERTICAL);
        int pad = AuroraMotion.dp(activity, 14);
        card.setPadding(pad, pad, pad, pad);
        card.setBackground(AuroraGraphics.makeGlassCard(activity, p, false, false, 0));

        TextView dLbl = new TextView(activity);
        dLbl.setText(AuroraI18n.t(lang, "Interface Density", "Mật độ giao diện", "Arayüz Yoğunluğu"));
        dLbl.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f);
        dLbl.setTypeface(Typeface.DEFAULT_BOLD);
        dLbl.setTextColor(p.textPrimary);
        dLbl.setPadding(0, 0, 0, AuroraMotion.dp(activity, 8));
        card.addView(dLbl);

        LinearLayout dRow = new LinearLayout(activity);
        dRow.setOrientation(LinearLayout.HORIZONTAL);
        String[] dLabels = new String[] {
            AuroraI18n.t(lang, "Compact", "Gọn", "Sıkı"),
            AuroraI18n.t(lang, "Comfortable", "Vừa vặn", "Rahat"),
            AuroraI18n.t(lang, "Spacious", "Thoáng", "Ferah")
        };
        for (int i = 0; i < 3; i++) {
            final int val = i;
            TextView ch = AuroraComponents.makeChip(activity, p, dLabels[i], cfg.density == val, p.accent, v -> {
                cfg.density = val;
                onChange.run();
            });
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
            if (i < 2) lp.rightMargin = AuroraMotion.dp(activity, 6);
            dRow.addView(ch, lp);
        }
        card.addView(dRow);

        TextView iLbl = new TextView(activity);
        iLbl.setText(AuroraI18n.t(lang, "Icon Medallion Style", "Phong cách biểu tượng", "Simge Madalyon Stili"));
        iLbl.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f);
        iLbl.setTypeface(Typeface.DEFAULT_BOLD);
        iLbl.setTextColor(p.textPrimary);
        iLbl.setPadding(0, AuroraMotion.dp(activity, 14), 0, AuroraMotion.dp(activity, 8));
        card.addView(iLbl);

        HorizontalScrollView hsv = new HorizontalScrollView(activity);
        hsv.setHorizontalScrollBarEnabled(false);
        hsv.setHorizontalFadingEdgeEnabled(true);
        hsv.setFadingEdgeLength(AuroraMotion.dp(activity, 20));
        LinearLayout iRow = new LinearLayout(activity);
        iRow.setOrientation(LinearLayout.HORIZONTAL);
        String[] iLabels = new String[] {
            AuroraI18n.t(lang, "Squircle Glow", "Squircle Phát sáng", "Parlayan Kare"),
            AuroraI18n.t(lang, "Circle Fill", "Tròn Đặc", "Dolu Daire"),
            AuroraI18n.t(lang, "Outline Minimal", "Viền Tối giản", "Sade Çerçeve"),
            AuroraI18n.t(lang, "Holographic", "Lăng kính Holo", "Holografik")
        };
        for (int i = 0; i < 4; i++) {
            final int val = i;
            TextView ch = AuroraComponents.makeChip(activity, p, iLabels[i], cfg.iconStyle == val, p.accent, v -> {
                cfg.iconStyle = val;
                onChange.run();
            });
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            lp.rightMargin = AuroraMotion.dp(activity, 6);
            iRow.addView(ch, lp);
        }
        hsv.addView(iRow);
        card.addView(hsv);
        return card;
    }

    private static View buildMotionAndDisplayCard(Activity activity, AuroraConfig cfg,
            AuroraTokens.AuroraPalette p, String lang, Runnable onChange) {
        LinearLayout card = new LinearLayout(activity);
        card.setOrientation(LinearLayout.VERTICAL);
        int pad = AuroraMotion.dp(activity, 14);
        card.setPadding(pad, pad, pad, pad);
        card.setBackground(AuroraGraphics.makeGlassCard(activity, p, false, false, 0));

        TextView sLbl = new TextView(activity);
        sLbl.setText(AuroraI18n.t(lang, "Spring Motion Speed", "Tốc độ chuyển động lò xo", "Yay Animasyon Hızı"));
        sLbl.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f);
        sLbl.setTypeface(Typeface.DEFAULT_BOLD);
        sLbl.setTextColor(p.textPrimary);
        sLbl.setPadding(0, 0, 0, AuroraMotion.dp(activity, 8));
        card.addView(sLbl);

        LinearLayout sRow = new LinearLayout(activity);
        sRow.setOrientation(LinearLayout.HORIZONTAL);
        int[] speeds = { 0, 50, 100, 150 };
        String[] sNames = new String[] {
            AuroraI18n.t(lang, "Off", "Tắt", "Kapalı"),
            AuroraI18n.t(lang, "0.5x", "Chậm", "0.5x"),
            AuroraI18n.t(lang, "1.0x", "Chuẩn", "1.0x"),
            AuroraI18n.t(lang, "1.5x", "Siêu nhanh", "1.5x")
        };
        int curSpeed = cfg.effectiveMotionSpeedPct();
        for (int i = 0; i < 4; i++) {
            final int sp = speeds[i];
            TextView ch = AuroraComponents.makeChip(activity, p, sNames[i], curSpeed == sp, p.accent, v -> {
                cfg.snapshotEffectiveToCustom();
                cfg.motionSpeedPct = sp;
                onChange.run();
            });
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
            if (i < 3) lp.rightMargin = AuroraMotion.dp(activity, 6);
            sRow.addView(ch, lp);
        }
        card.addView(sRow);

        TextView intLbl = new TextView(activity);
        intLbl.setText(AuroraI18n.t(lang, "Animation Intensity", "Cường độ chuyển động", "Animasyon Yoğunluğu"));
        intLbl.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f);
        intLbl.setTypeface(Typeface.DEFAULT_BOLD);
        intLbl.setTextColor(p.textPrimary);
        intLbl.setPadding(0, AuroraMotion.dp(activity, 12), 0, AuroraMotion.dp(activity, 8));
        card.addView(intLbl);

        LinearLayout intRow = new LinearLayout(activity);
        intRow.setOrientation(LinearLayout.HORIZONTAL);
        String[] intNames = new String[] {
            AuroraI18n.t(lang, "Off", "Tắt", "Kapalı"),
            AuroraI18n.t(lang, "Subtle", "Nhẹ nhàng", "Hafif"),
            AuroraI18n.t(lang, "Expressive", "Biểu cảm", "Canlı")
        };
        int curInt = cfg.effectiveMotionIntensity();
        for (int i = 0; i < 3; i++) {
            final int val = i;
            TextView ch = AuroraComponents.makeChip(activity, p, intNames[i], curInt == val, p.accent, v -> {
                cfg.snapshotEffectiveToCustom();
                cfg.motionIntensity = val;
                onChange.run();
            });
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
            if (i < 2) lp.rightMargin = AuroraMotion.dp(activity, 6);
            intRow.addView(ch, lp);
        }
        card.addView(intRow);

        card.addView(makeSwitchRow(activity, p,
            AuroraI18n.t(lang, "Ambient Animated Aurora", "Hiệu ứng cực quang chuyển động (Ambient)", "Hareketli Aurora Ortam Efekti"),
            AuroraI18n.t(lang, "Auto-pauses off-screen, zero background GPU use",
                "Tự dừng khi đóng màn hình, 0% hao pin nền",
                "Ekran dışındayken otomatik durur, arka planda sıfır GPU"),
            cfg.effectiveAmbientEnabled(), checked -> {
                cfg.snapshotEffectiveToCustom();
                cfg.ambientEffects = checked;
                onChange.run();
            }));
        card.addView(makeSwitchRow(activity, p,
            AuroraI18n.t(lang, "Contextual Haptic Feedback", "Phản hồi rung xúc giác (Haptics)", "Dokunsal Titreşim (Haptics)"),
            AuroraI18n.t(lang, "Subtle tactile ticks on toggles, chips & sliders",
                "Rung nhẹ tinh tế khi gạt công tắc & kéo thanh trượt",
                "Anahtar, çip ve kaydırıcılarda hafif dokunsal tepki"),
            cfg.haptics, checked -> {
                cfg.haptics = checked;
                onChange.run();
            }));
        float hz = AuroraMotion.detectRefreshRate(activity);
        card.addView(makeSwitchRow(activity, p,
            AuroraI18n.t(lang, "High Refresh Rate Priority (90–144Hz)", "Ưu tiên tần số quét cao (90–144Hz)", "Yüksek Yenileme Hızı (90–144Hz)"),
            String.format(Locale.US, AuroraI18n.t(lang,
                "Current display: %.0f Hz (native resolution safe)",
                "Màn hình hiện tại: %.0f Hz (không ép độ phân giải)",
                "Mevcut ekran: %.0f Hz (doğal çözünürlük korunur)"), hz),
            cfg.highRefreshRate, checked -> {
                cfg.highRefreshRate = checked;
                onChange.run();
            }));
        return card;
    }

    private static View buildBackupResetCard(Activity activity, AuroraConfig cfg,
            AuroraTokens.AuroraPalette p, String lang, Runnable onReload) {
        LinearLayout card = new LinearLayout(activity);
        card.setOrientation(LinearLayout.VERTICAL);
        int pad = AuroraMotion.dp(activity, 14);
        card.setPadding(pad, pad, pad, pad);
        card.setBackground(AuroraGraphics.makeGlassCard(activity, p, false, false, 0));

        LinearLayout row = new LinearLayout(activity);
        row.setOrientation(LinearLayout.HORIZONTAL);
        TextView exp = AuroraComponents.makeButton(activity, p,
            AuroraI18n.t(lang, "Copy JSON", "Chép JSON", "JSON Kopyala"), 1, v -> {
            try {
                String json = cfg.toJson();
                ClipboardManager cm = (ClipboardManager) activity.getSystemService(Context.CLIPBOARD_SERVICE);
                if (cm != null) {
                    cm.setPrimaryClip(ClipData.newPlainText("Aurora X0R Theme", json));
                    Toast.makeText(activity, AuroraI18n.t(lang,
                        "Aurora theme JSON copied!",
                        "Đã chép cấu hình Aurora JSON!",
                        "Aurora tema JSON kopyalandı!"), Toast.LENGTH_SHORT).show();
                }
            } catch (Throwable ignored) { }
        });
        TextView imp = AuroraComponents.makeButton(activity, p,
            AuroraI18n.t(lang, "Paste JSON", "Dán JSON", "JSON Yapıştır"), 1, v -> {
            CharSequence txt = null;
            try {
                ClipboardManager cm = (ClipboardManager) activity.getSystemService(Context.CLIPBOARD_SERVICE);
                ClipData clip = cm != null ? cm.getPrimaryClip() : null;
                if (clip != null && clip.getItemCount() > 0) {
                    ClipData.Item item = clip.getItemAt(0);
                    // Plain text strictly: never call coerceToText(activity) which opens arbitrary content:// URIs.
                    txt = item != null ? item.getText() : null;
                }
            } catch (Throwable ignored) { }
            AuroraConfig parsed = (txt != null && txt.length() <= AuroraConfig.MAX_IMPORT_CHARS)
                ? AuroraConfig.parseJsonOrNull(txt.toString()) : null;
            if (parsed != null) {
                copyFields(parsed, cfg);
                Toast.makeText(activity, AuroraI18n.t(lang,
                    "JSON loaded into preview! Tap Apply to save.",
                    "Đã nạp bản xem trước JSON! Nhấn Áp dụng để lưu.",
                    "JSON önizlemeye yüklendi! Kaydetmek için Uygula'ya dokunun."), Toast.LENGTH_SHORT).show();
                onReload.run();
            } else {
                Toast.makeText(activity, AuroraI18n.t(lang,
                    "No valid Aurora JSON in clipboard",
                    "Clipboard không chứa JSON Aurora hợp lệ",
                    "Panoda geçerli Aurora JSON bulunamadı"), Toast.LENGTH_SHORT).show();
            }
        });
        TextView rst = AuroraComponents.makeButton(activity, p,
            AuroraI18n.t(lang, "Reset", "Mặc định", "Sıfırla"), 2, v -> {
            copyFields(new AuroraConfig(), cfg);
            Toast.makeText(activity, AuroraI18n.t(lang,
                "Reset preview to default! Tap Apply to save.",
                "Đã đặt bản xem trước về mặc định! Nhấn Áp dụng để lưu.",
                "Önizleme varsayılana sıfırlandı! Kaydetmek için Uygula'ya dokunun."), Toast.LENGTH_SHORT).show();
            onReload.run();
        });
        LinearLayout.LayoutParams b1 = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        b1.rightMargin = AuroraMotion.dp(activity, 6);
        LinearLayout.LayoutParams b2 = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        b2.rightMargin = AuroraMotion.dp(activity, 6);
        LinearLayout.LayoutParams b3 = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        row.addView(exp, b1);
        row.addView(imp, b2);
        row.addView(rst, b3);
        card.addView(row);
        return card;
    }

    private interface BoolConsumer { void accept(boolean v); }
    private interface IntConsumer { void accept(int v); }

    private static View makeSwitchRow(Activity activity, AuroraTokens.AuroraPalette p,
            String title, String sub, boolean checked, BoolConsumer onToggle) {
        LinearLayout row = new LinearLayout(activity);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(0, AuroraMotion.dp(activity, 12), 0, AuroraMotion.dp(activity, 4));

        LinearLayout col = new LinearLayout(activity);
        col.setOrientation(LinearLayout.VERTICAL);
        TextView t = new TextView(activity);
        t.setText(title);
        t.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13.5f);
        t.setTypeface(Typeface.DEFAULT_BOLD);
        t.setTextColor(p.textPrimary);
        col.addView(t);

        if (sub != null && !sub.isEmpty()) {
            TextView s = new TextView(activity);
            s.setText(sub);
            s.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f);
            s.setTextColor(p.textSecondary);
            col.addView(s);
        }
        row.addView(col, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        AuroraComponents.AuroraSwitch sw = new AuroraComponents.AuroraSwitch(activity, p, checked);
        sw.setOnCheckedChangeListener((v, isChecked) -> onToggle.accept(isChecked));
        row.addView(sw);
        return row;
    }

    private static View makeSliderRow(Activity activity, AuroraTokens.AuroraPalette p,
            String label, int min, int max, int step, int value, String unit,
            IntConsumer onDrag, Runnable onRelease) {
        LinearLayout box = new LinearLayout(activity);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(0, AuroraMotion.dp(activity, 4), 0, AuroraMotion.dp(activity, 4));

        LinearLayout top = new LinearLayout(activity);
        top.setOrientation(LinearLayout.HORIZONTAL);
        TextView t = new TextView(activity);
        t.setText(label);
        t.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f);
        t.setTextColor(p.textPrimary);
        top.addView(t, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        TextView valView = new TextView(activity);
        valView.setText(value + unit);
        valView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f);
        valView.setTypeface(Typeface.DEFAULT_BOLD);
        valView.setTextColor(p.accentInk);
        top.addView(valView);
        box.addView(top);

        AuroraComponents.AuroraSlider slider = new AuroraComponents.AuroraSlider(activity, p, min, max, step, value);
        slider.setContentDescription(label);
        slider.setOnSliderChangeListener((v, fromUser) -> {
            valView.setText(v + unit);
            if (fromUser && onDrag != null) onDrag.accept(v);
        });
        if (onRelease != null) {
            slider.setOnSliderReleaseListener(onRelease);
        }
        box.addView(slider, new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        return box;
    }

    private static int getColorSlot(AuroraConfig cfg, int slot) {
        switch (slot) {
            case 1: return cfg.customSecondary;
            case 2: return cfg.customBg;
            case 3: return cfg.customSurface;
            default: return cfg.customAccent;
        }
    }

    private static void setColorSlot(AuroraConfig cfg, int slot, int color) {
        switch (slot) {
            case 1: cfg.customSecondary = color; break;
            case 2: cfg.customBg = color; break;
            case 3: cfg.customSurface = color; break;
            default: cfg.customAccent = color; break;
        }
    }

    private static void copyFields(AuroraConfig src, AuroraConfig dst) {
        dst.perfMode = src.perfMode;
        dst.themePreset = src.themePreset;
        dst.surfaceMode = src.surfaceMode;
        dst.materialYou = src.materialYou;
        dst.customAccent = src.customAccent;
        dst.customSecondary = src.customSecondary;
        dst.customBg = src.customBg;
        dst.customSurface = src.customSurface;
        dst.transparencyPct = src.transparencyPct;
        dst.glassPct = src.glassPct;
        dst.blurDp = src.blurDp;
        dst.glowPct = src.glowPct;
        dst.shadowPct = src.shadowPct;
        dst.cornerRadiusDp = src.cornerRadiusDp;
        dst.density = src.density;
        dst.iconStyle = src.iconStyle;
        dst.motionSpeedPct = src.motionSpeedPct;
        dst.motionIntensity = src.motionIntensity;
        dst.ambientEffects = src.ambientEffects;
        dst.haptics = src.haptics;
        dst.highRefreshRate = src.highRefreshRate;
    }
}
