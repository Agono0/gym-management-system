package com.gym.controller;

import com.gym.dao.AttendanceDao;
import com.gym.dao.EquipmentDao;
import com.gym.dao.SessionDao;
import com.gym.model.Equipment;
import com.gym.model.EquipmentStatus;
import com.gym.model.SessionStatus;
import com.gym.ui.Data;
import com.gym.ui.I18n;
import com.gym.ui.UiKit;
import io.m3fx.controls.card.CardVariant;
import io.m3fx.controls.card.M3Card;
import io.m3fx.controls.button.M3Button;
import io.m3fx.controls.chip.M3Chip;
import io.m3fx.controls.effect.M3GlassPane;
import io.m3fx.controls.floorplan.M3GymFloorMap;
import io.m3fx.controls.iconbutton.M3IconButton;
import io.m3fx.controls.progress.M3LinearProgress;
import io.m3fx.controls.overlay.M3Overlay;
import io.m3fx.controls.scene3d.M3ModelViewer3D;
import io.m3fx.core.theme.ColorRole;
import javafx.fxml.FXML;
import javafx.geometry.Insets;
import javafx.scene.Parent;
import javafx.scene.control.Label;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.scene.shape.Circle;
import javafx.scene.shape.Rectangle;
import javafx.scene.transform.Scale;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

public class GymFloorMapController implements ScreenController {

    private static final double MIN_ZOOM = 0.5;
    private static final double MAX_ZOOM = 3.0;
    private static final double ZOOM_STEP = 1.15;

    @FXML private StackPane viewRoot;
    @FXML private StackPane canvasStackPane;
    @FXML private M3GymFloorMap gymFloorMap;
    @FXML private M3Chip occupancyChip;
    @FXML private VBox zoneCardsBox;
    @FXML private Label zoomPercentLabel;
    @FXML private M3Chip layerPinsChip;
    @FXML private M3Chip layerHeatmapChip;
    @FXML private M3Chip layerZonesChip;
    @FXML private M3Chip layerSensorsChip;
    @FXML private M3GlassPane inspectionGlassCard;
    @FXML private Label inspect3dPlaceholder;
    @FXML private Label inspectEquipmentNameLabel;
    @FXML private M3Chip inspectStatusChip;
    @FXML private M3Chip inspectConditionChip;
    @FXML private M3ModelViewer3D inspectModelViewer3D;
    @FXML private Label inspectLastMaintLabel;
    @FXML private M3IconButton zoomOutBtn;
    @FXML private M3IconButton zoomInBtn;
    @FXML private M3Button resetViewBtn;
    @FXML private M3IconButton closeInspectBtn;
    @FXML private M3Button markMaintenanceBtn;
    @FXML private M3Button fullAssetBtn;
    @FXML private M3Button placePinBtn;
    @FXML private Circle legendAvailableDot;
    @FXML private Circle legendOccupiedDot;
    @FXML private Circle legendMaintenanceDot;

    private boolean pinsShown = true;
    private List<M3GymFloorMap.EquipmentNode> savedPins = List.of();
    @FXML private Label mapNotice;
    private M3GymFloorMap.EquipmentNode inspectedNode;

    private final M3Overlay feedback = new M3Overlay();

    private final Scale mapScale = new Scale(1.0, 1.0);

    public GymFloorMapController() {
        viewRoot = FxmlSupport.load(this, "gym-floor-map");
        viewRoot.getChildren().add(feedback);

        Rectangle clip = new Rectangle();
        clip.widthProperty().bind(canvasStackPane.widthProperty());
        clip.heightProperty().bind(canvasStackPane.heightProperty());
        canvasStackPane.setClip(clip);
        mapScale.pivotXProperty().bind(gymFloorMap.widthProperty().divide(2));
        mapScale.pivotYProperty().bind(gymFloorMap.heightProperty().divide(2));
        gymFloorMap.getTransforms().add(mapScale);

        gymFloorMap.getEquipmentList().clear();
        List<String> zoneNames = new ArrayList<>();
        for (String zone : ZONE_CATEGORIES.keySet()) {
            zoneNames.add(zoneName(zone));
        }
        gymFloorMap.setZoneNames(zoneNames);
        gymFloorMap.setZonesVisible(true);

        wireView();
        gymFloorMap.setOnInspect3D(this::showInspectionCard);
        loadOccupancy();
    }

    private void wireView() {
        zoomOutBtn.setOnAction(e -> onZoomOut());
        zoomInBtn.setOnAction(e -> onZoomIn());
        resetViewBtn.setOnAction(e -> onResetView());
        closeInspectBtn.setOnAction(e -> onCloseInspection());
        markMaintenanceBtn.setOnAction(e -> onScheduleServiceFromMap());
        fullAssetBtn.setOnAction(e -> onOpenFullAssetDetails());
        layerPinsChip.setOnAction(e -> onTogglePinsLayer());
        zoomPercentLabel.setText(I18n.tr("ui.value.percent", 100));
        legendAvailableDot.setFill(UiKit.themeRole(ColorRole.TERTIARY));
        legendOccupiedDot.setFill(UiKit.themeRole(ColorRole.ERROR));
        legendMaintenanceDot.setFill(UiKit.themeRole(ColorRole.SECONDARY));
    }

    static final Map<String, String> ZONE_CATEGORIES = zoneCategories();

    private static Map<String, String> zoneCategories() {
        Map<String, String> zones = new LinkedHashMap<>();
        zones.put("Cardio Deck", "CARDIO");
        zones.put("Free Weights Arena", "FREE WEIGHTS");
        zones.put("Olympic Platforms", "STRENGTH");
        zones.put("Functional Turf", "RECOVERY");
        return zones;
    }

    private static String zoneName(String zone) {
        return switch (zone) {
            case "Cardio Deck" -> I18n.tr("floor.zone.cardio");
            case "Free Weights Arena" -> I18n.tr("floor.zone.freeWeights");
            case "Olympic Platforms" -> I18n.tr("floor.zone.olympic");
            case "Functional Turf" -> I18n.tr("floor.zone.turf");
            default -> zone;
        };
    }

    public void loadOccupancy() {
        Data.loadAsync(zoneCardsBox,
                () -> {
                    Data.ensureReady();
                    List<Equipment> equipment = new EquipmentDao().findAll();
                    String today = LocalDate.now().toString();
                    int insideNow = 0;
                    for (var attendance : new AttendanceDao().findAll()) {
                        if (today.equals(attendance.getDate())
                                && (attendance.getCheckOut() == null
                                    || attendance.getCheckOut().isBlank())) {
                            insideNow++;
                        }
                    }
                    int confirmedToday = 0;
                    int sessionsToday = 0;
                    for (var session : new SessionDao().findAll()) {
                        if (today.equals(session.getDate())) {
                            sessionsToday++;
                            if (session.getStatus() == SessionStatus.CONFIRMED) {
                                confirmedToday++;
                            }
                        }
                    }
                    return new OccupancySnapshot(equipment, insideNow, sessionsToday,
                            confirmedToday);
                },
                snapshot -> {
                    occupancyChip.setText(I18n.tr("floor.header.occupancy",
                            snapshot.insideNow(), snapshot.sessionsToday(),
                            snapshot.confirmedToday()));
                    rebuildZoneCards(snapshot.equipment());
                },
                error -> {
                    occupancyChip.setText(I18n.tr("floor.header.occupancyError"));
                    zoneCardsBox.getChildren().setAll(
                            UiKit.errorState(error.getMessage(), this::loadOccupancy));
                });
    }

    private record OccupancySnapshot(List<Equipment> equipment, int insideNow,
                                     int sessionsToday, int confirmedToday) {
    }

    private void rebuildZoneCards(List<Equipment> equipment) {
        zoneCardsBox.getChildren().clear();
        for (Map.Entry<String, String> zone : ZONE_CATEGORIES.entrySet()) {
            List<Equipment> inZone = equipment.stream()
                    .filter(item -> zone.getValue().equalsIgnoreCase(
                            item.getCategory() == null ? "" : item.getCategory().trim()))
                    .toList();
            zoneCardsBox.getChildren().add(zoneCard(zone.getKey(), inZone));
        }
    }

    private M3Card zoneCard(String zone, List<Equipment> inZone) {
        M3Card card = new M3Card(CardVariant.ELEVATED);
        card.getStyleClass().add("zone-stat-card");
        VBox content = new VBox(8);
        content.getStyleClass().add("zone-stat-box");
        content.setPadding(new Insets(12, 14, 12, 14));
        Label nameLabel = styledLabel(zoneName(zone), "zone-name");
        nameLabel.setWrapText(true);

        if (inZone.isEmpty()) {
            Label noData = styledLabel(I18n.tr("floor.zone.noData"), "zone-val-low");
            noData.setWrapText(true);
            content.getChildren().addAll(new VBox(2, nameLabel, noData));
            card.setContent(content);
            return card;
        }
        long operational = inZone.stream()
                .filter(item -> item.getStatus() != EquipmentStatus.IN_MAINTENANCE
                        && item.getStatus() != EquipmentStatus.RETIRED)
                .count();
        double ratio = (double) operational / inZone.size();
        Label valueLabel = styledLabel(
                I18n.tr("floor.zone.operational", operational, inZone.size()), "zone-val-normal");
        if (ratio < 0.6) {
            valueLabel.getStyleClass().add("zone-val-warn");
        }
        valueLabel.setWrapText(true);
        VBox row = new VBox(2, nameLabel, valueLabel);
        M3LinearProgress bar = new M3LinearProgress(ratio);
        bar.getStyleClass().add(ratio < 0.6 ? "progress-warn" : "progress-normal");
        content.getChildren().addAll(row, bar);
        card.setContent(content);
        return card;
    }

    private static Label styledLabel(String text, String styleClass) {
        Label label = new Label(text);
        label.getStyleClass().add(styleClass);
        return label;
    }

    @Override
    public Parent getRoot() {
        return viewRoot;
    }

    private static String statusText(M3GymFloorMap.EquipmentStatus status) {
        String key = switch (status) {
            case AVAILABLE -> "floor.status.available";
            case IN_USE -> "floor.status.inUse";
            case MAINTENANCE -> "floor.status.maintenance";
        };
        String text = I18n.tr(key);
        return I18n.isRtl() ? text : text.toUpperCase(Locale.ROOT);
    }

    private void showInspectionCard(M3GymFloorMap.EquipmentNode node) {
        if (node == null) {
            return;
        }
        inspectedNode = node;
        inspectEquipmentNameLabel.setText(I18n.tr("floor.inspect.title", node.name, node.id));
        if (node.status != null) {
            inspectStatusChip.setText(statusText(node.status));
            inspectConditionChip.setText(I18n.tr(node.status
                    == M3GymFloorMap.EquipmentStatus.MAINTENANCE
                    ? "floor.inspect.conditionService" : "floor.inspect.conditionGood"));
        }
        inspectLastMaintLabel.setText(I18n.tr("floor.inspect.operator",
                node.currentUser == null || node.currentUser.isBlank() ? "—" : node.currentUser,
                node.timeRemainingMinutes));
        if (node.modelType != null) {
            inspectModelViewer3D.setCurrentModel(node.modelType);
        }
        boolean canDraw3d = javafx.application.Platform.isSupported(
                javafx.application.ConditionalFeature.SCENE3D);
        inspectModelViewer3D.setVisible(canDraw3d);
        inspectModelViewer3D.setManaged(canDraw3d);
        inspect3dPlaceholder.setText(I18n.tr("floor.inspect.no3d"));
        inspect3dPlaceholder.setVisible(!canDraw3d);
        inspect3dPlaceholder.setManaged(!canDraw3d);
        inspectionGlassCard.setMaxHeight(canDraw3d ? 440 : javafx.scene.layout.Region.USE_PREF_SIZE);
        inspectionGlassCard.setVisible(true);
    }

    public void inspectFirstPin() {
        var nodes = gymFloorMap.getEquipmentList();
        if (nodes != null && !nodes.isEmpty()) {
            showInspectionCard(nodes.get(0));
        }
    }

    private void applyZoom(double factor) {
        double zoom = Math.max(MIN_ZOOM, Math.min(MAX_ZOOM, mapScale.getX() * factor));
        mapScale.setX(zoom);
        mapScale.setY(zoom);
        zoomPercentLabel.setText(I18n.tr("ui.value.percent", Math.round(zoom * 100)));
    }

    public void onZoomIn() {
        applyZoom(ZOOM_STEP);
    }

    public void onZoomOut() {
        applyZoom(1.0 / ZOOM_STEP);
    }

    public void onResetView() {
        mapScale.setX(1.0);
        mapScale.setY(1.0);
        zoomPercentLabel.setText(I18n.tr("ui.value.percent", 100));
    }

    public void onTogglePinsLayer() {
        if (pinsShown) {
            savedPins = List.copyOf(gymFloorMap.getEquipmentList());
            gymFloorMap.getEquipmentList().clear();
        } else if (!savedPins.isEmpty()) {
            gymFloorMap.getEquipmentList().setAll(savedPins);
        }
        pinsShown = !pinsShown;
        refreshMapCanvas();
    }

    private void refreshMapCanvas() {
        canvasStackPane.getChildren().setAll(gymFloorMap, inspectionGlassCard);
    }

    public void onToggleHeatmapLayer() {
    }

    public void onToggleZonesLayer() {
    }

    public void onToggleSensorsLayer() {
    }

    public void onCloseInspection() {
        inspectionGlassCard.setVisible(false);
    }

    public void onScheduleServiceFromMap() {
        if (inspectedNode == null) {
            return;
        }
        inspectedNode.status = M3GymFloorMap.EquipmentStatus.MAINTENANCE;
        inspectStatusChip.setText(statusText(M3GymFloorMap.EquipmentStatus.MAINTENANCE));
        inspectConditionChip.setText(I18n.tr("floor.inspect.conditionService"));
        refreshMapCanvas();
    }

    public void onOpenFullAssetDetails() {
        AppShellController shell = shellFromScene();
        if (shell == null) {
            feedback.showStatus(I18n.tr("floor.status.openShell"));
            return;
        }
        shell.openScreenViaRail("navEquipment", Screen.EQUIPMENT, null);
    }

    public void showOpenShellStatusForCapture() {
        feedback.showStatus(I18n.tr("floor.status.openShell"));
    }

    private AppShellController shellFromScene() {
        if (viewRoot.getScene() == null
                || !(viewRoot.getScene().getRoot() instanceof javafx.scene.Parent sceneRoot)) {
            return null;
        }
        Object shell = sceneRoot.getProperties().get(AppShellController.SHELL_CONTROLLER_KEY);
        return shell instanceof AppShellController controller ? controller : null;
    }

}
