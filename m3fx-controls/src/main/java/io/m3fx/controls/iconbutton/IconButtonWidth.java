package io.m3fx.controls.iconbutton;

/**
 * The three M3 Expressive icon-button widths.
 *
 * <p>Expressive icon buttons are not always circles: narrow packs the icon tighter, wide gives it
 * more air. The width changes the side space around the icon, never the container height, so the
 * size step still sets how tall the button is. {@link IconButtonSize#containerWidth} turns a
 * width into px.
 */
public enum IconButtonWidth {

    /** Narrow: the icon with the tightest side space. */
    NARROW("m3-icon-button-width-narrow"),

    /** Default: a circle on a round button, the width this library shipped before the scale. */
    DEFAULT("m3-icon-button-width-default"),

    /** Wide: the icon with the widest side space. */
    WIDE("m3-icon-button-width-wide");

    private final String styleClass;

    IconButtonWidth(String styleClass) {
        this.styleClass = styleClass;
    }

    /**
     * Returns the style class an icon button carries for this width.
     *
     * @return the style class
     */
    public String styleClass() {
        return styleClass;
    }
}
