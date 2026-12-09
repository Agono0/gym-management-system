package io.m3fx.controls.chart;

import javafx.beans.property.*;
import javafx.scene.paint.Color;

@SuppressWarnings("this-escape")
public class M3FunnelStage {

    private final StringProperty name = new SimpleStringProperty(this, "name", "");
    private final DoubleProperty count = new SimpleDoubleProperty(this, "count", 0.0);
    private final DoubleProperty value = new SimpleDoubleProperty(this, "value", 0.0);
    private final ObjectProperty<Color> color = new SimpleObjectProperty<>(this, "color", null);

    public M3FunnelStage(String name, double count) {
        this(name, count, 0.0, null);
    }

    public M3FunnelStage(String name, double count, double value) {
        this(name, count, value, null);
    }

    public M3FunnelStage(String name, double count, Color color) {
        this(name, count, count, color);
    }

    public M3FunnelStage(String name, double count, double value, Color color) {
        setName(name);
        setCount(count);
        setValue(value);
        setColor(color);
    }

    public StringProperty nameProperty() {
        return name;
    }

    public String getName() {
        return name.get();
    }

    public final void setName(String name) {
        this.name.set(name == null ? "" : name);
    }

    public DoubleProperty countProperty() {
        return count;
    }

    public double getCount() {
        return count.get();
    }

    public final void setCount(double count) {
        this.count.set(Double.isFinite(count) ? count : 0.0);
    }

    public DoubleProperty valueProperty() {
        return value;
    }

    public double getValue() {
        return value.get();
    }

    public final void setValue(double value) {
        this.value.set(Double.isFinite(value) ? value : 0.0);
    }

    public ObjectProperty<Color> colorProperty() {
        return color;
    }

    public Color getColor() {
        return color.get();
    }

    public final void setColor(Color color) {
        this.color.set(color);
    }

    @Override
    public String toString() {
        return String.format("M3FunnelStage['%s', count=%.0f, val=%.1f]", getName(), getCount(), getValue());
    }
}
