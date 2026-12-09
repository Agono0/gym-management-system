package io.m3fx.controls.glass;

import javafx.beans.DefaultProperty;
import javafx.beans.property.BooleanProperty;
import javafx.beans.property.DoubleProperty;
import javafx.beans.property.ObjectProperty;
import javafx.beans.property.SimpleBooleanProperty;
import javafx.beans.property.SimpleDoubleProperty;
import javafx.beans.property.SimpleObjectProperty;
import javafx.collections.ObservableList;
import javafx.scene.Node;
import javafx.scene.control.Control;
import javafx.scene.control.Label;
import javafx.scene.control.Skin;
import javafx.scene.layout.StackPane;
import javafx.scene.paint.Color;

@SuppressWarnings("this-escape")
@DefaultProperty("glassChildren")
public class M3GlassPane extends Control {

    public static final double SATURATION_AUTO = -1.0;

    private final ObjectProperty<GlassEffectParams> effect =
            new SimpleObjectProperty<>(this, "effect");
    private final ObjectProperty<GlassVariant> variant =
            new SimpleObjectProperty<>(this, "variant", GlassVariant.REGULAR);
    private final ObjectProperty<Color> tint = new SimpleObjectProperty<>(this, "tint");
    private final ObjectProperty<GlassShape> shape =
            new SimpleObjectProperty<>(this, "shape", GlassShape.CAPSULE);
    private final BooleanProperty interactive =
            new SimpleBooleanProperty(this, "interactive", false);
    private final BooleanProperty shadow = new SimpleBooleanProperty(this, "shadow", true);
    private final DoubleProperty blurRadius = new SimpleDoubleProperty(this, "blurRadius", 16.0);
    private final DoubleProperty cornerRadius = new SimpleDoubleProperty(this, "cornerRadius", 16.0);
    private final DoubleProperty glassOpacity = new SimpleDoubleProperty(this, "glassOpacity",
            GlassStyles.LIQUID_LAYER_TINT_ALPHA);
    private final DoubleProperty refraction =
            new SimpleDoubleProperty(this, "refraction", GlassRefraction.DEFAULT_REFRACTION);
    private final DoubleProperty specular = new SimpleDoubleProperty(this, "specular", 0.35);
    private final DoubleProperty specularAngle = new SimpleDoubleProperty(this, "specularAngle", 110.0);
    private final DoubleProperty saturation =
            new SimpleDoubleProperty(this, "saturation", SATURATION_AUTO);

    private final ObjectProperty<GlassEffectParams.MapStyle> mapStyle =
            new SimpleObjectProperty<>(this, "mapStyle", GlassEffectParams.MapStyle.LIQUIDGL);
    private final DoubleProperty bevelDepth =
            new SimpleDoubleProperty(this, "bevelDepth", GlassRefraction.DEFAULT_BEVEL_DEPTH);
    private final DoubleProperty bevelWidth =
            new SimpleDoubleProperty(this, "bevelWidth", GlassRefraction.DEFAULT_BEVEL_WIDTH);
    private final DoubleProperty frost = new SimpleDoubleProperty(this, "frost", 0.0);
    private final DoubleProperty aberration = new SimpleDoubleProperty(this, "aberration", 0.0);
    private final DoubleProperty magnify =
            new SimpleDoubleProperty(this, "magnify", GlassRefraction.DEFAULT_MAGNIFY);
    private final DoubleProperty nikdelvinDepth =
            new SimpleDoubleProperty(this, "nikdelvinDepth", GlassRefraction.DEFAULT_NIKDELVIN_DEPTH);
    private final DoubleProperty nikdelvinStrength =
            new SimpleDoubleProperty(this, "nikdelvinStrength", GlassRefraction.DEFAULT_NIKDELVIN_STRENGTH);
    private final BooleanProperty fluidInteraction =
            new SimpleBooleanProperty(this, "fluidInteraction", false);
    private final DoubleProperty interactionRadius =
            new SimpleDoubleProperty(this, "interactionRadius", 0.35);
    private final DoubleProperty interactionStrength =
            new SimpleDoubleProperty(this, "interactionStrength", 0.5);
    private final DoubleProperty interactionViscosity =
            new SimpleDoubleProperty(this, "interactionViscosity", 0.65);

    private final BooleanProperty tilt = new SimpleBooleanProperty(this, "tilt", false);
    private final DoubleProperty tiltFactor = new SimpleDoubleProperty(this, "tiltFactor", 5.0);
    private final DoubleProperty tiltEase = new SimpleDoubleProperty(this, "tiltEase", 400.0);

    private final BooleanProperty draggable = new SimpleBooleanProperty(this, "draggable", false);
    private final BooleanProperty buttonMode = new SimpleBooleanProperty(this, "buttonMode", false);

    final StackPane contentBox = new StackPane();

    public M3GlassPane() {
        this(null, 16.0, 16.0);
    }

    public M3GlassPane(Node content) {
        this(content, 16.0, 16.0);
    }

    public M3GlassPane(Node content, double cornerRadius, double blurRadius) {
        getStyleClass().addAll("m3-glass-pane", "glass-pane");
        setCornerRadius(cornerRadius);
        setBlurRadius(blurRadius);
        if (content != null) {
            setContent(content);
        }
        setAccessibleRole(javafx.scene.AccessibleRole.PARENT);
    }

    public static M3GlassPane regular() {
        M3GlassPane pane = new M3GlassPane();
        pane.setVariant(GlassVariant.REGULAR);
        pane.setBlurRadius(16.0);
        return pane;
    }

    public static M3GlassPane clear() {
        M3GlassPane pane = new M3GlassPane();
        pane.setVariant(GlassVariant.CLEAR);
        pane.setBlurRadius(4.0);
        return pane;
    }

    public static M3GlassPane interactive() {
        M3GlassPane pane = new M3GlassPane();
        pane.setInteractive(true);
        pane.setFluidInteraction(true);
        pane.setTilt(true);
        return pane;
    }

    public static M3GlassPane button(String text) {
        Label label = new Label(text);
        M3GlassPane pane = new M3GlassPane(label);
        pane.setButtonMode(true);
        pane.setInteractive(true);
        pane.setGlassShape(GlassShape.CAPSULE);
        pane.getStyleClass().add("liquid-glass-button");
        return pane;
    }

    public static M3GlassPane of(GlassEffectParams params) {
        M3GlassPane pane = new M3GlassPane();
        if (params != null) {
            pane.setGlassEffect(params);
        }
        return pane;
    }

    @Override
    protected Skin<?> createDefaultSkin() {
        return new GlassPaneSkin(this);
    }

    public ObjectProperty<GlassEffectParams> glassEffectProperty() {
        return effect;
    }

    public GlassEffectParams getGlassEffect() {
        return effect.get();
    }

    public void setGlassEffect(GlassEffectParams params) {
        effect.set(params);
        if (params != null) {
            setVariant(params.variant());
            setTint(params.tint());
            setInteractive(params.isInteractive());
            setGlassShape(params.shape());
            setCornerRadius(params.cornerRadius());
            setMapStyle(params.mapStyle());
            setRefraction(params.refraction());
            setBevelDepth(params.bevelDepth());
            setBevelWidth(params.bevelWidth());
            setFrost(params.frost());
            setAberration(params.aberration());
            setMagnify(params.magnify());
            setNikdelvinDepth(params.nikdelvinDepth());
            setNikdelvinStrength(params.nikdelvinStrength());
            setFluidInteraction(params.isFluidInteraction());
            setInteractionRadius(params.interactionRadius());
            setInteractionStrength(params.interactionStrength());
            setInteractionViscosity(params.interactionViscosity());
            setTilt(params.isTilt());
            setTiltFactor(params.tiltFactor());
            setTiltEase(params.tiltEase());
            setDraggable(params.isDraggable());
            setButtonMode(params.isButtonMode());
        }
    }

    public ObjectProperty<GlassVariant> variantProperty() {
        return variant;
    }

    public GlassVariant getVariant() {
        return variant.get();
    }

    public void setVariant(GlassVariant newVariant) {
        variant.set(newVariant == null ? GlassVariant.REGULAR : newVariant);
    }

    public ObjectProperty<Color> tintProperty() {
        return tint;
    }

    public Color getTint() {
        return tint.get();
    }

    public void setTint(Color newTint) {
        tint.set(newTint);
    }

    public ObjectProperty<GlassShape> glassShapeProperty() {
        return shape;
    }

    public GlassShape getGlassShape() {
        return shape.get();
    }

    public void setGlassShape(GlassShape newShape) {
        shape.set(newShape == null ? GlassShape.CAPSULE : newShape);
    }

    public BooleanProperty interactiveProperty() {
        return interactive;
    }

    public boolean isInteractive() {
        return interactive.get();
    }

    public void setInteractive(boolean newInteractive) {
        interactive.set(newInteractive);
    }

    public BooleanProperty shadowProperty() {
        return shadow;
    }

    public boolean isShadow() {
        return shadow.get();
    }

    public void setShadow(boolean newShadow) {
        shadow.set(newShadow);
    }

    public DoubleProperty blurRadiusProperty() {
        return blurRadius;
    }

    public double getBlurRadius() {
        return blurRadius.get();
    }

    public void setBlurRadius(double newRadius) {
        blurRadius.set(newRadius);
    }

    public DoubleProperty cornerRadiusProperty() {
        return cornerRadius;
    }

    public double getCornerRadius() {
        return cornerRadius.get();
    }

    public void setCornerRadius(double newRadius) {
        cornerRadius.set(newRadius);
    }

    public DoubleProperty glassOpacityProperty() {
        return glassOpacity;
    }

    public double getGlassOpacity() {
        return glassOpacity.get();
    }

    public void setGlassOpacity(double newOpacity) {
        glassOpacity.set(newOpacity);
    }

    public DoubleProperty refractionProperty() {
        return refraction;
    }

    public double getRefraction() {
        return refraction.get();
    }

    public void setRefraction(double newRefraction) {
        refraction.set(newRefraction);
    }

    public ObjectProperty<GlassEffectParams.MapStyle> mapStyleProperty() {
        return mapStyle;
    }

    public GlassEffectParams.MapStyle getMapStyle() {
        return mapStyle.get();
    }

    public void setMapStyle(GlassEffectParams.MapStyle newMapStyle) {
        mapStyle.set(newMapStyle == null ? GlassEffectParams.MapStyle.LIQUIDGL : newMapStyle);
    }

    public DoubleProperty bevelDepthProperty() {
        return bevelDepth;
    }

    public double getBevelDepth() {
        return bevelDepth.get();
    }

    public void setBevelDepth(double newDepth) {
        bevelDepth.set(newDepth);
    }

    public DoubleProperty bevelWidthProperty() {
        return bevelWidth;
    }

    public double getBevelWidth() {
        return bevelWidth.get();
    }

    public void setBevelWidth(double newWidth) {
        bevelWidth.set(newWidth);
    }

    public DoubleProperty frostProperty() {
        return frost;
    }

    public double getFrost() {
        return frost.get();
    }

    public void setFrost(double newFrost) {
        frost.set(newFrost);
    }

    public DoubleProperty aberrationProperty() {
        return aberration;
    }

    public double getAberration() {
        return aberration.get();
    }

    public void setAberration(double newAberration) {
        aberration.set(newAberration);
    }

    public DoubleProperty magnifyProperty() {
        return magnify;
    }

    public double getMagnify() {
        return magnify.get();
    }

    public void setMagnify(double newMagnify) {
        magnify.set(newMagnify);
    }

    public DoubleProperty nikdelvinDepthProperty() {
        return nikdelvinDepth;
    }

    public double getNikdelvinDepth() {
        return nikdelvinDepth.get();
    }

    public void setNikdelvinDepth(double newDepth) {
        nikdelvinDepth.set(newDepth);
    }

    public DoubleProperty nikdelvinStrengthProperty() {
        return nikdelvinStrength;
    }

    public double getNikdelvinStrength() {
        return nikdelvinStrength.get();
    }

    public void setNikdelvinStrength(double newStrength) {
        nikdelvinStrength.set(newStrength);
    }

    public BooleanProperty fluidInteractionProperty() {
        return fluidInteraction;
    }

    public boolean isFluidInteraction() {
        return fluidInteraction.get();
    }

    public void setFluidInteraction(boolean enabled) {
        fluidInteraction.set(enabled);
    }

    public DoubleProperty interactionRadiusProperty() {
        return interactionRadius;
    }

    public double getInteractionRadius() {
        return interactionRadius.get();
    }

    public void setInteractionRadius(double newRadius) {
        interactionRadius.set(newRadius);
    }

    public DoubleProperty interactionStrengthProperty() {
        return interactionStrength;
    }

    public double getInteractionStrength() {
        return interactionStrength.get();
    }

    public void setInteractionStrength(double newStrength) {
        interactionStrength.set(newStrength);
    }

    public DoubleProperty interactionViscosityProperty() {
        return interactionViscosity;
    }

    public double getInteractionViscosity() {
        return interactionViscosity.get();
    }

    public void setInteractionViscosity(double newViscosity) {
        interactionViscosity.set(newViscosity);
    }

    public BooleanProperty tiltProperty() {
        return tilt;
    }

    public boolean isTilt() {
        return tilt.get();
    }

    public void setTilt(boolean enabled) {
        tilt.set(enabled);
    }

    public DoubleProperty tiltFactorProperty() {
        return tiltFactor;
    }

    public double getTiltFactor() {
        return tiltFactor.get();
    }

    public void setTiltFactor(double newFactor) {
        tiltFactor.set(newFactor);
    }

    public DoubleProperty tiltEaseProperty() {
        return tiltEase;
    }

    public double getTiltEase() {
        return tiltEase.get();
    }

    public void setTiltEase(double newEase) {
        tiltEase.set(newEase);
    }

    public BooleanProperty draggableProperty() {
        return draggable;
    }

    public boolean isDraggable() {
        return draggable.get();
    }

    public void setDraggable(boolean enabled) {
        draggable.set(enabled);
    }

    public BooleanProperty buttonModeProperty() {
        return buttonMode;
    }

    public boolean isButtonMode() {
        return buttonMode.get();
    }

    public void setButtonMode(boolean enabled) {
        buttonMode.set(enabled);
    }

    public DoubleProperty specularProperty() {
        return specular;
    }

    public double getSpecular() {
        return specular.get();
    }

    public void setSpecular(double newSpecular) {
        specular.set(newSpecular);
    }

    public DoubleProperty specularAngleProperty() {
        return specularAngle;
    }

    public double getSpecularAngle() {
        return specularAngle.get();
    }

    public void setSpecularAngle(double newSpecularAngle) {
        specularAngle.set(newSpecularAngle);
    }

    public DoubleProperty saturationProperty() {
        return saturation;
    }

    public double getSaturation() {
        return saturation.get();
    }

    public void setSaturation(double newSaturation) {
        saturation.set(newSaturation);
    }

    public StackPane getContentBox() {
        return contentBox;
    }

    public ObservableList<Node> getGlassChildren() {
        return contentBox.getChildren();
    }

    public Node getContent() {
        return contentBox.getChildren().isEmpty() ? null : contentBox.getChildren().get(0);
    }

    public void setContent(Node node) {
        contentBox.getChildren().setAll(node);
    }

    public void invalidateBackdrop() {
        requestLayout();
        Skin<?> skin = getSkin();
        if (skin instanceof GlassPaneSkin glassSkin) {
            glassSkin.invalidateBackdrop();
        }
    }
}
