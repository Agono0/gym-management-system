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

/**
 * Opening a member used to take the whole window down with an IndexOutOfBoundsException inside the
 * JavaFX pulse: the profile replaces the dossier inside its content host while the scene's CSS pass
 * is walking that same children list, and the pass then asks for a child that has just been taken
 * away.
 *
 * <p>The test opens a real member in a real window at the width the app shell leaves, drives the
 * pulse the way a display does, and fails if anything reaches the FX thread's uncaught handler.
 * Nothing here reads a return value: the failure mode is a crash, so the assertion is that no crash
 * happened.
 */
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


    /** Every line of text the screen is showing, so the test can see the load landed. */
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

        // 1010 is what the shell leaves for a screen at a 1280 window, which is the width class
        // that swaps the dossier between the desktop grid and the compact stack.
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
            // Drive pulses the way a display does, long enough for the load to land and the
            // width class to swap the dossier.
            for (int pulse = 0; pulse < 40; pulse++) {
                Thread.sleep(50);
                fx(() -> {
                    root.applyCss();
                    root.layout();
                    return null;
                });
            }
            // And once more at a narrower width, so the swap runs again in the other direction.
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

    /**
     * The path a person actually takes: the shell, the roster's row action, and the profile opened
     * through the rail handoff. The standalone screen above is the same controller, but the shell
     * is where the dossier is installed into a host that is already on screen and mid-pulse.
     */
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
