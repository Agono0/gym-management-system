package io.m3fx.controls.internal;

import io.m3fx.core.token.TypeScale;
import javafx.geometry.NodeOrientation;
import javafx.scene.Node;
import javafx.scene.text.Font;
import javafx.scene.text.FontWeight;

public final class M3Fonts {

    private static volatile boolean loaded;

    private M3Fonts() {}

    public static final String FALLBACK_FAMILY = "System";

    public static final String ARABIC_FAMILY = "Cairo";


    public static final String LATIN_REGULAR = "Roboto Regular";
    public static final String LATIN_MEDIUM = "Roboto Medium";
    public static final String LATIN_BOLD = "Roboto Bold";
    public static final String ARABIC_REGULAR = ARABIC_FAMILY;
    public static final String ARABIC_MEDIUM = "Cairo Medium";
    public static final String ARABIC_BOLD = "Cairo Bold";

    public static final String RTL_STYLE_CLASS = "rtl";

    public static String arabicFaceFor(FontWeight weight) {
        if (weight == FontWeight.BOLD || weight == FontWeight.EXTRA_BOLD || weight == FontWeight.BLACK) {
            return ARABIC_BOLD;
        }
        if (weight == FontWeight.MEDIUM || weight == FontWeight.SEMI_BOLD) {
            return ARABIC_MEDIUM;
        }
        return ARABIC_REGULAR;
    }

    public static Font face(Node node, FontWeight weight, double size) {
        return Font.font(
                isRtl(node) ? arabicFaceFor(weight) : TypeScale.DEFAULT_FAMILY, weight, size);
    }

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

    public static synchronized void load() {
        if (loaded) {
            return;
        }
        loaded = true;
        String[] candidates = {
            "/io/m3fx/fonts/Roboto-Regular.ttf",
            "/io/m3fx/fonts/Roboto-Medium.ttf",
            "/io/m3fx/fonts/Roboto-Bold.ttf",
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
            }
        }
    }

    public static boolean isLoaded() {
        return loaded;
    }
}
