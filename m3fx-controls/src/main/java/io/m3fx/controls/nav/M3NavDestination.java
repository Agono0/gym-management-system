package io.m3fx.controls.nav;

import io.m3fx.controls.icon.M3Icon;
import java.util.function.Supplier;
import javafx.beans.property.SimpleStringProperty;
import javafx.beans.property.StringProperty;
import javafx.scene.Node;

public record M3NavDestination(String label, Supplier<Node> icon, Supplier<Node> selectedIcon) {

    public static M3NavDestination of(String label, String icon, String selectedIcon) {
        return new M3NavDestination(
                label,
                () -> M3Icon.symbol(icon),
                selectedIcon == null ? null : () -> M3Icon.symbol(selectedIcon));
    }

    public static M3NavDestination of(String label, String icon) {
        return of(label, icon, null);
    }

    public static M3NavDestination ofNode(String label, Node icon) {
        return new M3NavDestination(label, () -> icon, null);
    }

    public StringProperty labelProperty() {
        return new SimpleStringProperty(label);
    }
}
