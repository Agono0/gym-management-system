package io.m3fx.controls.iconbutton;

import io.m3fx.core.token.ShapeTokens;

/**
 * The five M3 Expressive icon-button sizes.
 *
 * <p>M3 Expressive gives icon buttons the same five-step scale as buttons (32dp, 40dp, 56dp,
 * 96dp, 136dp) and, on top of it, three widths: narrow, default and wide. The container width is
 * the icon plus the leading and trailing space of the chosen width, so the default width of a
 * round icon button is a circle and the narrow and wide widths are shorter and longer rounded
 * rectangles.
 *
 * <p>Values are the generated androidx.compose.material3 token sets
 * {@code IconButtonXSmallTokens}, {@code IconButtonSmallTokens}, {@code IconButtonMediumTokens},
 * {@code IconButtonLargeTokens} and {@code IconButtonXLargeTokens} (material3 1.5.0), read on
 * 2026-12-08; {@code docs/SPEC_NOTES/button-sizes.md} holds the table and the sources.
 * {@code ButtonSizeCssTest} pins the stylesheet's corner radii to this enum.
 *
 * <p>The default is {@link #SMALL}: the 40dp circle inside a 48dp touch target this library
 * shipped before the scale existed.
 */
public enum IconButtonSize {

    /** Extra small: 32dp tall, 20dp icon, 6dp default sides. */
    EXTRA_SMALL("xs", 32, 20, 4, 6, 10, ShapeTokens.MEDIUM, 8, 1),

    /** Small (the default): 40dp tall, 24dp icon, 8dp default sides. */
    SMALL("s", 40, 24, 4, 8, 14, ShapeTokens.MEDIUM, 8, 1),

    /** Medium: 56dp tall, 24dp icon, 16dp default sides. */
    MEDIUM("m", 56, 24, 12, 16, 24, ShapeTokens.LARGE, 12, 1),

    /** Large: 96dp tall, 32dp icon, 32dp default sides, 2dp outline. */
    LARGE("l", 96, 32, 16, 32, 48, ShapeTokens.EXTRA_LARGE, 16, 2),

    /** Extra large: 136dp tall, 40dp icon, 48dp default sides, 3dp outline. */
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

    /**
     * Returns the size class suffix, {@code xs} to {@code xl}.
     *
     * @return the suffix used by {@link #styleClass()}
     */
    public String suffix() {
        return suffix;
    }

    /**
     * Returns the style class an icon button carries for this size.
     *
     * @return the style class, such as {@code m3-icon-button-size-xs}
     */
    public String styleClass() {
        return "m3-icon-button-size-" + suffix;
    }

    /**
     * Returns the container height in px ({@code ContainerHeight}); a round icon button at its
     * default width is this wide too.
     *
     * @return the container height in px
     */
    public double containerSize() {
        return containerSize;
    }

    /**
     * Returns the icon edge in px ({@code IconSize}).
     *
     * @return the icon size in px
     */
    public double iconSize() {
        return iconSize;
    }

    /**
     * Returns the side space for a narrow container in px ({@code NarrowLeadingSpace}).
     *
     * @return the narrow side space in px
     */
    public double narrowSpace() {
        return narrowSpace;
    }

    /**
     * Returns the side space for the default container in px ({@code DefaultLeadingSpace}).
     *
     * @return the default side space in px
     */
    public double defaultSpace() {
        return defaultSpace;
    }

    /**
     * Returns the side space for a wide container in px ({@code WideLeadingSpace}).
     *
     * @return the wide side space in px
     */
    public double wideSpace() {
        return wideSpace;
    }

    /**
     * Returns the side space for a width variant.
     *
     * @param width the width variant, {@code null} for the default width
     * @return the side space in px
     */
    public double space(IconButtonWidth width) {
        IconButtonWidth w = width == null ? IconButtonWidth.DEFAULT : width;
        return switch (w) {
            case NARROW -> narrowSpace;
            case DEFAULT -> defaultSpace;
            case WIDE -> wideSpace;
        };
    }

    /**
     * Returns the container width in px for a width variant: the icon plus both side spaces.
     *
     * @param width the width variant, {@code null} for the default width
     * @return the container width in px
     */
    public double containerWidth(IconButtonWidth width) {
        return iconSize + 2 * space(width);
    }

    /**
     * Returns the resting corner radius of a square icon button
     * ({@code ContainerShapeSquare}).
     *
     * @return the square resting radius in px
     */
    public double squareCorner() {
        return squareCorner;
    }

    /**
     * Returns the corner radius while pressed ({@code PressedContainerShape}).
     *
     * @return the pressed radius in px
     */
    public double pressedCorner() {
        return pressedCorner;
    }

    /**
     * Returns the outlined-variant border width in px ({@code OutlinedOutlineWidth}).
     *
     * @return the outline width in px
     */
    public double outlineWidth() {
        return outlineWidth;
    }
}
