package com.gym.ui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.m3fx.controls.button.M3Button;
import io.m3fx.controls.dialog.M3Dialog;
import io.m3fx.controls.overlay.M3Overlay;
import io.m3fx.controls.textfield.M3TextField;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import java.util.function.BooleanSupplier;
import java.util.function.Supplier;
import javafx.application.Platform;
import javafx.event.Event;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.Label;
import javafx.scene.control.ListView;
import javafx.scene.control.ScrollPane;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.input.MouseButton;
import javafx.scene.input.MouseEvent;
import javafx.scene.input.ScrollEvent;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.stage.Stage;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/**
 * How every modal in the app answers a click outside it, Escape and the wheel.
 *
 * <p>A click on the scrim closes a dialog, and Escape does the same. A destructive confirmation
 * ignores both. A dialog holding typed input ignores both until the input reads as it did when
 * the dialog opened. A busy dialog ignores both. A wheel over the dialog never moves the page
 * behind it, a wheel over the scrim moves nothing, and a wheel on the scrim is not a click.
 *
 * <p>Driven with real events on the real overlay, the way a pointer delivers them.
 */
class DialogsTest {

    private static final double PAGE_HEIGHT = 3000;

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

    private static <T> T fx(Supplier<T> action) throws Exception {
        CompletableFuture<T> result = new CompletableFuture<>();
        Platform.runLater(() -> {
            try {
                result.complete(action.get());
            } catch (Throwable thrown) {
                result.completeExceptionally(thrown);
            }
        });
        return result.get(30, TimeUnit.SECONDS);
    }

    private static void await(BooleanSupplier condition, String message) throws Exception {
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(10);
        while (System.nanoTime() < deadline) {
            if (fx(condition::getAsBoolean)) {
                return;
            }
            Thread.sleep(50);
        }
        throw new AssertionError(message);
    }

    /** A page taller than the window with the screen overlay on top of it, as a real screen is. */
    private record Screen(Stage stage, StackPane root, ScrollPane page, M3Overlay overlay) {

        Node scrim() {
            Node scrim = root.lookup(".m3-scrim");
            assertNotNull(scrim, "the overlay has a scrim");
            return scrim;
        }

        void close() {
            stage.close();
        }
    }

    private Screen screen() throws Exception {
        return fx(() -> {
            VBox tall = new VBox();
            tall.setPrefHeight(PAGE_HEIGHT);
            tall.setMinHeight(PAGE_HEIGHT);
            ScrollPane page = new ScrollPane(tall);
            page.setFitToWidth(true);
            StackPane root = new StackPane(page);
            M3Overlay overlay = UiKit.installFeedback(root);
            Stage stage = new Stage();
            stage.setScene(new Scene(root, 900, 600));
            stage.show();
            root.applyCss();
            root.layout();
            return new Screen(stage, root, page, overlay);
        });
    }

    /** A dialog with a text field and a long list, the shape of the picker and the forms. */
    private M3Dialog dialog(M3Button... actions) {
        M3TextField field = new M3TextField("Search", io.m3fx.controls.textfield.TextFieldVariant.OUTLINED);
        ListView<String> list = new ListView<>();
        for (int i = 0; i < 40; i++) {
            list.getItems().add("row " + i);
        }
        list.setPrefHeight(200);
        return M3Dialog.basic("Sell a plan", new VBox(10, field, list), actions);
    }

    private static void clickScrim(Screen screen) throws Exception {
        fx(() -> {
            Node scrim = screen.scrim();
            Event.fireEvent(scrim, new MouseEvent(MouseEvent.MOUSE_CLICKED, 10, 10, 10, 10,
                    MouseButton.PRIMARY, 1,
                    false, false, false, false, true, false, false, true, false, false, null));
            return null;
        });
    }

    private static void pressEscape(Screen screen, Node inside) throws Exception {
        fx(() -> {
            Event.fireEvent(inside, new KeyEvent(KeyEvent.KEY_PRESSED, "", "", KeyCode.ESCAPE,
                    false, false, false, false));
            return null;
        });
    }

    private static void wheel(Node target, double deltaY) throws Exception {
        fx(() -> {
            Event.fireEvent(target, new ScrollEvent(ScrollEvent.SCROLL, 10, 10, 10, 10,
                    false, false, false, false, false, false, 0, deltaY, 0, deltaY,
                    ScrollEvent.HorizontalTextScrollUnits.NONE, 0,
                    ScrollEvent.VerticalTextScrollUnits.NONE, 0, 0, null));
            return null;
        });
    }

    private static boolean showing(M3Dialog dialog) throws Exception {
        return fx(() -> dialog.getScene() != null);
    }

    @Test
    void aClickOnTheScrimClosesTheDialog() throws Exception {
        Screen screen = screen();
        M3Dialog dialog = fx(() -> {
            M3Dialog made = dialog(M3Button.text("Cancel"), M3Button.filled("Continue"));
            Dialogs.show(screen.overlay(), made);
            return made;
        });
        assertTrue(showing(dialog), "the dialog opens");

        clickScrim(screen);

        await(() -> !showingUnchecked(dialog), "a click on the scrim closes the dialog");
        fx(() -> {
            screen.close();
            return null;
        });
    }

    @Test
    void escapeClosesTheDialogAndLeavesTheTypedInputAloneWhenItIsUntouched() throws Exception {
        Screen screen = screen();
        M3Dialog dialog = fx(() -> {
            M3Dialog made = dialog(M3Button.text("Cancel"), M3Button.filled("Continue"));
            Dialogs.show(screen.overlay(), made);
            return made;
        });
        M3TextField field = fx(() -> (M3TextField) dialog.lookup(".m3-text-field"));

        pressEscape(screen, field == null ? dialog : field);

        await(() -> !showingUnchecked(dialog), "Escape closes an untouched dialog");
        fx(() -> {
            screen.close();
            return null;
        });
    }

    @Test
    void typedInputKeepsTheDialogOpenOnAClickOutside() throws Exception {
        Screen screen = screen();
        M3Dialog dialog = fx(() -> {
            M3Dialog made = dialog(M3Button.text("Cancel"), M3Button.filled("Continue"));
            Dialogs.show(screen.overlay(), made);
            return made;
        });
        fx(() -> {
            dialog.getContent().lookupAll(".text-field").forEach(node -> {
                if (node instanceof javafx.scene.control.TextField typed) {
                    typed.setText("Ahmed");
                }
            });
            return null;
        });

        clickScrim(screen);
        pressEscape(screen, dialog);

        Thread.sleep(300);
        assertTrue(showing(dialog), "typed input is not thrown away by a click outside or Escape");

        fx(() -> {
            dialog.getContent().lookupAll(".text-field").forEach(node -> {
                if (node instanceof javafx.scene.control.TextField typed) {
                    typed.setText("");
                }
            });
            return null;
        });
        clickScrim(screen);
        await(() -> !showingUnchecked(dialog), "cleared input lets the click outside close it again");
        fx(() -> {
            screen.close();
            return null;
        });
    }

    @Test
    void aDestructiveConfirmationIgnoresAClickOutsideAndEscape() throws Exception {
        Screen screen = screen();
        M3Dialog dialog = fx(() -> {
            M3Dialog made = M3Dialog.basic("Delete this slot?",
                    new Label("Slot 3 is removed from the schedule."),
                    M3Button.text("Keep"), M3Button.text("Delete"));
            Dialogs.show(screen.overlay(), made, Dialogs.Dismiss.EXPLICIT);
            return made;
        });

        clickScrim(screen);
        pressEscape(screen, dialog);
        Thread.sleep(300);

        assertTrue(showing(dialog), "a destructive confirmation is not answered by a stray click");

        fx(() -> {
            screen.close();
            return null;
        });
    }

    @Test
    void aBusyDialogIgnoresAClickOutside() throws Exception {
        Screen screen = screen();
        M3Dialog dialog = fx(() -> {
            M3Dialog made = M3Dialog.basic("Add member", new Label("Saving..."),
                    M3Button.text("Cancel"), M3Button.filled("Add"));
            Dialogs.show(screen.overlay(), made);
            Dialogs.setBusy(made, true);
            return made;
        });

        clickScrim(screen);
        Thread.sleep(300);
        assertTrue(showing(dialog), "a dialog with a request in flight does not close");

        fx(() -> {
            Dialogs.setBusy(dialog, false);
            return null;
        });
        clickScrim(screen);
        await(() -> !showingUnchecked(dialog), "it closes again once the request is done");
        fx(() -> {
            screen.close();
            return null;
        });
    }

    @Test
    void aWheelOverTheDialogScrollsTheDialogAndNeverThePageBehindIt() throws Exception {
        Screen screen = screen();
        M3Dialog dialog = fx(() -> {
            VBox tall = new VBox();
            tall.setPrefHeight(2000);
            tall.setMinHeight(2000);
            ScrollPane inner = new ScrollPane(tall);
            inner.setId("dialogScroll");
            inner.setPrefHeight(200);
            M3Dialog made = M3Dialog.basic("Sell a plan", new VBox(10, inner),
                    M3Button.text("Cancel"), M3Button.filled("Continue"));
            Dialogs.show(screen.overlay(), made);
            screen.root().applyCss();
            screen.root().layout();
            return made;
        });
        Thread.sleep(300);
        ScrollPane inner = fx(() -> (ScrollPane) dialog.lookup("#dialogScroll"));
        assertNotNull(inner, "the dialog holds the content the operator scrolls");
        double pageBefore = fx(() -> screen.page().getVvalue());

        Node content = fx(() -> inner.getContent());
        wheel(content, -400);
        Thread.sleep(200);

        assertTrue(fx(() -> inner.getVvalue()) > 0,
                "the wheel scrolls the dialog's own content first");
        assertEquals(pageBefore, fx(() -> screen.page().getVvalue()), 0.0001,
                "the page behind the dialog stays where it was");

        fx(() -> {
            inner.setVvalue(1);
            return null;
        });
        for (int i = 0; i < 3; i++) {
            wheel(content, -400);
        }
        Thread.sleep(200);

        assertEquals(pageBefore, fx(() -> screen.page().getVvalue()), 0.0001,
                "at the end of the dialog's content the wheel still does not chain to the page");
        assertTrue(showing(dialog), "the wheel does not close the dialog");
        fx(() -> {
            screen.close();
            return null;
        });
    }

    @Test
    void aWheelOverTheListInTheDialogLeavesThePageAlone() throws Exception {
        Screen screen = screen();
        M3Dialog dialog = fx(() -> {
            M3Dialog made = dialog(M3Button.text("Cancel"), M3Button.filled("Continue"));
            Dialogs.show(screen.overlay(), made);
            return made;
        });
        ListView<?> list = fx(() -> (ListView<?>) dialog.getContent().lookup(".list-view"));
        assertNotNull(list, "the dialog holds the list the operator scrolls");
        double pageBefore = fx(() -> screen.page().getVvalue());

        for (int i = 0; i < 5; i++) {
            wheel(list, -400);
        }
        Thread.sleep(200);

        assertEquals(pageBefore, fx(() -> screen.page().getVvalue()), 0.0001,
                "a wheel over the list never moves the page behind it");
        fx(() -> {
            screen.close();
            return null;
        });
    }

    @Test
    void aWheelOnTheScrimScrollsNothingAndIsNotAClick() throws Exception {
        Screen screen = screen();
        M3Dialog dialog = fx(() -> {
            M3Dialog made = dialog(M3Button.text("Cancel"), M3Button.filled("Continue"));
            Dialogs.show(screen.overlay(), made);
            return made;
        });
        double before = fx(() -> screen.page().getVvalue());

        wheel(screen.scrim(), -400);
        Thread.sleep(200);

        assertEquals(before, fx(() -> screen.page().getVvalue()), 0.0001,
                "a wheel on the scrim does not move the page");
        assertTrue(showing(dialog), "a wheel on the scrim is not read as a click");
        fx(() -> {
            screen.close();
            return null;
        });
    }

    private static boolean showingUnchecked(M3Dialog dialog) {
        return dialog.getScene() != null;
    }
}
