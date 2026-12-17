package app.zaxor.aurora;

import android.app.Activity;
import android.content.Context;
import android.content.pm.PackageInfo;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Build;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * Reusable futuristic Dashboard Control Center chrome (Living Aurora Hero Banner, real active/applied
 * progress gauge, 1-tap Aurora Studio / Surface Cycle / About actions, Bento quick-metrics strip,
 * and Smart Filter chips for All / Active / Inactive / Favorites / Recents) shared across all 14 apps.
 */
public final class AuroraHubChrome {
    private AuroraHubChrome() { }

    public static final String FILTER_ALL = "ALL";
    public static final String FILTER_ACTIVE = "ACTIVE";
    public static final String FILTER_INACTIVE = "INACTIVE";
    public static final String FILTER_FAVORITES = "FAVORITES";
    public static final String FILTER_RECENTS = "RECENTS";

    public interface OnFilterSelected {
        void onSelect(String filterId);
    }

    /** Safely resolves the actual installed host application's versionName (never fabricated). */
    public static String resolveHostVersion(Context ctx) {
        if (ctx == null) return "";
        try {
            PackageInfo pi = ctx.getPackageManager().getPackageInfo(ctx.getPackageName(), 0);
            return pi != null && pi.versionName != null ? pi.versionName : "";
        } catch (Throwable ignored) {
            return "";
        }
    }

    /**
     * Builds the living futuristic Aurora Hero Control Banner with:
     * - Dynamic app identity badge + real active/applied patch progress bar
     * - 1-tap Aurora Theme Studio launcher
     * - 1-tap Quick Surface Cycle (Auto -> Dark -> AMOLED -> Light)
     * - 1-tap About & Integrated Changelog launcher
     */
    public static View buildHeroDashboard(Activity activity, AuroraTokens.BrandSpec brand,
            AuroraConfig config, AuroraTokens.AuroraPalette p,
            int activeCount, int appliedCount, boolean vi,
            Runnable onThemeChanged, Runnable onOptionalClose) {
        return buildHeroDashboard(activity, brand, config, p, activeCount, appliedCount,
            vi, onThemeChanged, onOptionalClose, true);
    }

    public static View buildHeroDashboard(Activity activity, AuroraTokens.BrandSpec brand,
            AuroraConfig config, AuroraTokens.AuroraPalette p,
            int activeCount, int appliedCount, boolean vi,
            Runnable onThemeChanged, Runnable onOptionalClose, boolean showTopActions) {
        String lang = AuroraI18n.resolveForAurora(vi);
        AuroraGraphics.AuroraHeroContainer hero = new AuroraGraphics.AuroraHeroContainer(activity, p);
        LinearLayout col = new LinearLayout(activity);
        col.setOrientation(LinearLayout.VERTICAL);
        int pad = AuroraMotion.dp(activity, 16);
        col.setPadding(pad, pad, pad, AuroraMotion.dp(activity, 14));

        // Top row: Brand medallion + full-width Title/Version + optional Close button (zero title clipping on portrait).
        LinearLayout topRow = new LinearLayout(activity);
        topRow.setOrientation(LinearLayout.HORIZONTAL);
        topRow.setGravity(Gravity.CENTER_VERTICAL);

        AuroraGraphics.IconMedallionView med = new AuroraGraphics.IconMedallionView(
            activity, AuroraGraphics.Icon.SPARKLE, p.accent, p);
        int mSz = AuroraMotion.dp(activity, 38);
        LinearLayout.LayoutParams mlp = new LinearLayout.LayoutParams(mSz, mSz);
        mlp.rightMargin = AuroraMotion.dp(activity, 11);
        topRow.addView(med, mlp);

        LinearLayout titleCol = new LinearLayout(activity);
        titleCol.setOrientation(LinearLayout.VERTICAL);
        TextView title = new TextView(activity);
        title.setText(brand.appName);
        title.setTextSize(TypedValue.COMPLEX_UNIT_SP, 18.5f);
        title.setTypeface(Typeface.DEFAULT_BOLD);
        title.setTextColor(p.heroTextPrimary);
        title.setMaxLines(1);
        title.setEllipsize(TextUtils.TruncateAt.END);
        titleCol.addView(title);

        float hz = AuroraMotion.detectRefreshRate(activity);
        StringBuilder subSb = new StringBuilder();
        if (!brand.bundleVersion.isEmpty()) {
            subSb.append("v").append(brand.bundleVersion.replace("v", ""));
        }
        if (!brand.hostVersion.isEmpty()) {
            String compactHost = brand.hostVersion;
            int buildIdx = compactHost.indexOf(" build ");
            if (buildIdx > 0) compactHost = compactHost.substring(0, buildIdx).trim();
            int dashIdx = compactHost.indexOf("-googleplay");
            if (dashIdx > 0) compactHost = compactHost.substring(0, dashIdx).trim();
            if (subSb.length() > 0) subSb.append(" • ");
            subSb.append(compactHost);
        }
        if (subSb.length() > 0) subSb.append(" • ");
        subSb.append(String.format(Locale.US, "%.0fHz", hz));

        TextView sub = new TextView(activity);
        sub.setText(subSb.toString());
        sub.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f);
        sub.setTextColor(p.heroTextSecondary);
        sub.setMaxLines(1);
        sub.setEllipsize(TextUtils.TruncateAt.END);
        titleCol.addView(sub);
        LinearLayout.LayoutParams tLp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        tLp.rightMargin = AuroraMotion.dp(activity, 8);
        topRow.addView(titleCol, tLp);

        int denom = Math.max(appliedCount, activeCount);
        float ratio = denom > 0 ? ((float) activeCount / (float) denom) : 0f;
        int btnSz = AuroraMotion.dp(activity, 44);
        if (denom > 0) {
            AuroraComponents.AuroraRingGauge ring = new AuroraComponents.AuroraRingGauge(activity, p, ratio);
            LinearLayout.LayoutParams rLp = new LinearLayout.LayoutParams(btnSz, btnSz);
            if (showTopActions && onOptionalClose != null) {
                rLp.rightMargin = AuroraMotion.dp(activity, 6);
            }
            topRow.addView(ring, rLp);
        }
        if (showTopActions && onOptionalClose != null) {
            FrameLayout closeBtn = AuroraComponents.makeIconButton(activity, p,
                AuroraGraphics.Icon.CLOSE, p.textSecondary,
                AuroraI18n.t(lang, "Close", "Đóng", "Kapat"), v -> onOptionalClose.run());
            topRow.addView(closeBtn, new LinearLayout.LayoutParams(btnSz, btnSz));
        }
        col.addView(topRow);

        // Metrics row + Live progress gauge
        LinearLayout statsRow = new LinearLayout(activity);
        statsRow.setOrientation(LinearLayout.HORIZONTAL);
        statsRow.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout.LayoutParams stLp = new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        stLp.topMargin = AuroraMotion.dp(activity, 12);
        stLp.bottomMargin = AuroraMotion.dp(activity, 6);

        TextView statText = new TextView(activity);
        statText.setText(denom > 0
            ? AuroraI18n.t(lang,
                activeCount + " / " + denom + " features active",
                activeCount + " / " + denom + " tính năng đang bật",
                activeCount + " / " + denom + " özellik etkin")
            : AuroraI18n.t(lang,
                activeCount + " active features",
                activeCount + " tính năng đang bật",
                activeCount + " etkin özellik"));
        statText.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f);
        statText.setTypeface(Typeface.DEFAULT_BOLD);
        statText.setTextColor(p.heroTextPrimary);
        statsRow.addView(statText, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        String modeTag = AuroraConfig.perfModeLabel(config.perfMode, AuroraI18n.LANG_EN);
        TextView perfPill = new TextView(activity);
        perfPill.setText(hero.isAgslActive() ? (modeTag + " • AGSL") : modeTag);
        perfPill.setTextSize(TypedValue.COMPLEX_UNIT_SP, 10.5f);
        perfPill.setTypeface(Typeface.DEFAULT_BOLD);
        perfPill.setTextColor(p.textPrimary);
        perfPill.setPadding(AuroraMotion.dp(activity, 9), AuroraMotion.dp(activity, 4),
            AuroraMotion.dp(activity, 9), AuroraMotion.dp(activity, 4));
        GradientDrawable pillBg = new GradientDrawable();
        pillBg.setColor(AuroraTokens.withAlpha(p.cardBase, p.dark ? 190 : 215));
        pillBg.setCornerRadius(AuroraMotion.dp(activity, 12));
        pillBg.setStroke(AuroraMotion.dp(activity, 1f), AuroraTokens.withAlpha(p.accent, 110));
        perfPill.setBackground(pillBg);
        statsRow.addView(perfPill);
        col.addView(statsRow, stLp);

        col.addView(AuroraComponents.makeProgressMeter(activity, p, ratio));

        // Clean Bento spotlight / interactive action dock row (zero raw emojis, spacious title above)
        Set<String> favs = AuroraConfig.getFavorites(activity);
        List<String> recents = AuroraConfig.getRecents(activity);
        LinearLayout bentoRow = new LinearLayout(activity);
        bentoRow.setOrientation(LinearLayout.HORIZONTAL);
        bentoRow.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout.LayoutParams brLp = new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        brLp.topMargin = AuroraMotion.dp(activity, 10);

        TextView chipStudio = AuroraComponents.makeChip(activity, p,
            "✦ " + AuroraConfig.themePresetName(config.themePreset, lang),
            false, 0, v -> AuroraThemeStudioDialog.show(activity, brand, vi, onThemeChanged));
        LinearLayout.LayoutParams c1 = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        c1.rightMargin = AuroraMotion.dp(activity, 8);
        bentoRow.addView(chipStudio, c1);

        if (showTopActions) {
            FrameLayout modeBtn = AuroraComponents.makeIconButton(activity, p,
                p.dark ? AuroraGraphics.Icon.SUN : AuroraGraphics.Icon.MOON,
                AuroraTokens.ensureReadableInk(p.accentSecondary, p.chipBg, 4.5),
                AuroraI18n.t(lang, "Cycle Surface Mode", "Đổi chế độ Sáng/Tối/AMOLED", "Yüzey Modunu Değiştir"), v -> {
                    AuroraConfig.cycleSurfaceMode(activity);
                    if (onThemeChanged != null) onThemeChanged.run();
                });
            LinearLayout.LayoutParams bLp = new LinearLayout.LayoutParams(btnSz, btnSz);
            bLp.rightMargin = AuroraMotion.dp(activity, 6);
            bentoRow.addView(modeBtn, bLp);

            FrameLayout studioBtn = AuroraComponents.makeIconButton(activity, p,
                AuroraGraphics.Icon.PALETTE, p.accentInk,
                AuroraI18n.t(lang, "Open Aurora Theme Studio", "Mở Aurora Theme Studio", "Aurora Tema Stüdyosunu Aç"), v -> {
                    AuroraThemeStudioDialog.show(activity, brand, vi, onThemeChanged);
                });
            LinearLayout.LayoutParams sLp = new LinearLayout.LayoutParams(btnSz, btnSz);
            sLp.rightMargin = AuroraMotion.dp(activity, 6);
            bentoRow.addView(studioBtn, sLp);

            FrameLayout infoBtn = AuroraComponents.makeIconButton(activity, p,
                AuroraGraphics.Icon.INFO, p.textPrimary,
                AuroraI18n.t(lang, "About & Changelog", "Thông tin & Nhật ký", "Hakkında ve Değişiklikler"), v -> {
                    AuroraAboutDialog.show(activity, brand, activeCount, appliedCount, vi);
                });
            bentoRow.addView(infoBtn, new LinearLayout.LayoutParams(btnSz, btnSz));
        } else {
            TextView chipMeta = AuroraComponents.makeChip(activity, p,
                "★ " + favs.size() + "  •  ◷ " + recents.size(),
                false, 0, v -> AuroraAboutDialog.show(activity, brand, activeCount, appliedCount, vi));
            bentoRow.addView(chipMeta, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        }
        col.addView(bentoRow, brLp);

        hero.addView(col);
        AuroraMotion.animateEntrance(hero, 0, p);
        return hero;
    }

    /**
     * Builds a sleek horizontal smart filter bar (All, Active, Inactive, Favorites, Recents)
     * with real live counts and smooth spring chip selection.
     */
    public static HorizontalScrollView buildSmartFilterStrip(Context ctx, AuroraTokens.AuroraPalette p,
            String selectedFilter, int totalCount, int activeCount, int favCount, int recentCount,
            boolean vi, OnFilterSelected listener) {
        HorizontalScrollView hsv = new HorizontalScrollView(ctx);
        hsv.setHorizontalScrollBarEnabled(false);
        LinearLayout row = new LinearLayout(ctx);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setPadding(0, AuroraMotion.dp(ctx, 4), 0, AuroraMotion.dp(ctx, 4));

        String lang = AuroraI18n.resolveForAurora(vi);
        int inactiveCount = Math.max(0, totalCount - activeCount);
        String[][] items = {
            { FILTER_ALL, AuroraI18n.t(lang, "All", "Tất cả", "Tümü") + (totalCount > 0 ? " (" + totalCount + ")" : "") },
            { FILTER_ACTIVE, AuroraI18n.t(lang, "Active", "Đang bật", "Etkin") + " (" + activeCount + ")" },
            { FILTER_INACTIVE, AuroraI18n.t(lang, "Inactive", "Đang tắt", "Kapalı") + " (" + inactiveCount + ")" },
            { FILTER_FAVORITES, AuroraI18n.t(lang, "★ Favorites", "★ Yêu thích", "★ Favoriler") + " (" + favCount + ")" },
            { FILTER_RECENTS, AuroraI18n.t(lang, "◷ Recent", "◷ Gần đây", "◷ Son") + " (" + recentCount + ")" }
        };
        for (int i = 0; i < items.length; i++) {
            final String fid = items[i][0];
            boolean sel = fid.equals(selectedFilter);
            int accentOverride = FILTER_FAVORITES.equals(fid) ? 0xFFF59E0B
                : (FILTER_ACTIVE.equals(fid) ? p.success : p.accent);
            TextView chip = AuroraComponents.makeChip(ctx, p, items[i][1], sel, accentOverride, v -> {
                if (listener != null) listener.onSelect(fid);
            });
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            lp.rightMargin = AuroraMotion.dp(ctx, 7);
            row.addView(chip, lp);
        }
        hsv.addView(row);
        return hsv;
    }

    /** Creates an accessible 1-tap Star Favorite toggle button for any feature row. */
    public static View makeFavoriteStarButton(Context ctx, AuroraTokens.AuroraPalette p,
            String featureId, Runnable onToggled) {
        final boolean[] fav = { AuroraConfig.isFavorite(ctx, featureId) };
        TextView star = new TextView(ctx);
        star.setText(fav[0] ? "★" : "☆");
        star.setTextSize(TypedValue.COMPLEX_UNIT_SP, 17f);
        star.setGravity(Gravity.CENTER);
        star.setMinWidth(AuroraMotion.dp(ctx, 44));
        star.setMinHeight(AuroraMotion.dp(ctx, 44));
        star.setTextColor(fav[0] ? 0xFFFBBF24 : p.textMuted);
        star.setContentDescription(fav[0] ? "Remove favorite" : "Add favorite");
        AuroraMotion.attachSpringPress(star, p);
        star.setOnClickListener(v -> {
            fav[0] = AuroraConfig.toggleFavorite(ctx, featureId);
            star.setText(fav[0] ? "★" : "☆");
            star.setTextColor(fav[0] ? 0xFFFBBF24 : p.textMuted);
            star.setContentDescription(fav[0] ? "Remove favorite" : "Add favorite");
            AuroraMotion.hapticTick(v, p);
            if (onToggled != null) onToggled.run();
        });
        return star;
    }
}
