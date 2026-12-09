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
import javafx.geometry.Pos;
import javafx.scene.Parent;
import javafx.scene.control.Label;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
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

/**
 * 2.5D Interactive Blueprint &amp; 3D Spatial Linking screen on real data (C5).
 * Conforms to docs/ui/facility/GYM_FLOOR_MAP_UI.md Section 7 and the com.gym.ui foundation
 * contracts (app-ui-foundation.md §9): the header chip counts people currently inside
 * (AttendanceDao, today's check-ins without a check-out) and today's CONFIRMED sessions; the
 * zone telemetry cards derive from EquipmentDao per the documented zone→category mapping —
 * never invented percentages, and a zone without equipment rows shows an honest "no data"
 * state.
 *
 * <p>No machine pin is drawn. {@code M3GymFloorMap} fabricates twelve pins in its constructor
 * (invented machine names, occupants and minutes remaining) and {@link Equipment} carries no
 * floor position, so not one of them could stand for a real row: the list is emptied at load.
 * The component's four demo zones are hidden for the same reason, so the canvas holds the grid
 * and one notice that says what is not drawn and why: no machine pin without a floor position,
 * no heatmap or sensor layer because the component has neither, and the demo zone rectangles
 * hidden on purpose. The layer chips and "Place Equipment Pin" are disabled rather than faked,
 * and the screen carries no perspective toggle and no DXF/PDF export button, because neither
 * exists.
 *
 * <p>The node tree lives in {@code /fxml/gym-floor-map.fxml} (standard FXML: it loads with a
 * plain {@link javafx.fxml.FXMLLoader}); loading it injects every {@code @FXML} field below,
 * and {@link #wireView()} adds what markup cannot express — handlers, tooltips, the theme-role
 * legend dot fills, the clip/zoom transform wiring and the pin-inspection callback.
 */
public class GymFloorMapController implements ScreenController {

    /** Zoom bounds and step for the blueprint viewport. */
    private static final double MIN_ZOOM = 0.5;
    private static final double MAX_ZOOM = 3.0;
    private static final double ZOOM_STEP = 1.15;

    // ---- View fields (injected from gym-floor-map.fxml) ----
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
    /** The honest state over the blueprint: no machine pin can stand for a stored row. */
    private VBox mapNotice;
    /** The pin currently shown in the inspection card (presentational; map-local state). */
    private M3GymFloorMap.EquipmentNode inspectedNode;

    /**
     * The screen's feedback layer. Without one a status message or a dialog has nowhere to draw, so
     * the map's "open the Equipment screen" notice used to be created and thrown away unseen.
     */
    private final M3Overlay feedback = new M3Overlay();

    /** Scales the blueprint inside the clipped viewport; 1.0 = 100%. */
    private final Scale mapScale = new Scale(1.0, 1.0);

    /**
     * Creates the screen: loads the FXML tree, wires behavior and starts the first real
     * occupancy load. The clip/zoom wiring happens here, after the tree exists.
     */
    public GymFloorMapController() {
        // The node tree lives in /fxml/gym-floor-map.fxml; loading it injects every @FXML field.
        viewRoot = FxmlSupport.load(this, "gym-floor-map");
        // The screen root carries the feedback layer, the way the pages that declare it in their
        // FXML do, so it leaves the scene with the page.
        viewRoot.getChildren().add(feedback);

        // Clip the zoomed blueprint to the canvas viewport so it scales instead of spilling
        // over the telemetry rail; keep zoom pivoted at the center of the map.
        Rectangle clip = new Rectangle();
        clip.widthProperty().bind(canvasStackPane.widthProperty());
        clip.heightProperty().bind(canvasStackPane.heightProperty());
        canvasStackPane.setClip(clip);
        mapScale.pivotXProperty().bind(gymFloorMap.widthProperty().divide(2));
        mapScale.pivotYProperty().bind(gymFloorMap.heightProperty().divide(2));
        gymFloorMap.getTransforms().add(mapScale);

        // M3GymFloorMap fabricates twelve pins in its constructor (invented machines, occupants
        // and minutes remaining). Equipment rows have no floor position, so none of them can
        // stand for a real machine: drop them and say what the map is, instead of drawing a
        // floor that no record backs.
        gymFloorMap.getEquipmentList().clear();
        // The canvas draws the four zones the rail knows, named from the same table and in the
        // same order, so the map and the rail never disagree about which zones exist. The
        // rectangles are the component's quadrant grid: they say which zones there are, not
        // where they sit in the building.
        List<String> zoneNames = new ArrayList<>();
        for (String zone : ZONE_CATEGORIES.keySet()) {
            zoneNames.add(zoneName(zone));
        }
        gymFloorMap.setZoneNames(zoneNames);
        gymFloorMap.setZonesVisible(true);
        mapNotice = UiKit.emptyState(I18n.tr("floor.map.noPins"), null, null);
        mapNotice.setMouseTransparent(true);
        mapNotice.setMaxWidth(420);
        mapNotice.setMaxHeight(Region.USE_PREF_SIZE);
        StackPane.setAlignment(mapNotice, Pos.BOTTOM_CENTER);
        // The status strip floats over the page's bottom band (the fallback bar a screen gets when
        // its scene has no inline one). At a 20px margin the strip's top edge cut the notice's
        // last line, so the notice keeps clear of that band instead of sharing it.
        StackPane.setMargin(mapNotice, new Insets(0, 24, 100, 24));
        canvasStackPane.getChildren().add(1, mapNotice);

        wireView();
        // One-click 3D inspection: open the floating card for the tapped machine pin.
        gymFloorMap.setOnInspect3D(this::showInspectionCard);
        loadOccupancy();
    }

    /**
     * Wires behavior onto the nodes loaded from {@code gym-floor-map.fxml}: the button and
     * chip handlers and the legend dot fills (theme roles are runtime values markup cannot
     * express). No tooltip is installed on a disabled control: a disabled node receives no
     * mouse events, so the tooltip would never appear and the reason would stay invisible.
     */
    private void wireView() {
        zoomOutBtn.setOnAction(e -> onZoomOut());
        zoomInBtn.setOnAction(e -> onZoomIn());
        resetViewBtn.setOnAction(e -> onResetView());
        closeInspectBtn.setOnAction(e -> onCloseInspection());
        markMaintenanceBtn.setOnAction(e -> onScheduleServiceFromMap());
        fullAssetBtn.setOnAction(e -> onOpenFullAssetDetails());
        // The pins chip is disabled in the layer strip because there is no pin to show, so this
        // handler cannot fire today; it stays wired for when equipment records carry a floor
        // position and a real pin becomes possible.
        layerPinsChip.setOnAction(e -> onTogglePinsLayer());
        // The zoom readout is a formatted number, never a baked-in "100%".
        zoomPercentLabel.setText(I18n.tr("ui.value.percent", 100));
        // Why the layer chips and Place Equipment Pin are disabled lives in the canvas notice
        // (floor.map.noPins), the one place on this screen a reader actually looks.
        // Semantic role mapping, no hardcoded hex: available = success → the tertiary accent
        // (green family under this seed), occupied/live = the error role, maintenance/service =
        // the neutral secondary accent.
        legendAvailableDot.setFill(UiKit.themeRole(ColorRole.TERTIARY));
        legendOccupiedDot.setFill(UiKit.themeRole(ColorRole.ERROR));
        legendMaintenanceDot.setFill(UiKit.themeRole(ColorRole.SECONDARY));
    }

    // ------------------------------------------------------------------
    // Real data (C5): zone readiness + building occupancy
    // ------------------------------------------------------------------

    /**
     * The documented zone-to-equipment-category mapping (app-ui-foundation.md section 9).
     * Sessions and attendance carry no zone/equipment link, so zone "occupancy" is derived
     * from the zone's equipment readiness (operational = not RETIRED and not IN_MAINTENANCE);
     * a zone without equipment rows shows an honest "no data" state.
     */
    static final Map<String, String> ZONE_CATEGORIES = zoneCategories();

    /**
     * The zone table in a fixed order: the rail's cards and the canvas's rectangles both read it,
     * so neither the card order nor the zone positions may change from one launch to the next
     * (a {@code Map.of} source would have handed them over in an arbitrary order).
     */
    private static Map<String, String> zoneCategories() {
        Map<String, String> zones = new LinkedHashMap<>();
        zones.put("Cardio Deck", "CARDIO");
        zones.put("Free Weights Arena", "FREE WEIGHTS");
        zones.put("Olympic Platforms", "STRENGTH");
        zones.put("Functional Turf", "RECOVERY");
        return zones;
    }

    /**
     * The localized zone name for a {@link #ZONE_CATEGORIES} key (the map keys are the zone's
     * English names; the category values stay untranslated matching strings).
     */
    private static String zoneName(String zone) {
        return switch (zone) {
            case "Cardio Deck" -> I18n.tr("floor.zone.cardio");
            case "Free Weights Arena" -> I18n.tr("floor.zone.freeWeights");
            case "Olympic Platforms" -> I18n.tr("floor.zone.olympic");
            case "Functional Turf" -> I18n.tr("floor.zone.turf");
            default -> zone;
        };
    }

    /**
     * Loads the telemetry rail and header chip from the real DAOs on a background task:
     * equipment readiness per zone (EquipmentDao), people currently inside (AttendanceDao:
     * today's check-ins without a check-out) and today's CONFIRMED session count (SessionDao).
     */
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
                            // Rule 17: occupancy counts CONFIRMED sessions only. The test is the
                            // enum itself: comparing the status's name to a string spelled the rule
                            // a second time, where a rename would quietly count nothing.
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

    /** One load's worth of telemetry data. */
    private record OccupancySnapshot(List<Equipment> equipment, int insideNow,
                                     int sessionsToday, int confirmedToday) {
    }

    /** Rebuilds the zone readiness cards from the loaded equipment rows. */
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

    /**
     * One zone readiness card: "n of m operational" with the ratio as the progress value, or
     * the honest "no equipment data" state when the zone's category has no rows.
     */
    private M3Card zoneCard(String zone, List<Equipment> inZone) {
        M3Card card = new M3Card(CardVariant.ELEVATED);
        card.getStyleClass().add("zone-stat-card");
        VBox content = new VBox(8);
        content.getStyleClass().add("zone-stat-box");
        content.setPadding(new Insets(12, 14, 12, 14));
        // Name stacked above the value: side by side, the name ellipsized in the 300px rail
        // ("Functional ... 1 of 1 operati...") because both labels competed for one line.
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

    /** Small label with one style class. */
    private static Label styledLabel(String text, String styleClass) {
        Label label = new Label(text);
        label.getStyleClass().add(styleClass);
        return label;
    }

    @Override
    public Parent getRoot() {
        return viewRoot;
    }

    /**
     * Localized status chip text for a map node (the component's enum labels are English).
     *
     * @param status the node status
     * @return the display label
     */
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
        // A 3D subscene draws nothing without hardware rendering, which leaves two blank rounded
        // boxes on the card: they read as unrendered content rather than as a viewport this machine
        // cannot fill. Say so instead of showing the emptiness.
        boolean canDraw3d = javafx.application.Platform.isSupported(
                javafx.application.ConditionalFeature.SCENE3D);
        inspectModelViewer3D.setVisible(canDraw3d);
        inspectModelViewer3D.setManaged(canDraw3d);
        inspect3dPlaceholder.setText(I18n.tr("floor.inspect.no3d"));
        inspect3dPlaceholder.setVisible(!canDraw3d);
        inspect3dPlaceholder.setManaged(!canDraw3d);
        // With the viewport hidden the card would keep its 440px height and leave a blank half.
        inspectionGlassCard.setMaxHeight(canDraw3d ? 440 : javafx.scene.layout.Region.USE_PREF_SIZE);
        inspectionGlassCard.setVisible(true);
    }

    /**
     * Opens the inspection card on the first pin. The card is the one surface in the app that sits
     * above something a person can see through, so it is the surface a capture of the glass
     * treatment needs; without this the card is {@code visible="false"} and the capture is of an
     * empty map. No pin is drawn today (see the class comment), so this is a no-op until
     * equipment rows carry a floor position.
     */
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

    /**
     * Pins layer toggle: hides/shows the map's equipment pins. The component redraws on
     * scene/size/mouse events but not on list changes, so the map node is re-added to its
     * container (public API) to force the redraw - a proper redraw hook is the flagged
     * lane-B gap.
     */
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

    /** Forces a map redraw through the public API (re-attaching fires the scene listener). */
    private void refreshMapCanvas() {
        canvasStackPane.getChildren().setAll(gymFloorMap, mapNotice, inspectionGlassCard);
    }

    public void onToggleHeatmapLayer() {
        // Disabled in the layer strip: the component exposes no heatmap layer.
    }

    public void onToggleZonesLayer() {
        // Disabled in the layer strip: the component exposes no zone-boundary toggle.
    }

    public void onToggleSensorsLayer() {
        // Disabled in the layer strip: the component exposes no sensor layer.
    }

    public void onCloseInspection() {
        inspectionGlassCard.setVisible(false);
    }

    /**
     * Presentational: flips the inspected pin into the map's MAINTENANCE state so the map and
     * the inspection card agree. The map's pins are the component's demo nodes (the Equipment
     * model has no floor locations), so there is deliberately no DAO write behind this.
     */
    public void onScheduleServiceFromMap() {
        if (inspectedNode == null) {
            return;
        }
        inspectedNode.status = M3GymFloorMap.EquipmentStatus.MAINTENANCE;
        inspectStatusChip.setText(statusText(M3GymFloorMap.EquipmentStatus.MAINTENANCE));
        inspectConditionChip.setText(I18n.tr("floor.inspect.conditionService"));
        refreshMapCanvas();
    }

    /**
     * Navigates to the Equipment screen through the shell's rail-key handoff (falls back to a
     * status message in standalone previews/tests without the owning shell).
     */
    public void onOpenFullAssetDetails() {
        AppShellController shell = shellFromScene();
        if (shell == null) {
            feedback.showStatus(I18n.tr("floor.status.openShell"));
            return;
        }
        shell.openScreenViaRail("navEquipment", Screen.EQUIPMENT, null);
    }

    /** Capture seam: shows the status the map gives when the owning shell is missing. */
    public void showOpenShellStatusForCapture() {
        feedback.showStatus(I18n.tr("floor.status.openShell"));
    }

    /** The owning shell controller, published by AppShellController in the scene properties. */
    private AppShellController shellFromScene() {
        if (viewRoot.getScene() == null
                || !(viewRoot.getScene().getRoot() instanceof javafx.scene.Parent sceneRoot)) {
            return null;
        }
        Object shell = sceneRoot.getProperties().get(AppShellController.SHELL_CONTROLLER_KEY);
        return shell instanceof AppShellController controller ? controller : null;
    }

}
