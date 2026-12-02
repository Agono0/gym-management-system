package io.m3fx.controls.glass;

import javafx.scene.Node;
import javafx.scene.paint.Color;

/**
 * Two named treatments for a glass surface, kept side by side so the choice between them can be
 * made from renders instead of from an argument.
 *
 * <p>{@link #m3Surface(Node, Color)} is option A: the surface is treated as a Material 3
 * container. Translucency is a light tonal wash over the backdrop and depth comes from M3
 * elevation (the drop shadow), not from optics. Refraction, bevel, aberration, magnification and
 * the Nikdelvin rim are all zero, so nothing in the surface distorts or smears what is behind it.
 * This is the option that can honestly be described as an exact M3 match.
 *
 * <p>{@link #liquidLayer(Node, Color)} is option B: the Liquid Glass pipeline is kept as it is
 * (16px blur, refraction, specular rim) and only tinted with an M3 surface color so it sits in
 * the theme. The look stays distinctive, and the project is then "M3 Expressive plus a glass
 * layer" rather than an exact M3 match.
 *
 * <p>Both presets take the tint from the caller because the theme owns the color: pass
 * {@code theme.get(ColorRole.SURFACE_CONTAINER)} for the surface a glass card sits on.
 *
 * <p>Renders of both, at 100% and 200% text scale, come from {@code ./gradlew glassAb}
 * ({@code com.gym.tools.GlassAbShooter}).
 */
public final class GlassStyles {

    /** M3 shape token, medium: both presets use it so only the treatment differs between them. */
    public static final double M3_SHAPE_MEDIUM = 16.0;

    /** Option A: alpha of the tonal wash. High enough that body text stays legible on any backdrop. */
    public static final double M3_SURFACE_TINT_ALPHA = 0.92;

    /** Option A: backdrop blur in px. Just enough to soften the edges behind the surface. */
    public static final double M3_SURFACE_BLUR = 8.0;

    /** Option B: alpha of the tint laid over the Liquid Glass pipeline. */
    public static final double LIQUID_LAYER_TINT_ALPHA = 0.45;

    /** Option B: backdrop blur in px, the Liquid Glass {@code regular} value. */
    public static final double LIQUID_LAYER_BLUR = 16.0;

    private GlassStyles() {}

    /**
     * Option A: an M3 surface with a tonal wash. No refraction, no bevel, no aberration, no
     * magnification, no rim highlight, and a shadow for elevation.
     *
     * @param content the content shown on the surface, may be {@code null}
     * @param tint the M3 surface color the wash is drawn from, may be {@code null} for untinted
     * @return a configured glass pane
     */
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

    /**
     * Option B: the Liquid Glass surface, tinted into the M3 theme. Keeps the blur, the
     * refraction bezel and the specular rim.
     *
     * @param content the content shown on the surface, may be {@code null}
     * @param tint the M3 surface color the glass is tinted with, may be {@code null} for untinted
     * @return a configured glass pane
     */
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

    /** Returns the color at the given alpha, or {@code null} when the color is {@code null}. */
    private static Color withAlpha(Color color, double alpha) {
        if (color == null) {
            return null;
        }
        return new Color(color.getRed(), color.getGreen(), color.getBlue(), alpha);
    }
}
