package com.gym.ui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.m3fx.controls.appbar.M3TopAppBar;
import io.m3fx.controls.appbar.TopAppBarVariant;
import io.m3fx.controls.button.ButtonVariant;
import io.m3fx.controls.button.M3Button;
import io.m3fx.controls.button.M3SplitButton;
import io.m3fx.controls.card.CardVariant;
import io.m3fx.controls.card.M3Card;
import io.m3fx.controls.chip.ChipVariant;
import io.m3fx.controls.chip.M3Chip;
import io.m3fx.controls.icon.M3Icon;
import io.m3fx.controls.iconbutton.IconButtonVariant;
import io.m3fx.controls.iconbutton.M3IconButton;
import io.m3fx.controls.progress.M3LinearProgress;
import io.m3fx.controls.segmented.M3SegmentedButton;
import io.m3fx.controls.selection.M3Switch;
import io.m3fx.controls.slider.M3Slider;
import io.m3fx.controls.textfield.M3TextField;
import io.m3fx.controls.textfield.TextFieldVariant;
import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import java.util.function.Supplier;
import javafx.application.Platform;
import javafx.fxml.FXMLLoader;
import javafx.fxml.LoadException;
import javafx.scene.Node;
import javafx.scene.Parent;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/**
 * FXML round trip for the m3fx controls the screens use, through a real {@link FXMLLoader}.
 *
 * <p>The existing controller tests prove the app's own screens load. This one proves the
 * controls themselves are FXML-usable: a public no-argument constructor, and for every
 * attribute the screens write, a setter the loader can reach whose type it can convert from
 * text. A reflection check only proves a method exists; only the loader proves it is callable
 * with a string and that the value arrives.
 *
 * <p>Lives in the app module on purpose. {@code m3fx-controls} has no {@code javafx.fxml} on its
 * module list, and adding it there is a build-file decision that is not ours to make, so the
 * round trip is asserted from the module that already ships FXMLLoader.
 */
class ControlsFxmlRoundTripTest {

    /** The controls and attributes the FXML screens actually use, in one document. */
    private static final String SCREEN_ATTRIBUTES = """
            <?xml version="1.0" encoding="UTF-8"?>

            <?import javafx.scene.layout.VBox?>
            <?import io.m3fx.controls.appbar.M3TopAppBar?>
            <?import io.m3fx.controls.button.M3Button?>
            <?import io.m3fx.controls.button.M3SplitButton?>
            <?import io.m3fx.controls.card.M3Card?>
            <?import io.m3fx.controls.chip.M3Chip?>
            <?import io.m3fx.controls.icon.M3Icon?>
            <?import io.m3fx.controls.iconbutton.M3IconButton?>
            <?import io.m3fx.controls.progress.M3LinearProgress?>
            <?import io.m3fx.controls.segmented.M3SegmentedButton?>
            <?import io.m3fx.controls.selection.M3Switch?>
            <?import io.m3fx.controls.slider.M3Slider?>
            <?import io.m3fx.controls.textfield.M3TextField?>

            <VBox xmlns:fx="http://javafx.com/fxml">
                <M3Button fx:id="button" text="Check in" variant="OUTLINED" wrapLabel="true"/>
                <M3Icon fx:id="icon" symbolName="check_in" size="20"/>
                <M3Chip fx:id="chip" text="Filter" variant="FILTER" closable="true"/>
                <M3TextField fx:id="field" labelText="Member" supportingText="Required"
                             maxLength="40" variant="OUTLINED" text="Ahmed"/>
                <M3Card fx:id="card" variant="FILLED"/>
                <M3Switch fx:id="sw" selected="true" showIcon="true"/>
                <M3Slider fx:id="slider" accessibleLabel="Volume" min="0" max="10" value="3.5"/>
                <M3LinearProgress fx:id="progress" progress="0.35"/>
                <M3TopAppBar fx:id="appBar" title="Membership" variant="CENTER_ALIGNED"/>
                <M3SplitButton fx:id="split" text="Fast check-in" variant="TONAL"/>
                <M3SegmentedButton fx:id="segmented" selectedIndex="1"/>
                <M3IconButton fx:id="iconButton" variant="FILLED"/>
            </VBox>
            """;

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
            } catch (Throwable t) {
                result.completeExceptionally(t);
            }
        });
        return result.get(30, TimeUnit.SECONDS);
    }

    private static FXMLLoader load(String fxml) {
        FXMLLoader loader = new FXMLLoader();
        try {
            loader.load(new ByteArrayInputStream(fxml.getBytes(StandardCharsets.UTF_8)));
        } catch (Exception e) {
            throw new AssertionError("FXML did not load: " + e.getMessage(), e);
        }
        return loader;
    }

    @Test
    void screenAttributesRoundTripThroughTheLoader() throws Exception {
        FXMLLoader loader = fx(() -> load(SCREEN_ATTRIBUTES));
        Parent root = loader.getRoot();
        assertEquals(12, root.getChildrenUnmodifiable().size(), "every control in the document was built");

        M3Button button = node(loader, "button", M3Button.class);
        assertEquals("Check in", button.getText(), "text");
        assertEquals(ButtonVariant.OUTLINED, button.getVariant(), "variant");
        assertTrue(button.isWrapLabel(), "wrapLabel");

        M3Icon icon = node(loader, "icon", M3Icon.class);
        assertEquals("check_in", icon.getSymbolName(), "symbolName");
        assertEquals(20.0, icon.getSize(), 0.001, "size");

        M3Chip chip = node(loader, "chip", M3Chip.class);
        assertEquals(ChipVariant.FILTER, chip.getVariant(), "variant");
        assertTrue(chip.isClosable(), "closable");

        M3TextField field = node(loader, "field", M3TextField.class);
        assertEquals("Member", field.getLabelText(), "labelText");
        assertEquals("Required", field.getSupportingText(), "supportingText");
        assertEquals(40, field.getMaxLength(), "maxLength");
        assertEquals(TextFieldVariant.OUTLINED, field.getVariant(), "variant");
        assertEquals("Ahmed", field.getText(), "text");

        assertEquals(CardVariant.FILLED, node(loader, "card", M3Card.class).getVariant(), "card variant");

        M3Switch sw = node(loader, "sw", M3Switch.class);
        assertTrue(sw.isSelected(), "selected");
        assertTrue(sw.isShowIcon(), "showIcon");

        M3Slider slider = node(loader, "slider", M3Slider.class);
        assertEquals("Volume", slider.getAccessibleLabel(), "accessibleLabel");
        assertEquals(0.0, slider.getMin(), 0.001, "min");
        assertEquals(10.0, slider.getMax(), 0.001, "max");
        assertEquals(3.5, slider.getValue(), 0.001, "value");

        assertEquals(0.35, node(loader, "progress", M3LinearProgress.class).getProgress(), 0.001,
                "progress");

        M3TopAppBar appBar = node(loader, "appBar", M3TopAppBar.class);
        assertEquals("Membership", appBar.getTitle(), "title");
        assertEquals(TopAppBarVariant.CENTER_ALIGNED, appBar.getVariant(), "variant");

        M3SplitButton split = node(loader, "split", M3SplitButton.class);
        assertEquals("Fast check-in", split.getText(), "text");
        assertEquals(ButtonVariant.TONAL, split.getVariant(), "variant");

        assertEquals(1, node(loader, "segmented", M3SegmentedButton.class).getSelectedIndex(),
                "selectedIndex");

        assertEquals(IconButtonVariant.FILLED, node(loader, "iconButton", M3IconButton.class).getVariant(),
                "variant");
    }

    /**
     * Proof the round trip above can fail. An attribute name the loader cannot resolve is a load
     * error, not a silent no-op, so a control that loses a setter breaks this suite instead of
     * quietly rendering its default in Scene Builder.
     */
    @Test
    void anUnresolvableAttributeFailsTheLoad() throws Exception {
        String broken = """
                <?xml version="1.0" encoding="UTF-8"?>

                <?import javafx.scene.layout.VBox?>
                <?import io.m3fx.controls.icon.M3Icon?>

                <VBox xmlns:fx="http://javafx.com/fxml">
                    <M3Icon symbolNam="check_in"/>
                </VBox>
                """;
        Throwable failure = loadFailure(broken);
        assertInstanceOf(LoadException.class, failure, "a misspelled attribute must fail the load");
        assertTrue(deepestMessage(failure).contains("symbolNam"),
                "the failure names the attribute: " + deepestMessage(failure));
    }

    /** Loads on the FX thread and hands back whatever the loader threw, or null when it succeeded. */
    private static Throwable loadFailure(String fxml) throws Exception {
        CompletableFuture<Throwable> outcome = new CompletableFuture<>();
        Platform.runLater(() -> {
            try {
                new FXMLLoader().load(new ByteArrayInputStream(fxml.getBytes(StandardCharsets.UTF_8)));
                outcome.complete(null);
            } catch (Throwable t) {
                outcome.complete(t);
            }
        });
        return outcome.get(30, TimeUnit.SECONDS);
    }

    private static String deepestMessage(Throwable t) {
        String message = "";
        for (Throwable cause = t; cause != null; cause = cause.getCause()) {
            message = String.valueOf(cause.getMessage());
        }
        return message;
    }

    private static <T extends Node> T node(FXMLLoader loader, String fxId, Class<T> type) {
        Object found = loader.getNamespace().get(fxId);
        assertTrue(found != null, "no node with fx:id " + fxId);
        return assertInstanceOf(type, found, fxId);
    }
}
