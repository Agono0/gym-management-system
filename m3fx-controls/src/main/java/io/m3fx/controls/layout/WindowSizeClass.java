package io.m3fx.controls.layout;

public enum WindowSizeClass {
    COMPACT,
    MEDIUM,
    EXPANDED;

    public static WindowSizeClass forWidth(double widthDp) {
        if (widthDp < 600) {
            return COMPACT;
        }
        if (widthDp < 840) {
            return MEDIUM;
        }
        return EXPANDED;
    }

    public static WindowSizeClass forHeight(double heightDp) {
        if (heightDp < 480) {
            return COMPACT;
        }
        if (heightDp < 900) {
            return MEDIUM;
        }
        return EXPANDED;
    }
}
