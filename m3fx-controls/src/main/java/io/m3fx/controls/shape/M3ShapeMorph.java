package io.m3fx.controls.shape;

import io.m3fx.controls.internal.SpringAnimation;
import io.m3fx.controls.common.SpringParams;
import io.m3fx.controls.internal.ThemeColors;
import io.m3fx.core.theme.ColorRole;
import javafx.beans.property.DoubleProperty;
import javafx.beans.property.ObjectProperty;
import javafx.beans.property.SimpleDoubleProperty;
import javafx.beans.property.SimpleObjectProperty;
import javafx.scene.canvas.Canvas;
import javafx.scene.canvas.GraphicsContext;
import javafx.scene.layout.Region;
import javafx.scene.paint.Color;

@SuppressWarnings("this-escape")
public class M3ShapeMorph extends Region {

    public enum ShapeType {
        ROUNDED_RECTANGLE,
        PILL,
        CIRCLE,
        CLOVER,
        SCALLOP,
        DIAMOND
    }

    private final ObjectProperty<ShapeType> shapeType =
            new SimpleObjectProperty<>(this, "shapeType", ShapeType.ROUNDED_RECTANGLE);
    private final DoubleProperty morphProgress =
            new SimpleDoubleProperty(this, "morphProgress", 1.0);

    private ShapeType fromShape = ShapeType.ROUNDED_RECTANGLE;
    private ShapeType toShape = ShapeType.ROUNDED_RECTANGLE;
    private final Canvas canvas = new Canvas();

    public M3ShapeMorph() {
        this(ShapeType.ROUNDED_RECTANGLE);
    }

    public M3ShapeMorph(ShapeType initialShape) {
        getStyleClass().add("m3-shape-morph");
        getChildren().add(canvas);
        setShapeType(initialShape);
        this.fromShape = initialShape;
        this.toShape = initialShape;

        morphProgressProperty().addListener((obs, oldV, newV) -> renderCanvas());
        shapeTypeProperty().addListener((obs, oldV, newV) -> {
            fromShape = oldV == null ? newV : oldV;
            toShape = newV;
            renderCanvas();
        });

        canvas.widthProperty().bind(widthProperty());
        canvas.heightProperty().bind(heightProperty());

        widthProperty().addListener((obs, o, n) -> renderCanvas());
        heightProperty().addListener((obs, o, n) -> renderCanvas());
        sceneProperty().addListener((obs, o, n) -> renderCanvas());

        setMinSize(48, 48);
        setPrefSize(120, 120);
    }

    public ObjectProperty<ShapeType> shapeTypeProperty() {
        return shapeType;
    }

    public ShapeType getShapeType() {
        return shapeType.get();
    }

    public void setShapeType(ShapeType shapeType) {
        this.shapeType.set(shapeType);
    }

    public DoubleProperty morphProgressProperty() {
        return morphProgress;
    }

    public double getMorphProgress() {
        return morphProgress.get();
    }

    public void morphTo(ShapeType newShape, SpringParams params) {
        if (newShape == null) {
            return;
        }
        if (newShape == this.toShape && morphProgress.get() >= 1.0) {
            return;
        }
        this.fromShape = this.toShape;
        this.toShape = newShape;
        this.shapeType.set(newShape);
        this.morphProgress.set(0.0);
        SpringAnimation.animate(morphProgress, 1.0, params == null ? SpringAnimation.DEFAULT : params, null);
    }

    public void morphTo(ShapeType newShape) {
        morphTo(newShape, SpringAnimation.BOUNCY);
    }

    private void renderCanvas() {
        double w = getWidth() > 0 ? getWidth() : getPrefWidth();
        double h = getHeight() > 0 ? getHeight() : getPrefHeight();
        if (w <= 0 || h <= 0) {
            return;
        }

        GraphicsContext gc = canvas.getGraphicsContext2D();
        gc.clearRect(0, 0, w, h);

        Color fill = ThemeColors.resolve(this, ColorRole.PRIMARY_CONTAINER);
        Color stroke = ThemeColors.resolve(this, ColorRole.PRIMARY);

        gc.setFill(fill);
        gc.setStroke(stroke);
        gc.setLineWidth(2.0);

        double t = Math.max(0.0, Math.min(1.0, getMorphProgress()));
        drawMorphedShape(gc, w, h, fromShape, toShape, t);
    }

    private static void drawMorphedShape(
            GraphicsContext gc, double w, double h, ShapeType from, ShapeType to, double t) {
        double padding = 3.0;
        double cx = w / 2.0;
        double cy = h / 2.0;
        double maxRadius = (Math.min(w, h) / 2.0) - padding;

        double cornerRadiusFrom = getCornerRadius(from, maxRadius);
        double cornerRadiusTo = getCornerRadius(to, maxRadius);
        double cr = cornerRadiusFrom + (cornerRadiusTo - cornerRadiusFrom) * t;

        double petalDepthFrom = getPetalDepth(from);
        double petalDepthTo = getPetalDepth(to);
        double pd = petalDepthFrom + (petalDepthTo - petalDepthFrom) * t;

        double diamondFrom = from == ShapeType.DIAMOND ? 1.0 : 0.0;
        double diamondTo = to == ShapeType.DIAMOND ? 1.0 : 0.0;
        double dw = diamondFrom + (diamondTo - diamondFrom) * t;

        int lobes = (int) Math.round(lobeCount(from) + (lobeCount(to) - lobeCount(from)) * t);

        if (pd > 0.02) {
            gc.beginPath();
            double angleStep = (2 * Math.PI) / lobes;
            double rBase = maxRadius * (1.0 - pd * 0.35);
            double rCtrl = maxRadius * (1.0 + pd * 0.35);

            double x0 = cx + rBase * Math.cos(0);
            double y0 = cy + rBase * Math.sin(0);
            gc.moveTo(x0, y0);

            for (int i = 0; i < lobes; i++) {
                double a1 = i * angleStep;
                double aMid = a1 + angleStep * 0.5;
                double a2 = (i + 1) * angleStep;

                double cx1 = cx + rCtrl * Math.cos(aMid);
                double cy1 = cy + rCtrl * Math.sin(aMid);
                double xEnd = cx + rBase * Math.cos(a2);
                double yEnd = cy + rBase * Math.sin(a2);

                gc.bezierCurveTo(cx1, cy1, cx1, cy1, xEnd, yEnd);
            }
            gc.closePath();
            gc.fill();
            gc.stroke();
            return;
        }

        if (dw > 0.5) {
            gc.beginPath();
            gc.moveTo(cx, padding);
            gc.lineTo(w - padding, cy);
            gc.lineTo(cx, h - padding);
            gc.lineTo(padding, cy);
            gc.closePath();
            gc.fill();
            gc.stroke();
            return;
        }

        double rx = padding;
        double ry = padding;
        double rw = w - padding * 2;
        double rh = h - padding * 2;
        double arc = Math.min(cr * 2, Math.min(rw, rh));

        gc.fillRoundRect(rx, ry, rw, rh, arc, arc);
        gc.strokeRoundRect(rx, ry, rw, rh, arc, arc);
    }

    private static double getCornerRadius(ShapeType type, double maxRadius) {
        return switch (type) {
            case ROUNDED_RECTANGLE -> 16.0;
            case PILL -> maxRadius;
            case CIRCLE -> maxRadius;
            case DIAMOND -> 0.0;
            default -> 24.0;
        };
    }

    private static double getPetalDepth(ShapeType type) {
        return switch (type) {
            case CLOVER -> 0.45;
            case SCALLOP -> 0.30;
            default -> 0.0;
        };
    }

    private static int lobeCount(ShapeType type) {
        return type == ShapeType.SCALLOP ? 8 : 4;
    }
}
