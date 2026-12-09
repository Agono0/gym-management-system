package io.m3fx.controls.internal;

import io.m3fx.core.token.TypeScale;
import javafx.geometry.NodeOrientation;
import javafx.scene.Node;
import javafx.scene.text.Font;
import javafx.scene.text.FontWeight;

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

    /**
     * Family of the bundled Arabic face; use it for right-to-left locales. Cairo is the face
     * Arabic web interfaces are set in, so it is the one a reader already finds familiar.
     */
    public static final String ARABIC_FAMILY = "Cairo";

    /*
     * The type scale needs three weight steps, and a family name alone cannot reach them.
     *
     * JavaFX groups faces by the family name in the font file and resolves a requested weight
     * against the faces it found in that family. The bundled Roboto faces share the family
     * "Roboto" (Regular, Medium, Bold), but its weight lookup answers every request below bold
     * with the Medium face: -fx-font-weight: 400 and -fx-font-weight: 500 both render Roboto
     * Medium, and nothing reaches Regular. The Arabic faces carry their weight in the family
     * name too, so the Arabic family is named per weight rather than asked for a weight.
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
    public static final String ARABIC_MEDIUM = "Cairo Medium";
    /** Arabic face for 700-weight roles. */
    public static final String ARABIC_BOLD = "Cairo Bold";

    /**
     * Style class that turns on the stylesheet's right-to-left face rules. Put it on the scene
     * root for Arabic; m3fx.css re-points every Latin face at the Arabic face under it.
     */
    public static final String RTL_STYLE_CLASS = "rtl";

    /**
     * Arabic face name for a weight. The Arabic faces carry their weight in the family name, so a
     * weight alone cannot reach them.
     *
     * @param weight the requested weight
     * @return the bundled Arabic family for that weight
     */
    public static String arabicFaceFor(FontWeight weight) {
        if (weight == FontWeight.BOLD || weight == FontWeight.EXTRA_BOLD || weight == FontWeight.BLACK) {
            return ARABIC_BOLD;
        }
        if (weight == FontWeight.MEDIUM || weight == FontWeight.SEMI_BOLD) {
            return ARABIC_MEDIUM;
        }
        return ARABIC_REGULAR;
    }

    /**
     * The theme face at a size: the Latin family the stylesheet names, or the Arabic family when
     * the node is laid out right-to-left.
     *
     * <p>Canvas text cannot inherit a CSS face, so a component that draws its own text asks here at
     * draw time instead of naming a family. The node's effective orientation is only meaningful
     * once it is in the scene graph, which is why this is asked per draw and not stored in a
     * constant. Left-to-right keeps {@code TypeScale.DEFAULT_FAMILY} and the requested weight, so
     * Latin rendering is unchanged.
     *
     * @param node the node whose orientation decides the face, may be {@code null} for Latin
     * @param weight the requested weight
     * @param size the font size in px
     * @return the font to draw with
     */
    public static Font face(Node node, FontWeight weight, double size) {
        return Font.font(
                isRtl(node) ? arabicFaceFor(weight) : TypeScale.DEFAULT_FAMILY, weight, size);
    }

    /**
     * Whether a node reads right to left: its effective orientation is RTL, or it sits under a
     * node carrying the {@link #RTL_STYLE_CLASS} the stylesheet keys its Arabic faces off.
     *
     * <p>Both signals are honoured because they arrive at different times: an app that sets
     * {@code nodeOrientation} on its scene root reaches a node through inheritance, while one
     * that only toggles the style class reaches it through the parent chain, which is all a
     * canvas draw can see.
     *
     * @param node the node to test, may be {@code null}
     * @return true when text in this node should be drawn in an Arabic face
     */
    public static boolean isRtl(Node node) {
        if (node == null) {
            return false;
        }
        if (node.getEffectiveNodeOrientation() == NodeOrientation.RIGHT_TO_LEFT) {
            return true;
        }
        for (Node n = node; n != null; n = n.getParent()) {
            if (n.getStyleClass().contains(RTL_STYLE_CLASS)) {
                return true;
            }
        }
        return false;
    }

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
            "/io/m3fx/fonts/Cairo-Regular.ttf",
            "/io/m3fx/fonts/Cairo-Medium.ttf",
            "/io/m3fx/fonts/Cairo-Bold.ttf",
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
