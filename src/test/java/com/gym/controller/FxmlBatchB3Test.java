package com.gym.controller;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;

import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import javafx.application.Platform;
import javafx.fxml.FXML;
import javafx.scene.Node;
import javafx.scene.Parent;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/**
 * Structural checks for the screens converted in this batch, on top of {@link FxmlScreensTest}:
 * every {@code @FXML} node field carries its {@code fx:id} as the node id
 * (the loader assigns it, so CSS id selectors and cross-screen navigation keep working), and no node carries a duplicated style class. Nothing here waits on database
 * content, so there are no timing assumptions.
 */
class FxmlBatchB3Test {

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
    @ValueSource(strings = {"payment", "progress", "schedule", "trainer-list", "trainer-profile", "workout"})
    void fxIdsResolveAndStyleClassesAreUnique(String key) throws Exception {
        CompletableFuture<ScreenController> created = new CompletableFuture<>();
        Platform.runLater(() -> {
            try {
                created.complete(Screen.byKey(key).create());
            } catch (Throwable t) {
                created.completeExceptionally(t);
            }
        });
        ScreenController controller = created.get(60, TimeUnit.SECONDS);
        CompletableFuture<List<String>> problems = new CompletableFuture<>();
        Platform.runLater(() -> {
            try {
                List<String> found = new ArrayList<>();
                Parent root = controller.getRoot();
                for (Field f : controller.getClass().getDeclaredFields()) {
                    if (f.isAnnotationPresent(FXML.class) && Node.class.isAssignableFrom(f.getType())) {
                        f.setAccessible(true);
                        Node node = (Node) f.get(controller);
                        assertNotNull(node, f.getName());
                        if (!f.getName().equals(node.getId())) {
                            found.add("id of " + f.getName() + " is " + node.getId());
                        }
                    }
                }
                collect(root, new HashSet<>(), found);
                problems.complete(found);
            } catch (Throwable t) {
                problems.completeExceptionally(t);
            }
        });
        assertEquals(List.of(), problems.get(30, TimeUnit.SECONDS), key);
    }

    private static void collect(Node node, Set<Node> seen, List<String> found) {
        if (!seen.add(node)) {
            return;
        }
        Set<String> classes = new HashSet<>();
        for (String c : node.getStyleClass()) {
            if (!classes.add(c)) {
                found.add("duplicate style class '" + c + "' on " + node.getClass().getSimpleName()
                        + (node.getId() == null ? "" : "#" + node.getId()));
            }
        }
        if (node instanceof Parent p) {
            for (Node child : p.getChildrenUnmodifiable()) {
                collect(child, seen, found);
            }
        }
    }
}
