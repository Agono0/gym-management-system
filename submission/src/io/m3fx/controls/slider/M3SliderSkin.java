package io.m3fx.controls.slider;

import javafx.geometry.Insets;
import javafx.scene.Node;
import javafx.scene.control.Slider;
import javafx.scene.control.skin.SliderSkin;
import javafx.scene.layout.Pane;
import javafx.scene.layout.Region;

/**
 * Slider skin that paints the M3 two-colour track.
 *
 * <p>{@code md.comp.slider} splits the track into an <em>active</em> portion, from the start of the
 * run to the handle, coloured {@code md.sys.color.primary}, and an <em>inactive</em> portion,
 * coloured {@code md.sys.color.secondary-container}. JavaFX's stock {@link SliderSkin} paints a
 * single track colour for the whole run, so the split needs one extra node. Everything else (track
 * geometry, handle, tick axis, drag and keyboard handling, focus) stays with {@code SliderSkin}; this
 * skin only positions a region over the active half of the track.
 *
 * <p>The region is a child of the stock track pane, directly above the track background, so tick
 * marks drawn by {@code SliderSkin} stay on top of it. Its colours come from the stylesheet
 * ({@code .m3-slider-active-track}), so theme changes need no work here.
 */
public final class M3SliderSkin extends SliderSkin {

    private final Region activeTrack = new Region();
    private Node track;
    private Node thumb;
    private boolean installed;

    /**
     * Creates the skin.
     *
     * @param control the slider this skin is installed on
     */
    public M3SliderSkin(Slider control) {
        super(control);
        activeTrack.getStyleClass().add("m3-slider-active-track");
        activeTrack.setManaged(false);
        activeTrack.setMouseTransparent(true);
        // Value changes move the handle without changing the track's own geometry, so the skin has
        // to ask for a layout pass to reposition the active portion.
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

    /** Attaches the active-track region once {@code SliderSkin} has built its track pane. */
    private void installActiveTrack() {
        track = getSkinnable().lookup(".track");
        thumb = getSkinnable().lookup(".thumb");
        if (!(track instanceof Pane trackPane) || thumb == null) {
            return;
        }
        // Index 1: above the track background, below any later child (tick axis, if present).
        int index = trackPane.getChildren().isEmpty() ? 0 : 1;
        trackPane.getChildren().add(index, activeTrack);
        installed = true;
    }

    /** Stretches the active-track region from the start of the run to the centre of the handle. */
    private void positionActiveTrack() {
        Pane trackPane = (Pane) track;
        // The track pane is laid out with insets, so the run starts at its left inset, not at the
        // pane's own x. Measuring from the pane edge left a nub of active track at the minimum.
        Insets insets = trackPane.getInsets();
        double runStart = insets.getLeft();
        double runEnd = trackPane.getWidth() - insets.getRight();
        double handleCentre = thumb.getLayoutX() + thumb.getLayoutBounds().getWidth() / 2.0;
        double activeWidth = Math.max(0, Math.min(handleCentre - runStart, runEnd - runStart));
        activeTrack.resizeRelocate(runStart, insets.getTop(), activeWidth,
                Math.max(0, trackPane.getHeight() - insets.getTop() - insets.getBottom()));
    }
}
