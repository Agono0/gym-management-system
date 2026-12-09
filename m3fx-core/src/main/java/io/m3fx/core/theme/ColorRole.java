package io.m3fx.core.theme;

public enum ColorRole {
    PRIMARY("primary"),
    PRIMARY_DIM("primary-dim"),
    ON_PRIMARY("on-primary"),
    PRIMARY_CONTAINER("primary-container"),
    ON_PRIMARY_CONTAINER("on-primary-container"),
    PRIMARY_FIXED("primary-fixed"),
    PRIMARY_FIXED_DIM("primary-fixed-dim"),
    ON_PRIMARY_FIXED("on-primary-fixed"),
    ON_PRIMARY_FIXED_VARIANT("on-primary-fixed-variant"),
    INVERSE_PRIMARY("inverse-primary"),
    SECONDARY("secondary"),
    SECONDARY_DIM("secondary-dim"),
    ON_SECONDARY("on-secondary"),
    SECONDARY_CONTAINER("secondary-container"),
    ON_SECONDARY_CONTAINER("on-secondary-container"),
    SECONDARY_FIXED("secondary-fixed"),
    SECONDARY_FIXED_DIM("secondary-fixed-dim"),
    ON_SECONDARY_FIXED("on-secondary-fixed"),
    ON_SECONDARY_FIXED_VARIANT("on-secondary-fixed-variant"),
    TERTIARY("tertiary"),
    TERTIARY_DIM("tertiary-dim"),
    ON_TERTIARY("on-tertiary"),
    TERTIARY_CONTAINER("tertiary-container"),
    ON_TERTIARY_CONTAINER("on-tertiary-container"),
    TERTIARY_FIXED("tertiary-fixed"),
    TERTIARY_FIXED_DIM("tertiary-fixed-dim"),
    ON_TERTIARY_FIXED("on-tertiary-fixed"),
    ON_TERTIARY_FIXED_VARIANT("on-tertiary-fixed-variant"),
    ERROR("error"),
    ERROR_DIM("error-dim"),
    ON_ERROR("on-error"),
    ERROR_CONTAINER("error-container"),
    ON_ERROR_CONTAINER("on-error-container"),
    BACKGROUND("background"),
    ON_BACKGROUND("on-background"),
    SURFACE("surface"),
    ON_SURFACE("on-surface"),
    SURFACE_VARIANT("surface-variant"),
    ON_SURFACE_VARIANT("on-surface-variant"),
    SURFACE_DIM("surface-dim"),
    SURFACE_BRIGHT("surface-bright"),
    SURFACE_CONTAINER_LOWEST("surface-container-lowest"),
    SURFACE_CONTAINER_LOW("surface-container-low"),
    SURFACE_CONTAINER("surface-container"),
    SURFACE_CONTAINER_HIGH("surface-container-high"),
    SURFACE_CONTAINER_HIGHEST("surface-container-highest"),
    SURFACE_TINT("surface-tint"),
    INVERSE_SURFACE("inverse-surface"),
    INVERSE_ON_SURFACE("inverse-on-surface"),
    OUTLINE("outline"),
    OUTLINE_VARIANT("outline-variant"),
    SCRIM("scrim"),
    SHADOW("shadow");

    private final String cssName;

    ColorRole(String cssName) {
        this.cssName = cssName;
    }

    public String cssName() {
        return cssName;
    }

    public String cssVariable() {
        return "-md-sys-color-" + cssName;
    }
}
