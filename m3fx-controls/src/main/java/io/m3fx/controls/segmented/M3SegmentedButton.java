package io.m3fx.controls.segmented;

import io.m3fx.controls.icon.M3Icon;
import javafx.beans.property.BooleanProperty;
import javafx.beans.property.IntegerProperty;
import javafx.beans.property.SimpleBooleanProperty;
import javafx.beans.property.SimpleIntegerProperty;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.ToggleButton;
import javafx.scene.control.ToggleGroup;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import java.util.ArrayList;
import java.util.List;

/**
 * M3 segmented button: a connected row of 2-5 single-select segments.
 *
 * <p>See
 * <a href="https://m3.material.io/components/segmented-buttons/overview">M3 segmented
 * buttons</a>. Height 40dp, full-shape container with per-segment dividers, check icon on the
 * selected segment. Includes the Expressive button-group look via the same connected styling.
 */
// Suppressed this-escape (false positives javac 27 cannot see across the module boundary):
// (1) the JavaFX property-bean idiom new Simple*Property(this, ...) - the property
// constructor only stores the bean reference, exactly like every built-in control;
// (2) constructor calls to JavaFX final methods (getStyleClass(), setAccessibleRole())
// - final, but javac does not honor ACC_FINAL for symbols from another module. This
// class's own overridable methods are never called during construction.
@SuppressWarnings("this-escape")
public class M3SegmentedButton extends HBox {

    private final IntegerProperty selectedIndex = new SimpleIntegerProperty(this, "selectedIndex", -1);
    private final BooleanProperty wrapLabel = new SimpleBooleanProperty(this, "wrapLabel", false);
    private final ToggleGroup group = new ToggleGroup();
    private final ObservableList<String> segments = FXCollections.observableArrayList();
    private final List<ToggleButton> segmentButtons = new ArrayList<>();
    private final List<M3Icon> checkIcons = new ArrayList<>();

    /** Creates an empty segmented button. */
    public M3SegmentedButton() {
        this(List.of());
    }

    /**
     * Creates a segmented button.
     *
     * @param segments segment labels
     */
    public M3SegmentedButton(List<String> segments) {
        getStyleClass().add("m3-segmented");
        setAlignment(Pos.CENTER);
        setMinWidth(Region.USE_PREF_SIZE);
        setSegments(segments);
        wrapLabel.addListener((obs, oldV, on) -> applyWrap());
        selectedIndex.addListener((obs, oldV, newV) -> selectInGroup(newV.intValue()));
        // Radio-group style arrow navigation: arrows move the selection (and focus) between
        // segments, wrapping at the ends; Home/End jump to the first/last segment.
        addEventHandler(KeyEvent.KEY_PRESSED, e -> {
            int count = segmentButtons.size();
            if (count < 2 || isDisabled()) {
                return;
            }
            int target;
            switch (e.getCode()) {
                case LEFT, KP_LEFT, UP, KP_UP -> target = wrapIndex(anchor() - 1, count);
                case RIGHT, KP_RIGHT, DOWN, KP_DOWN -> target = wrapIndex(anchor() + 1, count);
                case HOME -> target = 0;
                case END -> target = count - 1;
                default -> {
                    return;
                }
            }
            e.consume();
            segmentButtons.get(target).requestFocus();
            setSelectedIndex(target);
        });
    }

    /** Index of the segment to navigate from: the selected one, else the focused one, else 0. */
    private int anchor() {
        int selected = getSelectedIndex();
        if (selected >= 0 && selected < segmentButtons.size()) {
            return selected;
        }
        Node focusOwner = getScene() != null ? getScene().getFocusOwner() : null;
        for (int i = 0; i < segmentButtons.size(); i++) {
            if (segmentButtons.get(i) == focusOwner) {
                return i;
            }
        }
        return 0;
    }

    /** Modulo that wraps negative indices to the end ({@code wrapIndex(-1, 3) == 2}). */
    private static int wrapIndex(int index, int count) {
        int wrapped = index % count;
        return wrapped < 0 ? wrapped + count : wrapped;
    }

    /**
     * Sets the segment labels (rebuilds segments, 2-5 expected) and restores the selection.
     *
     * @param segments labels
     */
    public void setSegments(List<String> segments) {
        // Detach old toggles first: ToggleGroup holds strong references, and stale detached
        // buttons would shift every group index and break selection restore below.
        for (ToggleButton old : segmentButtons) {
            old.setToggleGroup(null);
        }
        getChildren().clear();
        segmentButtons.clear();
        checkIcons.clear();
        this.segments.setAll(segments == null ? List.of() : segments);
        for (int i = 0; i < this.segments.size(); i++) {
            final int index = i;
            ToggleButton segment = new ToggleButton(this.segments.get(i));
            segment.getStyleClass().add("m3-segmented-segment");
            if (i == 0) {
                segment.getStyleClass().add("m3-segmented-first");
            }
            if (i == this.segments.size() - 1) {
                segment.getStyleClass().add("m3-segmented-last");
            }
            segment.setToggleGroup(group);
            segment.setMaxWidth(Double.MAX_VALUE);
            segment.setMinWidth(isWrapLabel() ? Region.USE_COMPUTED_SIZE : Region.USE_PREF_SIZE);
            segment.setWrapText(isWrapLabel());
            HBox.setHgrow(segment, Priority.ALWAYS);
            segment.setOnAction(e -> setSelectedIndex(index));
            segmentButtons.add(segment);
            checkIcons.add(buildCheckIcon());
            getChildren().add(segment);
        }
        // Re-apply the current selection to the freshly built toggles (a rebuild clears
        // the group's selected toggle, so refreshCheckmarks alone would lose the state).
        selectInGroup(getSelectedIndex());
    }

    /**
     * Returns the wrapLabel property. When {@code true} segment labels may wrap and the control
     * can shrink below its single-line width. Default {@code false}.
     *
     * @return the wrapLabel property
     */
    public BooleanProperty wrapLabelProperty() {
        return wrapLabel;
    }

    /**
     * Returns whether segment labels may wrap.
     *
     * @return {@code true} if wrapping is enabled
     */
    public boolean isWrapLabel() {
        return wrapLabel.get();
    }

    /**
     * Sets whether segment labels may wrap (opt-in, default {@code false}).
     *
     * @param wrapLabel {@code true} to allow wrapping and shrinking
     */
    public void setWrapLabel(boolean wrapLabel) {
        this.wrapLabel.set(wrapLabel);
    }

    private void applyWrap() {
        boolean on = isWrapLabel();
        double min = on ? Region.USE_COMPUTED_SIZE : Region.USE_PREF_SIZE;
        setMinWidth(min);
        for (ToggleButton segment : segmentButtons) {
            segment.setWrapText(on);
            segment.setMinWidth(min);
        }
        requestLayout();
    }

    /** Returns the segment labels. */
    public ObservableList<String> getSegments() {
        return segments;
    }

    /** Returns the selected index property (-1 = none). */
    public IntegerProperty selectedIndexProperty() {
        return selectedIndex;
    }

    /** Returns the selected index. */
    public int getSelectedIndex() {
        return selectedIndex.get();
    }

    /**
     * Sets the selected index.
     *
     * @param selectedIndex the new index, or -1 to clear
     */
    public void setSelectedIndex(int selectedIndex) {
        this.selectedIndex.set(selectedIndex);
    }

    private void selectInGroup(int index) {
        if (index >= 0 && index < group.getToggles().size()) {
            group.selectToggle(group.getToggles().get(index));
        } else {
            group.selectToggle(null);
        }
        refreshCheckmarks();
    }

    /** Shows the M3 check icon (18px box, spec with-icon-icon-size) on the selected segment only. */
    private void refreshCheckmarks() {
        for (int i = 0; i < segmentButtons.size(); i++) {
            ToggleButton segment = segmentButtons.get(i);
            segment.setGraphic(i == getSelectedIndex() ? checkIcons.get(i) : null);
        }
    }

    /** Builds one 18x18 check icon per segment (reused across selection changes). */
    private M3Icon buildCheckIcon() {
        M3Icon check = M3Icon.symbol("check");
        check.setMinSize(18, 18);
        check.setPrefSize(18, 18);
        check.setMaxSize(18, 18);
        return check;
    }
}
