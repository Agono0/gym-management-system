package io.m3fx.controls.button;

/**
 * The two M3 Expressive button shapes.
 *
 * <p>Expressive buttons come round (the default pill, {@code ContainerShapeRound} =
 * {@code corner-full}) or square ({@code ContainerShapeSquare}: corner-medium on the two small
 * steps, corner-large on medium, corner-extra-large on large and extra large). Both shapes
 * tighten to the same pressed corner while held; {@link ButtonSize} carries the radii.
 */
public enum ButtonShape {

    /** Round: a pill at rest, tightening to the pressed corner while held. */
    ROUND("m3-button-shape-round"),

    /** Square: a rounded rectangle at rest, tightening to the pressed corner while held. */
    SQUARE("m3-button-shape-square");

    private final String styleClass;

    ButtonShape(String styleClass) {
        this.styleClass = styleClass;
    }

    /**
     * Returns the style class a button carries for this shape.
     *
     * @return the style class
     */
    public String styleClass() {
        return styleClass;
    }
}
