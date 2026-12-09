package com.gym.tools;

import com.gym.GymApp;
import io.m3fx.controls.M3Stylesheets;
import io.m3fx.controls.glass.GlassStyles;
import io.m3fx.controls.glass.M3GlassPane;
import io.m3fx.core.theme.ColorRole;
import io.m3fx.core.theme.M3Theme;
import io.m3fx.core.theme.ThemeVariant;
import javafx.animation.PauseTransition;
import javafx.application.Application;
import javafx.application.Platform;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.Label;
import javafx.scene.image.PixelFormat;
import javafx.scene.image.WritableImage;
import javafx.scene.layout.Background;
import javafx.scene.layout.BackgroundFill;
import javafx.scene.layout.CornerRadii;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Pane;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.scene.paint.Color;
import javafx.scene.paint.CycleMethod;
import javafx.scene.paint.LinearGradient;
import javafx.scene.paint.Stop;
import javafx.scene.shape.Circle;
import javafx.stage.Stage;
import javafx.util.Duration;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

public final class GlassAbShooter extends Application {

    private static final long SETTLE_MS = Long.getLong("glassab.settleMs", 2500L);
    private static final int WIDTH = 1280;

    private static final double CONTENT_WIDTH = 286;
    private static final int HEIGHT = 800;

    private static final String[][] TYPE_SCALE = {
        {"headline-large", "32"}, {"headline-medium", "28"}, {"headline-small", "24"},
        {"title-large", "32"}, {"title-medium", "16"}, {"title-small", "14"},
        {"body-large", "16"}, {"body-medium", "14"}, {"body-small", "12"},
        {"label-large", "14"}, {"label-medium", "12"}, {"label-small", "11"}
    };

    private Path outDir = Path.of("build", "glass-ab");
    private Parent captureRoot;
    private final List<Path> written = new ArrayList<>();
    private final List<String> failures = new ArrayList<>();

    @Override
    public void start(Stage stage) throws Exception {
        for (String arg : getParameters().getRaw()) {
            if (!arg.startsWith("--")) {
                outDir = Path.of(arg);
            }
        }
        Files.createDirectories(outDir);
        stage.setOpacity(0);
        stage.show();
        render(stage, 0);
    }

    private void render(Stage stage, int index) {
        double scale = index == 0 ? 1.0 : 2.0;
        if (index > 1) {
            finish(stage);
            return;
        }
        try {
            M3Theme theme = M3Theme.fromSeed(GymApp.SEED_PURPLE, ThemeVariant.TONAL_SPOT, true);
            M3Stylesheets.setLatestTheme(theme);
            captureRoot = buildRoot(theme);
            StackPane frame = new StackPane(captureRoot);
            frame.setMinSize(WIDTH, HEIGHT);
            frame.setPrefSize(WIDTH, HEIGHT);
            frame.setMaxSize(WIDTH, HEIGHT);
            Scene scene = new Scene(frame, WIDTH, HEIGHT);
            M3Stylesheets.applyTo(scene, theme);
            scene.getStylesheets().add(typeScaleStylesheet(scale));
            com.gym.ui.I18n.applyFontFamily(frame);
            stage.setScene(scene);
        } catch (Exception ex) {
            failures.add("scale " + scale + " — build failed: " + ex);
            render(stage, index + 1);
            return;
        }
        PauseTransition settle = new PauseTransition(Duration.millis(SETTLE_MS));
        settle.setOnFinished(e -> {
            try {
                write(stage, scale);
            } catch (Exception ex) {
                failures.add("scale " + scale + " — snapshot failed: " + ex);
            }
            render(stage, index + 1);
        });
        settle.play();
    }

    private Parent buildRoot(M3Theme theme) {
        Color surfaceContainer = theme.get(ColorRole.SURFACE_CONTAINER);

        Pane hero = new Pane();
        hero.setBackground(new Background(new BackgroundFill(
                new LinearGradient(0, 0, 1, 1, true, CycleMethod.NO_CYCLE,
                        new Stop(0, Color.web("#12263F")),
                        new Stop(0.55, Color.web("#6B2FA0")),
                        new Stop(1, Color.web("#B33A0F"))),
                CornerRadii.EMPTY, Insets.EMPTY)));
        Circle warm = new Circle(320, 170, 210, Color.web("#FF8A00", 0.55));
        Circle cool = new Circle(1010, 650, 280, Color.web("#00C2A8", 0.45));
        Circle light = new Circle(690, 300, 150, Color.web("#FFD166", 0.50));
        hero.getChildren().addAll(warm, cool, light);

        Label backdropTitle = new Label("Cairo Strength Club");
        backdropTitle.getStyleClass().add("headline-medium");
        backdropTitle.setTextFill(Color.web("#FFFFFF", 0.92));

        Label backdropArabic = new Label("لوحة الأجهزة والاشتراكات");
        backdropArabic.getStyleClass().add("title-medium");
        backdropArabic.setTextFill(Color.web("#FFFFFF", 0.88));

        VBox header = new VBox(4, backdropTitle, backdropArabic);
        header.setAlignment(Pos.TOP_LEFT);
        header.setPadding(new Insets(40, 48, 0, 48));

        StackPane root = new StackPane(hero, header, cardRow(surfaceContainer));
        StackPane.setAlignment(header, Pos.TOP_LEFT);
        return root;
    }

    private Node cardRow(Color surfaceContainer) {
        HBox row = new HBox(32,
                treatment("A — M3 surface", GlassStyles.m3Surface(sampleContent(), surfaceContainer)),
                treatment("B — Liquid Glass", GlassStyles.liquidLayer(sampleContent(), surfaceContainer)),
                treatment("D — rim glass, 0.78 wash", GlassStyles.m3GlassBalanced(sampleContent(), surfaceContainer)));
        row.setAlignment(Pos.TOP_CENTER);
        row.setPadding(new Insets(170, 40, 40, 40));
        return row;
    }

    private Node treatment(String caption, M3GlassPane pane) {
        Label label = new Label(caption);
        label.getStyleClass().add("label-large");
        label.setTextFill(Color.web("#FFFFFF", 0.95));
        pane.setMinWidth(364);
        pane.setPrefWidth(364);
        pane.setMaxWidth(364);
        pane.setMinHeight(220);
        VBox column = new VBox(10, label, pane);
        column.setAlignment(Pos.TOP_CENTER);
        column.setMinWidth(380);
        column.setPrefWidth(380);
        column.setMaxWidth(380);
        return column;
    }

    private Node sampleContent() {
        Label title = new Label("Gold membership");
        title.getStyleClass().add("title-medium");
        title.setMaxWidth(CONTENT_WIDTH);
        title.setWrapText(true);

        Label body = new Label("12 sessions left · renews 14 Dec");
        body.getStyleClass().add("body-medium");
        body.setWrapText(true);
        body.setMaxWidth(CONTENT_WIDTH);

        Label arabic = new Label("١٢ حصة متبقية");
        arabic.getStyleClass().add("body-medium");
        arabic.setWrapText(true);
        arabic.setMaxWidth(CONTENT_WIDTH);
        arabic.setPrefWidth(CONTENT_WIDTH);
        arabic.setNodeOrientation(javafx.geometry.NodeOrientation.RIGHT_TO_LEFT);

        Label small = new Label("Body copy sits on the surface, not behind it");
        small.getStyleClass().add("body-small");
        small.setWrapText(true);
        small.setMaxWidth(CONTENT_WIDTH);

        Label action = new Label("Renew");
        action.setStyle("-fx-background-color: -md-sys-color-primary;"
                + " -fx-text-fill: -md-sys-color-on-primary;"
                + " -fx-background-radius: 20px;"
                + " -fx-padding: 8 22 8 22;"
                + " -fx-font-weight: bold;");

        VBox box = new VBox(12, title, body, arabic, small, action);
        box.setAlignment(Pos.CENTER_LEFT);
        box.setPadding(new Insets(8));
        box.setPrefWidth(CONTENT_WIDTH);
        box.setMaxWidth(CONTENT_WIDTH);
        return box;
    }

    private String typeScaleStylesheet(double scale) throws Exception {
        StringBuilder css = new StringBuilder("/* generated by GlassAbShooter: text scale ")
                .append(scale).append(" */\n");
        for (String[] type : TYPE_SCALE) {
            long px = Math.round(Integer.parseInt(type[1]) * scale);
            css.append('.').append(type[0]).append(" { -fx-font-size: ").append(px).append("px; }\n");
        }
        Path file = Files.createTempFile("glassab-typescale-", ".css");
        Files.writeString(file, css.toString());
        return file.toUri().toString();
    }

    private void write(Stage stage, double scale) throws Exception {
        Parent root = captureRoot;
        root.resize(WIDTH, HEIGHT);
        root.applyCss();
        root.layout();
        WritableImage image = root.snapshot(null, null);
        int width = (int) image.getWidth();
        int height = (int) image.getHeight();
        int[] pixels = new int[width * height];
        image.getPixelReader().getPixels(0, 0, width, height,
                PixelFormat.getIntArgbInstance(), pixels, 0, width);
        BufferedImage buffered = new BufferedImage(width, height, BufferedImage.TYPE_INT_ARGB);
        buffered.setRGB(0, 0, width, height, pixels, 0, width);
        Path file = outDir.resolve("glass-ab_scale" + (int) (scale * 100) + ".png");
        ImageIO.write(buffered, "png", file.toFile());
        written.add(file);
    }

    private void finish(Stage stage) {
        stage.close();
        System.out.println("[GlassAbShooter] wrote " + written.size() + " renders to "
                + outDir.toAbsolutePath());
        for (Path file : written) {
            System.out.println("[GlassAbShooter] " + file);
        }
        for (String failure : failures) {
            System.err.println("[GlassAbShooter] FAILURE " + failure);
        }
        Platform.exit();
    }

    public static void main(String[] args) {
        launch(args);
    }
}

final class GlassAbLauncher {

    private GlassAbLauncher() {}

    public static void main(String[] args) {
        javafx.application.Application.launch(GlassAbShooter.class, args);
    }
}
