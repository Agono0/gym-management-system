package io.m3fx.controls.picker;

import io.m3fx.controls.button.M3Button;
import io.m3fx.controls.dialog.M3Dialog;
import io.m3fx.controls.overlay.OverlayHost;
import java.time.LocalDate;
import java.util.function.Consumer;

@SuppressWarnings("this-escape")
public class M3DateDialog extends M3Dialog {

    private final M3Calendar calendar = new M3Calendar();

    public M3DateDialog() {
        this(LocalDate.now());
    }

    public M3DateDialog(LocalDate initial) {
        getStyleClass().add("m3-date-dialog");
        setTitle("Select date");
        calendar.setSelectedDate(initial == null ? LocalDate.now() : initial);
        setContent(calendar);
    }

    public M3Calendar getCalendar() {
        return calendar;
    }

    public LocalDate getSelectedDate() {
        return calendar.getSelectedDate();
    }

    public static M3DateDialog showIn(OverlayHost layer, Consumer<LocalDate> onConfirm) {
        return showIn(layer, LocalDate.now(), onConfirm);
    }

    public static M3DateDialog showIn(
            OverlayHost layer, LocalDate initial, Consumer<LocalDate> onConfirm) {
        M3DateDialog dialog = new M3DateDialog(initial);
        M3Button cancel = M3Button.text("Cancel");
        M3Button ok = M3Button.text("OK");
        cancel.setOnAction(e -> dialog.hide());
        ok.setOnAction(e -> {
            dialog.hide();
            if (onConfirm != null && dialog.getSelectedDate() != null) {
                onConfirm.accept(dialog.getSelectedDate());
            }
        });
        dialog.getActionsBox().getChildren().addAll(cancel, ok);
        dialog.showIn(layer);
        dialog.getCalendar().requestFocus();
        return dialog;
    }
}
