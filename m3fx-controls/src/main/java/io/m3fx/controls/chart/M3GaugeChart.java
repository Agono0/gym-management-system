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

/**
 * M3 Radial Gauge / Speedometer Chart for real-time telemetry, athletic biometrics,
 * heart rate monitoring, and output metrics with spring-interpolated animations.
 */
// Suppressed this-escape (false positives javac 27 cannot see across the module boundary):
// (1) the JavaFX property-bean idiom new Simple*Property(this, ...) - the property
// constructor only stores the bean reference, exactly like every built-in control;
// (2) constructor calls to JavaFX final methods (getStyleClass(), setAccessibleRole())
// - final, but javac does not honor ACC_FINAL for symbols from another module. This
// class's own overridable methods are never called during construction.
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

    /** Creates a default percentage gauge (0 to 100%). */
    public M3GaugeChart() {
        this("METRIC", 0.0, 100.0, "%");
    }

    /**
     * Creates a customized radial gauge.
     *
     * @param title gauge metric title
     * @param min minimum value
     * @param max maximum value
     * @param unit value unit string
     */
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

    /** Render invocations, counted by the B6 theme-repaint tests (package-private). */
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

        // 1. Draw Background Track Arc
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

        // Note: JavaFX canvas arc angles: 0 is 3 o'clock, counter-clockwise positive
        gc.strokeArc(arcX, arcY, arcDiam, arcDiam, sAngle, -swAngle, ArcType.OPEN);

        // 2. Draw Progress Arc
        if (norm > 0.001) {
            Color progColor = getProgressColor();
            Color beadColor;
            if (progColor == null) {
                // Dynamic threshold coloring: Primary -> Tertiary -> Error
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
                // Custom accent: use the surface color so the bead stays legible in both modes
                beadColor = ThemeColors.resolve(this, ColorRole.SURFACE);
            }

            gc.setStroke(progColor);
            gc.setLineWidth(trackWidth);
            gc.strokeArc(arcX, arcY, arcDiam, arcDiam, sAngle, -swAngle * norm, ArcType.OPEN);

            // Small indicator bead at the tip
            double currentAngleDeg = sAngle - (swAngle * norm);
            double currentAngleRad = Math.toRadians(currentAngleDeg);
            double tipX = cx + radius * Math.cos(currentAngleRad);
            double tipY = cy - radius * Math.sin(currentAngleRad);

            gc.setFill(beadColor);
            gc.fillOval(tipX - trackWidth * 0.45, tipY - trackWidth * 0.45, trackWidth * 0.9, trackWidth * 0.9);
        }

        // 3. Draw Center Numerical Value & Unit
        Color onSurface = ThemeColors.resolve(this, ColorRole.ON_SURFACE);
        Color onSurfaceVar = ThemeColors.resolve(this, ColorRole.ON_SURFACE_VARIANT);

        gc.setTextAlign(TextAlignment.CENTER);
        gc.setTextBaseline(VPos.CENTER);

        // Value and unit share one baseline: stacking the unit under the number left it sitting
        // alone on its own line ("1" then "%") and, at small radii, collided with the title.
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

        // Title under the value
        gc.setTextAlign(TextAlignment.CENTER);
        gc.setFill(onSurfaceVar);
        gc.setFont(M3Fonts.face(this, FontWeight.BOLD, Math.max(9.0, radius * 0.13)));
        gc.fillText(getTitle().toUpperCase(java.util.Locale.ROOT), cx, cy + (radius * 0.46));
    }

    /** The raw gauge value; changes animate the arc with the M3 gentle spring. */
    public DoubleProperty valueProperty() {
        return value;
    }

    /** Gets the raw gauge value. */
    public double getValue() {
        return value.get();
    }

    /** Sets the raw gauge value; the change animates with the M3 gentle spring. */
    public void setValue(double value) {
        this.value.set(value);
    }

    /** The spring-animated value currently driving the rendered arc. */
    public DoubleProperty animatedValueProperty() {
        return animatedValue;
    }

    /** Gets the spring-animated value currently driving the rendered arc. */
    public double getAnimatedValue() {
        return animatedValue.get();
    }

    /** The lower bound of the gauge scale. */
    public DoubleProperty minValueProperty() {
        return minValue;
    }

    /** Gets the lower bound of the gauge scale. */
    public double getMinValue() {
        return minValue.get();
    }

    /** Sets the lower bound of the gauge scale. */
    public void setMinValue(double minValue) {
        this.minValue.set(minValue);
    }

    /** The upper bound of the gauge scale. */
    public DoubleProperty maxValueProperty() {
        return maxValue;
    }

    /** Gets the upper bound of the gauge scale. */
    public double getMaxValue() {
        return maxValue.get();
    }

    /** Sets the upper bound of the gauge scale. */
    public void setMaxValue(double maxValue) {
        this.maxValue.set(maxValue);
    }

    /** The metric title rendered under the value. */
    public StringProperty titleProperty() {
        return title;
    }

    /** Gets the metric title rendered under the value. */
    public String getTitle() {
        return title.get();
    }

    /** Sets the metric title rendered under the value. */
    public void setTitle(String title) {
        this.title.set(title);
    }

    /** The unit suffix rendered under the value. */
    public StringProperty unitProperty() {
        return unit;
    }

    /** Gets the unit suffix rendered under the value. */
    public String getUnit() {
        return unit.get();
    }

    /** Sets the unit suffix rendered under the value. */
    public void setUnit(String unit) {
        this.unit.set(unit);
    }

    /** Start angle of the track in JavaFX arc degrees (0 = 3 o'clock, positive = counter-clockwise). */
    public DoubleProperty startAngleProperty() {
        return startAngle;
    }

    /** Gets the start angle of the track in JavaFX arc degrees. */
    public double getStartAngle() {
        return startAngle.get();
    }

    /** Sets the start angle of the track in JavaFX arc degrees. */
    public void setStartAngle(double startAngle) {
        this.startAngle.set(startAngle);
    }

    /** Clockwise angular extent of the track in degrees. */
    public DoubleProperty sweepAngleProperty() {
        return sweepAngle;
    }

    /** Gets the clockwise angular extent of the track in degrees. */
    public double getSweepAngle() {
        return sweepAngle.get();
    }

    /** Sets the clockwise angular extent of the track in degrees. */
    public void setSweepAngle(double sweepAngle) {
        this.sweepAngle.set(sweepAngle);
    }

    /** Custom track color, or {@code null} for a dimmed outline-variant track. */
    public ObjectProperty<Color> trackColorProperty() {
        return trackColor;
    }

    /** Gets the custom track color, or {@code null} for the dimmed default track. */
    public Color getTrackColor() {
        return trackColor.get();
    }

    /** Sets the custom track color; {@code null} restores the dimmed outline-variant track. */
    public void setTrackColor(Color trackColor) {
        this.trackColor.set(trackColor);
    }

    /**
     * Custom progress color, or {@code null} for the dynamic threshold ramp
     * (primary &rarr; tertiary &rarr; error as the value approaches the maximum).
     */
    public ObjectProperty<Color> progressColorProperty() {
        return progressColor;
    }

    /** Gets the custom progress color, or {@code null} for the dynamic threshold ramp. */
    public Color getProgressColor() {
        return progressColor.get();
    }

    /** Sets the custom progress color; {@code null} restores the dynamic threshold ramp. */
    public void setProgressColor(Color progressColor) {
        this.progressColor.set(progressColor);
    }

    /** Measured width of a string in the given font, for laying out canvas text. */
    private static double measureText(String text, Font font) {
        javafx.scene.text.Text probe = new javafx.scene.text.Text(text);
        probe.setFont(font);
        return probe.getLayoutBounds().getWidth();
    }
}

