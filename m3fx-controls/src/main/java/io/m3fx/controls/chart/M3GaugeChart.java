package io.m3fx.controls.chart;

import io.m3fx.controls.internal.SpringAnimation;
import io.m3fx.controls.internal.ThemeColors;
import io.m3fx.core.theme.ColorRole;
import io.m3fx.controls.internal.M3Fonts;
import javafx.beans.property.*;
import javafx.geometry.VPos;
import javafx.scene.canvas.Canvas;
import javafx.scene.canvas.GraphicsContext;
import javafx.scene.layout.Region;
import javafx.scene.paint.Color;
import javafx.scene.shape.ArcType;
import javafx.scene.shape.StrokeLineCap;
import javafx.scene.text.Font;
import javafx.scene.text.FontWeight;
import javafx.scene.text.TextAlignment;

@SuppressWarnings("this-escape")
public class M3GaugeChart extends Region {

    private final DoubleProperty value = new SimpleDoubleProperty(this, "value", 0.0);
    private final DoubleProperty animatedValue = new SimpleDoubleProperty(this, "animatedValue", 0.0);
    private final DoubleProperty minValue = new SimpleDoubleProperty(this, "minValue", 0.0);
    private final DoubleProperty maxValue = new SimpleDoubleProperty(this, "maxValue", 100.0);

    private final StringProperty title = new SimpleStringProperty(this, "title", "METRIC");
    private final StringProperty unit = new SimpleStringProperty(this, "unit", "%");

    private final DoubleProperty startAngle = new SimpleDoubleProperty(this, "startAngle", 135.0);
    private final DoubleProperty sweepAngle = new SimpleDoubleProperty(this, "sweepAngle", 270.0);

    private final ObjectProperty<Color> trackColor = new SimpleObjectProperty<>(this, "trackColor", null);
    private final ObjectProperty<Color> progressColor = new SimpleObjectProperty<>(this, "progressColor", null);

    private final Canvas canvas = new Canvas();

    public M3GaugeChart() {
        this("METRIC", 0.0, 100.0, "%");
    }

    public M3GaugeChart(String title, double min, double max, String unit) {
        getStyleClass().add("m3-gauge-chart");

        setTitle(title);
        setMinValue(min);
        setMaxValue(max);
        setUnit(unit);

        getChildren().add(canvas);
        canvas.widthProperty().bind(widthProperty());
        canvas.heightProperty().bind(heightProperty());

        widthProperty().addListener(e -> redraw());
        heightProperty().addListener(e -> redraw());
        minValue.addListener(e -> redraw());
        maxValue.addListener(e -> redraw());
        this.title.addListener(e -> redraw());
        this.unit.addListener(e -> redraw());
        startAngle.addListener(e -> redraw());
        sweepAngle.addListener(e -> redraw());

        value.addListener((obs, o, n) -> {
            SpringAnimation.animate(animatedValue, n.doubleValue(), SpringAnimation.GENTLE, null);
        });

        animatedValue.addListener(e -> redraw());

        ChartThemeSupport.attach(this, this::redraw);

        ChartA11y.install(this, () -> ChartA11y.t("chart.a11y.gauge", "{0}: {1}, range {2} to {3}",
                getTitle(), ChartA11y.num(getValue())
                        + (getUnit() == null || getUnit().isEmpty() ? "" : " " + getUnit()),
                ChartA11y.num(getMinValue()), ChartA11y.num(getMaxValue())),
                value, this.title, this.unit, minValue, maxValue);

        setPrefSize(240, 240);
        setMinSize(160, 160);
    }

    int renderCountForTesting;

    private void redraw() {
        renderCountForTesting++;
        double w = getWidth();
        double h = getHeight();
        if (w <= 0 || h <= 0) return;

        GraphicsContext gc = canvas.getGraphicsContext2D();
        gc.clearRect(0, 0, w, h);

        double cx = w / 2.0;
        double cy = h / 2.0;
        double radius = Math.min(cx, cy) - 24.0;
        if (radius <= 10) return;

        double min = getMinValue();
        double max = Math.max(min + 0.001, getMaxValue());
        double curVal = getAnimatedValue();
        double norm = Math.max(0.0, Math.min(1.0, (curVal - min) / (max - min)));

        double sAngle = getStartAngle();
        double swAngle = getSweepAngle();

        double trackWidth = Math.max(8.0, radius * 0.14);

        Color bgTrack = getTrackColor();
        if (bgTrack == null) {
            Color outline = ThemeColors.resolve(this, ColorRole.OUTLINE_VARIANT);
            bgTrack = Color.color(outline.getRed(), outline.getGreen(), outline.getBlue(), 0.35);
        }

        gc.setLineWidth(trackWidth);
        gc.setLineCap(StrokeLineCap.ROUND);
        gc.setStroke(bgTrack);

        double arcX = cx - radius;
        double arcY = cy - radius;
        double arcDiam = radius * 2.0;

        gc.strokeArc(arcX, arcY, arcDiam, arcDiam, sAngle, -swAngle, ArcType.OPEN);

        if (norm > 0.001) {
            Color progColor = getProgressColor();
            Color beadColor;
            if (progColor == null) {
                if (norm < 0.65) {
                    progColor = ThemeColors.resolve(this, ColorRole.PRIMARY);
                    beadColor = ThemeColors.resolve(this, ColorRole.ON_PRIMARY);
                } else if (norm < 0.85) {
                    progColor = ThemeColors.resolve(this, ColorRole.TERTIARY);
                    beadColor = ThemeColors.resolve(this, ColorRole.ON_TERTIARY);
                } else {
                    progColor = ThemeColors.resolve(this, ColorRole.ERROR);
                    beadColor = ThemeColors.resolve(this, ColorRole.ON_ERROR);
                }
            } else {
                beadColor = ThemeColors.resolve(this, ColorRole.SURFACE);
            }

            gc.setStroke(progColor);
            gc.setLineWidth(trackWidth);
            gc.strokeArc(arcX, arcY, arcDiam, arcDiam, sAngle, -swAngle * norm, ArcType.OPEN);

            double currentAngleDeg = sAngle - (swAngle * norm);
            double currentAngleRad = Math.toRadians(currentAngleDeg);
            double tipX = cx + radius * Math.cos(currentAngleRad);
            double tipY = cy - radius * Math.sin(currentAngleRad);

            gc.setFill(beadColor);
            gc.fillOval(tipX - trackWidth * 0.45, tipY - trackWidth * 0.45, trackWidth * 0.9, trackWidth * 0.9);
        }

        Color onSurface = ThemeColors.resolve(this, ColorRole.ON_SURFACE);
        Color onSurfaceVar = ThemeColors.resolve(this, ColorRole.ON_SURFACE_VARIANT);

        gc.setTextAlign(TextAlignment.CENTER);
        gc.setTextBaseline(VPos.CENTER);

        Font valueFont = M3Fonts.face(this, FontWeight.BOLD, Math.max(16.0, radius * 0.34));
        Font unitFont = M3Fonts.face(this, FontWeight.NORMAL, Math.max(10.0, radius * 0.16));
        String valText = (Math.abs(curVal - Math.round(curVal)) < 0.05)
                ? String.format(java.util.Locale.ROOT, "%.0f", curVal)
                : String.format(java.util.Locale.ROOT, "%.1f", curVal);
        String unitText = getUnit() == null ? "" : getUnit().trim();
        double gap = unitText.isEmpty() ? 0.0 : Math.max(3.0, radius * 0.07);
        double valueWidth = measureText(valText, valueFont);
        double unitWidth = unitText.isEmpty() ? 0.0 : measureText(unitText, unitFont);
        double blockLeft = cx - (valueWidth + gap + unitWidth) / 2.0;
        double valueLine = cy - radius * 0.06;

        gc.setTextAlign(TextAlignment.LEFT);
        gc.setFill(onSurface);
        gc.setFont(valueFont);
        gc.fillText(valText, blockLeft, valueLine);
        if (!unitText.isEmpty()) {
            gc.setFill(onSurfaceVar);
            gc.setFont(unitFont);
            gc.fillText(unitText, blockLeft + valueWidth + gap, valueLine);
        }

        gc.setTextAlign(TextAlignment.CENTER);
        gc.setFill(onSurfaceVar);
        gc.setFont(M3Fonts.face(this, FontWeight.BOLD, Math.max(9.0, radius * 0.13)));
        gc.fillText(getTitle().toUpperCase(java.util.Locale.ROOT), cx, cy + (radius * 0.46));
    }

    public DoubleProperty valueProperty() {
        return value;
    }

    public double getValue() {
        return value.get();
    }

    public void setValue(double value) {
        this.value.set(value);
    }

    public DoubleProperty animatedValueProperty() {
        return animatedValue;
    }

    public double getAnimatedValue() {
        return animatedValue.get();
    }

    public DoubleProperty minValueProperty() {
        return minValue;
    }

    public double getMinValue() {
        return minValue.get();
    }

    public void setMinValue(double minValue) {
        this.minValue.set(minValue);
    }

    public DoubleProperty maxValueProperty() {
        return maxValue;
    }

    public double getMaxValue() {
        return maxValue.get();
    }

    public void setMaxValue(double maxValue) {
        this.maxValue.set(maxValue);
    }

    public StringProperty titleProperty() {
        return title;
    }

    public String getTitle() {
        return title.get();
    }

    public void setTitle(String title) {
        this.title.set(title);
    }

    public StringProperty unitProperty() {
        return unit;
    }

    public String getUnit() {
        return unit.get();
    }

    public void setUnit(String unit) {
        this.unit.set(unit);
    }

    public DoubleProperty startAngleProperty() {
        return startAngle;
    }

    public double getStartAngle() {
        return startAngle.get();
    }

    public void setStartAngle(double startAngle) {
        this.startAngle.set(startAngle);
    }

    public DoubleProperty sweepAngleProperty() {
        return sweepAngle;
    }

    public double getSweepAngle() {
        return sweepAngle.get();
    }

    public void setSweepAngle(double sweepAngle) {
        this.sweepAngle.set(sweepAngle);
    }

    public ObjectProperty<Color> trackColorProperty() {
        return trackColor;
    }

    public Color getTrackColor() {
        return trackColor.get();
    }

    public void setTrackColor(Color trackColor) {
        this.trackColor.set(trackColor);
    }

    public ObjectProperty<Color> progressColorProperty() {
        return progressColor;
    }

    public Color getProgressColor() {
        return progressColor.get();
    }

    public void setProgressColor(Color progressColor) {
        this.progressColor.set(progressColor);
    }

    private static double measureText(String text, Font font) {
        javafx.scene.text.Text probe = new javafx.scene.text.Text(text);
        probe.setFont(font);
        return probe.getLayoutBounds().getWidth();
    }
}

