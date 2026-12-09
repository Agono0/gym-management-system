package io.m3fx.controls.common;

import javafx.scene.control.Separator;

@SuppressWarnings("this-escape")
public class M3Divider extends Separator {

    public M3Divider() {
        this(javafx.geometry.Orientation.HORIZONTAL);
    }

    public M3Divider(javafx.geometry.Orientation orientation) {
        getStyleClass().add("m3-divider");
        setFocusTraversable(false);
        setOrientation(orientation);
        orientationProperty().addListener((obs, oldV, newV) ->
                syncOrientationClass(newV == javafx.geometry.Orientation.VERTICAL));
        syncOrientationClass(orientation == javafx.geometry.Orientation.VERTICAL);
    }

    private void syncOrientationClass(boolean vertical) {
        if (vertical) {
            if (!getStyleClass().contains("vertical")) {
                getStyleClass().add("vertical");
            }
        } else {
            getStyleClass().remove("vertical");
        }
    }

    public static M3Divider withInsets(double startInset, double endInset) {
        M3Divider divider = new M3Divider();
        divider.setStyle(
                "-fx-padding: 0 " + endInset + "px 0 " + startInset + "px;");
        return divider;
    }
}
