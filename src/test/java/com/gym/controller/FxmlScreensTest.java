package com.gym.controller;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.reflect.Field;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import javafx.application.Platform;
import javafx.fxml.FXML;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/**
 * Real-controller FXML load test: every converted screen is created through its normal
 * constructor, which loads {@code /fxml/<key>.fxml} with {@link javafx.fxml.FXMLLoader} and
 * injects the controller. Fails when the FXML does not load, names a different controller than
 * the class loading it, or leaves any {@code @FXML} field unset (a missing or misspelled fx:id).
 */
class FxmlScreensTest {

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

    @ParameterizedTest
    @ValueSource(strings = {"login", "staff", "dashboard", "live-workout-hud", "attendance", "availability", "customer-list", "customer-profile", "equipment", "gym-floor-map", "medical-profile", "membership", "payment", "progress", "schedule", "trainer-list", "trainer-profile", "workout", "app-shell", "settings"})
    void screenLoadsFromFxmlWithItsRealController(String key) throws Exception {
        Screen screen = Screen.byKey(key);
        CompletableFuture<ScreenController> created = new CompletableFuture<>();
        Platform.runLater(() -> {
            try {
                created.complete(screen.create());
            } catch (Throwable t) {
                created.completeExceptionally(t);
            }
        });
        ScreenController controller = created.get(60, TimeUnit.SECONDS);
        assertNotNull(controller.getRoot(), key + " root");

        String xml = new String(getClass().getResourceAsStream("/fxml/" + key + ".fxml").readAllBytes(),
                StandardCharsets.UTF_8);
        assertFalse(xml.contains("toggleGroup=\"$"),
                key + ".fxml must use the nested <toggleGroup> form (Scene Builder cannot refresh the $ form)");
        assertTrue(xml.contains("fx:controller=\"" + controller.getClass().getName() + "\""),
                key + ".fxml must name " + controller.getClass().getName() + " as fx:controller");

        List<String> unset = new ArrayList<>();
        for (Field f : controller.getClass().getDeclaredFields()) {
            if (f.isAnnotationPresent(FXML.class)) {
                f.setAccessible(true);
                if (f.get(controller) == null) {
                    unset.add(f.getName());
                }
                assertTrue(xml.contains("fx:id=\"" + f.getName() + "\""),
                        key + ".fxml has no fx:id for @FXML field " + f.getName());
            }
        }
        assertEquals(List.of(), unset, "@FXML fields left unset for " + key);
    }
}
