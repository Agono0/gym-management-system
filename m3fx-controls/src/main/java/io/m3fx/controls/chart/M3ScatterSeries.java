package io.m3fx.controls.chart;

import javafx.beans.property.*;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import javafx.scene.paint.Color;

import java.util.Collection;

@SuppressWarnings("this-escape")
public class M3ScatterSeries {

    private final StringProperty name = new SimpleStringProperty(this, "name", "");
    private final ObjectProperty<Color> color = new SimpleObjectProperty<>(this, "color", null);
    private final BooleanProperty showTrendline = new SimpleBooleanProperty(this, "showTrendline", true);
    private final ObservableList<M3ScatterPoint> data = FXCollections.observableArrayList();

    public M3ScatterSeries(String name) {
        setName(name);
    }

    public M3ScatterSeries(String name, Color color) {
        this(name);
        setColor(color);
    }

    public M3ScatterSeries(String name, Collection<M3ScatterPoint> points) {
        this(name);
        if (points != null) {
            this.data.addAll(points);
        }
    }

    public M3ScatterSeries(String name, Color color, Collection<M3ScatterPoint> points) {
        this(name, points);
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

    public ObjectProperty<Color> colorProperty() {
        return color;
    }

    public Color getColor() {
        return color.get();
    }

    public final void setColor(Color color) {
        this.color.set(color);
    }

    public BooleanProperty showTrendlineProperty() {
        return showTrendline;
    }

    public boolean isShowTrendline() {
        return showTrendline.get();
    }

    public final void setShowTrendline(boolean show) {
        this.showTrendline.set(show);
    }

    public ObservableList<M3ScatterPoint> getData() {
        return data;
    }

    public ObservableList<M3ScatterPoint> getPoints() {
        return data;
    }
}
