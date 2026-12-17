package app.zaxor.aurora;

import java.text.Normalizer;
import java.util.Locale;

/**
 * Shared trilingual (English / Vietnamese / Turkish) localization engine and
 * Vietnamese + Turkish diacritic-insensitive search normalizer for Aurora X0R
 * across all 14 patched applications (GitHub Issue #14).
 *
 * <p>100% pure Java / Android API 24–38 compatible (zero Java 11+ APIs, strictly
 * {@link Locale#ROOT} case-folding so Turkish dotted/dotless {@code İ}/{@code ı}
 * never corrupt keys or search queries).
 */
public final class AuroraI18n {
    public static final String LANG_AUTO = "auto";
    public static final String LANG_EN = "en";
    public static final String LANG_VI = "vi";
    public static final String LANG_TR = "tr";

    private static volatile String activeLanguageMode = LANG_AUTO;

    private AuroraI18n() { }

    /** Normalizes any language preference string into one of {@code auto|en|vi|tr}. */
    public static String normalizeMode(String raw) {
        if (raw == null) return LANG_AUTO;
        String s = raw.trim().toLowerCase(Locale.ROOT);
        if (LANG_VI.equals(s)) return LANG_VI;
        if (LANG_EN.equals(s)) return LANG_EN;
        if (LANG_TR.equals(s)) return LANG_TR;
        return LANG_AUTO;
    }

    /** Records the host app's active language mode so shared Aurora modals follow it automatically. */
    public static void syncActiveLanguageMode(String mode) {
        activeLanguageMode = normalizeMode(mode);
    }

    public static String getActiveLanguageMode() {
        return activeLanguageMode;
    }

    /** Resolves an explicit or {@code auto} language mode to a concrete code ({@code en|vi|tr}). */
    public static String resolveEffective(String mode) {
        String norm = normalizeMode(mode);
        if (LANG_VI.equals(norm)) return LANG_VI;
        if (LANG_TR.equals(norm)) return LANG_TR;
        if (LANG_EN.equals(norm)) return LANG_EN;
        return resolveSystemLanguage();
    }

    /** Resolves the current JVM/Android default locale into {@code vi}, {@code tr}, or {@code en}. */
    public static String resolveSystemLanguage() {
        Locale loc = Locale.getDefault();
        if (loc == null) return LANG_EN;
        String code = loc.getLanguage();
        if (code == null) return LANG_EN;
        String lower = code.toLowerCase(Locale.ROOT);
        if (lower.startsWith("vi")) return LANG_VI;
        if (lower.startsWith("tr")) return LANG_TR;
        return LANG_EN;
    }

    /**
     * Resolves the effective Aurora UI language while keeping full binary compatibility with
     * legacy {@code boolean vi} callers across all 14 applications.
     */
    public static String resolveForAurora(boolean legacyViFlag) {
        if (legacyViFlag) return LANG_VI;
        String eff = resolveEffective(activeLanguageMode);
        return LANG_TR.equals(eff) ? LANG_TR : LANG_EN;
    }

    public static boolean isVietnamese(String mode) {
        return LANG_VI.equals(resolveEffective(mode));
    }

    public static boolean isTurkish(String mode) {
        return LANG_TR.equals(resolveEffective(mode));
    }

    /** Cycles through all 4 language modes deterministically: {@code auto -> vi -> tr -> en -> auto}. */
    public static String cycleMode(String current) {
        String norm = normalizeMode(current);
        if (LANG_AUTO.equals(norm)) return LANG_VI;
        if (LANG_VI.equals(norm)) return LANG_TR;
        if (LANG_TR.equals(norm)) return LANG_EN;
        return LANG_AUTO;
    }

    /** Short uppercase badge label for compact chips ({@code AUTO}, {@code VI}, {@code TR}, {@code EN}). */
    public static String chipLabel(String mode) {
        String norm = normalizeMode(mode);
        if (LANG_VI.equals(norm)) return "VI";
        if (LANG_TR.equals(norm)) return "TR";
        if (LANG_EN.equals(norm)) return "EN";
        return "AUTO";
    }

    /** Native display label for language pickers and dialogs. */
    public static String displayLabel(String mode) {
        String norm = normalizeMode(mode);
        if (LANG_VI.equals(norm)) return "Tiếng Việt";
        if (LANG_TR.equals(norm)) return "Türkçe";
        if (LANG_EN.equals(norm)) return "English";
        String eff = resolveSystemLanguage();
        if (LANG_VI.equals(eff)) return "Tự động (VI)";
        if (LANG_TR.equals(eff)) return "Otomatik (TR)";
        return "Auto (EN)";
    }

    /** Trilingual selector accepting an explicit resolved or raw language mode. */
    public static String t(String lang, String en, String vi, String tr) {
        String eff = resolveEffective(lang);
        if (LANG_VI.equals(eff)) return vi != null ? vi : en;
        if (LANG_TR.equals(eff)) return tr != null ? tr : en;
        return en;
    }

    /**
     * Convenience selector for legacy bilingual {@code (en, vi)} call sites:
     * returns {@code vi} in Vietnamese, translates {@code en} via {@link AuroraTrDictionary} in
     * Turkish, and returns {@code en} in English.
     */
    public static String selectEnViOrTr(String mode, String en, String vi) {
        String eff = resolveEffective(mode);
        if (LANG_VI.equals(eff)) return vi != null ? vi : en;
        if (LANG_TR.equals(eff)) return translateEnToTr(en);
        return en;
    }

    /** Translates an English UI label, heading, or patch description into natural Turkish. */
    public static String translateEnToTr(String en) {
        return AuroraTrDictionary.translate(en);
    }

    /**
     * Folds Vietnamese ({@code đ/Đ} + combining tones) and Turkish ({@code ı/İ/ş/ğ/ç/ö/ü})
     * characters to lowercase ASCII for instant diacritic-free live search across all 14 apps.
     */
    public static String foldForSearch(String input) {
        if (input == null || input.isEmpty()) return "";
        StringBuilder pre = new StringBuilder(input.length());
        for (int i = 0; i < input.length(); i++) {
            char c = input.charAt(i);
            switch (c) {
                case '\u0111': // đ
                case '\u0110': // Đ
                    pre.append('d');
                    break;
                case '\u0131': // ı (Turkish dotless i)
                case '\u0130': // İ (Turkish dotted capital I)
                    pre.append('i');
                    break;
                default:
                    pre.append(c);
                    break;
            }
        }
        String nfd = Normalizer.normalize(pre.toString(), Normalizer.Form.NFD);
        StringBuilder out = new StringBuilder(nfd.length());
        for (int i = 0; i < nfd.length(); i++) {
            char c = nfd.charAt(i);
            int type = Character.getType(c);
            if (type == Character.NON_SPACING_MARK
                    || type == Character.COMBINING_SPACING_MARK
                    || type == Character.ENCLOSING_MARK) {
                continue;
            }
            if (c >= 'A' && c <= 'Z') {
                out.append((char) (c + ('a' - 'A')));
            } else {
                out.append(Character.toLowerCase(c));
            }
        }
        return out.toString().trim();
    }

    /** Resets volatile active language state for pure-JVM unit tests. */
    public static void clearForTests() {
        activeLanguageMode = LANG_AUTO;
    }
}
