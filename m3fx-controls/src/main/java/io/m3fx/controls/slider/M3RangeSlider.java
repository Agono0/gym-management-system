package io.m3fx.controls.slider;

import javafx.beans.property.DoubleProperty;
import javafx.beans.property.SimpleDoubleProperty;
import javafx.scene.layout.HBox;

@SuppressWarnings("this-escape")
public class M3RangeSlider extends HBox {

    private final DoubleProperty min = new SimpleDoubleProperty(this, "min", 0);
    private final DoubleProperty max = new SimpleDoubleProperty(this, "max", 100);
    private final DoubleProperty lowValue = new SimpleDoubleProperty(this, "lowValue", 25);
    private final DoubleProperty highValue = new SimpleDoubleProperty(this, "highValue", 75);

    private final M3Slider lowSlider = new M3Slider();
    private final M3Slider highSlider = new M3Slider();

    public M3RangeSlider() {
        this(0, 100, 25, 75);
    }

    public M3RangeSlider(double min, double max, double low, double high) {
        getStyleClass().add("m3-range-slider");
        lowSlider.setMin(min);
        lowSlider.setMax(max);
        highSlider.setMin(min);
        highSlider.setMax(max);
        setMin(min);
        setMax(max);
        lowSlider.valueProperty().bindBidirectional(lowValue);
        highSlider.valueProperty().bindBidirectional(highValue);
        lowSlider.setAccessibleLabel("Low value");
        highSlider.setAccessibleLabel("High value");
        lowValue.addListener((obs, oldV, newV) -> {
            if (newV.doubleValue() > getHighValue()) {
                setLowValue(getHighValue());
            }
        });
        highValue.addListener((obs, oldV, newV) -> {
            if (newV.doubleValue() < getLowValue()) {
                setHighValue(getLowValue());
            }
        });
        double lo = Math.min(low, high);
        double hi = Math.max(low, high);
        setLowValue(Math.min(lo, getLowValue()));
        setHighValue(hi);
        setLowValue(lo);
        getChildren().addAll(lowSlider, highSlider);
        setSpacing(8);
    }

    public DoubleProperty minProperty() {
        return min;
    }

    public double getMin() {
        return min.get();
    }

    public void setMin(double min) {
        this.min.set(min);
        lowSlider.setMin(min);
        highSlider.setMin(min);
    }

    public DoubleProperty maxProperty() {
        return max;
    }

    public double getMax() {
        return max.get();
    }

    public void setMax(double max) {
        this.max.set(max);
        lowSlider.setMax(max);
        highSlider.setMax(max);
    }

    public DoubleProperty lowValueProperty() {
        return lowValue;
    }

    public double getLowValue() {
        return lowValue.get();
    }

    public void setLowValue(double lowValue) {
        this.lowValue.set(Math.min(lowValue, getHighValue()));
    }

    public DoubleProperty highValueProperty() {
        return highValue;
    }

    public double getHighValue() {
        return highValue.get();
    }

    public void setHighValue(double highValue) {
        this.highValue.set(Math.max(highValue, getLowValue()));
    }
}
