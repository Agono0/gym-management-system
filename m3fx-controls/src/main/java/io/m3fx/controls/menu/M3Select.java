package io.m3fx.controls.menu;

import javafx.beans.DefaultProperty;
import io.m3fx.controls.icon.M3Icon;
import javafx.beans.property.ObjectProperty;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import javafx.scene.Node;
import javafx.scene.control.ComboBox;
import javafx.scene.control.ListCell;

@SuppressWarnings("this-escape")
@DefaultProperty("options")
public class M3Select<T> extends ComboBox<T> {

    public M3Select() {
        this(FXCollections.observableArrayList());
    }

    public ObservableList<T> getOptions() {
        return getItems();
    }

    public M3Select(ObservableList<T> options) {
        super(options);
        getStyleClass().add("m3-select");
        setButtonCell(new ListCell<>() {
            @Override
            protected void updateItem(T item, boolean empty) {
                super.updateItem(item, empty);
                setText(empty || item == null ? getPromptText() : item.toString());
            }
        });
        setCellFactory(lv -> new ListCell<>() {
            private final Node check = M3Icon.symbol("check");

            {
                valueProperty().addListener((obs, o, v) -> refreshCheck());
            }

            private void refreshCheck() {
                T item = getItem();
                setGraphic(!isEmpty() && item != null && item.equals(getValue()) ? check : null);
            }

            @Override
            protected void updateItem(T item, boolean empty) {
                super.updateItem(item, empty);
                setText(empty || item == null ? null : item.toString());
                refreshCheck();
            }
        });
        setFocusTraversable(true);
        setMaxHeight(USE_PREF_SIZE);
    }

    public ObjectProperty<T> selectedValueProperty() {
        return valueProperty();
    }
}
