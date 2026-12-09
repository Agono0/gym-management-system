package com.gym.controller;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;

import com.gym.model.PaymentMethod;
import javafx.beans.property.SimpleObjectProperty;
import javafx.scene.control.Toggle;
import org.junit.jupiter.api.Test;

class PaymentMethodSelectionTest {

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
        PaymentController.keepOneSelected(selection, previous -> selection.set(previous));

        selection.set(CASH);
        assertEquals(PaymentMethod.CASH, PaymentController.resolveMethod(selection.get(), CASH, TRANSFER));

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
