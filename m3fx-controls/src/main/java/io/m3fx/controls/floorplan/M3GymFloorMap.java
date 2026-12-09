package io.m3fx.controls.floorplan;

import io.m3fx.controls.button.ButtonVariant;
import io.m3fx.controls.button.M3Button;
import io.m3fx.controls.card.CardVariant;
import io.m3fx.controls.card.M3Card;
import io.m3fx.controls.common.M3ControlText;
import io.m3fx.controls.internal.M3Fonts;
import io.m3fx.controls.internal.ThemeColors;
import io.m3fx.controls.scene3d.M3ModelViewer3D.ModelType;
import io.m3fx.core.theme.ColorRole;
import io.m3fx.core.token.TypeScale;
import javafx.beans.property.BooleanProperty;
import javafx.beans.property.ObjectProperty;
import javafx.beans.property.SimpleBooleanProperty;
import javafx.beans.property.SimpleObjectProperty;
import javafx.collections.FXCollections;
import javafx.collections.ListChangeListener;
import javafx.collections.ObservableList;
import javafx.geometry.Insets;
import javafx.geometry.VPos;
import javafx.scene.Cursor;
import javafx.scene.canvas.Canvas;
import javafx.scene.canvas.GraphicsContext;
import javafx.scene.control.Label;
import javafx.scene.input.MouseEvent;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.scene.paint.Color;
import javafx.scene.text.Font;
import javafx.scene.text.FontWeight;
import javafx.scene.text.TextAlignment;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

@SuppressWarnings("this-escape")
public class M3GymFloorMap extends StackPane {

    private static final double DESIGN_WIDTH = 720.0;
    private static final double DESIGN_HEIGHT = 420.0;


    public enum EquipmentStatus {
        AVAILABLE("Available"),
        IN_USE("In Use"),
        MAINTENANCE("Maintenance");

        public final String label;

        EquipmentStatus(String label) {
            this.label = label;
        }
    }

    public static class ZoneArea {
        public final String name;
        public final double x, y, width, height;
        public final Color color;

        public ZoneArea(String name, double x, double y, double width, double height, Color color) {
            this.name = name;
            this.x = x;
            this.y = y;
            this.width = width;
            this.height = height;
            this.color = color;
        }
    }

    public static class EquipmentNode {
        public final String id;
        public final String name;
        public final ModelType modelType;
        public final double x, y;
        public EquipmentStatus status;
        public String currentUser;
        public int timeRemainingMinutes;

        public EquipmentNode(String id, String name, ModelType modelType, double x, double y,
                             EquipmentStatus status, String currentUser, int timeRemainingMinutes) {
            this.id = id;
            this.name = name;
            this.modelType = modelType;
            this.x = x;
            this.y = y;
            this.status = status;
            this.currentUser = currentUser;
            this.timeRemainingMinutes = timeRemainingMinutes;
        }
    }

    private final Canvas canvas = new Canvas();
    private final List<ZoneArea> zones = new ArrayList<>();
    private final ObservableList<EquipmentNode> equipmentList = FXCollections.observableArrayList();

    private final ObjectProperty<Consumer<EquipmentNode>> onInspect3D =
            new SimpleObjectProperty<>(this, "onInspect3D", null);

    private EquipmentNode hoveredNode = null;
    private EquipmentNode selectedNode = null;

    private final M3Card detailCard = new M3Card(CardVariant.ELEVATED);
    private final Label detailTitle = new Label();
    private final Label detailStatus = new Label();
    private final Label detailUser = new Label();
    private final M3Button inspect3DBtn = new M3Button("View in 3D Inspector", ButtonVariant.FILLED);

    public M3GymFloorMap() {
        getStyleClass().add("m3-gym-floor-map");

        getChildren().add(canvas);
        canvas.widthProperty().bind(widthProperty());
        canvas.heightProperty().bind(heightProperty());

        buildDefaultZones();
        buildDefaultEquipment();

        initDetailCard();

        canvas.addEventHandler(MouseEvent.MOUSE_MOVED, this::handleMouseMoved);
        canvas.addEventHandler(MouseEvent.MOUSE_CLICKED, this::handleMouseClicked);
        canvas.addEventHandler(MouseEvent.MOUSE_EXITED, e -> {
            hoveredNode = null;
            setCursor(Cursor.DEFAULT);
            redraw();
        });

        widthProperty().addListener(e -> redraw());
        heightProperty().addListener(e -> redraw());
        sceneProperty().addListener((obs, o, n) -> redraw());
        pinsVisible.addListener((obs, o, v) -> redraw());
        zonesVisible.addListener((obs, o, v) -> redraw());
        equipmentList.addListener((ListChangeListener<EquipmentNode>) c -> redraw());

        setPrefSize(720, 420);
        setMinSize(480, 300);
    }

    private void buildDefaultZones() {
        zones.add(new ZoneArea("FREE WEIGHTS ARENA", 20, 20, 320, 180,
                ThemeColors.resolve(this, ColorRole.PRIMARY)));
        zones.add(new ZoneArea("CARDIO DECK", 360, 20, 320, 180,
                ThemeColors.resolve(this, ColorRole.TERTIARY)));
        zones.add(new ZoneArea("FUNCTIONAL CROSSFIT CAGE", 20, 220, 320, 180,
                ThemeColors.resolve(this, ColorRole.SECONDARY)));
        zones.add(new ZoneArea("RECOVERY LOUNGE & SPA", 360, 220, 320, 180,
                ThemeColors.resolve(this, ColorRole.SURFACE_CONTAINER_HIGH)));
    }

    private void buildDefaultEquipment() {
        equipmentList.addAll(
                new EquipmentNode("EQ-01", "Power Squat Cage & Barbell", ModelType.SQUAT_RACK, 80, 80,
                        EquipmentStatus.IN_USE, null, 0),
                new EquipmentNode("EQ-02", "Dual Pulley Cable Crossover", ModelType.CABLE_CROSSOVER, 180, 80,
                        EquipmentStatus.AVAILABLE, null, 0),
                new EquipmentNode("EQ-03", "Commercial 45° Leg Press", ModelType.LEG_PRESS, 280, 80,
                        EquipmentStatus.IN_USE, null, 0),
                new EquipmentNode("EQ-04", "Olympic Flat Barbell Bench", ModelType.BARBELL, 100, 150,
                        EquipmentStatus.AVAILABLE, null, 0),
                new EquipmentNode("EQ-05", "Pro Hex Dumbbells (5-50kg)", ModelType.DUMBBELL, 200, 150,
                        EquipmentStatus.AVAILABLE, null, 0),
                new EquipmentNode("EQ-06", "Preacher Bicep Curl Bench", ModelType.PREACHER_BENCH, 290, 150,
                        EquipmentStatus.IN_USE, null, 0),

                new EquipmentNode("EQ-07", "Commercial HIIT Treadmill #1", ModelType.TREADMILL, 420, 80,
                        EquipmentStatus.AVAILABLE, null, 0),
                new EquipmentNode("EQ-08", "Magnetic Exercise Bike #2", ModelType.EXERCISE_BIKE, 520, 80,
                        EquipmentStatus.MAINTENANCE, null, 0),
                new EquipmentNode("EQ-09", "Water Ergometer Rowing Machine", ModelType.ROWING_MACHINE, 620, 80,
                        EquipmentStatus.IN_USE, null, 0),

                new EquipmentNode("EQ-10", "Heavy Leather Punching Bag", ModelType.PUNCHING_BAG, 100, 290,
                        EquipmentStatus.IN_USE, null, 0),
                new EquipmentNode("EQ-11", "Competition Kettlebell Station", ModelType.KETTLEBELL, 220, 290,
                        EquipmentStatus.AVAILABLE, null, 0),
                new EquipmentNode("EQ-12", "Multi-Angle Utility Bench", ModelType.WORKOUT_BENCH, 480, 290,
                        EquipmentStatus.AVAILABLE, null, 0)
        );
    }

    private void initDetailCard() {
        detailCard.setVisible(false);
        detailCard.setManaged(false);
        detailCard.setMaxSize(240, 160);

        detailTitle.getStyleClass().add("title-small-emphasized");
        detailStatus.getStyleClass().add("label-small-emphasized");
        detailUser.getStyleClass().add("label-small");

        inspect3DBtn.setOnAction(e -> {
            if (selectedNode != null && getOnInspect3D() != null) {
                getOnInspect3D().accept(selectedNode);
            }
        });

        VBox content = new VBox(6, detailTitle, detailStatus, detailUser, inspect3DBtn);
        content.setPadding(new Insets(12));
        detailCard.setContent(content);

        getChildren().add(detailCard);
    }

    private double scaleX() {
        return getWidth() > 0 ? getWidth() / DESIGN_WIDTH : 1.0;
    }

    private double scaleY() {
        return getHeight() > 0 ? getHeight() / DESIGN_HEIGHT : 1.0;
    }

    private void handleMouseMoved(MouseEvent e) {
        double w = getWidth();
        double h = getHeight();
        if (w <= 0 || h <= 0) {
            return;
        }
        double mx = e.getX() / scaleX();
        double my = e.getY() / scaleY();
        EquipmentNode found = null;
        if (!pinsVisible.get()) {
            if (hoveredNode != null) {
                hoveredNode = null;
                setCursor(Cursor.DEFAULT);
                redraw();
            }
            return;
        }

        for (EquipmentNode eq : equipmentList) {
            double dx = mx - eq.x;
            double dy = my - eq.y;
            if (dx * dx + dy * dy <= 225) {
                found = eq;
                break;
            }
        }

        if (found != hoveredNode) {
            hoveredNode = found;
            setCursor(hoveredNode != null ? Cursor.HAND : Cursor.DEFAULT);
            redraw();
        }
    }

    private void handleMouseClicked(MouseEvent e) {
        if (hoveredNode != null) {
            selectedNode = hoveredNode;
            showDetailCard(selectedNode);
        } else {
            selectedNode = null;
            detailCard.setVisible(false);
        }
        redraw();
    }

    private static String statusKey(EquipmentStatus status) {
        switch (status) {
            case IN_USE:
                return "control.floorMap.inUse";
            case MAINTENANCE:
                return "control.floorMap.maintenance";
            default:
                return "control.floorMap.available";
        }
    }

    private void showDetailCard(EquipmentNode node) {
        detailTitle.setText(node.name);
        detailStatus.setText(M3ControlText.text("control.floorMap.status", "Status: {0}",
                M3ControlText.text(statusKey(node.status), node.status.label)));
        detailStatus.setStyle("-fx-text-fill: " + toHex(statusColor(node.status)) + ";");

        if (node.status == EquipmentStatus.IN_USE) {
            detailUser.setText(node.currentUser == null || node.currentUser.isBlank()
                    ? M3ControlText.text("control.floorMap.occupiedNoMember",
                            "Occupied - no member recorded on this map")
                    : M3ControlText.text("control.floorMap.occupiedBy", "Occupied by: {0}",
                            node.currentUser)
                        + "\n" + M3ControlText.text("control.floorMap.timeLeft",
                            "Time left: ~{0} min", String.valueOf(node.timeRemainingMinutes)));
        } else if (node.status == EquipmentStatus.MAINTENANCE) {
            detailUser.setText(M3ControlText.text("control.floorMap.maintenanceDetail",
                    "Under routine technician maintenance"));
        } else {
            detailUser.setText(M3ControlText.text("control.floorMap.availableDetail",
                    "Open for all members right now"));
        }

        double cardX = Math.max(6, Math.min(getWidth() - 250, node.x * scaleX() + 18));
        double cardY = Math.max(6, Math.min(getHeight() - 170, node.y * scaleY() - 40));
        detailCard.setLayoutX(cardX);
        detailCard.setLayoutY(cardY);
        detailCard.setVisible(true);
    }

    private Color statusColor(EquipmentStatus status) {
        return switch (status) {
            case AVAILABLE -> ThemeColors.resolve(this, ColorRole.PRIMARY);
            case IN_USE -> ThemeColors.resolve(this, ColorRole.TERTIARY);
            case MAINTENANCE -> ThemeColors.resolve(this, ColorRole.ERROR);
        };
    }

    private void redraw() {
        double w = getWidth();
        double h = getHeight();
        if (w <= 0 || h <= 0 || !Double.isFinite(w) || !Double.isFinite(h)) return;
        w = Math.min(2560.0, w);
        h = Math.min(1600.0, h);

        double sx = w / DESIGN_WIDTH;
        double sy = h / DESIGN_HEIGHT;

        GraphicsContext gc = canvas.getGraphicsContext2D();
        gc.clearRect(0, 0, w, h);

        Color gridColor = ThemeColors.resolve(this, ColorRole.OUTLINE_VARIANT);
        gc.setStroke(Color.color(gridColor.getRed(), gridColor.getGreen(), gridColor.getBlue(), 0.12));
        gc.setLineWidth(1.0);
        for (double x = 0; x < w; x += 24) {
            gc.strokeLine(x, 0, x, h);
        }
        for (double y = 0; y < h; y += 24) {
            gc.strokeLine(0, y, w, y);
        }

        Color pinLabelColor = ThemeColors.resolve(this, ColorRole.ON_SURFACE);
        Color pinRingColor = ThemeColors.resolve(this, ColorRole.SURFACE);
        Font zoneTitleFont = M3Fonts.face(this, FontWeight.BOLD, TypeScale.LABEL_SMALL.size());
        Font pinLabelFont = M3Fonts.face(this, FontWeight.BOLD, TypeScale.LABEL_SMALL.size());
        for (ZoneArea z : zonesVisible.get() ? zones : List.<ZoneArea>of()) {
            double zx = z.x * sx;
            double zy = z.y * sy;
            double zw = z.width * sx;
            double zh = z.height * sy;

            Color fill = Color.color(z.color.getRed(), z.color.getGreen(), z.color.getBlue(), 0.08);
            gc.setFill(fill);
            gc.fillRoundRect(zx, zy, zw, zh, 14, 14);

            Color border = Color.color(z.color.getRed(), z.color.getGreen(), z.color.getBlue(), 0.35);
            gc.setStroke(border);
            gc.setLineWidth(1.5);
            gc.strokeRoundRect(zx, zy, zw, zh, 14, 14);

            gc.setFill(pinLabelColor);
            gc.setFont(zoneTitleFont);
            gc.setTextBaseline(VPos.TOP);
            boolean rtlTitle = M3Fonts.isRtl(this);
            String zoneTitle = io.m3fx.controls.chart.M3ChartText.text(
                    "floorMap.zone."
                            + z.name.toLowerCase(java.util.Locale.ROOT)
                                    .replaceAll("[^a-z0-9]+", "_")
                                    .replaceAll("^_|_$", ""),
                    z.name);
            zoneTitle = fitToWidth(zoneTitle, zoneTitleFont, Math.max(24.0, zw - 24.0));
            gc.setTextAlign(rtlTitle ? TextAlignment.RIGHT : TextAlignment.LEFT);
            gc.fillText(zoneTitle, rtlTitle ? zx + zw - 12 : zx + 12, zy + 10);
        }

        for (EquipmentNode eq : pinsVisible.get() ? equipmentList : List.<EquipmentNode>of()) {
            boolean isHover = (eq == hoveredNode);
            boolean isSelect = (eq == selectedNode);
            double r = isHover || isSelect ? 13.0 : 9.0;
            double px = eq.x * sx;
            double py = eq.y * sy;
            Color statusCol = statusColor(eq.status);

            if (isHover || isSelect) {
                Color halo = Color.color(
                        statusCol.getRed(), statusCol.getGreen(), statusCol.getBlue(), 0.35);
                gc.setFill(halo);
                gc.fillOval(px - r * 1.8, py - r * 1.8, r * 3.6, r * 3.6);
            }

            gc.setFill(statusCol);
            gc.fillOval(px - r, py - r, r * 2, r * 2);

            gc.setStroke(pinRingColor);
            gc.setLineWidth(2.0);
            gc.strokeOval(px - r, py - r, r * 2, r * 2);

            gc.setFill(pinLabelColor);
            gc.setFont(pinLabelFont);
            gc.setTextAlign(TextAlignment.CENTER);
            gc.setTextBaseline(VPos.TOP);
            gc.fillText(eq.id, px, py + r + 4);
        }
    }

    private static String fitToWidth(String text, Font font, double maxWidth) {
        if (text == null || text.isEmpty() || textWidth(text, font) <= maxWidth) {
            return text;
        }
        String ellipsis = "\u2026";
        int end = text.length();
        while (end > 0 && textWidth(text.substring(0, end) + ellipsis, font) > maxWidth) {
            end--;
        }
        return end <= 0 ? ellipsis : text.substring(0, end).trim() + ellipsis;
    }

    private static double textWidth(String text, Font font) {
        javafx.scene.text.Text probe = new javafx.scene.text.Text(text);
        probe.setFont(font);
        return probe.getLayoutBounds().getWidth();
    }

    private static String toHex(Color c) {
        return String.format("#%02X%02X%02X",
                (int) (c.getRed() * 255),
                (int) (c.getGreen() * 255),
                (int) (c.getBlue() * 255));
    }

    private final BooleanProperty pinsVisible = new SimpleBooleanProperty(this, "pinsVisible", true);

    private final BooleanProperty zonesVisible = new SimpleBooleanProperty(this, "zonesVisible", true);

    public BooleanProperty pinsVisibleProperty() {
        return pinsVisible;
    }

    public boolean isPinsVisible() {
        return pinsVisible.get();
    }

    public void setPinsVisible(boolean visible) {
        pinsVisible.set(visible);
    }

    public BooleanProperty zonesVisibleProperty() {
        return zonesVisible;
    }

    public boolean isZonesVisible() {
        return zonesVisible.get();
    }

    public void setZonesVisible(boolean visible) {
        zonesVisible.set(visible);
    }

    private static final double[][] ZONE_SLOTS = {
        {20, 20, 320, 180}, {360, 20, 320, 180}, {20, 220, 320, 180}, {360, 220, 320, 180}};

    private static final ColorRole[] ZONE_ROLES = {
        ColorRole.PRIMARY, ColorRole.TERTIARY, ColorRole.SECONDARY, ColorRole.SURFACE_CONTAINER_HIGH};

    public void setZoneNames(List<String> names) {
        zones.clear();
        if (names != null) {
            for (int i = 0; i < names.size() && i < ZONE_SLOTS.length; i++) {
                double[] slot = ZONE_SLOTS[i];
                zones.add(new ZoneArea(names.get(i), slot[0], slot[1], slot[2], slot[3],
                        ThemeColors.resolve(this, ZONE_ROLES[i])));
            }
        }
        redraw();
    }

    public ObservableList<EquipmentNode> getEquipmentList() {
        return equipmentList;
    }

    public ObjectProperty<Consumer<EquipmentNode>> onInspect3DProperty() {
        return onInspect3D;
    }

    public Consumer<EquipmentNode> getOnInspect3D() {
        return onInspect3D.get();
    }

    public void setOnInspect3D(Consumer<EquipmentNode> onInspect3D) {
        this.onInspect3D.set(onInspect3D);
    }
}
