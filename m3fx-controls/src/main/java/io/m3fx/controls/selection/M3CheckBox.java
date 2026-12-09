package io.m3fx.controls.selection;

import javafx.scene.control.CheckBox;

@SuppressWarnings("this-escape")
public class M3CheckBox extends CheckBox {

    public static final double TOUCH_TARGET = 48;

    public M3CheckBox() {
        this("");
    }

    public M3CheckBox(boolean selected) {
        this("");
        setSelected(selected);
    }

    public M3CheckBox(String text) {
        super(text == null ? "" : text);
        getStyleClass().add("m3-checkbox");
        setMinHeight(TOUCH_TARGET);
        setFocusTraversable(true);
    }

    public static M3CheckBox selected(String text, boolean selected) {
        M3CheckBox box = new M3CheckBox(text);
        box.setSelected(selected);
        return box;
    }
}
