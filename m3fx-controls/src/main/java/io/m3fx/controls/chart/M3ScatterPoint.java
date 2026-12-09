package io.m3fx.controls.chart;

import javafx.beans.property.DoubleProperty;
import javafx.beans.property.SimpleDoubleProperty;
import javafx.beans.property.SimpleStringProperty;
import javafx.beans.property.StringProperty;

@SuppressWarnings("this-escape")
public class M3ScatterPoint {

    private final DoubleProperty x = new SimpleDoubleProperty(this, "x", 0.0);
    private final DoubleProperty y = new SimpleDoubleProperty(this, "y", 0.0);
    private final DoubleProperty radius = new SimpleDoubleProperty(this, "radius", 6.0);
    private final StringProperty label = new SimpleStringProperty(this, "label", "");
    private final StringProperty extra = new SimpleStringProperty(this, "extra", "");

    public M3ScatterPoint(double x, double y) {
        this("", x, y, 6.0, "");
    }

    public M3ScatterPoint(String label, double x, double y) {
        this(label, x, y, 6.0, "");
    }

    public M3ScatterPoint(String label, double x, double y, double radius) {
        this(label, x, y, radius, "");
    }

    public M3ScatterPoint(double x, double y, double radius, String label) {
        this(label, x, y, radius, "");
    }

    public M3ScatterPoint(String label, double x, double y, double radius, String extra) {
        setLabel(label);
        setX(x);
        setY(y);
        setRadius(radius);
        setExtra(extra);
    }

    public DoubleProperty xProperty() {
        return x;
    }

    public double getX() {
        return x.get();
    }

    public final void setX(double x) {
        this.x.set(x);
    }

    public DoubleProperty yProperty() {
        return y;
    }

    public double getY() {
        return y.get();
    }

    public final void setY(double y) {
        this.y.set(y);
    }

    public DoubleProperty radiusProperty() {
        return radius;
    }

    public double getRadius() {
        return radius.get();
    }

    public final void setRadius(double radius) {
        this.radius.set(radius);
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

    public StringProperty extraProperty() {
        return extra;
    }

    public String getExtra() {
        return extra.get();
    }

    public final void setExtra(String extra) {
        this.extra.set(extra == null ? "" : extra);
    }

    @Override
    public String toString() {
        return String.format("M3ScatterPoint['%s', x=%.2f, y=%.2f, r=%.1f]", getLabel(), getX(), getY(), getRadius());
    }
}
