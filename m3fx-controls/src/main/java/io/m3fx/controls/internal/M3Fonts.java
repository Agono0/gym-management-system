package io.m3fx.controls.internal;

import javafx.scene.text.Font;

/**
 * Shared M3 font loader. Roboto is the M3 default typeface (Apache 2.0 / OFL); call
 * {@link #load()} once at startup. If Roboto files are bundled under
 * {@code /io/m3fx/fonts/}, they are registered; otherwise the platform sans-serif is used and the
 * theme's {@code -md-sys-typescale-*-font} lookups still resolve.
 */
public final class M3Fonts {

    private static volatile boolean loaded;

    private M3Fonts() {}

    /** Default font family used when Roboto is unavailable. */
    public static final String FALLBACK_FAMILY = "System";

    /** Family of the bundled Arabic face; use it for right-to-left locales. */
    public static final String ARABIC_FAMILY = "Noto Sans Arabic";

    /*
     * The type scale needs three weight steps, and a family name alone cannot reach them.
     *
     * JavaFX groups faces by the family name in the font file and resolves a requested weight
     * against the faces it found in that family. The bundled Roboto faces share the family
     * "Roboto" (Regular, Medium, Bold), but its weight lookup answers every request below bold
     * with the Medium face: -fx-font-weight: 400 and -fx-font-weight: 500 both render Roboto
     * Medium, and nothing reaches Regular. Noto Sans Arabic is worse: its Medium face carries
     * the family name "Noto Sans Arabic Med" in its own name table, so the Arabic family only
     * ever offers Regular and Bold.
     *
     * The stylesheet therefore names the face, not the weight. These constants are those names
     * and are the only place they appear in Java; m3fx.css repeats them in its type-scale block.
     */

    /** Latin face for 400-weight roles. */
    public static final String LATIN_REGULAR = "Roboto Regular";
    /** Latin face for 500-weight roles. */
    public static final String LATIN_MEDIUM = "Roboto Medium";
    /** Latin face for 700-weight roles. */
    public static final String LATIN_BOLD = "Roboto Bold";
    /** Arabic face for 400-weight roles. */
    public static final String ARABIC_REGULAR = ARABIC_FAMILY;
    /** Arabic face for 500-weight roles. */
    public static final String ARABIC_MEDIUM = "Noto Sans Arabic Med";
    /** Arabic face for 700-weight roles. */
    public static final String ARABIC_BOLD = "Noto Sans Arabic Bold";

    /**
     * Style class that turns on the stylesheet's right-to-left face rules. Put it on the scene
     * root for Arabic; m3fx.css re-points every Latin face at the Arabic face under it.
     */
    public static final String RTL_STYLE_CLASS = "rtl";

    /**
     * Loads bundled fonts exactly once (thread-safe). Safe to call repeatedly.
     */
    public static synchronized void load() {
        if (loaded) {
            return;
        }
        loaded = true;
        String[] candidates = {
            "/io/m3fx/fonts/Roboto-Regular.ttf",
            "/io/m3fx/fonts/Roboto-Medium.ttf",
            "/io/m3fx/fonts/Roboto-Bold.ttf",
            // Arabic faces: Roboto has no Arabic glyphs, so Arabic text was drawn by a per-machine
            // system fallback whose advance widths differ from what the label measured, which
            // pushed Arabic labels over their neighbours.
            "/io/m3fx/fonts/NotoSansArabic-Regular.ttf",
            "/io/m3fx/fonts/NotoSansArabic-Medium.ttf",
            "/io/m3fx/fonts/NotoSansArabic-Bold.ttf",
        };
        for (String path : candidates) {
            try (var stream = M3Fonts.class.getResourceAsStream(path)) {
                if (stream != null) {
                    Font.loadFont(stream, 12);
                }
            } catch (Exception ignored) {
                // Bundled font optional; fall back to system fonts.
            }
        }
    }

    /**
     * Returns {@code true} once {@link #load()} has run.
     *
     * @return whether fonts were loaded
     */
    public static boolean isLoaded() {
        return loaded;
    }
}
