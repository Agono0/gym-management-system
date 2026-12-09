package io.m3fx.controls.iconbutton;

import io.m3fx.core.token.ShapeTokens;

public enum IconButtonSize {

    EXTRA_SMALL("xs", 32, 20, 4, 6, 10, ShapeTokens.MEDIUM, 8, 1),

    SMALL("s", 40, 24, 4, 8, 14, ShapeTokens.MEDIUM, 8, 1),

    MEDIUM("m", 56, 24, 12, 16, 24, ShapeTokens.LARGE, 12, 1),

    LARGE("l", 96, 32, 16, 32, 48, ShapeTokens.EXTRA_LARGE, 16, 2),

    EXTRA_LARGE("xl", 136, 40, 32, 48, 72, ShapeTokens.EXTRA_LARGE, 16, 3);

    private final String suffix;
    private final double containerSize;
    private final double iconSize;
    private final double narrowSpace;
    private final double defaultSpace;
    private final double wideSpace;
    private final double squareCorner;
    private final double pressedCorner;
    private final double outlineWidth;

    IconButtonSize(
            String suffix,
            double containerSize,
            double iconSize,
            double narrowSpace,
            double defaultSpace,
            double wideSpace,
            double squareCorner,
            double pressedCorner,
            double outlineWidth) {
        this.suffix = suffix;
        this.containerSize = containerSize;
        this.iconSize = iconSize;
        this.narrowSpace = narrowSpace;
        this.defaultSpace = defaultSpace;
        this.wideSpace = wideSpace;
        this.squareCorner = squareCorner;
        this.pressedCorner = pressedCorner;
        this.outlineWidth = outlineWidth;
    }

    public String suffix() {
        return suffix;
    }

    public String styleClass() {
        return "m3-icon-button-size-" + suffix;
    }

    public double containerSize() {
        return containerSize;
    }

    public double iconSize() {
        return iconSize;
    }

    public double narrowSpace() {
        return narrowSpace;
    }

    public double defaultSpace() {
        return defaultSpace;
    }

    public double wideSpace() {
        return wideSpace;
    }

    public double space(IconButtonWidth width) {
        IconButtonWidth w = width == null ? IconButtonWidth.DEFAULT : width;
        return switch (w) {
            case NARROW -> narrowSpace;
            case DEFAULT -> defaultSpace;
            case WIDE -> wideSpace;
        };
    }

    public double containerWidth(IconButtonWidth width) {
        return iconSize + 2 * space(width);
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
