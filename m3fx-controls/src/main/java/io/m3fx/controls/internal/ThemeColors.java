package io.m3fx.controls.internal;

import io.m3fx.core.theme.ColorRole;
import io.m3fx.core.theme.M3Theme;
import io.m3fx.controls.M3Stylesheets;
import javafx.scene.Node;
import javafx.scene.paint.Color;

public final class ThemeColors {

    private ThemeColors() {}

    public static Color resolve(Node context, ColorRole role) {
        if (context != null && context.getScene() != null) {
            M3Theme theme = M3Stylesheets.getTheme(context.getScene());
            if (theme != null) {
                return theme.get(role);
            }
        }
        return M3Stylesheets.getLatestTheme().get(role);
    }
}
