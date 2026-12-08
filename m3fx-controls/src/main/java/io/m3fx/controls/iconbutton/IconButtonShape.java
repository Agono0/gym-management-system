package io.m3fx.controls.iconbutton;

/**
 * The two M3 Expressive icon-button shapes.
 *
 * <p>Round is the default and the shape this library shipped before the scale: the container is
 * a circle at its default width. Square uses {@code ContainerShapeSquare} (corner-medium on the
 * two small steps, corner-large on medium, corner-extra-large on large and extra large) and
 * tightens to the pressed corner while held. {@link IconButtonSize} carries the radii.
 */
public enum IconButtonShape {

    /** Round: a circle at the default width, tightening to the pressed corner while held. */
    ROUND("m3-icon-button-shape-round"),

    /** Square: a rounded rectangle, tightening to the pressed corner while held. */
    SQUARE("m3-icon-button-shape-square");

    private final String styleClass;

    IconButtonShape(String styleClass) {
        this.styleClass = styleClass;
    }

    /**
     * Returns the style class an icon button carries for this shape.
     *
     * @return the style class
     */
    public String styleClass() {
        return styleClass;
    }
}
