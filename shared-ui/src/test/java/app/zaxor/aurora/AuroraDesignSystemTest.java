package app.zaxor.aurora;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;

import java.util.List;
import java.util.Set;

import static org.junit.Assert.*;

/**
 * Exhaustive unit test suite for the shared Aurora X0R futuristic UI engine:
 * verifies WCAG 2.1 AA contrast across all 14 themes (112 surface/OS combinations) + extreme
 * custom colors, all 5 adaptive visual performance profiles, 0.25x AGSL shader scale,
 * JSON export/import clamping, Favorites/Recents persistence invariants, and spring physics.
 */
public class AuroraDesignSystemTest {
    private static final AuroraTokens.BrandSpec TEST_BRAND = new AuroraTokens.BrandSpec(
        "Test X0R", "Futuristic Suite", "1.52.0", "26.12.01",
        0xFF38BDF8, 0xFFA855F7, 0xFF34D399,
        AuroraAboutDialog.PROJECT_URL,
        new String[] { "Aurora X0R Next-Gen UI Engine" });

    @Before
    public void setUp() {
        AuroraConfig.clearForTests();
        AuroraI18n.clearForTests();
        AuroraGraphics.resetGpuBlurProbeForTests();
    }

    @After
    public void tearDown() {
        AuroraConfig.clearForTests();
        AuroraI18n.clearForTests();
        AuroraGraphics.resetGpuBlurProbeForTests();
    }

    @Test
    public void allFourteenThemesAcrossAllFourSurfaceModesMeetWcagAaContrast() {
        assertEquals(14, AuroraConfig.THEME_COUNT);
        assertEquals(0.25f, AuroraGraphics.AGSL_SCALE, 1e-6f);
        int[] brandAccents = { 0xFF38BDF8, 0xFFE50914, 0xFF0084FF, 0xFF1ED760, 0xFFFFB800, 0xFF81B64C };
        for (int preset = 0; preset < AuroraConfig.THEME_COUNT; preset++) {
            assertFalse("EN name empty for " + preset, AuroraConfig.themePresetName(preset, false).isEmpty());
            assertFalse("VI name empty for " + preset, AuroraConfig.themePresetName(preset, true).isEmpty());
            for (int surface = AuroraConfig.SURFACE_AUTO; surface <= AuroraConfig.SURFACE_AMOLED; surface++) {
                for (boolean osDark : new boolean[] { true, false }) {
                    AuroraConfig cfg = new AuroraConfig();
                    cfg.themePreset = preset;
                    cfg.surfaceMode = surface;
                    AuroraTokens.BrandSpec brand = new AuroraTokens.BrandSpec(
                        "App", "Suite", "1.52.0", "1.0",
                        brandAccents[preset % brandAccents.length], 0xFFA855F7, 0xFF34D399,
                        AuroraAboutDialog.PROJECT_URL, null);
                    AuroraTokens.AuroraPalette p = AuroraTokens.resolvePure(osDark, 0xFF60A5FA, 0xFFC084FC, cfg, brand);

                    String tag = "preset=" + preset + " surface=" + surface + " osDark=" + osDark;
                    assertTrue(tag + " primary contrast", AuroraTokens.contrastRatio(p.textPrimary, p.cardBase) >= 4.5);
                    assertTrue(tag + " secondary contrast", AuroraTokens.contrastRatio(p.textSecondary, p.cardBase) >= 4.5);
                    assertTrue(tag + " accentInk contrast", AuroraTokens.contrastRatio(p.accentInk, p.cardBase) >= 4.5);
                    assertTrue(tag + " heroTextPrimary contrast", AuroraTokens.contrastRatio(p.heroTextPrimary, p.heroStart) >= 4.5);
                    assertTrue(tag + " heroTextSecondary contrast", AuroraTokens.contrastRatio(p.heroTextSecondary, p.heroStart) >= 4.5);
                    assertTrue(tag + " onAccent contrast", AuroraTokens.contrastRatio(p.onAccent, p.accent) >= 4.5);
                    int dangerInk = AuroraTokens.pickOnAccent(p.danger);
                    assertTrue(tag + " danger button contrast", AuroraTokens.contrastRatio(dangerInk, p.danger) >= 4.5);
                }
            }
        }
    }

    @Test
    public void cycleSurfaceModePreservesPresetAndSnapshotCustomPreservesValues() {
        AuroraConfig cfg = new AuroraConfig();
        cfg.themePreset = AuroraConfig.THEME_CYBER_NEON;
        cfg.surfaceMode = AuroraConfig.SURFACE_AUTO;
        cfg.perfMode = AuroraConfig.PERF_ULTRA;
        cfg.save(null);

        AuroraConfig c1 = AuroraConfig.cycleSurfaceMode(null);
        assertEquals(AuroraConfig.SURFACE_DARK, c1.surfaceMode);
        assertEquals(AuroraConfig.THEME_CYBER_NEON, c1.themePreset);

        AuroraConfig c2 = AuroraConfig.cycleSurfaceMode(null);
        assertEquals(AuroraConfig.SURFACE_AMOLED, c2.surfaceMode);
        assertEquals(AuroraConfig.THEME_CYBER_NEON, c2.themePreset);

        AuroraConfig c3 = AuroraConfig.cycleSurfaceMode(null);
        assertEquals(AuroraConfig.SURFACE_LIGHT, c3.surfaceMode);
        assertEquals(AuroraConfig.THEME_CYBER_NEON, c3.themePreset);

        AuroraConfig c4 = AuroraConfig.cycleSurfaceMode(null);
        assertEquals(AuroraConfig.SURFACE_AUTO, c4.surfaceMode);
        assertEquals(AuroraConfig.THEME_CYBER_NEON, c4.themePreset);

        c4.snapshotEffectiveToCustom();
        assertEquals(AuroraConfig.PERF_CUSTOM, c4.perfMode);
        assertEquals(18, c4.blurDp);
        assertEquals(85, c4.glowPct);
    }

    @Test
    public void extremeCustomColorsStillGuaranteeReadableWcagInk() {
        int[] hostileBgs = { 0xFFFFFFFF, 0xFF000000, 0xFFFFFF00, 0xFFFF00FF, 0xFF00FFAA, 0xFF777777 };
        for (int bg : hostileBgs) {
            AuroraConfig cfg = new AuroraConfig();
            cfg.customBg = bg;
            cfg.customSurface = bg;
            cfg.customAccent = bg;
            AuroraTokens.AuroraPalette p = AuroraTokens.resolvePure(true, 0, 0, cfg, TEST_BRAND);
            assertTrue("Hostile bg " + AuroraConfig.formatHexRgb(bg) + " failed primary WCAG AA",
                AuroraTokens.contrastRatio(p.textPrimary, p.cardBase) >= 4.5);
            assertTrue("Hostile bg " + AuroraConfig.formatHexRgb(bg) + " failed onAccent WCAG AA",
                AuroraTokens.contrastRatio(p.onAccent, p.accent) >= 4.5);
        }
    }

    @Test
    public void surfaceModesAndAmoledTrueBlackWorkCleanly() {
        AuroraConfig cfg = new AuroraConfig();
        cfg.surfaceMode = AuroraConfig.SURFACE_AMOLED;
        AuroraTokens.AuroraPalette amoled = AuroraTokens.resolvePure(false, 0, 0, cfg, TEST_BRAND);
        assertTrue(amoled.dark);
        assertTrue(amoled.amoled);
        assertEquals(0xFF000000, amoled.bgTop);
        assertEquals(0xFF000000, amoled.bgMid);
        assertEquals(0xFF000000, amoled.bgBottom);

        cfg.surfaceMode = AuroraConfig.SURFACE_LIGHT;
        AuroraTokens.AuroraPalette light = AuroraTokens.resolvePure(true, 0, 0, cfg, TEST_BRAND);
        assertFalse(light.dark);
        assertFalse(light.amoled);
    }

    @Test
    public void allFivePerformanceModesComputeExpectedBudgets() {
        AuroraConfig cfg = new AuroraConfig();

        cfg.perfMode = AuroraConfig.PERF_ULTRA;
        assertTrue(cfg.isAgslShaderEligible());
        assertTrue(cfg.effectiveAmbientEnabled());
        assertEquals(18, cfg.effectiveBlurDp());
        assertEquals(85, cfg.effectiveGlowPct());

        cfg.perfMode = AuroraConfig.PERF_BALANCED;
        assertFalse(cfg.isAgslShaderEligible());
        assertTrue(cfg.effectiveAmbientEnabled());
        assertEquals(10, cfg.effectiveBlurDp());

        cfg.perfMode = AuroraConfig.PERF_PERFORMANCE;
        assertFalse(cfg.isAgslShaderEligible());
        assertFalse(cfg.effectiveAmbientEnabled());
        assertEquals(0, cfg.effectiveBlurDp());
        assertEquals(150, cfg.effectiveMotionSpeedPct());

        cfg.perfMode = AuroraConfig.PERF_MINIMAL;
        assertFalse(cfg.effectiveAmbientEnabled());
        assertEquals(0, cfg.effectiveGlassPct());
        assertEquals(0, cfg.effectiveGlowPct());
        assertEquals(0, cfg.effectiveMotionSpeedPct());
        assertEquals(AuroraConfig.MOTION_OFF, cfg.effectiveMotionIntensity());

        cfg.perfMode = AuroraConfig.PERF_CUSTOM;
        cfg.blurDp = 22;
        cfg.glowPct = 90;
        cfg.glassPct = 80;
        cfg.ambientEffects = true;
        assertEquals(22, cfg.effectiveBlurDp());
        assertEquals(90, cfg.effectiveGlowPct());
        assertTrue(cfg.isAgslShaderEligible());
    }

    @Test
    public void jsonExportImportRoundTripAndHostileClamping() {
        AuroraConfig cfg = new AuroraConfig();
        cfg.perfMode = AuroraConfig.PERF_CUSTOM;
        cfg.themePreset = AuroraConfig.THEME_CYBER_NEON;
        cfg.surfaceMode = AuroraConfig.SURFACE_AMOLED;
        cfg.materialYou = true;
        cfg.customAccent = 0xFF00F0FF;
        cfg.customSecondary = 0xFFFF2A85;
        cfg.transparencyPct = 24;
        cfg.glassPct = 88;
        cfg.blurDp = 16;
        cfg.glowPct = 75;
        cfg.shadowPct = 60;
        cfg.cornerRadiusDp = 24;
        cfg.density = AuroraConfig.DENSITY_SPACIOUS;
        cfg.iconStyle = AuroraConfig.ICON_HOLOGRAPHIC;
        cfg.motionSpeedPct = 150;
        cfg.motionIntensity = AuroraConfig.MOTION_EXPRESSIVE;
        cfg.ambientEffects = true;
        cfg.haptics = false;
        cfg.highRefreshRate = true;
        cfg.save(null);

        String json = AuroraConfig.exportJson(null);
        assertTrue(json.contains("\"format\":\"zaxor-aurora-ui\""));

        AuroraConfig.clearForTests();
        assertTrue(AuroraConfig.importJson(null, json));
        AuroraConfig loaded = AuroraConfig.load(null);
        assertEquals(AuroraConfig.PERF_CUSTOM, loaded.perfMode);
        assertEquals(AuroraConfig.THEME_CYBER_NEON, loaded.themePreset);
        assertEquals(AuroraConfig.SURFACE_AMOLED, loaded.surfaceMode);
        assertTrue(loaded.materialYou);
        assertEquals(0xFF00F0FF, loaded.customAccent);
        assertEquals(0xFFFF2A85, loaded.customSecondary);
        assertEquals(24, loaded.transparencyPct);
        assertEquals(88, loaded.glassPct);
        assertEquals(16, loaded.blurDp);
        assertEquals(24, loaded.cornerRadiusDp);
        assertEquals(AuroraConfig.ICON_HOLOGRAPHIC, loaded.iconStyle);
        assertFalse(loaded.haptics);

        // Reject invalid / wrong format / missing or wrong schema / oversized payloads.
        assertFalse(AuroraConfig.importJson(null, null));
        assertFalse(AuroraConfig.importJson(null, "{}"));
        assertFalse(AuroraConfig.importJson(null, "{\"format\":\"evil\"}"));
        assertFalse(AuroraConfig.importJson(null, "{\"format\":\"zaxor-aurora-ui\"}"));
        assertFalse(AuroraConfig.importJson(null, "{\"format\":\"zaxor-aurora-ui\",\"schema\":\"bad\"}"));
        assertFalse(AuroraConfig.importJson(null, "{\"format\":\"zaxor-aurora-ui\",\"schema\":99}"));

        // Out-of-range hostile numeric values clamp safely & alpha is normalized.
        assertTrue(AuroraConfig.importJson(null,
            "{\"format\":\"zaxor-aurora-ui\",\"schema\":1,\"aurora_blur_dp\":999,\"aurora_corner_radius_dp\":-50,\"aurora_theme_preset\":999,\"aurora_custom_accent\":12345}"));
        AuroraConfig clamped = AuroraConfig.load(null);
        assertEquals(24, clamped.blurDp);
        assertEquals(8, clamped.cornerRadiusDp);
        assertEquals(AuroraConfig.THEME_COUNT - 1, clamped.themePreset);
        assertEquals(0xFF003039, clamped.customAccent);
    }

    @Test
    public void favoritesAndRecentsValidateIdsAndRespectBounds() {
        assertFalse(AuroraConfig.isValidFeatureId(null));
        assertFalse(AuroraConfig.isValidFeatureId(""));
        assertFalse(AuroraConfig.isValidFeatureId("../evil"));
        assertFalse(AuroraConfig.isValidFeatureId("bad,comma"));
        assertTrue(AuroraConfig.isValidFeatureId("keep_recalled_messages"));
        assertTrue(AuroraConfig.isValidFeatureId("zalo.wave11-reminders"));

        assertTrue(AuroraConfig.toggleFavorite(null, "feat_a"));
        assertTrue(AuroraConfig.isFavorite(null, "feat_a"));
        assertFalse(AuroraConfig.toggleFavorite(null, "feat_a"));
        assertFalse(AuroraConfig.isFavorite(null, "feat_a"));

        for (int i = 0; i < 25; i++) {
            AuroraConfig.recordRecent(null, "recent_" + i);
        }
        List<String> recents = AuroraConfig.getRecents(null);
        assertEquals(AuroraConfig.MAX_RECENTS, recents.size());
        assertEquals("recent_24", recents.get(0));

        // Re-recording an older item promotes it to top without duplicates.
        AuroraConfig.recordRecent(null, "recent_15");
        recents = AuroraConfig.getRecents(null);
        assertEquals("recent_15", recents.get(0));
        assertEquals(AuroraConfig.MAX_RECENTS, recents.size());

        // Hex color helper check (strictly rejects signed +/- values).
        assertEquals(0xFF00F0FF, AuroraConfig.parseHexColorOrZero("#00F0FF"));
        assertEquals(0xFF1ED760, AuroraConfig.parseHexColorOrZero("1ed760"));
        assertEquals(0, AuroraConfig.parseHexColorOrZero("-00001"));
        assertEquals(0, AuroraConfig.parseHexColorOrZero("+00001"));
        assertEquals(0, AuroraConfig.parseHexColorOrZero("not-hex"));
        assertEquals("#00F0FF", AuroraConfig.formatHexRgb(0xFF00F0FF));
    }

    @Test
    public void springInterpolatorAndDurationScalingBehaveSmoothly() {
        AuroraMotion.SpringInterpolator spring = new AuroraMotion.SpringInterpolator(480f, 0.66f);
        assertEquals(0f, spring.getInterpolation(0f), 1e-5f);
        assertEquals(1f, spring.getInterpolation(1f), 1e-5f);
        for (int i = 1; i < 20; i++) {
            float v = spring.getInterpolation(i / 20f);
            assertFalse(Float.isNaN(v));
            assertFalse(Float.isInfinite(v));
            assertTrue("Spring value out of sane bounds: " + v, v >= -0.1f && v <= 1.25f);
        }

        AuroraConfig minCfg = new AuroraConfig();
        minCfg.perfMode = AuroraConfig.PERF_MINIMAL;
        AuroraTokens.AuroraPalette minP = AuroraTokens.resolvePure(true, 0, 0, minCfg, TEST_BRAND);
        assertEquals(0L, AuroraMotion.durationMs(null, minP, 240L));

        AuroraConfig perfCfg = new AuroraConfig();
        perfCfg.perfMode = AuroraConfig.PERF_PERFORMANCE;
        AuroraTokens.AuroraPalette perfP = AuroraTokens.resolvePure(true, 0, 0, perfCfg, TEST_BRAND);
        assertTrue(AuroraMotion.durationMs(null, perfP, 240L) < 200L);
    }

    @Test
    public void android7To18WindowChromeCutoutAndNavBarCompatibility() {
        // Android 7.0-7.1 (API 24-25) lacks light nav bar icons: force dark nav bar on light themes.
        assertEquals(0xFF0A0D16, AuroraMotion.resolveCompatNavBarColor(0xFFF5F8FC, false, 24));
        assertEquals(0xFF0A0D16, AuroraMotion.resolveCompatNavBarColor(0xFFF5F8FC, false, 25));
        // Dark themes on API 24-25 keep the palette's dark bottom bar.
        assertEquals(0xFF060812, AuroraMotion.resolveCompatNavBarColor(0xFF060812, true, 24));
        // Android 8.0+ (API 26-38) supports light navigation bar tinting.
        assertEquals(0xFFF5F8FC, AuroraMotion.resolveCompatNavBarColor(0xFFF5F8FC, false, 26));
        assertEquals(0xFFF5F8FC, AuroraMotion.resolveCompatNavBarColor(0xFFF5F8FC, false, 35));
        assertEquals(0xFFF5F8FC, AuroraMotion.resolveCompatNavBarColor(0xFFF5F8FC, false, 38));

        // Display cutout modes: DEFAULT on API 24-27, SHORT_EDGES on API 28-29, ALWAYS on API 30-38
        // (prevents Android 15-18 targetSdk>=35 IllegalArgumentException on SHORT_EDGES).
        assertEquals(0, AuroraMotion.resolveCutoutMode(24));
        assertEquals(0, AuroraMotion.resolveCutoutMode(27));
        assertEquals(1, AuroraMotion.resolveCutoutMode(28));
        assertEquals(1, AuroraMotion.resolveCutoutMode(29));
        assertEquals(3, AuroraMotion.resolveCutoutMode(30));
        assertEquals(3, AuroraMotion.resolveCutoutMode(35));
        assertEquals(3, AuroraMotion.resolveCutoutMode(37));
        assertEquals(3, AuroraMotion.resolveCutoutMode(38));
    }

    @Test
    public void android7To18AdaptivePerfDefaultAndReleaseLabels() {
        // Legacy Android 7.x and low-RAM devices default to PERF_PERFORMANCE.
        assertEquals(AuroraConfig.PERF_PERFORMANCE, AuroraConfig.defaultPerfModeForDevice(24, false));
        assertEquals(AuroraConfig.PERF_PERFORMANCE, AuroraConfig.defaultPerfModeForDevice(25, false));
        assertEquals(AuroraConfig.PERF_PERFORMANCE, AuroraConfig.defaultPerfModeForDevice(35, true));
        // Modern non-low-RAM devices default to PERF_BALANCED.
        assertEquals(AuroraConfig.PERF_BALANCED, AuroraConfig.defaultPerfModeForDevice(26, false));
        assertEquals(AuroraConfig.PERF_BALANCED, AuroraConfig.defaultPerfModeForDevice(35, false));
        assertEquals(AuroraConfig.PERF_BALANCED, AuroraConfig.defaultPerfModeForDevice(38, false));

        // Release labels across the entire Android 7.0 (API 24) -> Android 18 (API 38) span.
        assertEquals("Android 7.0", AuroraConfig.androidReleaseLabel(24));
        assertEquals("Android 7.1", AuroraConfig.androidReleaseLabel(25));
        assertEquals("Android 8.0", AuroraConfig.androidReleaseLabel(26));
        assertEquals("Android 12L", AuroraConfig.androidReleaseLabel(32));
        assertEquals("Android 15", AuroraConfig.androidReleaseLabel(35));
        assertEquals("Android 16", AuroraConfig.androidReleaseLabel(36));
        assertEquals("Android 17", AuroraConfig.androidReleaseLabel(37));
        assertEquals("Android 18", AuroraConfig.androidReleaseLabel(38));
    }

    @Test
    public void trilingualAuroraI18nTurkishModeSearchFoldingAndDictionary() {
        // 4-way deterministic cycle: auto -> vi -> tr -> en -> auto.
        assertEquals(AuroraI18n.LANG_VI, AuroraI18n.cycleMode(AuroraI18n.LANG_AUTO));
        assertEquals(AuroraI18n.LANG_TR, AuroraI18n.cycleMode(AuroraI18n.LANG_VI));
        assertEquals(AuroraI18n.LANG_EN, AuroraI18n.cycleMode(AuroraI18n.LANG_TR));
        assertEquals(AuroraI18n.LANG_AUTO, AuroraI18n.cycleMode(AuroraI18n.LANG_EN));

        // Normalization & Turkish Locale.ROOT resilience.
        assertEquals(AuroraI18n.LANG_TR, AuroraI18n.normalizeMode(" TR "));
        assertEquals(AuroraI18n.LANG_VI, AuroraI18n.normalizeMode("vi"));
        assertEquals(AuroraI18n.LANG_EN, AuroraI18n.normalizeMode("EN"));
        assertEquals(AuroraI18n.LANG_AUTO, AuroraI18n.normalizeMode("unknown"));

        // Chip & display labels.
        assertEquals("TR", AuroraI18n.chipLabel(AuroraI18n.LANG_TR));
        assertEquals("Türkçe", AuroraI18n.displayLabel(AuroraI18n.LANG_TR));

        // Active language sync bridges legacy boolean vi callers cleanly.
        AuroraI18n.syncActiveLanguageMode(AuroraI18n.LANG_TR);
        assertEquals(AuroraI18n.LANG_TR, AuroraI18n.resolveForAurora(false));
        assertEquals(AuroraI18n.LANG_VI, AuroraI18n.resolveForAurora(true));
        assertEquals("ULTRA • Maksimum", AuroraConfig.perfModeLabel(AuroraConfig.PERF_ULTRA, false));
        assertEquals("AMOLED Saf Siyah", AuroraConfig.themePresetName(AuroraConfig.THEME_AMOLED_OBSIDIAN, false));

        // All 14 themes & 5 perf modes have non-empty Turkish names.
        for (int i = 0; i < AuroraConfig.THEME_COUNT; i++) {
            assertFalse("TR theme name empty for " + i, AuroraConfig.themePresetName(i, AuroraI18n.LANG_TR).isEmpty());
        }
        for (int m = AuroraConfig.PERF_ULTRA; m <= AuroraConfig.PERF_CUSTOM; m++) {
            assertFalse("TR perf label empty for " + m, AuroraConfig.perfModeLabel(m, AuroraI18n.LANG_TR).isEmpty());
        }

        // Vietnamese + Turkish diacritic-insensitive search folding.
        assertEquals("istanbul", AuroraI18n.foldForSearch("İstanbul"));
        assertEquals("isik", AuroraI18n.foldForSearch("Işık"));
        assertEquals("guncelleme", AuroraI18n.foldForSearch("Güncelleme"));
        assertEquals("sifre", AuroraI18n.foldForSearch("Şifre"));
        assertEquals("cok guzel", AuroraI18n.foldForSearch("Çok Güzel"));
        assertEquals("dang bat", AuroraI18n.foldForSearch("Đang bật"));

        // Exact + prefix Turkish dictionary translations preserve URLs and format tokens.
        assertEquals("Gizlilik ve Güvenlik", AuroraI18n.selectEnViOrTr(AuroraI18n.LANG_TR, "Privacy & Security", "Quyền riêng tư"));
        assertEquals("Gizlilik ve Güvenlik", AuroraI18n.translateEnToTr("Privacy & Security"));
        assertTrue(AuroraI18n.translateEnToTr("Hide sponsored posts").contains("Gizle"));
        assertEquals(AuroraAboutDialog.PROJECT_URL,
            AuroraI18n.translateEnToTr(AuroraAboutDialog.PROJECT_URL));

        // Edge cases: never throw StringIndexOutOfBoundsException or mangle non-numeric Wait phrases.
        assertEquals("Restored settings", AuroraTrDictionary.translate("Restored settings"));
        assertEquals("12 ayar geri yüklendi", AuroraTrDictionary.translate("Restored 12 settings"));
        assertEquals("Wait for updates", AuroraTrDictionary.translate("Wait for updates"));
        assertEquals("30 sn bekleyin", AuroraTrDictionary.translate("Wait 30s"));
        assertEquals("Eşleşen ayar bulunamadı.", AuroraTrDictionary.translate("No matching settings found."));

        // Pure-JVM GPU blur probe safely returns false without throwing.
        assertFalse(AuroraGraphics.isGpuBlurOperational());
    }
}
