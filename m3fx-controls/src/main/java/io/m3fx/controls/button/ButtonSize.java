package io.m3fx.controls.button;

import io.m3fx.core.token.ShapeTokens;
import io.m3fx.core.token.TypeRole;
import io.m3fx.core.token.TypeScale;

public enum ButtonSize {

    EXTRA_SMALL("xs", 32, 20, 12, 12, 4, TypeScale.LABEL_LARGE, ShapeTokens.MEDIUM, 8, 1),

    SMALL("s", 40, 20, 16, 16, 8, TypeScale.LABEL_LARGE, ShapeTokens.MEDIUM, 8, 1),

    MEDIUM("m", 56, 24, 24, 24, 8, TypeScale.TITLE_MEDIUM, ShapeTokens.LARGE, 12, 1),

    LARGE("l", 96, 32, 48, 48, 12, TypeScale.HEADLINE_SMALL, ShapeTokens.EXTRA_LARGE, 16, 2),

    EXTRA_LARGE("xl", 136, 40, 64, 64, 16, TypeScale.HEADLINE_LARGE, ShapeTokens.EXTRA_LARGE, 16, 3);

    private final String suffix;
    private final double height;
    private final double iconSize;
    private final double leadingSpace;
    private final double trailingSpace;
    private final double iconLabelSpace;
    private final TypeRole labelRole;
    private final double squareCorner;
    private final double pressedCorner;
    private final double outlineWidth;

    ButtonSize(
            String suffix,
            double height,
            double iconSize,
            double leadingSpace,
            double trailingSpace,
            double iconLabelSpace,
            TypeRole labelRole,
            double squareCorner,
            double pressedCorner,
            double outlineWidth) {
        this.suffix = suffix;
        this.height = height;
        this.iconSize = iconSize;
        this.leadingSpace = leadingSpace;
        this.trailingSpace = trailingSpace;
        this.iconLabelSpace = iconLabelSpace;
        this.labelRole = labelRole;
        this.squareCorner = squareCorner;
        this.pressedCorner = pressedCorner;
        this.outlineWidth = outlineWidth;
    }

    public String suffix() {
        return suffix;
    }

    public String styleClass() {
        return "m3-button-size-" + suffix;
    }

    public double height() {
        return height;
    }

    public double iconSize() {
        return iconSize;
    }

    public double leadingSpace() {
        return leadingSpace;
    }

    public double trailingSpace() {
        return trailingSpace;
    }

    public double iconLabelSpace() {
        return iconLabelSpace;
    }

    public TypeRole labelRole() {
        return labelRole;
    }

    public double roundCorner() {
        return height / 2;
    }

    public double squareCorner() {
        return squareCorner;
    }

    public double pressedCorner() {
        return pressedCorner;
    }

    public double outlineWidth() {
        return outlineWidth;
    }
}
