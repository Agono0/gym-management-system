package com.gym.controller;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import java.util.function.Supplier;
import javafx.application.Platform;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.stage.Stage;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

class CustomerProfileCrashTest {

    private static final List<Throwable> UNCAUGHT = Collections.synchronizedList(new ArrayList<>());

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
        Thread.setDefaultUncaughtExceptionHandler((thread, failure) -> UNCAUGHT.add(failure));
    }

    private static <T> T fx(Supplier<T> action) throws Exception {
        CompletableFuture<T> result = new CompletableFuture<>();
        Platform.runLater(() -> {
            try {
                result.complete(action.get());
            } catch (Throwable failure) {
                result.completeExceptionally(failure);
            }
        });
        return result.get(30, TimeUnit.SECONDS);
    }


    private static String shownText(javafx.scene.Node node) {
        StringBuilder text = new StringBuilder();
        collectText(node, text);
        return text.toString();
    }

    private static void collectText(javafx.scene.Node node, StringBuilder text) {
        if (node instanceof javafx.scene.control.Labeled labeled && labeled.getText() != null
                && labeled.isVisible() && labeled.getParent() != null) {
            text.append(labeled.getText()).append('\n');
        }
        if (node instanceof javafx.scene.Parent parent) {
            for (javafx.scene.Node child : parent.getChildrenUnmodifiable()) {
                collectText(child, text);
            }
        }
    }

    @Test
    void openingAMemberInsideTheShellSurvivesTheCssPass() throws Exception {
        UNCAUGHT.clear();
        ScreenController controller = fx(() -> Screen.byKey("customer-profile").create());
        Parent root = controller.getRoot();

        Stage stage = fx(() -> {
            Stage window = new Stage();
            window.setScene(new Scene(root, 1010, 820));
            window.show();
            return window;
        });

        try {
            fx(() -> {
                ((CustomerProfileController) controller).showMember("Mona Adel", "M-0001");
                return null;
            });
            for (int pulse = 0; pulse < 40; pulse++) {
                Thread.sleep(50);
                fx(() -> {
                    root.applyCss();
                    root.layout();
                    return null;
                });
            }
            fx(() -> {
                stage.setWidth(760);
                return null;
            });
            for (int pulse = 0; pulse < 20; pulse++) {
                Thread.sleep(50);
                fx(() -> {
                    root.applyCss();
                    root.layout();
                    return null;
                });
            }
        } finally {
            fx(() -> {
                stage.hide();
                return null;
            });
        }

        assertTrue(UNCAUGHT.isEmpty(), "the FX thread threw while opening a member: " + UNCAUGHT);
        String showing = shownText(root);
        assertFalse(showing.contains(com.gym.ui.I18n.tr("ui.state.loading")),
                "the loading state was still on screen after the load: " + showing);
        assertFalse(showing.contains(com.gym.ui.I18n.tr("ui.state.error", "")),
                "the error state was on screen after the load: " + showing);
    }

    @Test
    void openingAMemberThroughTheShellSurvivesTheCssPass() throws Exception {
        UNCAUGHT.clear();
        ScreenController shell = fx(() -> Screen.byKey("app-shell").create());
        Parent root = shell.getRoot();
        Stage stage = fx(() -> {
            Stage window = new Stage();
            window.setScene(new Scene(root, 1280, 900));
            window.show();
            return window;
        });
        try {
            for (int pulse = 0; pulse < 6; pulse++) {
                Thread.sleep(40);
                fx(() -> {
                    root.applyCss();
                    root.layout();
                    return null;
                });
            }
            fx(() -> {
                ((AppShellController) shell).openScreenViaRail("navCustomers",
                        Screen.CUSTOMER_PROFILE,
                        controller -> ((CustomerProfileController) controller)
                                .showMember("Mona Adel", "M-0001"));
                return null;
            });
            for (int pulse = 0; pulse < 40; pulse++) {
                Thread.sleep(50);
                fx(() -> {
                    root.applyCss();
                    root.layout();
                    return null;
                });
            }
        } finally {
            fx(() -> {
                stage.hide();
                return null;
            });
        }
        assertTrue(UNCAUGHT.isEmpty(), "the FX thread threw opening a member in the shell: " + UNCAUGHT);
        String showing = shownText(root);
        assertFalse(showing.contains(com.gym.ui.I18n.tr("ui.state.loading")),
                "the loading state was still on screen after the load: " + showing);
        assertFalse(showing.contains(com.gym.ui.I18n.tr("ui.state.error", "")),
                "the error state was on screen after the load: " + showing);
    }
}
