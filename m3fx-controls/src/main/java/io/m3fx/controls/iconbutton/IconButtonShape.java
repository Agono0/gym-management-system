package io.m3fx.controls.iconbutton;

public enum IconButtonShape {

    ROUND("m3-icon-button-shape-round"),

    SQUARE("m3-icon-button-shape-square");

    private final String styleClass;

    IconButtonShape(String styleClass) {
        this.styleClass = styleClass;
    }

    public String styleClass() {
        return styleClass;
    }
}
