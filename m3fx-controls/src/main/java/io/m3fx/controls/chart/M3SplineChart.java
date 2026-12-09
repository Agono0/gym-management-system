package io.m3fx.controls.chart;

import io.m3fx.controls.internal.ThemeColors;
import io.m3fx.core.theme.ColorRole;
import io.m3fx.core.token.TypeScale;
import io.m3fx.controls.internal.M3Fonts;
import javafx.beans.property.BooleanProperty;
import javafx.beans.property.DoubleProperty;
import javafx.beans.property.SimpleBooleanProperty;
import javafx.beans.property.SimpleDoubleProperty;
import javafx.collections.FXCollections;
import javafx.collections.ListChangeListener;
import javafx.collections.ObservableList;
import javafx.scene.canvas.Canvas;
import javafx.scene.canvas.GraphicsContext;
import javafx.scene.input.MouseEvent;
import javafx.scene.layout.Region;
import javafx.scene.paint.Color;
import javafx.scene.paint.CycleMethod;
import javafx.scene.paint.LinearGradient;
import javafx.scene.paint.Stop;
import javafx.scene.shape.StrokeLineCap;
import javafx.scene.shape.StrokeLineJoin;
import javafx.scene.text.FontWeight;

import java.util.ArrayList;
import java.util.List;

@SuppressWarnings("this-escape")
public class M3SplineChart extends Region {

    private final ObservableList<M3DataSeries> seriesList = FXCollections.observableArrayList();
    private final BooleanProperty areaFill = new SimpleBooleanProperty(this, "areaFill", true);
    private final DoubleProperty fillOpacity = new SimpleDoubleProperty(this, "fillOpacity", 0.20);
    private final BooleanProperty showPoints = new SimpleBooleanProperty(this, "showPoints", true);
    private final BooleanProperty showGrid = new SimpleBooleanProperty(this, "showGrid", true);
    private final BooleanProperty showCrosshair = new SimpleBooleanProperty(this, "showCrosshair", true);

    private final Canvas canvas = new Canvas();

    private double hoverMouseX = -1;
    private double hoverMouseY = -1;
    private boolean isHovering = false;

    public M3SplineChart() {
        getStyleClass().add("m3-spline-chart");
        getChildren().add(canvas);

        canvas.widthProperty().bind(widthProperty());
        canvas.heightProperty().bind(heightProperty());

        widthProperty().addListener((obs, o, n) -> render());
        heightProperty().addListener((obs, o, n) -> render());
        ChartThemeSupport.attach(this, this::render);

        seriesList.addListener((ListChangeListener<M3DataSeries>) c -> {
            while (c.next()) {
                if (c.wasAdded()) {
                    for (M3DataSeries s : c.getAddedSubList()) {
                        s.getData().addListener((ListChangeListener<M3DataPoint>) c2 -> render());
                    }
                }
            }
            render();
        });

        areaFill.addListener((obs, o, n) -> render());
        fillOpacity.addListener((obs, o, n) -> render());
        showPoints.addListener((obs, o, n) -> render());
        showGrid.addListener((obs, o, n) -> render());
        showCrosshair.addListener((obs, o, n) -> render());

        initInteractivity();

        a11yRefresh = ChartA11y.install(this, () -> ChartA11y.describeSeries("chart.a11y.kind.line", "Line chart", seriesList), seriesList);

        setPrefSize(500, 260);
        setMinSize(200, 140);
    }

    private void initInteractivity() {
        canvas.addEventHandler(MouseEvent.MOUSE_MOVED, e -> {
            hoverMouseX = e.getX();
            hoverMouseY = e.getY();
            isHovering = true;
            render();
        });

        canvas.addEventHandler(MouseEvent.MOUSE_EXITED, e -> {
            isHovering = false;
            hoverMouseX = -1;
            hoverMouseY = -1;
            render();
        });
    }

    public ObservableList<M3DataSeries> getSeriesList() {
        return seriesList;
    }

    public BooleanProperty areaFillProperty() {
        return areaFill;
    }

    public boolean isAreaFill() {
        return areaFill.get();
    }

    public void setAreaFill(boolean areaFill) {
        this.areaFill.set(areaFill);
    }

    public DoubleProperty fillOpacityProperty() {
        return fillOpacity;
    }

    public double getFillOpacity() {
        return fillOpacity.get();
    }

    public void setFillOpacity(double fillOpacity) {
        this.fillOpacity.set(fillOpacity);
    }

    public BooleanProperty showPointsProperty() {
        return showPoints;
    }

    public boolean isShowPoints() {
        return showPoints.get();
    }

    public void setShowPoints(boolean showPoints) {
        this.showPoints.set(showPoints);
    }

    public BooleanProperty showGridProperty() {
        return showGrid;
    }

    public boolean isShowGrid() {
        return showGrid.get();
    }

    public void setShowGrid(boolean showGrid) {
        this.showGrid.set(showGrid);
    }

    public BooleanProperty showCrosshairProperty() {
        return showCrosshair;
    }

    public boolean isShowCrosshair() {
        return showCrosshair.get();
    }

    public void setShowCrosshair(boolean showCrosshair) {
        this.showCrosshair.set(showCrosshair);
    }

    private Color resolveSeriesColor(int index, M3DataSeries series) {
        if (series.getColor() != null) {
            return series.getColor();
        }
        return switch (index % 4) {
            case 0 -> ThemeColors.resolve(this, ColorRole.PRIMARY);
            case 1 -> ThemeColors.resolve(this, ColorRole.TERTIARY);
            case 2 -> ThemeColors.resolve(this, ColorRole.SECONDARY);
            default -> ThemeColors.resolve(this, ColorRole.ERROR);
        };
    }

    int renderCountForTesting;

    int drawnPointsForTesting;

    private Runnable a11yRefresh = () -> { };

    private void render() {
        a11yRefresh.run();
        renderCountForTesting++;
        drawnPointsForTesting = 0;
        double w = getWidth() > 0 ? getWidth() : getPrefWidth();
        double h = getHeight() > 0 ? getHeight() : getPrefHeight();
        if (w <= 0 || h <= 0) {
            return;
        }

        GraphicsContext gc = canvas.getGraphicsContext2D();
        gc.clearRect(0, 0, w, h);

        double padLeft = 44.0;
        double padRight = 24.0;
        double padTop = 20.0;
        double padBottom = 32.0;

        double plotW = w - padLeft - padRight;
        double plotH = h - padTop - padBottom;
        if (plotW <= 0 || plotH <= 0) {
            return;
        }

        double minVal = Double.MAX_VALUE;
        double maxVal = -Double.MAX_VALUE;
        int maxPoints = 0;

        for (M3DataSeries series : seriesList) {
            if (series.getData().size() > maxPoints) {
                maxPoints = series.getData().size();
            }
            for (M3DataPoint pt : series.getData()) {
                if (pt.getValue() < minVal) minVal = pt.getValue();
                if (pt.getValue() > maxVal) maxVal = pt.getValue();
            }
        }

        if (maxPoints < 1 || minVal == Double.MAX_VALUE) {
            return;
        }

        if (minVal == maxVal) {
            if (minVal > 0) {
                minVal = 0;
                maxVal += 10;
            } else if (minVal < 0) {
                maxVal = 0;
                minVal -= 10;
            } else {
                minVal = 0;
                maxVal = 10;
            }
        } else {
            double range = maxVal - minVal;
            if (minVal >= 0) {
                minVal = 0;
            } else {
                minVal -= range * 0.05;
            }
            maxVal = maxVal + range * 0.1;
        }

        double[] yTicks = ChartTicks.compute(minVal, maxVal, 4);
        minVal = yTicks[0];
        maxVal = yTicks[yTicks.length - 1];

        Color gridColor = ThemeColors.resolve(this, ColorRole.OUTLINE_VARIANT);
        Color textColor = ThemeColors.resolve(this, ColorRole.ON_SURFACE_VARIANT);

        if (isShowGrid()) {
            gc.setStroke(Color.color(gridColor.getRed(), gridColor.getGreen(), gridColor.getBlue(), 0.3));
            gc.setLineWidth(1.0);
            gc.setLineDashes(4.0, 4.0);

            gc.setFill(textColor);
            gc.setFont(M3Fonts.face(this, FontWeight.NORMAL, TypeScale.LABEL_SMALL.size()));

            int lastTick = yTicks.length - 1;
            for (int i = 0; i <= lastTick; i++) {
                double val = yTicks[lastTick - i];
                double y = padTop + i / (double) lastTick * plotH;

                gc.strokeLine(padLeft, y, padLeft + plotW, y);
                gc.fillText(ChartTicks.label(val), 6, y + 4);
            }
            gc.setLineDashes(null);
        }

        for (int sIdx = 0; sIdx < seriesList.size(); sIdx++) {
            M3DataSeries series = seriesList.get(sIdx);
            int n = series.getData().size();
            if (n < 1) continue;

            Color seriesColor = resolveSeriesColor(sIdx, series);
            double[] px = new double[n];
            double[] py = new double[n];

            for (int i = 0; i < n; i++) {
                px[i] = pointX(i, n, padLeft, plotW);
                double norm = (series.getData().get(i).getValue() - minVal) / (maxVal - minVal);
                py[i] = padTop + (1.0 - norm) * plotH;

            }

            if (n == 1) {
                gc.setFill(ThemeColors.resolve(this, ColorRole.SURFACE));
                gc.setStroke(seriesColor);
                gc.setLineWidth(2.0);
                gc.fillOval(px[0] - 3.5, py[0] - 3.5, 7, 7);
                gc.strokeOval(px[0] - 3.5, py[0] - 3.5, 7, 7);
                drawnPointsForTesting++;
                continue;
            }

            if (isAreaFill() && getFillOpacity() > 0.001) {
                gc.beginPath();
                gc.moveTo(px[0], py[0]);
                drawSmoothCurve(gc, px, py);
                gc.lineTo(px[n - 1], padTop + plotH);
                gc.lineTo(px[0], padTop + plotH);
                gc.closePath();

                Color topColor = Color.color(seriesColor.getRed(), seriesColor.getGreen(), seriesColor.getBlue(), getFillOpacity());
                Color btmColor = Color.color(seriesColor.getRed(), seriesColor.getGreen(), seriesColor.getBlue(), 0.0);
                LinearGradient grad = new LinearGradient(0, 0, 0, 1, true, CycleMethod.NO_CYCLE,
                        new Stop(0, topColor), new Stop(1, btmColor));
                gc.setFill(grad);
                gc.fill();
            }

            gc.beginPath();
            gc.moveTo(px[0], py[0]);
            drawSmoothCurve(gc, px, py);
            gc.setStroke(seriesColor);
            gc.setLineWidth(2.5);
            gc.setLineCap(StrokeLineCap.ROUND);
            gc.setLineJoin(StrokeLineJoin.ROUND);
            gc.stroke();

            if (isShowPoints()) {
                gc.setFill(ThemeColors.resolve(this, ColorRole.SURFACE));
                gc.setStroke(seriesColor);
                gc.setLineWidth(2.0);
                for (int i = 0; i < n; i++) {
                    gc.fillOval(px[i] - 3.5, py[i] - 3.5, 7, 7);
                    gc.strokeOval(px[i] - 3.5, py[i] - 3.5, 7, 7);
                }
                drawnPointsForTesting += n;
            }
        }

        if (!seriesList.isEmpty()) {
            M3DataSeries firstSeries = seriesList.get(0);
            int n = firstSeries.getData().size();
            gc.setFill(textColor);
            gc.setFont(M3Fonts.face(this, FontWeight.NORMAL, TypeScale.LABEL_SMALL.size()));

            int step = Math.max(1, n / 7);
            for (int i = 0; i < n; i += step) {
                double x = pointX(i, n, padLeft, plotW);
                String lbl = firstSeries.getData().get(i).getLabel();
                gc.fillText(lbl, x - 10, padTop + plotH + 18);
            }
        }

        if (isShowCrosshair() && isHovering && hoverMouseX >= padLeft - 20 && hoverMouseX <= padLeft + plotW + 20
                && !seriesList.isEmpty()) {
            M3DataSeries firstSeries = seriesList.get(0);
            int firstCount = firstSeries.getData().size();
            if (firstCount >= 2) {
                int[] indices = crosshairIndices(hoverMouseX, padLeft, plotW);
                double targetX = padLeft + (indices[0] / (double) (firstCount - 1)) * plotW;

                gc.setStroke(Color.color(textColor.getRed(), textColor.getGreen(), textColor.getBlue(), 0.5));
                gc.setLineWidth(1.0);
                gc.setLineDashes(3.0, 3.0);
                gc.strokeLine(targetX, padTop, targetX, padTop + plotH);
                gc.setLineDashes(null);

                List<String> tooltipLines = new ArrayList<>();
                tooltipLines.add(firstSeries.getData().get(indices[0]).getLabel());

                for (int sIdx = 0; sIdx < seriesList.size(); sIdx++) {
                    M3DataSeries series = seriesList.get(sIdx);
                    int n = series.getData().size();
                    if (indices[sIdx] < 0 || indices[sIdx] >= n) continue;
                    M3DataPoint pt = series.getData().get(indices[sIdx]);
                    double px = padLeft + (indices[sIdx] / (double) (n - 1)) * plotW;
                    double norm = (pt.getValue() - minVal) / (maxVal - minVal);
                    double py = padTop + (1.0 - norm) * plotH;
                    Color sColor = resolveSeriesColor(sIdx, series);

                    gc.setFill(Color.color(sColor.getRed(), sColor.getGreen(), sColor.getBlue(), 0.3));
                    gc.fillOval(px - 7, py - 7, 14, 14);
                    gc.setFill(sColor);
                    gc.fillOval(px - 4, py - 4, 8, 8);

                    tooltipLines.add(series.getName() + ": " + String.format("%.1f", pt.getValue()));
                }

                drawTooltip(gc, targetX, hoverMouseY, tooltipLines);
            }
        }
    }

    int[] crosshairIndices(double hoverX, double padLeft, double plotW) {
        int[] indices = new int[seriesList.size()];
        for (int s = 0; s < seriesList.size(); s++) {
            int n = seriesList.get(s).getData().size();
            indices[s] = n >= 2 ? nearestIndex(hoverX, padLeft, plotW, n) : -1;
        }
        return indices;
    }

    private void drawTooltip(GraphicsContext gc, double targetX, double targetY, List<String> lines) {
        double lineH = 16.0;
        double pad = 8.0;
        double tipW = 120.0;
        double tipH = pad * 2 + lines.size() * lineH;

        double tipX = targetX + 12;
        if (tipX + tipW > getWidth() - 10) {
            tipX = Math.max(10, targetX - tipW - 12);
        }
        double tipY = Math.max(10, Math.min(getHeight() - tipH - 10, targetY - tipH / 2.0));

        Color bg = ThemeColors.resolve(this, ColorRole.INVERSE_SURFACE);
        Color text = ThemeColors.resolve(this, ColorRole.INVERSE_ON_SURFACE);

        gc.setFill(bg);
        gc.fillRoundRect(tipX, tipY, tipW, tipH, 4, 4);

        gc.setFill(text);
        gc.setFont(M3Fonts.face(this, FontWeight.BOLD, TypeScale.LABEL_SMALL.size()));
        if (!lines.isEmpty()) {
            gc.fillText(lines.get(0), tipX + pad, tipY + pad + 11);
        }

        gc.setFont(M3Fonts.face(this, FontWeight.NORMAL, TypeScale.LABEL_SMALL.size()));
        for (int i = 1; i < lines.size(); i++) {
            gc.fillText(lines.get(i), tipX + pad, tipY + pad + 11 + i * lineH);
        }
    }

    static int nearestIndex(double hoverX, double padLeft, double plotW, int pointCount) {
        int best = -1;
        double bestDist = Double.MAX_VALUE;
        for (int i = 0; i < pointCount; i++) {
            double x = pointX(i, pointCount, padLeft, plotW);
            double dist = Math.abs(hoverX - x);
            if (dist < bestDist) {
                bestDist = dist;
                best = i;
            }
        }
        return best;
    }

    private static double pointX(int index, int count, double padLeft, double plotW) {
        return count <= 1 ? padLeft : padLeft + (index / (double) (count - 1)) * plotW;
    }

    private static void drawSmoothCurve(GraphicsContext gc, double[] x, double[] y) {
        int n = x.length;
        if (n == 2) {
            gc.lineTo(x[1], y[1]);
            return;
        }
        for (int i = 0; i < n - 1; i++) {
            double p0x = i > 0 ? x[i - 1] : x[i];
            double p0y = i > 0 ? y[i - 1] : y[i];
            double p1x = x[i];
            double p1y = y[i];
            double p2x = x[i + 1];
            double p2y = y[i + 1];
            double p3x = i < n - 2 ? x[i + 2] : p2x;
            double p3y = i < n - 2 ? y[i + 2] : p2y;

            double cp1x = p1x + (p2x - p0x) / 6.0;
            double cp1y = p1y + (p2y - p0y) / 6.0;
            double cp2x = p2x - (p3x - p1x) / 6.0;
            double cp2y = p2y - (p3y - p1y) / 6.0;

            double bandLo = Math.min(p1y, p2y);
            double bandHi = Math.max(p1y, p2y);
            cp1y = Math.max(bandLo, Math.min(bandHi, cp1y));
            cp2y = Math.max(bandLo, Math.min(bandHi, cp2y));

            gc.bezierCurveTo(cp1x, cp1y, cp2x, cp2y, p2x, p2y);
        }
    }
}

