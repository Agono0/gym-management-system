package com.gym.tools;

import com.gym.GymApp;
import io.m3fx.controls.M3Stylesheets;
import io.m3fx.controls.internal.MotionUtil;
import io.m3fx.controls.internal.MotionUtil.MotionDirection;
import io.m3fx.core.theme.M3Theme;
import io.m3fx.core.theme.ThemeVariant;
import javafx.animation.PauseTransition;
import javafx.animation.Timeline;
import javafx.animation.KeyFrame;
import javafx.application.Application;
import javafx.application.Platform;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.Label;
import javafx.scene.image.PixelFormat;
import javafx.scene.image.WritableImage;
import javafx.scene.layout.Background;
import javafx.scene.layout.BackgroundFill;
import javafx.scene.layout.CornerRadii;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.scene.paint.Color;
import javafx.stage.Stage;
import javafx.util.Duration;

import javax.imageio.ImageIO;
import java.awt.BasicStroke;
import java.awt.Font;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

/**
 * Dev-only frame strip for {@link MotionUtil#enter} and {@link MotionUtil#exit}: the same page
 * captured at fixed offsets through one entrance and one exit, composed into a single PNG.
 *
 * <p>A measured trace says the property reached a value; a strip says what the eye sees at 0, 60,
 * 120, 180, 240, 300 and 420 ms, which is the evidence a transition that changes every screen
 * needs. Run with {@code ./gradlew motionStrip}; output lands in
 * {@code build/motion-strip/motion-enter-exit-strip.png}.
 */
public final class MotionStripShooter extends Application {

    private static final long[] OFFSETS = {0, 60, 120, 180, 240, 300, 420};
    private static final int W = 560;
    private static final int H = 360;
    private static final double THUMB = 0.5;

    private Path outDir = Path.of("build", "motion-strip");
    private final List<BufferedImage> enterFrames = new ArrayList<>();
    private final List<BufferedImage> exitFrames = new ArrayList<>();
    private Stage stage;
    private VBox page;
    /** Set by the exit callback, so the strip stops at the frame where the page is gone. */
    private boolean exitDone;

    @Override
    public void start(Stage stage) throws Exception {
        this.stage = stage;
        for (String arg : getParameters().getRaw()) {
            if (!arg.startsWith("--")) {
                outDir = Path.of(arg);
            }
        }
        Files.createDirectories(outDir);

        M3Theme theme = M3Theme.fromSeed(GymApp.SEED_PURPLE, ThemeVariant.TONAL_SPOT, true);
        M3Stylesheets.setLatestTheme(theme);
        page = buildPage();
        StackPane root = new StackPane(page);
        root.setBackground(new Background(new BackgroundFill(
                theme.get(io.m3fx.core.theme.ColorRole.SURFACE), CornerRadii.EMPTY, Insets.EMPTY)));
        Scene scene = new Scene(root, W, H);
        M3Stylesheets.applyTo(scene, theme);
        com.gym.ui.I18n.applyFontFamily(root);

        stage.setOpacity(0);
        stage.setScene(scene);
        stage.show();

        after(700, () -> captureEnter());
    }

    /** The page whose entrance and exit are being photographed. */
    private VBox buildPage() {
        Label title = new Label("Session schedule");
        title.getStyleClass().add("title-medium");
        Label body = new Label("Today, 4 sessions, 2 confirmed");
        body.getStyleClass().add("body-medium");
        Label hint = new Label("A page like this enters on every navigation");
        hint.getStyleClass().add("body-small");
        VBox box = new VBox(10, title, body, hint);
        box.setAlignment(Pos.CENTER_LEFT);
        box.setPadding(new Insets(24));
        box.setMaxSize(420, 220);
        box.setStyle("-fx-background-color: -md-sys-color-surface-container-high;"
                + " -fx-background-radius: 16px;");
        return box;
    }

    /** Runs one entrance, sampling the scene at every offset. */
    private void captureEnter() {
        resetPage();
        MotionUtil.enter(page, MotionDirection.UP);
        sample(enterFrames, () -> false, () -> after(300, this::captureExit));
    }

    /** Runs one exit, sampling the scene at every offset. */
    private void captureExit() {
        resetPage();
        exitDone = false;
        MotionUtil.exit(page, () -> exitDone = true);
        sample(exitFrames, () -> exitDone, () -> after(300, this::finish));
    }

    /** Snapshots the scene at each offset, then calls {@code done}. */
    private void sample(List<BufferedImage> into, java.util.function.BooleanSupplier skip, Runnable done) {
        Timeline timeline = new Timeline();
        for (long offset : OFFSETS) {
            timeline.getKeyFrames().add(new KeyFrame(Duration.millis(offset), e -> {
                if (skip.getAsBoolean()) {
                    return;
                }
                try {
                    into.add(snapshot());
                } catch (Exception ex) {
                    System.err.println("[MotionStripShooter] capture at " + offset + " failed: " + ex);
                }
            }));
        }
        timeline.setOnFinished(e -> done.run());
        timeline.play();
    }

    /** Puts the page back at its resting state without animating. */
    private void resetPage() {
        page.setOpacity(1);
        page.setTranslateX(0);
        page.setTranslateY(0);
        page.setScaleX(1);
        page.setScaleY(1);
        stage.getScene().getRoot().applyCss();
        stage.getScene().getRoot().layout();
    }

    /** Renders the scene root into an AWT image. */
    private BufferedImage snapshot() {
        Parent root = stage.getScene().getRoot();
        WritableImage image = root.snapshot(null, null);
        int width = (int) image.getWidth();
        int height = (int) image.getHeight();
        int[] pixels = new int[width * height];
        image.getPixelReader().getPixels(0, 0, width, height,
                PixelFormat.getIntArgbInstance(), pixels, 0, width);
        BufferedImage buffered = new BufferedImage(width, height, BufferedImage.TYPE_INT_ARGB);
        buffered.setRGB(0, 0, width, height, pixels, 0, width);
        return buffered;
    }

    /** Composes both rows into one strip and exits. */
    private void finish() {
        try {
            int thumbW = (int) (W * THUMB);
            int thumbH = (int) (H * THUMB);
            int gutter = 8;
            int labelH = 26;
            int width = OFFSETS.length * (thumbW + gutter) + gutter;
            int height = 2 * (labelH + thumbH + gutter) + gutter;
            BufferedImage strip = new BufferedImage(width, height, BufferedImage.TYPE_INT_ARGB);
            Graphics2D g = strip.createGraphics();
            g.setRenderingHint(RenderingHints.KEY_INTERPOLATION,
                    RenderingHints.VALUE_INTERPOLATION_BILINEAR);
            g.setColor(new java.awt.Color(18, 18, 20));
            g.fillRect(0, 0, width, height);
            g.setFont(new Font("SansSerif", Font.PLAIN, 13));
            drawRow(g, enterFrames, 0, thumbW, thumbH, gutter, labelH, "enter");
            drawRow(g, exitFrames, 1, thumbW, thumbH, gutter, labelH, "exit");
            g.dispose();
            Path file = outDir.resolve("motion-enter-exit-strip.png");
            ImageIO.write(strip, "png", file.toFile());
            System.out.println("[MotionStripShooter] wrote " + file);
            System.out.println("[MotionStripShooter] enter frames " + enterFrames.size()
                    + ", exit frames " + exitFrames.size());
        } catch (Exception ex) {
            System.err.println("[MotionStripShooter] compose failed: " + ex);
        }
        stage.close();
        Platform.exit();
    }

    /** Draws one labelled row of thumbnails. */
    private void drawRow(Graphics2D g, List<BufferedImage> frames, int row, int thumbW, int thumbH,
                         int gutter, int labelH, String label) {
        int y = gutter + row * (labelH + thumbH + gutter);
        g.setColor(java.awt.Color.WHITE);
        g.drawString(label + " — frames at 0/60/120/180/240/300/420 ms", gutter, y + 16);
        int x = gutter;
        int top = y + labelH;
        for (int i = 0; i < frames.size(); i++) {
            g.drawImage(frames.get(i), x, top, thumbW, thumbH, null);
            g.setColor(new java.awt.Color(90, 90, 100));
            g.setStroke(new BasicStroke(1f));
            g.drawRect(x, top, thumbW, thumbH);
            g.setColor(java.awt.Color.WHITE);
            g.drawString(OFFSETS[Math.min(i, OFFSETS.length - 1)] + " ms", x + 4, top + thumbH - 6);
            x += thumbW + gutter;
        }
    }

    /** Runs an action after a delay on the FX thread. */
    private void after(long millis, Runnable action) {
        PauseTransition pause = new PauseTransition(Duration.millis(millis));
        pause.setOnFinished(e -> action.run());
        pause.play();
    }

    public static void main(String[] args) {
        launch(args);
    }
}

/** Classpath launcher: JavaFX will not start when the main class is itself an Application. */
final class MotionStripLauncher {

    private MotionStripLauncher() {}

    /** Starts the strip shooter. */
    public static void main(String[] args) {
        javafx.application.Application.launch(MotionStripShooter.class, args);
    }
}
