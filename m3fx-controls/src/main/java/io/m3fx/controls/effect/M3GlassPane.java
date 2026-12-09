package io.m3fx.controls.effect;

import javafx.scene.Node;

@SuppressWarnings("this-escape")
public class M3GlassPane extends io.m3fx.controls.glass.M3GlassPane {

    public M3GlassPane() {
        this(null);
    }

    public M3GlassPane(Node content) {
        super(content);
        setBlurRadius(16.0);
        setCornerRadius(16.0);
        setGlassOpacity(io.m3fx.controls.glass.GlassStyles.LIQUID_LAYER_TINT_ALPHA);
    }

    public M3GlassPane(Node content, double cornerRadius, double blurRadius) {
        super(content, cornerRadius, blurRadius);
    }
}
