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
import javafx.scene.input.KeyEvent;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import java.util.ArrayList;
import java.util.List;

@SuppressWarnings("this-escape")
public class M3SegmentedButton extends HBox {

    private final IntegerProperty selectedIndex = new SimpleIntegerProperty(this, "selectedIndex", -1);
    private final BooleanProperty wrapLabel = new SimpleBooleanProperty(this, "wrapLabel", false);
    private final ToggleGroup group = new ToggleGroup();
    private final ObservableList<String> segments = FXCollections.observableArrayList();
    private final List<ToggleButton> segmentButtons = new ArrayList<>();
    private final List<M3Icon> checkIcons = new ArrayList<>();

    public M3SegmentedButton() {
        this(List.of());
    }

    public M3SegmentedButton(List<String> segments) {
        getStyleClass().add("m3-segmented");
        setAlignment(Pos.CENTER);
        setMinWidth(Region.USE_PREF_SIZE);
        setSegments(segments);
        wrapLabel.addListener((obs, oldV, on) -> applyWrap());
        selectedIndex.addListener((obs, oldV, newV) -> selectInGroup(newV.intValue()));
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

    private static int wrapIndex(int index, int count) {
        int wrapped = index % count;
        return wrapped < 0 ? wrapped + count : wrapped;
    }

    public void setSegments(List<String> segments) {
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
        selectInGroup(getSelectedIndex());
    }

    public BooleanProperty wrapLabelProperty() {
        return wrapLabel;
    }

    public boolean isWrapLabel() {
        return wrapLabel.get();
    }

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

    public ObservableList<String> getSegments() {
        return segments;
    }

    public IntegerProperty selectedIndexProperty() {
        return selectedIndex;
    }

    public int getSelectedIndex() {
        return selectedIndex.get();
    }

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

    private void refreshCheckmarks() {
        for (int i = 0; i < segmentButtons.size(); i++) {
            ToggleButton segment = segmentButtons.get(i);
            segment.setGraphic(i == getSelectedIndex() ? checkIcons.get(i) : null);
        }
    }

    private M3Icon buildCheckIcon() {
        M3Icon check = M3Icon.symbol("check");
        check.setMinSize(18, 18);
        check.setPrefSize(18, 18);
        check.setMaxSize(18, 18);
        return check;
    }
}
