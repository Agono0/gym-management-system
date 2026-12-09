package io.m3fx.controls.picker;

import io.m3fx.controls.common.M3ControlText;
import javafx.beans.property.BooleanProperty;
import javafx.beans.property.ObjectProperty;
import javafx.beans.property.SimpleBooleanProperty;
import javafx.beans.property.SimpleObjectProperty;
import javafx.geometry.Pos;
import javafx.scene.control.Label;
import javafx.scene.control.Spinner;
import javafx.scene.control.ToggleButton;
import javafx.scene.layout.HBox;
import java.time.LocalTime;

@SuppressWarnings("this-escape")
public class M3TimePicker extends HBox {

    private final ObjectProperty<LocalTime> value =
            new SimpleObjectProperty<>(this, "value", LocalTime.now().withSecond(0).withNano(0));
    private final BooleanProperty twentyFourHour =
            new SimpleBooleanProperty(this, "twentyFourHour", false);

    private final Spinner<Integer> hourSpinner = new Spinner<>(1, 12, 12);
    private final Spinner<Integer> minuteSpinner = new Spinner<>(0, 59, 0);
    private final ToggleButton amPmToggle = new ToggleButton("AM");

    public M3TimePicker() {
        this(LocalTime.now().withSecond(0).withNano(0));
    }

    public M3TimePicker(LocalTime value) {
        getStyleClass().add("m3-time-picker");
        hourSpinner.getStyleClass().add("m3-time-spinner");
        minuteSpinner.getStyleClass().add("m3-time-spinner");
        amPmToggle.getStyleClass().add("m3-time-ampm");
        hourSpinner.setAccessibleText(M3ControlText.text("control.timePicker.hour", "Hour"));
        minuteSpinner.setAccessibleText(M3ControlText.text("control.timePicker.minute", "Minute"));
        amPmToggle.setAccessibleText(M3ControlText.text("control.timePicker.amPm", "AM or PM"));
        hourSpinner.setEditable(true);
        minuteSpinner.setEditable(true);
        Label colon = new Label(":");
        colon.getStyleClass().add("m3-time-colon");
        setAlignment(Pos.CENTER);
        setSpacing(8);
        getChildren().addAll(hourSpinner, colon, minuteSpinner, amPmToggle);
        hourSpinner.setPrefWidth(80);
        minuteSpinner.setPrefWidth(80);
        setValue(value == null ? LocalTime.now().withSecond(0).withNano(0) : value);
        hourSpinner.valueProperty().addListener((obs, oldV, newV) -> pushToValue());
        minuteSpinner.valueProperty().addListener((obs, oldV, newV) -> pushToValue());
        amPmToggle.setOnAction(e -> {
            amPmToggle.setText("AM".equals(amPmToggle.getText()) ? "PM" : "AM");
            pushToValue();
        });
        valueProperty().addListener((obs, oldV, newV) -> pullFromValue());
        twentyFourHourProperty().addListener((obs, oldV, h24) -> {
            amPmToggle.setVisible(!h24);
            amPmToggle.setManaged(!h24);
            if (h24) {
                hourSpinner.setValueFactory(
                        new javafx.scene.control.SpinnerValueFactory.IntegerSpinnerValueFactory(
                                0, 23, getValue() == null ? 0 : getValue().getHour()));
            } else {
                LocalTime current = getValue() == null ? LocalTime.MIDNIGHT : getValue();
                amPmToggle.setText(current.getHour() < 12 ? "AM" : "PM");
                int h12 = current.getHour() % 12 == 0 ? 12 : current.getHour() % 12;
                hourSpinner.setValueFactory(
                        new javafx.scene.control.SpinnerValueFactory.IntegerSpinnerValueFactory(
                                1, 12, h12));
            }
            pullFromValue();
        });
        setFocusTraversable(false);
        setMaxHeight(USE_PREF_SIZE);
    }

    public ObjectProperty<LocalTime> valueProperty() {
        return value;
    }

    public LocalTime getValue() {
        return value.get();
    }

    public void setValue(LocalTime value) {
        this.value.set(value == null ? LocalTime.MIDNIGHT : value.withSecond(0).withNano(0));
        pullFromValue();
    }

    public BooleanProperty twentyFourHourProperty() {
        return twentyFourHour;
    }

    public boolean isTwentyFourHour() {
        return twentyFourHour.get();
    }

    public void setTwentyFourHour(boolean twentyFourHour) {
        this.twentyFourHour.set(twentyFourHour);
    }

    private void pushToValue() {
        int hour = hourSpinner.getValue() == null ? (isTwentyFourHour() ? 0 : 12) : hourSpinner.getValue();
        int minute = minuteSpinner.getValue() == null ? 0 : minuteSpinner.getValue();
        if (isTwentyFourHour()) {
            hour = Math.min(23, Math.max(0, hour));
        } else {
            boolean isPm = "PM".equalsIgnoreCase(amPmToggle.getText());
            hour = (hour % 12) + (isPm ? 12 : 0);
        }
        value.set(LocalTime.of(hour % 24, Math.min(59, Math.max(0, minute))));
    }

    private void pullFromValue() {
        LocalTime time = getValue() == null ? LocalTime.MIDNIGHT : getValue();
        if (isTwentyFourHour()) {
            if (hourSpinner.getValueFactory() != null) {
                hourSpinner.getValueFactory().setValue(time.getHour());
            }
        } else {
            int displayHour = time.getHour() % 12 == 0 ? 12 : time.getHour() % 12;
            if (hourSpinner.getValueFactory() != null) {
                hourSpinner.getValueFactory().setValue(displayHour);
            }
            amPmToggle.setText(time.getHour() < 12 ? "AM" : "PM");
        }
        if (minuteSpinner.getValueFactory() != null) {
            minuteSpinner.getValueFactory().setValue(time.getMinute());
        }
    }
}
