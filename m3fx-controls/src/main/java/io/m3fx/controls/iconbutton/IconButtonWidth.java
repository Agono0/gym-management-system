package io.m3fx.controls.iconbutton;

public enum IconButtonWidth {

    NARROW("m3-icon-button-width-narrow"),

    DEFAULT("m3-icon-button-width-default"),

    WIDE("m3-icon-button-width-wide");

    private final String styleClass;

    IconButtonWidth(String styleClass) {
        this.styleClass = styleClass;
    }

    public String styleClass() {
        return styleClass;
    }
}
