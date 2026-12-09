package io.m3fx.controls.glass;

import javafx.scene.paint.Color;

public final class GlassEffectParams {

    public enum MapStyle {
        LIQUIDGL,
        SVG_DISPLACEMENT
    }

    private final GlassVariant variant;
    private final Color tint;
    private final boolean interactive;
    private final GlassShape shape;
    private final double cornerRadius;
    private final MapStyle mapStyle;
    private final double refraction;
    private final double bevelDepth;
    private final double bevelWidth;
    private final double frost;
    private final double aberration;
    private final double magnify;
    private final double nikdelvinDepth;
    private final double nikdelvinStrength;
    private final boolean fluidInteraction;
    private final double interactionRadius;
    private final double interactionStrength;
    private final double interactionViscosity;
    private final boolean tilt;
    private final double tiltFactor;
    private final double tiltEase;
    private final boolean draggable;
    private final boolean buttonMode;

    public GlassEffectParams() {
        this(GlassVariant.REGULAR, null, false, GlassShape.CAPSULE, 16.0,
                MapStyle.LIQUIDGL, GlassRefraction.DEFAULT_REFRACTION,
                GlassRefraction.DEFAULT_BEVEL_DEPTH, GlassRefraction.DEFAULT_BEVEL_WIDTH,
                0.0, 0.0, GlassRefraction.DEFAULT_MAGNIFY,
                GlassRefraction.DEFAULT_NIKDELVIN_DEPTH, GlassRefraction.DEFAULT_NIKDELVIN_STRENGTH,
                false, 0.35, 0.5, 0.65, false, 5.0, 400.0, false, false);
    }

    @SuppressWarnings("this-escape")
    private GlassEffectParams(
            GlassVariant variant, Color tint, boolean interactive, GlassShape shape,
            double cornerRadius, MapStyle mapStyle, double refraction, double bevelDepth,
            double bevelWidth, double frost, double aberration, double magnify,
            double nikdelvinDepth, double nikdelvinStrength, boolean fluidInteraction,
            double interactionRadius, double interactionStrength, double interactionViscosity,
            boolean tilt, double tiltFactor, double tiltEase, boolean draggable, boolean buttonMode) {
        this.variant = variant == null ? GlassVariant.REGULAR : variant;
        this.tint = tint;
        this.interactive = interactive;
        this.shape = shape == null ? GlassShape.CAPSULE : shape;
        this.cornerRadius = cornerRadius;
        this.mapStyle = mapStyle == null ? MapStyle.LIQUIDGL : mapStyle;
        this.refraction = refraction;
        this.bevelDepth = bevelDepth;
        this.bevelWidth = bevelWidth;
        this.frost = frost;
        this.aberration = aberration;
        this.magnify = magnify;
        this.nikdelvinDepth = nikdelvinDepth;
        this.nikdelvinStrength = nikdelvinStrength;
        this.fluidInteraction = fluidInteraction;
        this.interactionRadius = interactionRadius;
        this.interactionStrength = interactionStrength;
        this.interactionViscosity = interactionViscosity;
        this.tilt = tilt;
        this.tiltFactor = tiltFactor;
        this.tiltEase = tiltEase;
        this.draggable = draggable;
        this.buttonMode = buttonMode;
    }

    public GlassVariant variant() {
        return variant;
    }

    public Color tint() {
        return tint;
    }

    public boolean isInteractive() {
        return interactive;
    }

    public GlassShape shape() {
        return shape;
    }

    public double cornerRadius() {
        return cornerRadius;
    }

    public MapStyle mapStyle() {
        return mapStyle;
    }

    public double refraction() {
        return refraction;
    }

    public double bevelDepth() {
        return bevelDepth;
    }

    public double bevelWidth() {
        return bevelWidth;
    }

    public double frost() {
        return frost;
    }

    public double aberration() {
        return aberration;
    }

    public double magnify() {
        return magnify;
    }

    public double nikdelvinDepth() {
        return nikdelvinDepth;
    }

    public double nikdelvinStrength() {
        return nikdelvinStrength;
    }

    public boolean isFluidInteraction() {
        return fluidInteraction;
    }

    public double interactionRadius() {
        return interactionRadius;
    }

    public double interactionStrength() {
        return interactionStrength;
    }

    public double interactionViscosity() {
        return interactionViscosity;
    }

    public boolean isTilt() {
        return tilt;
    }

    public double tiltFactor() {
        return tiltFactor;
    }

    public double tiltEase() {
        return tiltEase;
    }

    public boolean isDraggable() {
        return draggable;
    }

    public boolean isButtonMode() {
        return buttonMode;
    }

    public GlassEffectParams variant(GlassVariant newVariant) {
        return copy(newVariant, shape, cornerRadius);
    }

    private GlassEffectParams copy(GlassVariant newVariant, GlassShape newShape, double radius) {
        return new GlassEffectParams(newVariant, tint, interactive, newShape, radius, mapStyle,
                refraction, bevelDepth, bevelWidth, frost, aberration, magnify, nikdelvinDepth,
                nikdelvinStrength, fluidInteraction, interactionRadius, interactionStrength,
                interactionViscosity, tilt, tiltFactor, tiltEase, draggable, buttonMode);
    }

    public GlassEffectParams tint(Color tintColor) {
        return new GlassEffectParams(variant, tintColor, interactive, shape, cornerRadius,
                mapStyle, refraction, bevelDepth, bevelWidth, frost, aberration, magnify,
                nikdelvinDepth, nikdelvinStrength, fluidInteraction, interactionRadius,
                interactionStrength, interactionViscosity, tilt, tiltFactor, tiltEase, draggable,
                buttonMode);
    }

    public GlassEffectParams interactive() {
        return new GlassEffectParams(variant, tint, true, shape, cornerRadius, mapStyle,
                refraction, bevelDepth, bevelWidth, frost, aberration, magnify,
                nikdelvinDepth, nikdelvinStrength, fluidInteraction, interactionRadius,
                interactionStrength, interactionViscosity, tilt, tiltFactor, tiltEase, draggable,
                buttonMode);
    }

    public GlassEffectParams in(GlassShape newShape, double radius) {
        return copy(variant, newShape, radius);
    }

    public GlassEffectParams mapStyle(MapStyle newMapStyle) {
        return new GlassEffectParams(variant, tint, interactive, shape, cornerRadius,
                newMapStyle == null ? mapStyle : newMapStyle, refraction, bevelDepth, bevelWidth,
                frost, aberration, magnify, nikdelvinDepth, nikdelvinStrength, fluidInteraction,
                interactionRadius, interactionStrength, interactionViscosity, tilt, tiltFactor,
                tiltEase, draggable, buttonMode);
    }

    public GlassEffectParams refraction(double value) {
        return new GlassEffectParams(variant, tint, interactive, shape, cornerRadius,
                mapStyle, value, bevelDepth, bevelWidth, frost, aberration, magnify,
                nikdelvinDepth, nikdelvinStrength, fluidInteraction, interactionRadius,
                interactionStrength, interactionViscosity, tilt, tiltFactor, tiltEase, draggable,
                buttonMode);
    }

    public GlassEffectParams bevelDepth(double value) {
        return new GlassEffectParams(variant, tint, interactive, shape, cornerRadius,
                mapStyle, refraction, value, bevelWidth, frost, aberration, magnify,
                nikdelvinDepth, nikdelvinStrength, fluidInteraction, interactionRadius,
                interactionStrength, interactionViscosity, tilt, tiltFactor, tiltEase, draggable,
                buttonMode);
    }

    public GlassEffectParams bevelWidth(double value) {
        return new GlassEffectParams(variant, tint, interactive, shape, cornerRadius,
                mapStyle, refraction, bevelDepth, value, frost, aberration, magnify,
                nikdelvinDepth, nikdelvinStrength, fluidInteraction, interactionRadius,
                interactionStrength, interactionViscosity, tilt, tiltFactor, tiltEase, draggable,
                buttonMode);
    }

    public GlassEffectParams frost(double value) {
        return new GlassEffectParams(variant, tint, interactive, shape, cornerRadius,
                mapStyle, refraction, bevelDepth, bevelWidth, value, aberration, magnify,
                nikdelvinDepth, nikdelvinStrength, fluidInteraction, interactionRadius,
                interactionStrength, interactionViscosity, tilt, tiltFactor, tiltEase, draggable,
                buttonMode);
    }

    public GlassEffectParams aberration(double value) {
        return new GlassEffectParams(variant, tint, interactive, shape, cornerRadius,
                mapStyle, refraction, bevelDepth, bevelWidth, frost, value, magnify,
                nikdelvinDepth, nikdelvinStrength, fluidInteraction, interactionRadius,
                interactionStrength, interactionViscosity, tilt, tiltFactor, tiltEase, draggable,
                buttonMode);
    }

    public GlassEffectParams magnify(double value) {
        return new GlassEffectParams(variant, tint, interactive, shape, cornerRadius,
                mapStyle, refraction, bevelDepth, bevelWidth, frost, aberration, value,
                nikdelvinDepth, nikdelvinStrength, fluidInteraction, interactionRadius,
                interactionStrength, interactionViscosity, tilt, tiltFactor, tiltEase, draggable,
                buttonMode);
    }

    public GlassEffectParams nikdelvinDepth(double value) {
        return new GlassEffectParams(variant, tint, interactive, shape, cornerRadius,
                mapStyle, refraction, bevelDepth, bevelWidth, frost, aberration, magnify,
                value, nikdelvinStrength, fluidInteraction, interactionRadius,
                interactionStrength, interactionViscosity, tilt, tiltFactor, tiltEase, draggable,
                buttonMode);
    }

    public GlassEffectParams nikdelvinStrength(double value) {
        return new GlassEffectParams(variant, tint, interactive, shape, cornerRadius,
                mapStyle, refraction, bevelDepth, bevelWidth, frost, aberration, magnify,
                nikdelvinDepth, value, fluidInteraction, interactionRadius,
                interactionStrength, interactionViscosity, tilt, tiltFactor, tiltEase, draggable,
                buttonMode);
    }

    public GlassEffectParams fluidInteraction(boolean enabled) {
        return new GlassEffectParams(variant, tint, interactive, shape, cornerRadius,
                mapStyle, refraction, bevelDepth, bevelWidth, frost, aberration, magnify,
                nikdelvinDepth, nikdelvinStrength, enabled, interactionRadius,
                interactionStrength, interactionViscosity, tilt, tiltFactor, tiltEase, draggable,
                buttonMode);
    }

    public GlassEffectParams fluidInteraction(double reach, double strength, double viscosity) {
        return new GlassEffectParams(variant, tint, interactive, shape, cornerRadius,
                mapStyle, refraction, bevelDepth, bevelWidth, frost, aberration, magnify,
                nikdelvinDepth, nikdelvinStrength, true, reach, strength, viscosity,
                tilt, tiltFactor, tiltEase, draggable, buttonMode);
    }

    public GlassEffectParams interactionRadius(double value) {
        return new GlassEffectParams(variant, tint, interactive, shape, cornerRadius,
                mapStyle, refraction, bevelDepth, bevelWidth, frost, aberration, magnify,
                nikdelvinDepth, nikdelvinStrength, fluidInteraction, value,
                interactionStrength, interactionViscosity, tilt, tiltFactor, tiltEase, draggable,
                buttonMode);
    }

    public GlassEffectParams tilt(boolean enabled) {
        return new GlassEffectParams(variant, tint, interactive, shape, cornerRadius,
                mapStyle, refraction, bevelDepth, bevelWidth, frost, aberration, magnify,
                nikdelvinDepth, nikdelvinStrength, fluidInteraction, interactionRadius,
                interactionStrength, interactionViscosity, enabled, tiltFactor, tiltEase, draggable,
                buttonMode);
    }

    public GlassEffectParams tilt(double factor, double ease) {
        return new GlassEffectParams(variant, tint, interactive, shape, cornerRadius,
                mapStyle, refraction, bevelDepth, bevelWidth, frost, aberration, magnify,
                nikdelvinDepth, nikdelvinStrength, fluidInteraction, interactionRadius,
                interactionStrength, interactionViscosity, true, factor, ease, draggable,
                buttonMode);
    }

    public GlassEffectParams draggable(boolean enabled) {
        return new GlassEffectParams(variant, tint, interactive, shape, cornerRadius,
                mapStyle, refraction, bevelDepth, bevelWidth, frost, aberration, magnify,
                nikdelvinDepth, nikdelvinStrength, fluidInteraction, interactionRadius,
                interactionStrength, interactionViscosity, tilt, tiltFactor, tiltEase, enabled,
                buttonMode);
    }

    public GlassEffectParams asButton() {
        return new GlassEffectParams(variant, tint, true, shape, cornerRadius,
                mapStyle, refraction, bevelDepth, bevelWidth, frost, aberration, magnify,
                nikdelvinDepth, nikdelvinStrength, fluidInteraction, interactionRadius,
                interactionStrength, interactionViscosity, tilt, tiltFactor, tiltEase, draggable,
                true);
    }
}
