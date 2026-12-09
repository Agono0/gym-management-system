package io.m3fx.controls.chart;

import javafx.beans.property.DoubleProperty;
import javafx.beans.property.SimpleDoubleProperty;
import javafx.beans.property.SimpleStringProperty;
import javafx.beans.property.StringProperty;

@SuppressWarnings("this-escape")
public class M3DataPoint {

    private final StringProperty label = new SimpleStringProperty(this, "label", "");
    private final DoubleProperty value = new SimpleDoubleProperty(this, "value", 0.0);

    public M3DataPoint(String label, double value) {
        setLabel(label);
        setValue(value);
    }

    public M3DataPoint(double value) {
        this("", value);
    }

    public StringProperty labelProperty() {
        return label;
    }

    public String getLabel() {
        return label.get();
    }

    public final void setLabel(String label) {
        this.label.set(label == null ? "" : label);
    }

    public DoubleProperty valueProperty() {
        return value;
    }

    public double getValue() {
        return value.get();
    }

    public final void setValue(double value) {
        this.value.set(value);
    }

    @Override
    public String toString() {
        return "M3DataPoint[label='" + getLabel() + "', value=" + getValue() + "]";
    }
}

