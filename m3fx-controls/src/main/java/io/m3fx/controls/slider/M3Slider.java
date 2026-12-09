package io.m3fx.controls.slider;

import javafx.beans.property.BooleanProperty;
import javafx.beans.property.DoubleProperty;
import javafx.beans.property.SimpleBooleanProperty;
import javafx.beans.property.SimpleStringProperty;
import javafx.beans.property.StringProperty;
import javafx.scene.control.Slider;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;

@SuppressWarnings("this-escape")
public class M3Slider extends Slider {

    public static final double TOUCH_TARGET = 48;

    private final BooleanProperty discrete = new SimpleBooleanProperty(this, "discrete", false);
    private final StringProperty accessibleLabel =
            new SimpleStringProperty(this, "accessibleLabel", "");

    public M3Slider() {
        this(0, 100, 50);
    }

    public M3Slider(double min, double max, double value) {
        super(min, max, value);
        getStyleClass().add("m3-slider");
        setNodeOrientation(javafx.geometry.NodeOrientation.LEFT_TO_RIGHT);
        setFocusTraversable(true);
        setMinHeight(TOUCH_TARGET);
        discreteProperty().addListener((obs, oldV, isDiscrete) -> {
            setSnapToTicks(isDiscrete);
            pseudoClassStateChanged(
                    javafx.css.PseudoClass.getPseudoClass("discrete"), isDiscrete);
        });
        valueProperty().addListener((obs, oldV, newV) -> updateAccessibleText());
        accessibleLabel.addListener((obs, oldV, newV) -> updateAccessibleText());
        updateAccessibleText();
        addEventFilter(KeyEvent.KEY_PRESSED, e -> {
            if (!e.isShiftDown() || isDisabled()) {
                return;
            }
            boolean increase = e.getCode() == KeyCode.RIGHT || e.getCode() == KeyCode.UP;
            boolean decrease = e.getCode() == KeyCode.LEFT || e.getCode() == KeyCode.DOWN;
            if (!increase && !decrease) {
                return;
            }
            double span = getMax() - getMin();
            double fine =
                    getBlockIncrement() > 0 ? getBlockIncrement() / 10 : (span > 0 ? span / 100 : 1);
            double target = getValue() + (increase ? fine : -fine);
            setValue(Math.clamp(target, getMin(), getMax()));
            e.consume();
        });
    }

    private void updateAccessibleText() {
        double value = getValue();
        String rendered =
                !Double.isInfinite(value) && value == Math.rint(value)
                        ? Long.toString((long) value)
                        : Double.toString(value);
        String label = accessibleLabel.get();
        setAccessibleText((label == null || label.isEmpty() ? "Value" : label) + ": " + rendered);
    }

    public StringProperty accessibleLabelProperty() {
        return accessibleLabel;
    }

    public String getAccessibleLabel() {
        return accessibleLabel.get();
    }

    public void setAccessibleLabel(String label) {
        accessibleLabel.set(label == null ? "" : label);
    }

    public static M3Slider discrete(double min, double max, double value, double step) {
        M3Slider slider = new M3Slider(min, max, value);
        slider.setMajorTickUnit(step);
        slider.setMinorTickCount(0);
        slider.setShowTickMarks(true);
        if (step > 0) {
            slider.setBlockIncrement(step);
        }
        slider.setDiscrete(true);
        return slider;
    }

    public BooleanProperty discreteProperty() {
        return discrete;
    }

    public boolean isDiscrete() {
        return discrete.get();
    }

    public void setDiscrete(boolean discrete) {
        this.discrete.set(discrete);
    }

    public DoubleProperty valuePropertyRef() {
        return valueProperty();
    }
}
