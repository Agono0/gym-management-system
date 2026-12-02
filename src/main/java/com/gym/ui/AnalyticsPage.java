package com.gym.ui;

import io.m3fx.controls.M3Stylesheets;
import io.m3fx.controls.appbar.M3TopAppBar;
import io.m3fx.controls.appbar.TopAppBarVariant;
import io.m3fx.controls.button.ButtonVariant;
import io.m3fx.controls.button.M3Button;
import io.m3fx.controls.button.M3SplitButton.SplitButtonSize;
import io.m3fx.controls.button.M3SplitButton;
import io.m3fx.controls.card.CardVariant;
import io.m3fx.controls.card.M3Card;
import io.m3fx.controls.carousel.M3Carousel;
import io.m3fx.controls.chart.M3ActivityCalendar;
import io.m3fx.controls.chart.M3BarChart;
import io.m3fx.controls.chart.M3DataPoint;
import io.m3fx.controls.chart.M3DataSeries;
import io.m3fx.controls.chart.M3DonutChart;
import io.m3fx.controls.chart.M3FunnelChart;
import io.m3fx.controls.chart.M3FunnelStage;
import io.m3fx.controls.chart.M3GaugeChart;
import io.m3fx.controls.chart.M3Heatmap;
import io.m3fx.controls.chart.M3RadarChart;
import io.m3fx.controls.chart.M3ScatterPlot;
import io.m3fx.controls.chart.M3ScatterPoint;
import io.m3fx.controls.chart.M3ScatterSeries;
import io.m3fx.controls.chart.M3Sparkline;
import io.m3fx.controls.chart.M3SplineChart;
import io.m3fx.controls.chip.ChipVariant;
import io.m3fx.controls.chip.M3Chip;
import io.m3fx.controls.command.M3CommandPalette;
import io.m3fx.controls.common.M3Badge;
import io.m3fx.controls.common.M3Divider;
import io.m3fx.controls.common.M3Tooltip;
import io.m3fx.controls.common.SpringParams;
import io.m3fx.controls.data.M3DataTable;
import io.m3fx.controls.data.M3SpeedDial;
import io.m3fx.controls.data.M3StatCard;
import io.m3fx.controls.data.M3Stepper;
import io.m3fx.controls.data.M3Timeline.Status;
import io.m3fx.controls.data.M3Timeline;
import io.m3fx.controls.dialog.M3Dialog;
import io.m3fx.controls.effect.M3GlowShadow;
import io.m3fx.controls.effect.M3Hologram;
import io.m3fx.controls.effect.M3ParticleCanvas;
import io.m3fx.controls.effect.M3PulseBeacon.BeaconStatus;
import io.m3fx.controls.effect.M3PulseBeacon;
import io.m3fx.controls.effect.M3Scanline;
import io.m3fx.controls.fab.FabSize;
import io.m3fx.controls.fab.M3Fab;
import io.m3fx.controls.fab.M3FabMenu;
import io.m3fx.controls.floorplan.M3GymFloorMap;
import io.m3fx.controls.glass.GlassAdaptivity;
import io.m3fx.controls.glass.GlassEffectParams;
import io.m3fx.controls.glass.GlassMorph;
import io.m3fx.controls.glass.GlassShape;
import io.m3fx.controls.glass.GlassVariant;
import io.m3fx.controls.glass.M3GlassEffectContainer;
import io.m3fx.controls.glass.M3GlassPane;
import io.m3fx.controls.icon.M3Icon;
import io.m3fx.controls.iconbutton.IconButtonVariant;
import io.m3fx.controls.iconbutton.M3IconButton;
import io.m3fx.controls.internal.SpringAnimation;
import io.m3fx.controls.layout.M3AdaptiveScaffold;
import io.m3fx.controls.list.M3ListItem;
import io.m3fx.controls.menu.M3Menu;
import io.m3fx.controls.menu.M3Select;
import io.m3fx.controls.nav.M3NavDestination;
import io.m3fx.controls.nav.M3NavigationBar;
import io.m3fx.controls.nav.M3NavigationDrawer;
import io.m3fx.controls.nav.M3NavigationRail;
import io.m3fx.controls.overlay.M3Overlay;
import io.m3fx.controls.picker.M3Calendar;
import io.m3fx.controls.picker.M3DateDialog;
import io.m3fx.controls.picker.M3DatePicker;
import io.m3fx.controls.picker.M3TimePicker;
import io.m3fx.controls.progress.M3CircularProgress;
import io.m3fx.controls.progress.M3LinearProgress;
import io.m3fx.controls.progress.M3WavyProgress;
import io.m3fx.controls.scene3d.M3AnatomyViewer3D.MuscleGroup;
import io.m3fx.controls.scene3d.M3AnatomyViewer3D;
import io.m3fx.controls.scene3d.M3GyroRing3D;
import io.m3fx.controls.scene3d.M3ModelViewer3D.ModelType;
import io.m3fx.controls.scene3d.M3ModelViewer3D;
import io.m3fx.controls.scene3d.M3Scene3D;
import io.m3fx.controls.scene3d.M3TiltCard3D;
import io.m3fx.controls.search.M3SearchBar;
import io.m3fx.controls.segmented.M3SegmentedButton;
import io.m3fx.controls.selection.M3CheckBox;
import io.m3fx.controls.selection.M3RadioButton;
import io.m3fx.controls.selection.M3Switch;
import io.m3fx.controls.shape.M3ShapeMorph.ShapeType;
import io.m3fx.controls.shape.M3ShapeMorph;
import io.m3fx.controls.sheet.M3BottomSheet;
import io.m3fx.controls.sheet.M3SideSheet;
import io.m3fx.controls.slider.M3RangeSlider;
import io.m3fx.controls.slider.M3Slider;
import io.m3fx.controls.snackbar.M3Snackbar;
import io.m3fx.controls.tabs.M3Tabs;
import io.m3fx.controls.tabs.TabVariant;
import io.m3fx.controls.textfield.M3TextField;
import io.m3fx.controls.textfield.TextFieldVariant;
import io.m3fx.controls.toolbar.M3Toolbar.ToolbarStyle;
import io.m3fx.controls.toolbar.M3Toolbar.ToolbarVariant;
import io.m3fx.controls.toolbar.M3Toolbar;
import io.m3fx.controls.workout.M3HeartRateZones;
import io.m3fx.controls.workout.M3IntervalTimer;
import io.m3fx.controls.workout.M3RepCounter;
import io.m3fx.controls.workout.M3WorkoutHUD;
import io.m3fx.core.theme.ColorRole;
import io.m3fx.core.theme.M3Theme;
import io.m3fx.core.theme.ThemeVariant;
import io.m3fx.core.token.ElevationLevel;
import io.m3fx.core.token.MotionTokens.MotionScheme;
import io.m3fx.core.token.MotionTokens;
import io.m3fx.core.token.ShapeTokens;
import java.io.File;
import java.net.URL;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.function.Consumer;
import javafx.application.Application;
import javafx.application.Platform;
import javafx.collections.FXCollections;
import javafx.geometry.Bounds;
import javafx.geometry.Insets;
import javafx.geometry.Orientation;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.ColorPicker;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.Tab;
import javafx.scene.control.ToggleGroup;
import javafx.scene.image.Image;
import javafx.scene.image.ImageView;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.FlowPane;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Pane;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.scene.paint.Color;
import javafx.scene.shape.Circle;
import javafx.scene.shape.Rectangle;
import javafx.stage.Stage;

/**
 * The Cyber Analytics page, lifted out of {@code MainApp} so the screen registry can mount it and
 * the screenshot harness can photograph it. It was the one page no capture could reach, which is
 * why the invented numbers on its charts survived as long as they did.
 */
public final class AnalyticsPage {

    private AnalyticsPage() {
    }

    public static VBox build() {
    Label desc = new Label("High-performance Canvas-based M3 Spline Charts, Rounded Bar Charts, Multi-Ring Concentric Gauges, and Occupancy Heatmaps — all tied directly into the M3 dynamic theme.");
    desc.setWrapText(true);
    desc.setStyle("-fx-font-size: 14px; -fx-text-fill: -md-sys-color-on-surface-variant;");

    // Spline Area Chart
    M3SplineChart splineChart = new M3SplineChart();
    M3DataSeries revSeries = new M3DataSeries("Monthly Revenue ($k)");
    revSeries.getData().addAll(
            new M3DataPoint("Jan", 42), new M3DataPoint("Feb", 48), new M3DataPoint("Mar", 55),
            new M3DataPoint("Apr", 62), new M3DataPoint("May", 78), new M3DataPoint("Jun", 85),
            new M3DataPoint("Jul", 92), new M3DataPoint("Aug", 88), new M3DataPoint("Sep", 96),
            new M3DataPoint("Oct", 110), new M3DataPoint("Nov", 118), new M3DataPoint("Dec", 128)
    );

    M3DataSeries costSeries = new M3DataSeries("Operating Costs ($k)");
    costSeries.getData().addAll(
            new M3DataPoint("Jan", 28), new M3DataPoint("Feb", 30), new M3DataPoint("Mar", 32),
            new M3DataPoint("Apr", 35), new M3DataPoint("May", 40), new M3DataPoint("Jun", 42),
            new M3DataPoint("Jul", 45), new M3DataPoint("Aug", 44), new M3DataPoint("Sep", 48),
            new M3DataPoint("Oct", 52), new M3DataPoint("Nov", 54), new M3DataPoint("Dec", 58)
    );

    splineChart.getSeriesList().addAll(revSeries, costSeries);
    splineChart.setPrefHeight(250);

    HBox splineControls = new HBox(16);
    splineControls.setAlignment(Pos.CENTER_LEFT);
    M3Switch fillToggle = new M3Switch(true);
    fillToggle.selectedProperty().addListener((obs, o, n) -> splineChart.setAreaFill(n));
    M3Switch gridToggle = new M3Switch(true);
    gridToggle.selectedProperty().addListener((obs, o, n) -> splineChart.setShowGrid(n));
    splineControls.getChildren().addAll(
            new Label("Gradient Area Fill:"), fillToggle,
            new Label("Dashed Gridlines:"), gridToggle,
            new Label("(Hover chart for interactive crosshair & tooltips)")
    );

    // Grouped Bar Chart
    M3BarChart barChart = new M3BarChart();
    M3DataSeries newMembers = M3DataSeries.of("New Memberships", 48, 65, 82, 74, 96, 110);
    M3DataSeries renewals = M3DataSeries.of("Renewals", 120, 135, 142, 158, 170, 185);
    barChart.getSeriesList().addAll(newMembers, renewals);
    barChart.setPrefHeight(220);

    // Donut Chart & Heatmap row
    M3DonutChart donutChart = new M3DonutChart();
    donutChart.setCenterHeadline("81%");
    donutChart.setCenterSubtitle("Daily Target Score");
    donutChart.addRing("Cardio Volume", 82, 100, null);
    donutChart.addRing("Strength Training", 68, 100, null);
    donutChart.addRing("Recovery & Sleep", 94, 100, null);
    donutChart.setPrefSize(240, 240);

    M3Heatmap heatmap = new M3Heatmap();
    // Populate realistic gym peak hour curve
    for (int r = 0; r < 7; r++) {
        for (int c = 0; c < 16; c++) {
            int hour = 6 + c;
            double intensity = 0.15;
            if ((hour >= 7 && hour <= 9) || (hour >= 17 && hour <= 20)) {
                intensity = 0.75 + (r % 3 == 0 ? 0.20 : 0.10);
            } else if (hour >= 12 && hour <= 14) {
                intensity = 0.50;
            }
            heatmap.setValue(r, c, Math.min(1.0, intensity));
        }
    }
    heatmap.setPrefHeight(220);
    HBox.setHgrow(heatmap, Priority.ALWAYS);

    HBox radialAndHeatmap = new HBox(24,
            new VBox(10, new Label("Concentric Target Rings"), donutChart),
            new VBox(10, new Label("Weekly Peak-Hours Occupancy Heatmap (Mon–Sun × 06:00–21:00)"), heatmap));
    radialAndHeatmap.setAlignment(Pos.CENTER_LEFT);

    // Radar Chart (Athlete Performance Attributes)
    M3RadarChart radarChart = new M3RadarChart(
            "STRENGTH", "ENDURANCE", "AGILITY", "FLEXIBILITY", "SPEED", "RECOVERY"
    );
    M3DataSeries currentProfile = new M3DataSeries("Current Athlete Profile");
    currentProfile.getData().addAll(
            new M3DataPoint("STRENGTH", 88),
            new M3DataPoint("ENDURANCE", 74),
            new M3DataPoint("AGILITY", 82),
            new M3DataPoint("FLEXIBILITY", 60),
            new M3DataPoint("SPEED", 90),
            new M3DataPoint("RECOVERY", 78)
    );
    M3DataSeries benchmarkProfile = new M3DataSeries("Target Benchmark");
    benchmarkProfile.setColor(Color.web("#00E5FF"));
    benchmarkProfile.getData().addAll(
            new M3DataPoint("STRENGTH", 95),
            new M3DataPoint("ENDURANCE", 85),
            new M3DataPoint("AGILITY", 90),
            new M3DataPoint("FLEXIBILITY", 80),
            new M3DataPoint("SPEED", 92),
            new M3DataPoint("RECOVERY", 85)
    );
    radarChart.getSeriesList().addAll(currentProfile, benchmarkProfile);
    radarChart.setPrefSize(380, 320);

    // Radial Gauges
    M3GaugeChart hrGauge = new M3GaugeChart("Heart Rate", 40, 200, "BPM");
    hrGauge.setValue(156);
    hrGauge.setPrefSize(200, 200);

    M3GaugeChart powerGauge = new M3GaugeChart("Power Output", 0, 600, "WATTS");
    powerGauge.setValue(385);
    powerGauge.setPrefSize(200, 200);

    M3Slider gaugeSlider = new M3Slider(40, 200, 156);
    gaugeSlider.setPrefWidth(220);
    gaugeSlider.valueProperty().addListener((obs, o, n) -> {
        hrGauge.setValue(n.doubleValue());
        powerGauge.setValue(n.doubleValue() * 2.8);
    });

    VBox gaugeColumn = new VBox(12,
            new HBox(16, hrGauge, powerGauge),
            new HBox(10, new Label("Live Telemetry Simulator:"), gaugeSlider)
    );
    gaugeColumn.setAlignment(Pos.CENTER);

    HBox radarAndGaugeRow = new HBox(24,
            new VBox(10, new Label("Multidimensional Athlete Skill Radar (Hover vertices for values)"), radarChart),
            new VBox(10, new Label("Biometric Radial Telemetry Gauges (Spring Physics)"), gaugeColumn)
    );
    radarAndGaugeRow.setAlignment(Pos.CENTER_LEFT);

    // Velocity-Based Training (VBT) Scatter Plot & OLS Regression
    M3ScatterPlot scatterPlot = new M3ScatterPlot();
    scatterPlot.setXAxisTitle("Relative Mechanical Load (% of 1RM)");
    scatterPlot.setYAxisTitle("Mean Concentric Velocity (m/s)");
    scatterPlot.setShowRegression(true);
    scatterPlot.setCrosshairEnabled(true);
    scatterPlot.setPrefHeight(280);

    M3ScatterSeries squatVbt = new M3ScatterSeries("Back Squat VBT Profile", Color.web("#4CAF50"));
    squatVbt.getPoints().addAll(
            new M3ScatterPoint(40, 1.05, 12, "40% 1RM - 100kg (Warmup Velocity)"),
            new M3ScatterPoint(50, 0.94, 13, "50% 1RM - 125kg (Dynamic Speed)"),
            new M3ScatterPoint(60, 0.81, 14, "60% 1RM - 150kg (Strength-Speed)"),
            new M3ScatterPoint(70, 0.67, 16, "70% 1RM - 175kg (Accelerative Strength)"),
            new M3ScatterPoint(80, 0.51, 18, "80% 1RM - 200kg (Maximum Strength)"),
            new M3ScatterPoint(90, 0.35, 20, "90% 1RM - 225kg (Near-Maximal)"),
            new M3ScatterPoint(95, 0.24, 22, "95% 1RM - 238kg (1RM Threshold Velocity)")
    );

    M3ScatterSeries benchVbt = new M3ScatterSeries("Barbell Bench Press VBT Profile", Color.web("#00E5FF"));
    benchVbt.getPoints().addAll(
            new M3ScatterPoint(45, 0.92, 12, "45% 1RM - 65kg (Speed-Strength)"),
            new M3ScatterPoint(55, 0.79, 13, "55% 1RM - 80kg (Strength-Speed)"),
            new M3ScatterPoint(65, 0.64, 15, "65% 1RM - 95kg (Accelerative)"),
            new M3ScatterPoint(75, 0.49, 17, "75% 1RM - 110kg (Max Strength)"),
            new M3ScatterPoint(85, 0.34, 19, "85% 1RM - 125kg (Heavy Drive)"),
            new M3ScatterPoint(92, 0.21, 21, "92% 1RM - 135kg (Sticking Point Boundary)")
    );

    scatterPlot.getSeriesList().addAll(squatVbt, benchVbt);

    HBox scatterControls = new HBox(16);
    scatterControls.setAlignment(Pos.CENTER_LEFT);
    M3Switch regToggle = new M3Switch(true);
    regToggle.selectedProperty().addListener((obs, o, n) -> scatterPlot.setShowRegression(n));
    M3Switch crosshairToggle = new M3Switch(true);
    crosshairToggle.selectedProperty().addListener((obs, o, n) -> scatterPlot.setCrosshairEnabled(n));
    scatterControls.getChildren().addAll(
            new Label("Linear Regression Trendline (OLS y=mx+b):"), regToggle,
            new Label("Dynamic Crosshair & Readout:"), crosshairToggle,
            new Label("(Bubble radius corresponds to mechanical barbell load)")
    );

    // The points below are a worked example, not a member's measurements: the scatter is a
    // demonstration of what the feature shows, so it says so on the chart rather than in a
    // footnote a reader can miss.
    Label sampleDataBadge = new Label("SAMPLE DATA - a worked example, not a member's measurements");
    sampleDataBadge.setFont(javafx.scene.text.Font.font("Roboto", javafx.scene.text.FontWeight.BOLD, 12));
    sampleDataBadge.setStyle("-fx-text-fill: -md-sys-color-on-tertiary-container;"
            + " -fx-background-color: -md-sys-color-tertiary-container;"
            + " -fx-padding: 6px 12px; -fx-background-radius: 8px;");
    VBox vbtSection = new VBox(10, sampleDataBadge, scatterControls, scatterPlot);

    // Member Acquisition & Conversion Funnel
    M3FunnelChart funnelChart = new M3FunnelChart();
    funnelChart.setPrefHeight(320);
    funnelChart.getStages().addAll(
            new M3FunnelStage("Website Visits & Digital Ad Reach", 12500, Color.web("#7E57C2")),
            new M3FunnelStage("Free 3-Day VIP Trial Passes Claimed", 5200, Color.web("#5C6BC0")),
            new M3FunnelStage("Attended Facility Tour & First Workout", 3400, Color.web("#26A69A")),
            new M3FunnelStage("Converted to Paid Tier (Basic / Premium / Pro)", 1850, Color.web("#4CAF50")),
            new M3FunnelStage("Retained Active at 90+ Days (Sticky Athletes)", 1520, Color.web("#29B6F6"))
    );

    // 52-Week Annual Member Workout Consistency Heatmap
    M3ActivityCalendar activityCalendar = new M3ActivityCalendar(2026);
    activityCalendar.setPrefHeight(190);
    java.time.LocalDate simDate = java.time.LocalDate.of(2026, 1, 1);
    java.util.Random rnd = new java.util.Random(42);
    while (simDate.getYear() == 2026) {
        java.time.DayOfWeek dow = simDate.getDayOfWeek();
        boolean isWorkoutDay = (dow != java.time.DayOfWeek.SUNDAY && rnd.nextDouble() > 0.28);
        if (isWorkoutDay) {
            int sets = 3 + rnd.nextInt(9);
            activityCalendar.setCount(simDate, sets);
        }
        simDate = simDate.plusDays(1);
    }

    Label streakBadge = new Label(
            String.format("🔥 Longest Streak: %d Days   |   ⚡ Current Streak: %d Days   |   🏋️ Total Workouts: %d Sessions",
                    activityCalendar.calculateLongestStreak(),
                    activityCalendar.calculateCurrentStreak(),
                    activityCalendar.calculateTotalCount())
    );
    streakBadge.setFont(javafx.scene.text.Font.font("Roboto", javafx.scene.text.FontWeight.BOLD, 12));
    streakBadge.setStyle("-fx-text-fill: -md-sys-color-primary; -fx-padding: 6px 12px; -fx-background-color: -md-sys-color-primary-container; -fx-background-radius: 8px;");

    VBox calendarSection = new VBox(10,
            streakBadge,
            activityCalendar
    );

    return new VBox(20,
            section("Cyber Analytics & Metrics Overview", desc),
            section("Velocity-Based Training (VBT) Scatter Plot & OLS Regression", vbtSection),
            section("Gym Member Lifecycle & Conversion Funnel Chart", funnelChart),
            section("52-Week Annual Member Training Consistency Heatmap", calendarSection),
            section("M3 Smooth Spline Chart (Interactive Crosshair & Tooltips)", splineControls, splineChart),
            section("M3 Grouped Bar Chart (Pill-Top Rounded Columns)", barChart),
            section("Expressive Radial Gauges & Density Heatmap", radialAndHeatmap),
            section("Athletic Skill Matrix & Biometric Telemetry Speedometers", radarAndGaugeRow)
    );
    }

    static VBox section(String title, Node... content) {
        Label heading = new Label(title);
        heading.setStyle("-fx-font-size: 17px; -fx-font-family: \"Roboto Bold\"; -fx-text-fill: -md-sys-color-primary; -fx-padding: 0 0 4 0;");
        VBox box = new VBox(10);
        box.getChildren().add(heading);
        box.getChildren().addAll(content);
        box.setStyle("-fx-background-color: -md-sys-color-surface; -fx-padding: 8 0 16 0;");
        return box;
    }

}
