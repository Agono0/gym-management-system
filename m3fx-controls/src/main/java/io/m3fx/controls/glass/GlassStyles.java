package io.m3fx.controls.glass;

import javafx.scene.Node;
import javafx.scene.paint.Color;

public final class GlassStyles {

    public static final double M3_SHAPE_MEDIUM = 16.0;

    public static final double M3_SURFACE_TINT_ALPHA = 0.92;

    public static final double M3_SURFACE_BLUR = 8.0;

    public static final double LIQUID_LAYER_TINT_ALPHA = 0.45;

    public static final double LIQUID_LAYER_BLUR = 16.0;

    public static final double GLASS_EDGE_REFRACTION = 0.02;

    public static final double GLASS_EDGE_BEVEL_WIDTH = 0.04;

    public static final double GLASS_BALANCED_TINT_ALPHA = 0.78;

    private GlassStyles() {}

    public static M3GlassPane m3Surface(Node content, Color tint) {
        GlassEffectParams params = new GlassEffectParams()
                .variant(GlassVariant.REGULAR)
                .tint(withAlpha(tint, M3_SURFACE_TINT_ALPHA))
                .in(GlassShape.RECT, M3_SHAPE_MEDIUM)
                .refraction(0)
                .bevelDepth(0)
                .bevelWidth(0)
                .frost(0)
                .aberration(0)
                .magnify(1.0)
                .nikdelvinDepth(0)
                .nikdelvinStrength(0);
        M3GlassPane pane = new M3GlassPane(content, M3_SHAPE_MEDIUM, M3_SURFACE_BLUR);
        pane.setGlassEffect(params);
        pane.setGlassOpacity(M3_SURFACE_TINT_ALPHA);
        pane.setShadow(true);
        return pane;
    }

    public static M3GlassPane liquidLayer(Node content, Color tint) {
        GlassEffectParams params = new GlassEffectParams()
                .variant(GlassVariant.REGULAR)
                .tint(withAlpha(tint, LIQUID_LAYER_TINT_ALPHA))
                .in(GlassShape.RECT, M3_SHAPE_MEDIUM);
        M3GlassPane pane = new M3GlassPane(content, M3_SHAPE_MEDIUM, LIQUID_LAYER_BLUR);
        pane.setGlassEffect(params);
        pane.setGlassOpacity(LIQUID_LAYER_TINT_ALPHA);
        pane.setShadow(true);
        return pane;
    }

    public static M3GlassPane m3GlassEdge(Node content, Color tint) {
        GlassEffectParams params = new GlassEffectParams()
                .variant(GlassVariant.REGULAR)
                .tint(withAlpha(tint, M3_SURFACE_TINT_ALPHA))
                .in(GlassShape.RECT, M3_SHAPE_MEDIUM)
                .refraction(GLASS_EDGE_REFRACTION)
                .bevelDepth(GlassRefraction.DEFAULT_BEVEL_DEPTH)
                .bevelWidth(GLASS_EDGE_BEVEL_WIDTH)
                .frost(0)
                .aberration(0)
                .magnify(1.0)
                .nikdelvinDepth(0)
                .nikdelvinStrength(0);
        M3GlassPane pane = new M3GlassPane(content, M3_SHAPE_MEDIUM, M3_SURFACE_BLUR);
        pane.setGlassEffect(params);
        pane.setGlassOpacity(M3_SURFACE_TINT_ALPHA);
        pane.setShadow(true);
        return pane;
    }

    public static M3GlassPane m3GlassBalanced(Node content, Color tint) {
        GlassEffectParams params = new GlassEffectParams()
                .variant(GlassVariant.REGULAR)
                .tint(withAlpha(tint, GLASS_BALANCED_TINT_ALPHA))
                .in(GlassShape.RECT, M3_SHAPE_MEDIUM)
                .refraction(GLASS_EDGE_REFRACTION)
                .bevelDepth(GlassRefraction.DEFAULT_BEVEL_DEPTH)
                .bevelWidth(GLASS_EDGE_BEVEL_WIDTH)
                .frost(0)
                .aberration(0)
                .magnify(1.0)
                .nikdelvinDepth(0)
                .nikdelvinStrength(0);
        M3GlassPane pane = new M3GlassPane(content, M3_SHAPE_MEDIUM, M3_SURFACE_BLUR);
        pane.setGlassEffect(params);
        pane.setGlassOpacity(GLASS_BALANCED_TINT_ALPHA);
        pane.setShadow(true);
        return pane;
    }

    public static M3GlassPane defaultSurface(Node content, Color tint) {
        return liquidLayer(content, tint);
    }

    private static Color withAlpha(Color color, double alpha) {
        if (color == null) {
            return null;
        }
        return new Color(color.getRed(), color.getGreen(), color.getBlue(), alpha);
    }
}
