package io.m3fx.controls.selection;

import javafx.scene.control.RadioButton;

@SuppressWarnings("this-escape")
public class M3RadioButton extends RadioButton {

    public static final double TOUCH_TARGET = 48;

    public M3RadioButton() {
        this("");
    }

    public M3RadioButton(String text) {
        super(text == null ? "" : text);
        getStyleClass().add("m3-radio");
        setMinHeight(TOUCH_TARGET);
        setFocusTraversable(true);
    }

    public static M3RadioButton selected(String text, boolean selected) {
        M3RadioButton radio = new M3RadioButton(text);
        radio.setSelected(selected);
        return radio;
    }
}
