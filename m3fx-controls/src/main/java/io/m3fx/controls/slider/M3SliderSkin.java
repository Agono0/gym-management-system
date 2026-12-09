package io.m3fx.controls.slider;

import javafx.geometry.Insets;
import javafx.scene.Node;
import javafx.scene.control.Slider;
import javafx.scene.control.skin.SliderSkin;
import javafx.scene.layout.Pane;
import javafx.scene.layout.Region;

public final class M3SliderSkin extends SliderSkin {

    private final Region activeTrack = new Region();
    private Node track;
    private Node thumb;
    private boolean installed;

    public M3SliderSkin(Slider control) {
        super(control);
        activeTrack.getStyleClass().add("m3-slider-active-track");
        activeTrack.setManaged(false);
        activeTrack.setMouseTransparent(true);
        control.valueProperty().addListener((obs, oldValue, newValue) -> control.requestLayout());
    }

    @Override
    protected void layoutChildren(double x, double y, double width, double height) {
        super.layoutChildren(x, y, width, height);
        if (!installed) {
            installActiveTrack();
        }
        if (installed) {
            positionActiveTrack();
        }
    }

    private void installActiveTrack() {
        track = getSkinnable().lookup(".track");
        thumb = getSkinnable().lookup(".thumb");
        if (!(track instanceof Pane trackPane) || thumb == null) {
            return;
        }
        int index = trackPane.getChildren().isEmpty() ? 0 : 1;
        trackPane.getChildren().add(index, activeTrack);
        installed = true;
    }

    private void positionActiveTrack() {
        Pane trackPane = (Pane) track;
        Insets insets = trackPane.getInsets();
        double runStart = insets.getLeft();
        double runEnd = trackPane.getWidth() - insets.getRight();
        double handleCentre = thumb.getLayoutX() + thumb.getLayoutBounds().getWidth() / 2.0;
        double activeWidth = Math.max(0, Math.min(handleCentre - runStart, runEnd - runStart));
        activeTrack.resizeRelocate(runStart, insets.getTop(), activeWidth,
                Math.max(0, trackPane.getHeight() - insets.getTop() - insets.getBottom()));
    }
}
