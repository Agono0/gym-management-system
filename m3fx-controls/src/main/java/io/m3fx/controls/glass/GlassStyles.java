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

    /** Option C: refraction strength, twice the Liquid Glass default so the thin edge reads. */
    public static final double GLASS_EDGE_REFRACTION = 0.02;

    /** Option C: bevel width as a fraction of the shorter side, so the band stays at the rim. */
    public static final double GLASS_EDGE_BEVEL_WIDTH = 0.04;

    /**
     * Option D: the wash that lets the glass read. Below the 0.90 legibility floor on purpose,
     * because at 0.92 the rim optics are invisible and the treatment is the plain M3 surface.
     */
    public static final double GLASS_BALANCED_TINT_ALPHA = 0.78;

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

    /**
     * Option C: A's tonal wash with the glass confined to the rim. The surface keeps option A's
     * 0.92 wash, its 8px blur and its M3 shadow, so body text sits on one contrast no matter what
     * is behind it, and adds refraction and the bevel only inside a band 4% of the shorter side
     * wide at the rim. Nothing distorts the middle of the surface, where the text is.
     *
     * <p>This is the treatment for a project that wants glass to still read as glass while
     * holding M3's legibility: the optics are decoration on the edge, not a lens over the copy.
     *
     * @param content the content shown on the surface, may be {@code null}
     * @param tint the M3 surface color the wash is drawn from, may be {@code null} for untinted
     * @return a configured glass pane
     */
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

    /**
     * Option D: C's rim glass over a lighter wash, 0.78 instead of 0.92. This is the treatment
     * that can read as glass and still hold text: the backdrop shows through enough for the rim
     * and the surface tone to be visible, and the optics stay in the 4% band at the rim so nothing
     * distorts the middle of the surface.
     *
     * <p>It sits deliberately below the 0.90 floor the plain surface keeps, which is why it is a
     * separate preset and not a tweak of {@link #m3Surface}: the trade is the point.
     *
     * @param content the content shown on the surface, may be {@code null}
     * @param tint the M3 surface color the wash is drawn from, may be {@code null} for untinted
     * @return a configured glass pane
     */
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

    /**
     * The default surface for a card: {@link #liquidLayer}, preset B, the preset the project ships.
     * Two conditions travel with it: it is used sparingly, and text that crosses it has to hold.
     * Use {@link #m3Surface} instead where a surface must not depend on its backdrop at all, and
     * leave a surface flat where nothing sits behind it, because glass over a flat fill is a tinted
     * card pretending to be glass.
     *
     * @param content the content shown on the surface, may be {@code null}
     * @param tint the M3 surface color the wash is drawn from, may be {@code null} for untinted
     * @return a configured glass pane
     */
    public static M3GlassPane defaultSurface(Node content, Color tint) {
        return liquidLayer(content, tint);
    }

    /** Returns the color at the given alpha, or {@code null} when the color is {@code null}. */
    private static Color withAlpha(Color color, double alpha) {
        if (color == null) {
            return null;
        }
        return new Color(color.getRed(), color.getGreen(), color.getBlue(), alpha);
    }
}
