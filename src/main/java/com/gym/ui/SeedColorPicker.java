package com.gym.ui;

import io.m3fx.controls.slider.M3Slider;
import io.m3fx.core.theme.ColorRole;
import io.m3fx.core.theme.M3Theme;
import java.util.List;
import java.util.function.Consumer;
import javafx.geometry.Pos;
import javafx.scene.control.Label;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import javafx.scene.paint.Color;
import javafx.scene.shape.Circle;

/**
 * The seed picker: hue, saturation and brightness describe one seed colour, and the swatches
 * under them are the roles the library derives from that seed.
 *
 * <p>The preview is the point. A picker that tints one accent and leaves the surfaces alone is a
 * colour wheel with labels; here the swatches come from the same derivation the app paints with
 * ({@link AppTheme#resolveWith(Color)}), so what the picker shows is what every screen gets.
 *
 * <p>Every change reports the seed through {@link #setOnSeedChanged(Consumer)}; the screen turns
 * that into a palette and hands it to {@link ThemeManager}, so this control holds no theme state
 * of its own.
 */
public final class SeedColorPicker extends VBox {

    /** The roles the preview shows: primary, its container, and the surface ramp. */
    private static final List<ColorRole> PREVIEW_ROLES = List.of(
            ColorRole.PRIMARY, ColorRole.ON_PRIMARY, ColorRole.PRIMARY_CONTAINER,
            ColorRole.SURFACE, ColorRole.SURFACE_VARIANT);

    private final M3Slider hue = new M3Slider(0, 360, 265);
    private final M3Slider saturation = new M3Slider(0, 100, 46);
    private final M3Slider brightness = new M3Slider(0, 100, 49);
    private final Label seedValue = new Label();
    private final HBox preview = new HBox(14);

    /** Reports the seed on every change; the screen decides what a seed means. */
    private Consumer<Color> onSeedChanged = color -> { };

    /** True while this control is being written to from outside, so it does not echo the change. */
    private boolean syncing;

    /** Builds the picker on the seed in force. */
    public SeedColorPicker() {
        super(10);
        seedValue.getStyleClass().add("settings-theme-state");

        Label seedTitle = new Label(I18n.tr("settings.palette.seed"));
        seedTitle.getStyleClass().add("card-subtitle");
        Region gap = new Region();
        HBox.setHgrow(gap, Priority.ALWAYS);
        HBox seedRow = new HBox(12, seedTitle, gap, seedValue);
        seedRow.setAlignment(Pos.CENTER_LEFT);

        Label previewTitle = new Label(I18n.tr("settings.palette.preview"));
        previewTitle.getStyleClass().add("card-subtitle");
        preview.setAlignment(Pos.CENTER_LEFT);

        getChildren().addAll(
                seedRow,
                sliderRow("settings.palette.hue", hue),
                sliderRow("settings.palette.saturation", saturation),
                sliderRow("settings.palette.brightness", brightness),
                previewTitle,
                preview);

        for (M3Slider slider : List.of(hue, saturation, brightness)) {
            // The preview follows the drag; the app follows the release. Applying every pixel of
            // a drag would repaint the whole app (and write the preference) hundreds of times.
            slider.valueChangingProperty().addListener((obs, wasChanging, changing) -> {
                if (!changing) {
                    report();
                }
            });
            slider.valueProperty().addListener((obs, old, now) -> {
                renderPreview();
                if (!slider.isValueChanging()) {
                    report();
                }
            });
        }
        setSeed(ThemeManager.palette().seed());
    }

    /** What to call when the seed changes. */
    public void setOnSeedChanged(Consumer<Color> listener) {
        onSeedChanged = listener == null ? color -> { } : listener;
    }

    /** The seed the three sliders describe. */
    public Color seed() {
        return Color.hsb(hue.getValue(), saturation.getValue() / 100.0,
                brightness.getValue() / 100.0);
    }

    /**
     * Points the sliders at {@code seed} without reporting it back: the caller already knows,
     * and echoing it would turn one palette change into a loop.
     *
     * @param seed the seed to show; {@code null} is ignored
     */
    public void setSeed(Color seed) {
        if (seed == null || ThemePalette.hex(seed).equals(ThemePalette.hex(seed()))) {
            renderPreview();
            return;
        }
        syncing = true;
        try {
            hue.setValue(seed.getHue());
            saturation.setValue(seed.getSaturation() * 100);
            brightness.setValue(seed.getBrightness() * 100);
        } finally {
            syncing = false;
        }
        renderPreview();
    }

    /** Tells the screen the seed the sliders now describe, unless it is the one being set here. */
    private void report() {
        if (!syncing) {
            onSeedChanged.accept(seed());
        }
    }

    /** Redraws the preview after the theme's mode or palette changed under the picker. */
    public void refresh() {
        renderPreview();
    }

    /** Redraws the seed value and the derived roles for the seed the sliders now describe. */
    private void renderPreview() {
        Color seed = seed();
        seedValue.setText(ThemePalette.hex(seed));
        M3Theme derived = ThemeManager.current().resolveWith(seed);
        preview.getChildren().clear();
        for (ColorRole role : PREVIEW_ROLES) {
            preview.getChildren().add(swatch(role, derived.get(role)));
        }
    }

    private VBox swatch(ColorRole role, Color fill) {
        Circle dot = new Circle(15, fill);
        dot.setStroke(UiKit.themeRole(ColorRole.OUTLINE));
        dot.setStrokeWidth(1);
        Label name = new Label(I18n.tr(roleKey(role)));
        name.getStyleClass().add("settings-theme-detail");
        name.setWrapText(true);
        name.setMaxWidth(88);
        VBox box = new VBox(6, dot, name);
        box.setAlignment(Pos.TOP_CENTER);
        return box;
    }

    /** One labelled slider row: the label, the track that takes the width, the live value. */
    private HBox sliderRow(String labelKey, M3Slider slider) {
        Label name = new Label(I18n.tr(labelKey));
        name.getStyleClass().add("card-subtitle");
        name.setMinWidth(104);
        slider.setMaxWidth(Double.MAX_VALUE);
        HBox.setHgrow(slider, Priority.ALWAYS);
        Label value = new Label(String.valueOf(Math.round(slider.getValue())));
        value.getStyleClass().add("settings-theme-detail");
        value.setMinWidth(40);
        value.setAlignment(Pos.CENTER_RIGHT);
        slider.valueProperty().addListener((obs, old, now) ->
                value.setText(String.valueOf(Math.round(now.doubleValue()))));
        HBox row = new HBox(12, name, slider, value);
        row.setAlignment(Pos.CENTER_LEFT);
        return row;
    }

    private static String roleKey(ColorRole role) {
        return switch (role) {
            case PRIMARY -> "settings.palette.role.primary";
            case ON_PRIMARY -> "settings.palette.role.onPrimary";
            case PRIMARY_CONTAINER -> "settings.palette.role.container";
            case SURFACE -> "settings.palette.role.surface";
            default -> "settings.palette.role.variant";
        };
    }
}
