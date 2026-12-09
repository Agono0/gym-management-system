package io.m3fx.controls.tabs;

import java.util.Locale;
import javafx.beans.property.ObjectProperty;
import javafx.beans.property.SimpleObjectProperty;
import javafx.scene.Node;
import javafx.scene.control.Tab;
import javafx.scene.control.TabPane;
import javafx.scene.input.KeyEvent;
import java.util.ArrayList;
import java.util.List;

@SuppressWarnings("this-escape")
public class M3Tabs extends TabPane {

    private final ObjectProperty<TabVariant> variant =
            new SimpleObjectProperty<>(this, "variant", TabVariant.PRIMARY);

    public M3Tabs() {
        this(TabVariant.PRIMARY);
    }

    public M3Tabs(TabVariant variant, Tab... tabs) {
        getStyleClass().add("m3-tabs");
        if (tabs != null) {
            getTabs().addAll(tabs);
        }
        setVariant(variant);
        variantProperty().addListener((obs, oldV, newV) -> updateStyleClass(oldV, newV));
        setFocusTraversable(true);
        setTabMinHeight(48);
        addEventFilter(KeyEvent.KEY_PRESSED, e -> {
            if (e.isConsumed() || isDisabled()) {
                return;
            }
            int count = getTabs().size();
            if (count < 2) {
                return;
            }
            int current = getSelectionModel().getSelectedIndex();
            int target;
            switch (e.getCode()) {
                case HOME -> target = 0;
                case END -> target = count - 1;
                case LEFT, KP_LEFT -> {
                    if (current <= 0) {
                        target = count - 1;
                    } else {
                        return;
                    }
                }
                case RIGHT, KP_RIGHT -> {
                    if (current >= count - 1) {
                        target = 0;
                    } else {
                        return;
                    }
                }
                default -> {
                    return;
                }
            }
            e.consume();
            selectEnabledTab(target);
        });
    }

    private void selectEnabledTab(int startIndex) {
        int count = getTabs().size();
        for (int tried = 0; tried < count; tried++) {
            int index = Math.floorMod(startIndex + tried, count);
            Tab tab = getTabs().get(index);
            if (!tab.isDisabled()) {
                getSelectionModel().select(index);
                focusHeader(index);
                return;
            }
        }
    }

    private void focusHeader(int index) {
        List<Node> headers = new ArrayList<>(lookupAll(".headers-region .tab"));
        if (headers.size() == getTabs().size() && index < headers.size()) {
            headers.get(index).requestFocus();
        }
    }

    public ObjectProperty<TabVariant> variantProperty() {
        return variant;
    }

    public TabVariant getVariant() {
        return variant.get();
    }

    public void setVariant(TabVariant variant) {
        TabVariant old = this.variant.get();
        this.variant.set(variant == null ? TabVariant.PRIMARY : variant);
        updateStyleClass(old, this.variant.get());
    }

    private void updateStyleClass(TabVariant oldV, TabVariant newV) {
        if (oldV != null) {
            getStyleClass().remove("m3-tabs-" + oldV.name().toLowerCase(Locale.ROOT));
        }
        if (newV != null && !getStyleClass().contains("m3-tabs-" + newV.name().toLowerCase(Locale.ROOT))) {
            getStyleClass().add("m3-tabs-" + newV.name().toLowerCase(Locale.ROOT));
        }
    }
}
