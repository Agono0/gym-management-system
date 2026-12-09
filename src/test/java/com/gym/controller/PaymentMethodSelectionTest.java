package com.gym.controller;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;

import com.gym.model.PaymentMethod;
import javafx.beans.property.SimpleObjectProperty;
import javafx.scene.control.Toggle;
import org.junit.jupiter.api.Test;

/**
 * The tender chips are an exclusive single-choice group, and a chip clears itself when it is
 * clicked while already selected. A cashier who tapped Cash twice therefore used to empty the
 * group, and an empty group resolved to CARD - a cash payment recorded as a card payment. The
 * guard in {@link PaymentController#keepOneSelected} is what stops that, and these are the tests
 * that fail if it goes away.
 *
 * <p>They drive the guard through the selection itself rather than through live chips, so the rule
 * is tested without starting a JavaFX toolkit: a selection that falls to nothing puts the previous
 * toggle back.
 */
class PaymentMethodSelectionTest {

    /** A toggle that is nothing but an identity, which is all the mapping needs. */
    private static final class Marker implements Toggle {
        @Override
        public javafx.scene.control.ToggleGroup getToggleGroup() {
            return null;
        }

        @Override
        public void setToggleGroup(javafx.scene.control.ToggleGroup group) {
        }

        @Override
        public javafx.beans.property.ObjectProperty<javafx.scene.control.ToggleGroup> toggleGroupProperty() {
            return null;
        }

        @Override
        public boolean isSelected() {
            return false;
        }

        @Override
        public void setSelected(boolean selected) {
        }

        @Override
        public javafx.beans.property.BooleanProperty selectedProperty() {
            return null;
        }

        @Override
        public Object getUserData() {
            return null;
        }

        @Override
        public void setUserData(Object value) {
        }

        @Override
        public javafx.collections.ObservableMap<Object, Object> getProperties() {
            return null;
        }
    }

    private static final Toggle CARD = new Marker();
    private static final Toggle CASH = new Marker();
    private static final Toggle TRANSFER = new Marker();

    @Test
    void aSecondTapOnTheSelectedTenderKeepsThatTender() {
        SimpleObjectProperty<Toggle> selection = new SimpleObjectProperty<>();
        // The guard puts the toggle back the way the group would: by selecting it again.
        PaymentController.keepOneSelected(selection, previous -> selection.set(previous));

        selection.set(CASH);
        assertEquals(PaymentMethod.CASH, PaymentController.resolveMethod(selection.get(), CASH, TRANSFER));

        // Exactly what a second click on the already-selected chip does: it clears the selection.
        selection.set(null);

        assertSame(CASH, selection.get(), "the chosen tender must survive a second tap");
        assertEquals(PaymentMethod.CASH, PaymentController.resolveMethod(selection.get(), CASH, TRANSFER),
                "a second tap on Cash must not turn the payment into a card payment");
    }

    @Test
    void transferSurvivesTheSameWayAndCardIsOnlyTheDefault() {
        SimpleObjectProperty<Toggle> selection = new SimpleObjectProperty<>();
        PaymentController.keepOneSelected(selection, previous -> selection.set(previous));

        selection.set(TRANSFER);
        selection.set(null);
        assertSame(TRANSFER, selection.get());
        assertEquals(PaymentMethod.TRANSFER, PaymentController.resolveMethod(selection.get(), CASH, TRANSFER));

        assertEquals(PaymentMethod.CARD, PaymentController.resolveMethod(null, CASH, TRANSFER),
                "an empty group still reads as card, which is why it must never happen silently");
    }
}
