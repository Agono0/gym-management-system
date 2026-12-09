package com.gym.ui;

import io.m3fx.controls.dialog.M3Dialog;
import io.m3fx.controls.overlay.M3Overlay;
import io.m3fx.controls.sheet.M3BottomSheet;
import io.m3fx.controls.sheet.M3SideSheet;
import java.util.ArrayList;
import java.util.List;
import javafx.beans.value.ChangeListener;
import javafx.beans.value.ObservableValue;
import javafx.event.Event;
import javafx.event.EventHandler;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.TextInputControl;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.input.MouseEvent;
import javafx.scene.input.ScrollEvent;

/**
 * Opens every dialog, sheet and modal panel in the app, so they all answer a click outside the
 * same way.
 *
 * <p>A click on the scrim behind a surface closes it, and Escape does the same thing. Two kinds
 * of surface opt out and are closed only by their own buttons: a destructive confirmation, where
 * a stray click must not answer "no" for the operator, and a step the operator has already
 * committed to (a sale with its member chosen). A surface holding typed input closes only while
 * that input still reads as it did when the surface opened, so a half-typed form is never thrown
 * away by a click outside it. A surface marked busy with {@link #setBusy} does not close at all
 * while a request is in flight.
 *
 * <p>A wheel over a surface scrolls the surface's own scrollable content and stops there, so the
 * page behind never moves; a wheel over the scrim scrolls nothing.
 *
 * <p>The library already gives an {@link M3Dialog} and a sheet a scrim that closes on click and
 * an Escape that closes, so the guards here only take a dismissal away. The guards live on the
 * surface and the scrim and are removed when the surface leaves the scene, so nothing leaks from
 * one dialog to the next.
 */
public final class Dialogs {

    /** How a surface answers a click on the scrim behind it, and the Escape key. */
    public enum Dismiss {
        /** The click closes it, unless the operator has typed into it. */
        LIGHT,
        /** Only the surface's own buttons close it. */
        EXPLICIT
    }

    private static final String DISMISS_KEY = "gym.dialogs.dismiss";
    private static final String BUSY_KEY = "gym.dialogs.busy";
    private static final String SCRIM_STYLE_CLASS = "m3-scrim";

    private Dialogs() {
    }

    /**
     * Shows a dialog that a click outside may close.
     *
     * @param overlay the screen's overlay
     * @param dialog the dialog
     */
    public static void show(M3Overlay overlay, M3Dialog dialog) {
        show(overlay, dialog, Dismiss.LIGHT);
    }

    /**
     * Shows a dialog with the given dismissal policy.
     *
     * @param overlay the screen's overlay
     * @param dialog the dialog
     * @param dismiss whether a click outside may close it
     */
    public static void show(M3Overlay overlay, M3Dialog dialog, Dismiss dismiss) {
        guard(overlay, dialog, dismiss, null);
        overlay.showDialog(dialog);
    }

    /**
     * Shows a side sheet that a click outside may close.
     *
     * @param overlay the screen's overlay
     * @param sheet the sheet
     */
    public static void showSheet(M3Overlay overlay, M3SideSheet sheet) {
        guard(overlay, sheet, Dismiss.LIGHT, null);
        overlay.showSheet(sheet);
    }

    /**
     * Shows a bottom sheet that a click outside may close.
     *
     * @param overlay the screen's overlay
     * @param sheet the sheet
     */
    public static void showSheet(M3Overlay overlay, M3BottomSheet sheet) {
        guard(overlay, sheet, Dismiss.LIGHT, null);
        overlay.showSheet(sheet);
    }

    /**
     * Shows a plain node on the dialog layer, over the same scrim, for a surface that is not an
     * {@link M3Dialog} but has to behave like one. The node must already hold its content: the
     * typed-input guard reads it at this moment.
     *
     * @param overlay the screen's overlay
     * @param panel the panel to show
     * @param dismiss whether a click outside may close it
     * @param onDismiss closes the panel when Escape is allowed to (the scrim closes it by itself)
     */
    public static void showPanel(M3Overlay overlay, Node panel, Dismiss dismiss, Runnable onDismiss) {
        guard(overlay, panel, dismiss, onDismiss);
        overlay.showModal(panel);
    }

    /**
     * Changes the dismissal policy of a surface that is already showing, for a surface that moves
     * from a step with nothing to lose to a step with something to lose.
     *
     * @param surface the showing dialog, sheet or panel
     * @param dismiss the new policy
     */
    public static void setDismiss(Node surface, Dismiss dismiss) {
        surface.getProperties().put(DISMISS_KEY, dismiss);
    }

    /**
     * Marks a surface busy while a request is in flight. A busy surface does not close on a click
     * outside, on Escape, or on anything but its own buttons.
     *
     * @param surface the showing dialog, sheet or panel
     * @param busy whether a request is in flight
     */
    public static void setBusy(Node surface, boolean busy) {
        surface.getProperties().put(BUSY_KEY, busy);
    }

    /**
     * Keeps a wheel over the overlay's scrim from scrolling the page behind it. Called once per
     * overlay, when the overlay is installed.
     *
     * @param overlay the screen's overlay
     */
    public static void keepWheelOffThePage(M3Overlay overlay) {
        Node scrim = scrimOf(overlay);
        if (scrim != null) {
            scrim.addEventHandler(ScrollEvent.SCROLL, Event::consume);
        }
    }

    private static void guard(M3Overlay overlay, Node surface, Dismiss dismiss, Runnable onDismiss) {
        surface.getProperties().put(DISMISS_KEY, dismiss);
        // A wheel over the surface scrolls the surface's own content and stops there. A handler,
        // not a filter: the content under the pointer must get the event first.
        surface.addEventHandler(ScrollEvent.SCROLL, Event::consume);
        Node scrim = scrimOf(overlay);
        if (scrim == null) {
            return;
        }
        TextSnapshot typed = TextSnapshot.of(surface);
        EventHandler<MouseEvent> onScrimClick = event -> {
            if (!closes(surface, typed)) {
                event.consume();
            }
        };
        EventHandler<KeyEvent> onEscape = event -> {
            if (event.getCode() != KeyCode.ESCAPE) {
                return;
            }
            if (!closes(surface, typed)) {
                event.consume();
                return;
            }
            if (onDismiss != null) {
                event.consume();
                onDismiss.run();
            }
        };
        scrim.addEventFilter(MouseEvent.MOUSE_CLICKED, onScrimClick);
        surface.addEventFilter(KeyEvent.KEY_PRESSED, onEscape);
        // A plain panel has no focus of its own, so its Escape is caught on the scene instead.
        Scene scene = onDismiss == null ? null : overlay.getScene();
        if (scene != null) {
            scene.addEventFilter(KeyEvent.KEY_PRESSED, onEscape);
        }
        releaseWhenClosed(surface, scrim, scene, onScrimClick, onEscape);
    }

    /** Removes the guards once the surface leaves the scene, so they never outlive it. */
    private static void releaseWhenClosed(Node surface, Node scrim, Scene scene,
                                          EventHandler<MouseEvent> onScrimClick,
                                          EventHandler<KeyEvent> onEscape) {
        surface.sceneProperty().addListener(new ChangeListener<Scene>() {
            @Override
            public void changed(ObservableValue<? extends Scene> observable, Scene was, Scene now) {
                if (now != null) {
                    return;
                }
                scrim.removeEventFilter(MouseEvent.MOUSE_CLICKED, onScrimClick);
                surface.removeEventFilter(KeyEvent.KEY_PRESSED, onEscape);
                if (scene != null) {
                    scene.removeEventFilter(KeyEvent.KEY_PRESSED, onEscape);
                }
                surface.sceneProperty().removeListener(this);
            }
        });
    }

    private static boolean closes(Node surface, TextSnapshot typed) {
        if (Boolean.TRUE.equals(surface.getProperties().get(BUSY_KEY))) {
            return false;
        }
        if (surface.getProperties().get(DISMISS_KEY) == Dismiss.EXPLICIT) {
            return false;
        }
        return !typed.changed();
    }

    private static Node scrimOf(Node node) {
        if (node.getStyleClass().contains(SCRIM_STYLE_CLASS)) {
            return node;
        }
        if (node instanceof Parent parent) {
            for (Node child : parent.getChildrenUnmodifiable()) {
                Node found = scrimOf(child);
                if (found != null) {
                    return found;
                }
            }
        }
        return null;
    }

    /**
     * What every text field in a surface read when it opened, so a click outside can tell typed
     * input from the values the surface came with.
     */
    private record TextSnapshot(List<TextInputControl> fields, List<String> opened) {

        static TextSnapshot of(Node surface) {
            List<TextInputControl> fields = new ArrayList<>();
            collect(surface, fields);
            List<String> opened = new ArrayList<>(fields.size());
            for (TextInputControl field : fields) {
                opened.add(textOf(field));
            }
            return new TextSnapshot(List.copyOf(fields), List.copyOf(opened));
        }

        boolean changed() {
            for (int i = 0; i < fields.size(); i++) {
                if (!textOf(fields.get(i)).equals(opened.get(i))) {
                    return true;
                }
            }
            return false;
        }

        private static void collect(Node node, List<TextInputControl> into) {
            if (node instanceof TextInputControl field) {
                into.add(field);
            }
            if (node instanceof Parent parent) {
                for (Node child : parent.getChildrenUnmodifiable()) {
                    collect(child, into);
                }
            }
        }

        private static String textOf(TextInputControl field) {
            String text = field.getText();
            return text == null ? "" : text;
        }
    }
}
