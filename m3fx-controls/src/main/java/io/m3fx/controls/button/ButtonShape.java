package io.m3fx.controls.button;

public enum ButtonShape {

    ROUND("m3-button-shape-round"),

    SQUARE("m3-button-shape-square");

    private final String styleClass;

    ButtonShape(String styleClass) {
        this.styleClass = styleClass;
    }

    public String styleClass() {
        return styleClass;
    }
}
