package com.gym.controller;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.lang.reflect.Field;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.ResourceBundle;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import javafx.application.Platform;
import javafx.fxml.FXML;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/**
 * The launch gate's FXML contract. The gate is an overlay, not a {@link Screen}, so
 * {@link FxmlScreensTest} and {@link SceneBuilderContractTest} never reach its file: this class
 * holds the same checks for the one file — it loads through the real controller, every
 * {@code @FXML} field is injected, the editor can build the controller on its own, every
 * {@code %key} exists, and the file keeps to what Scene Builder can round-trip.
 */
class LaunchGateFxmlTest {

    private static final String KEY = "launch-gate";
    private static final String BUNDLE = "com.gym.i18n.messages";

    @BeforeAll
    static void startToolkit() throws Exception {
        CompletableFuture<Void> started = new CompletableFuture<>();
        try {
            Platform.setImplicitExit(false);
            Platform.startup(() -> started.complete(null));
        } catch (IllegalStateException alreadyRunning) {
            started.complete(null);
        }
        started.get(30, TimeUnit.SECONDS);
    }

    @Test
    void loadsFromFxmlWithItsRealController() throws Exception {
        CompletableFuture<LaunchGateController> created = new CompletableFuture<>();
        Platform.runLater(() -> {
            try {
                created.complete(new LaunchGateController());
            } catch (Throwable t) {
                created.completeExceptionally(t);
            }
        });
        LaunchGateController controller = created.get(60, TimeUnit.SECONDS);
        Parent root = controller.getRoot();
        assertNotNull(root, "launch-gate root");

        String xml = xml();
        assertTrue(xml.contains("fx:controller=\"" + LaunchGateController.class.getName() + "\""),
                "launch-gate.fxml must name LaunchGateController as fx:controller");

        List<String> unset = new ArrayList<>();
        for (Field field : LaunchGateController.class.getDeclaredFields()) {
            if (!field.isAnnotationPresent(FXML.class)) {
                continue;
            }
            field.setAccessible(true);
            if (field.get(controller) == null) {
                unset.add(field.getName());
            }
            assertTrue(xml.contains("fx:id=\"" + field.getName() + "\""),
                    "launch-gate.fxml has no fx:id for @FXML field " + field.getName());
        }
        assertEquals(List.of(), unset, "@FXML fields left unset (missing or misspelled fx:id)");

        // The scrim and the two layers, in paint order.
        assertEquals(3, ((StackPane) root).getChildren().size(),
                "the overlay holds the scrim, the splash layer and the gate layer");
    }

    @Test
    void theEditorCanBuildTheController() throws Exception {
        assertNotNull(LaunchGateController.class.getConstructor(),
                "LaunchGateController needs a public no-arg constructor for Scene Builder");
    }

    @Test
    void everyImportResolves() {
        List<String> unresolved = new ArrayList<>();
        Matcher imports = Pattern.compile("<\\?import\\s+([\\w.$]+)\\s*\\?>").matcher(xml());
        while (imports.find()) {
            try {
                Class.forName(imports.group(1), false, getClass().getClassLoader());
            } catch (ClassNotFoundException | LinkageError missing) {
                unresolved.add(imports.group(1));
            }
        }
        assertEquals(List.of(), unresolved, "launch-gate.fxml imports classes the editor cannot load");
    }

    @Test
    void everyKeyExistsInTheBundle() {
        ResourceBundle bundle = ResourceBundle.getBundle(BUNDLE);
        Set<String> missing = new LinkedHashSet<>();
        Matcher keys = Pattern.compile("\"(%[\\w.\\-]+)\"").matcher(xml());
        while (keys.find()) {
            String key = keys.group(1).substring(1);
            if (!bundle.containsKey(key)) {
                missing.add(key);
            }
        }
        assertEquals(Set.of(), missing, "launch-gate.fxml uses keys the bundle does not define");
    }

    @Test
    void keepsToConstructsSceneBuilderCanRoundTrip() {
        String xml = xml();
        assertFalse(xml.contains("toggleGroup=\"$"),
                "launch-gate.fxml must use the nested <toggleGroup> form");
        assertFalse(xml.contains("<fx:define"),
                "launch-gate.fxml must not use <fx:define>: Scene Builder cannot edit it");
        assertEquals(0, xml.split("style=\"", -1).length - 1,
                "styles belong in theme/app.css (.launch-* classes), not in the file");
    }

    /**
     * The splash copy belongs under the brand mark, which the splash layer centres in the window.
     * The FXML carries a fixed 92px spacer, which only lines up on a 184px-tall window: on a real
     * one the headline, tagline, progress line and version sit at the top of an empty screen while
     * the badge floats alone in the middle. This test asserts the property that fixes it - the
     * spacer's height follows the window through its binding - rather than measured pixels, which
     * a headless toolkit does not resolve the same way a shown window does.
     */
    @Test
    void theSplashCopyFollowsTheCentredBrandMarkAtAnyWindowSize() throws Exception {
        CompletableFuture<double[]> measured = new CompletableFuture<>();
        Platform.runLater(() -> {
            try {
                LaunchGateController controller = new LaunchGateController();
                Parent root = controller.getRoot();
                new Scene(root, 1280, 800);
                Region spacer = (Region) field(controller, "splashText", VBox.class)
                        .getChildren().get(0);
                assertTrue(spacer.prefHeightProperty().isBound(),
                        "the splash spacer must follow the window, not hold a fixed 92px");
                // A scene root is sized by the scene's layout pass, which a headless run does not
                // perform, so the window size is applied explicitly before each measurement.
                root.resize(1280, 800);
                root.applyCss();
                root.layout();
                double atDefault = spacer.getPrefHeight();
                root.resize(1280, 1000);
                root.applyCss();
                root.layout();
                double atTall = spacer.getPrefHeight();
                measured.complete(new double[] {atDefault, atTall});
            } catch (Throwable t) {
                measured.completeExceptionally(t);
            }
        });
        double[] heights = measured.get(60, TimeUnit.SECONDS);
        // Half the window, plus half the 96px badge, plus a 22px gap: the copy hangs under the
        // mark instead of a fixed offset from the top edge.
        assertEquals(800 / 2 + 48 + 22, heights[0], 1.0,
                "at an 800px-tall window the spacer must reach the middle, not 92px");
        assertEquals(1000 / 2 + 48 + 22, heights[1], 1.0,
                "a taller window moves the copy down with the badge");
    }

    /** Reads one private view field, the way the loader would have injected it. */
    private static <T> T field(LaunchGateController controller, String name, Class<T> type)
            throws Exception {
        Field field = LaunchGateController.class.getDeclaredField(name);
        field.setAccessible(true);
        return type.cast(field.get(controller));
    }

    private static String xml() {
        try (InputStream stream = LaunchGateFxmlTest.class.getResourceAsStream("/fxml/" + KEY + ".fxml")) {
            assertNotNull(stream, "/fxml/" + KEY + ".fxml is missing");
            return new String(stream.readAllBytes(), StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }
}
