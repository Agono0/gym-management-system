package io.m3fx.controls.picker;

import javafx.scene.control.DatePicker;
import java.time.LocalDate;

@SuppressWarnings("this-escape")
public class M3DatePicker extends DatePicker {

    public M3DatePicker() {
        this(null);
    }

    public M3DatePicker(LocalDate value) {
        super(value);
        getStyleClass().add("m3-date-picker");
        setFocusTraversable(true);
        setMaxHeight(USE_PREF_SIZE);
        Runnable refreshFocus = () ->
                pseudoClassStateChanged(
                        javafx.css.PseudoClass.getPseudoClass("input-focused"),
                        isFocused() || (getEditor() != null && getEditor().isFocused()));
        focusedProperty().addListener((obs, oldV, newV) -> refreshFocus.run());
        if (getEditor() != null) {
            getEditor().focusedProperty().addListener((obs, oldV, newV) -> refreshFocus.run());
        }
        refreshFocus.run();
    }
}
