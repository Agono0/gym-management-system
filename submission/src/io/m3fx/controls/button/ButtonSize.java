package io.m3fx.controls.button;

import io.m3fx.core.token.ShapeTokens;
import io.m3fx.core.token.TypeRole;
import io.m3fx.core.token.TypeScale;

/**
 * The five M3 Expressive button sizes, with the metrics each one carries.
 *
 * <p>M3 Expressive replaced the single 40dp button with a five-step scale: extra small (32dp),
 * small (40dp), medium (56dp), large (96dp) and extra large (136dp). Each step fixes its own
 * icon size, side padding, icon-to-label gap, label type role and pressed corner. A button that
 * grows keeps the same anatomy; only these numbers change.
 *
 * <p>Values are the generated androidx.compose.material3 token sets
 * {@code ButtonXSmallTokens}, {@code ButtonSmallTokens}, {@code ButtonMediumTokens},
 * {@code ButtonLargeTokens} and {@code ButtonXLargeTokens} (material3 1.5.0), read on
 * 2026-12-08; {@code docs/SPEC_NOTES/button-sizes.md} holds the table and the sources.
 * {@code ButtonSizeCssTest} pins the stylesheet to this enum, so a number can only change here.
 *
 * <p>The default is {@link #SMALL}, which is the 40dp button this library shipped before the
 * scale existed, so existing screens keep their layout.
 */
public enum ButtonSize {

    /** Extra small: 32dp tall, 20dp icon, 12dp sides, 4dp icon gap, label-large. */
    EXTRA_SMALL("xs", 32, 20, 12, 12, 4, TypeScale.LABEL_LARGE, ShapeTokens.MEDIUM, 8, 1),

    /** Small (the default): 40dp tall, 20dp icon, 16dp sides, 8dp icon gap, label-large. */
    SMALL("s", 40, 20, 16, 16, 8, TypeScale.LABEL_LARGE, ShapeTokens.MEDIUM, 8, 1),

    /** Medium: 56dp tall, 24dp icon, 24dp sides, 8dp icon gap, title-medium. */
    MEDIUM("m", 56, 24, 24, 24, 8, TypeScale.TITLE_MEDIUM, ShapeTokens.LARGE, 12, 1),

    /** Large: 96dp tall, 32dp icon, 48dp sides, 12dp icon gap, headline-small, 2dp outline. */
    LARGE("l", 96, 32, 48, 48, 12, TypeScale.HEADLINE_SMALL, ShapeTokens.EXTRA_LARGE, 16, 2),

    /** Extra large: 136dp tall, 40dp icon, 64dp sides, 16dp icon gap, headline-large, 3dp outline. */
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

    /**
     * Returns the size class suffix, {@code xs} to {@code xl}.
     *
     * @return the suffix used by {@link #styleClass()}
     */
    public String suffix() {
        return suffix;
    }

    /**
     * Returns the style class a button carries for this size.
     *
     * @return the style class, such as {@code m3-button-size-xs}
     */
    public String styleClass() {
        return "m3-button-size-" + suffix;
    }

    /**
     * Returns the container height in px ({@code ContainerHeight} of the matching token set).
     *
     * @return the height in px
     */
    public double height() {
        return height;
    }

    /**
     * Returns the icon edge in px ({@code IconSize} of the matching token set).
     *
     * @return the icon size in px
     */
    public double iconSize() {
        return iconSize;
    }

    /**
     * Returns the space before the content in px ({@code LeadingSpace}).
     *
     * @return the leading space in px
     */
    public double leadingSpace() {
        return leadingSpace;
    }

    /**
     * Returns the space after the content in px ({@code TrailingSpace}).
     *
     * @return the trailing space in px
     */
    public double trailingSpace() {
        return trailingSpace;
    }

    /**
     * Returns the gap between icon and label in px ({@code IconLabelSpace}).
     *
     * @return the icon-label gap in px
     */
    public double iconLabelSpace() {
        return iconLabelSpace;
    }

    /**
     * Returns the label type role ({@code LabelText} of the matching token set).
     *
     * @return the type role for the label
     */
    public TypeRole labelRole() {
        return labelRole;
    }

    /**
     * Returns the resting corner radius of a round button: half the height, the spec's
     * {@code corner-full} applied to a container this tall.
     *
     * @return the round resting radius in px
     */
    public double roundCorner() {
        return height / 2;
    }

    /**
     * Returns the resting corner radius of a square button ({@code ContainerShapeSquare}).
     *
     * @return the square resting radius in px
     */
    public double squareCorner() {
        return squareCorner;
    }

    /**
     * Returns the corner radius while pressed ({@code PressedContainerShape}), the shape the
     * Expressive button morphs to under the finger.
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
