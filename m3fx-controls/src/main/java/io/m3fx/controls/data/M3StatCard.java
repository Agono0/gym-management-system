package io.m3fx.controls.data;

import io.m3fx.controls.card.CardVariant;
import io.m3fx.controls.card.M3Card;
import io.m3fx.controls.common.BidiDirection;
import io.m3fx.controls.chart.M3Sparkline;
import io.m3fx.controls.effect.M3GlowShadow;
import io.m3fx.core.theme.ColorRole;
import javafx.beans.binding.Bindings;
import javafx.beans.property.BooleanProperty;
import javafx.beans.property.SimpleBooleanProperty;
import javafx.beans.property.SimpleStringProperty;
import javafx.beans.property.StringProperty;
import javafx.geometry.Pos;
import javafx.scene.control.Label;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;

/**
 * High-impact M3 Telemetry Metric Card displaying an analytic headline, delta badge,
 * optional embedded sparkline or graphic, and glowing border hover response.
 */
// Suppressed this-escape (false positives javac 27 cannot see across the module boundary):
// (1) the JavaFX property-bean idiom new Simple*Property(this, ...) - the property
// constructor only stores the bean reference, exactly like every built-in control;
// (2) constructor calls to JavaFX final methods (getStyleClass(), setAccessibleRole())
// - final, but javac does not honor ACC_FINAL for symbols from another module. This
// class's own overridable methods are never called during construction.
@SuppressWarnings("this-escape")
public class M3StatCard extends M3Card {

    /** Sane minimum title width in px: below it the wrapped title ellipsizes. */
    static final double TITLE_MIN_WIDTH = 72;
    /** Horizontal insets around the header row in px (card 16+16 CSS + layout box 16+16). */
    static final double CONTENT_HORIZONTAL_INSETS = 64;
    /** Header-row gap between title and badge in px. */
    static final double HEADER_GAP = 8;

    static final double DELTA_PILL_H_PADDING = 16;
    static final double DELTA_ARROW_ALLOWANCE = 16;

    private final StringProperty title = new SimpleStringProperty(this, "title", "");
    private final StringProperty value = new SimpleStringProperty(this, "value", "");
    private final StringProperty deltaText = new SimpleStringProperty(this, "deltaText", "");
    private final BooleanProperty deltaPositive = new SimpleBooleanProperty(this, "deltaPositive", true);
    private final BooleanProperty glowOnHover = new SimpleBooleanProperty(this, "glowOnHover", true);
    private final BooleanProperty trendArrow = new SimpleBooleanProperty(this, "trendArrow", true);
    /**
     * When set, the value label takes the direction of the value it shows instead of the page's.
     * Screens that put a person, a clinic or a city in a card turn this on; the rest keep the
     * page direction and are unaffected because the flag defaults to false.
     */
    private final BooleanProperty autoValueDirection =
            new SimpleBooleanProperty(this, "autoValueDirection", false);

    private final Label titleLabel = new Label();
    private final Label valueLabel = new Label();
    private final HBox deltaBadge = new HBox(4);
    private final HBox deltaRow = new HBox();
    private final Label deltaArrow = new Label();
    private final Label deltaTextLabel = new Label();
    private final HBox headerRow = new HBox(8);
    private final HBox valueRow = new HBox(12);
    private final VBox layoutBox = new VBox(10);
    private M3Sparkline sparkline;

    /** Creates an empty stat card. */
    public M3StatCard() {
        this("", "", "");
    }

    /**
     * Creates a stat card with title and value.
     *
     * @param title metric title
     * @param value large formatted headline value
     */
    public M3StatCard(String title, String value) {
        this(title, value, "");
    }

    /**
     * Creates a stat card with title, value, and delta change percentage.
     *
     * @param title metric title
     * @param value large formatted headline value
     * @param delta delta change string (e.g. "+14.5%")
     */
    public M3StatCard(String title, String value, String delta) {
        super(CardVariant.ELEVATED);
        getStyleClass().add("m3-stat-card");

        titleLabel.getStyleClass().add("m3-stat-title");
        // B10: the title never slivers - it keeps at least the sane minimum width and its
        // full text stays reachable through the title tooltip ("title - delta").
        // The title keeps its full text: HBox must never shrink it below its preferred width
        // to make room for the delta badge ("EQUIPMENT HEALTH" ellipsized to "EQUIPMEN...").
        // When both cannot fit, the badge hides (see its visibleProperty below).
        titleLabel.setMinWidth(javafx.scene.layout.Region.USE_PREF_SIZE);
        titleLabel.textProperty().bind(titleProperty());

        valueLabel.getStyleClass().add("m3-stat-value");
        valueLabel.textProperty().bind(valueProperty());

        deltaBadge.getStyleClass().add("m3-stat-delta");
        // RTL fix: the trend arrow is its own node, never a character inside the delta string.
        // Concatenating "▲ " + text put a bidi-neutral glyph inside the Arabic run, so an RTL
        // scene reordered it into the number ("200▲", "0▲ مدفوعات اليوم"). Two nodes let JavaFX
        // mirror the pair as layout, so the arrow stays on the logical start in both
        // orientations, and the delta text keeps its own direction.
        deltaArrow.getStyleClass().addAll("m3-stat-delta-label", "m3-stat-delta-arrow");
        deltaArrow.textProperty().bind(Bindings.createStringBinding(
                () -> isDeltaPositive() ? "\u25B2" : "\u25BC",
                deltaPositiveProperty()));
        deltaArrow.visibleProperty().bind(trendArrowProperty());
        deltaArrow.managedProperty().bind(trendArrowProperty());
        deltaTextLabel.getStyleClass().addAll("m3-stat-delta-label", "m3-stat-delta-text");
        deltaTextLabel.textProperty().bind(deltaTextProperty());
        deltaBadge.getChildren().setAll(deltaArrow, deltaTextLabel);
        deltaBadge.setAlignment(Pos.CENTER_LEFT);
        // Spoken form replaces the ▲/▼ glyphs with words so screen readers announce the trend.
        deltaBadge.accessibleTextProperty().bind(Bindings.createStringBinding(
                () -> (isTrendArrow() ? (isDeltaPositive() ? "up " : "down ") : "")
                        + getDeltaText(),
                deltaTextProperty(), deltaPositiveProperty(), trendArrowProperty()));
        updateDeltaBadgeStyle(isDeltaPositive());
        deltaPositiveProperty().addListener((obs, o, pos) -> updateDeltaBadgeStyle(pos));

        deltaBadge.managedProperty().bind(deltaBadge.visibleProperty());
        deltaBadge.visibleProperty().bind(Bindings.createBooleanBinding(
                () -> {
                    String deltaText = deltaTextProperty().get();
                    return deltaText != null && !deltaText.isEmpty();
                },
                deltaTextProperty()));
        // The pill is laid out by the card instead of being measured against it. Every earlier
        // version bound the label's width to the card's own width minus an allowance, pinned the
        // label to that width as its minimum, and pinned the pill to its preferred size. When the
        // allowance came out smaller than the text, the label was laid out narrower than the text
        // it held, and a label narrower than its text with an ellipsis overrun reports the loss at
        // both ends - which is exactly what the cards showed.
        //
        // Nothing is measured now: the caption wraps at the width the row gives it, the pill takes
        // that width instead of insisting on its preferred one, and the card grows to the height
        // the wrapped text needs.
        deltaTextLabel.setWrapText(true);
        deltaTextLabel.setMinWidth(0);
        deltaTextLabel.setMaxWidth(Double.MAX_VALUE);
        deltaTextLabel.setTextOverrun(javafx.scene.control.OverrunStyle.CLIP);
        // A horizontal box asks a child for its one-line height, so a wrapped label would be given
        // room for one line and silently clip the rest. The label states the height it needs at the
        // width it actually got, and the pill and card follow it.
        deltaTextLabel.minHeightProperty().bind(javafx.beans.binding.Bindings.createDoubleBinding(
                () -> deltaTextLabel.prefHeight(deltaTextLabel.getWidth()),
                deltaTextLabel.widthProperty(), deltaTextLabel.textProperty()));
        deltaBadge.setMinWidth(0);
        // The badge keeps its content width (the chip shape) and is only squeezed when the card is
        // narrower than the text, where the label wraps instead of clipping. The row that holds it
        // fills the card, so the squeeze is available width, never a width this class computes.
        deltaBadge.setMaxWidth(javafx.scene.layout.Region.USE_PREF_SIZE);
        deltaBadge.setFillHeight(true);
        deltaTextProperty().addListener((obs, o, text) ->
                io.m3fx.controls.common.M3Tooltip.install(deltaBadge, text));
        io.m3fx.controls.common.M3Tooltip.install(deltaBadge, getDeltaText());

        headerRow.setAlignment(Pos.CENTER_LEFT);
        headerRow.getChildren().add(titleLabel);
        updateTitleTooltip();
        titleProperty().addListener((obs, o, text) -> updateTitleTooltip());
        deltaTextProperty().addListener((obs, o, text) -> updateTitleTooltip());

        valueRow.setAlignment(Pos.CENTER_LEFT);
        valueRow.getChildren().add(valueLabel);

        layoutBox.setAlignment(Pos.TOP_LEFT);
        deltaRow.setAlignment(Pos.CENTER_LEFT);
        deltaRow.getChildren().setAll(deltaBadge);
        deltaRow.managedProperty().bind(deltaBadge.visibleProperty());
        deltaRow.visibleProperty().bind(deltaBadge.visibleProperty());
        layoutBox.getChildren().addAll(headerRow, valueRow, deltaRow);
        layoutBox.setPadding(new javafx.geometry.Insets(14, 16, 14, 16));
        setContent(layoutBox);

        // Set B: the headline value shrinks to fit the card instead of ending in an ellipsis; below
        // MIN_VALUE_FONT it still clips, but the full value stays in a tooltip.
        valueLabel.setMinWidth(javafx.scene.layout.Region.USE_PREF_SIZE);
        valueProperty().addListener((obs, o, v) -> fitValue());
        valueProperty().addListener((obs, o, v) -> applyAutoValueDirection(v));
        autoValueDirection.addListener((obs, o, on) -> applyAutoValueDirection(getValue()));
        widthProperty().addListener((obs, o, w) -> fitValue());
        valueLabel.fontProperty().addListener((obs, o, f) -> {
            if (f != null && lastFamily != null && !lastFamily.equals(f.getFamily())) {
                fitValue();
            }
        });
        valueLabel.skinProperty().addListener((obs, o, sk) -> fitValue());

        setTitle(title);
        setValue(value);
        setDeltaText(delta);

        hoverProperty().addListener((obs, o, hover) -> {
            if (isGlowOnHover()) {
                if (hover) {
                    M3GlowShadow.apply(this, ColorRole.PRIMARY, 16.0, 0.3);
                } else {
                    M3GlowShadow.stopPulse(this);
                }
            }
        });

        setPrefWidth(240);
    }

    /** Base headline value size in px, matches {@code .m3-stat-value} in m3fx.css. */
    static final double VALUE_FONT = 26;
    /** Smallest headline value size in px the fit may shrink to. */
    static final double MIN_VALUE_FONT = 14;
    private String lastFamily;
    private String lastFitFragment = "";
    private javafx.scene.control.Tooltip valueTooltip;

    /** Shrinks the headline value font until the text fits the card width (never below the minimum). */
    private void fitValue() {
        String text = getValue();
        double width = getWidth();
        if (text == null || text.isEmpty() || width <= 0) {
            return;
        }
        javafx.scene.text.Font base = valueLabel.getFont();
        lastFamily = base.getFamily();
        double avail = width - CONTENT_HORIZONTAL_INSETS
                - (sparkline != null ? 90 + valueRow.getSpacing() : 0);
        double size = VALUE_FONT;
        while (size > MIN_VALUE_FONT) {
            javafx.scene.text.Text probe = new javafx.scene.text.Text(text);
            probe.setFont(javafx.scene.text.Font.font(lastFamily, javafx.scene.text.FontWeight.BOLD, size));
            if (probe.getLayoutBounds().getWidth() <= avail) {
                break;
            }
            size -= 1;
        }
        // Only the font-size declaration this fit added is replaced; any other inline style the
        // caller set on the label is kept.
        String current = valueLabel.getStyle() == null ? "" : valueLabel.getStyle();
        if (!lastFitFragment.isEmpty()) {
            current = current.replace(lastFitFragment, "");
        }
        lastFitFragment = size >= VALUE_FONT ? "" : "-fx-font-size: " + size + "px;";
        String next = current + lastFitFragment;
        if (!next.equals(valueLabel.getStyle())) {
            valueLabel.setStyle(next.isEmpty() ? null : next);
        }
        // The tooltip object is created once and reused; only its text and attachment change.
        if (size < VALUE_FONT) {
            if (valueTooltip == null) {
                valueTooltip = io.m3fx.controls.common.M3Tooltip.plain(text);
            } else if (!text.equals(valueTooltip.getText())) {
                valueTooltip.setText(text);
            }
            if (valueLabel.getTooltip() != valueTooltip) {
                valueLabel.setTooltip(valueTooltip);
            }
        } else if (valueTooltip != null && valueLabel.getTooltip() == valueTooltip) {
            valueLabel.setTooltip(null);
        }
    }

    private javafx.scene.text.Font deltaFont() {
        javafx.scene.text.Font font = deltaTextLabel.getFont();
        return font != null ? font : javafx.scene.text.Font.getDefault();
    }



    private void updateDeltaBadgeStyle(boolean positive) {
        deltaBadge.getStyleClass().removeAll("positive", "negative");
        deltaBadge.getStyleClass().add(positive ? "positive" : "negative");
    }

    /**
     * Keeps the title tooltip current: "title — delta". It is the always-available channel for
     * the full delta text when the badge hides on narrow cards (B10).
     */
    private void updateTitleTooltip() {
        String text = getTitle();
        // Null-safe: callers (e.g. CustomerProfileController's placeholder cards) may pass a
        // null delta — treat it like an empty one instead of NPE-ing the FX thread.
        String delta = getDeltaText();
        if (delta != null && !delta.isEmpty()) {
            text += " — " + delta;
        }
        if (!text.isEmpty()) {
            io.m3fx.controls.common.M3Tooltip.install(titleLabel, text);
        }
    }

    /**
     * Attaches (or replaces) a mini sparkline next to the headline value.
     *
     * @param values sparkline data values
     */
    public void setSparkline(double... values) {
        if (sparkline != null) {
            valueRow.getChildren().remove(sparkline);
        }
        sparkline = M3Sparkline.of(values);
        sparkline.setPrefSize(90, 28);
        HBox.setHgrow(sparkline, Priority.ALWAYS);
        valueRow.getChildren().add(sparkline);
    }

    /** The metric title in the card header. */
    public StringProperty titleProperty() {
        return title;
    }

    public String getTitle() {
        return title.get();
    }

    public void setTitle(String title) {
        this.title.set(title);
    }

    /** The large headline value. */
    public StringProperty valueProperty() {
        return value;
    }

    public String getValue() {
        return value.get();
    }

    /** Whether the value label follows the direction of the value it shows. Default: false. */
    public boolean isAutoValueDirection() {
        return autoValueDirection.get();
    }

    /** Turns the value's own direction on or off for this card. */
    public void setAutoValueDirection(boolean auto) {
        autoValueDirection.set(auto);
    }

    /** The auto-direction flag, so a builder can bind it. */
    public BooleanProperty autoValueDirectionProperty() {
        return autoValueDirection;
    }

    /** Points the value label at the value's own direction when the flag is on. */
    private void applyAutoValueDirection(String value) {
        if (!isAutoValueDirection()) {
            return;
        }
        javafx.geometry.NodeOrientation wanted = BidiDirection.of(value);
        if (wanted != null && valueLabel.getNodeOrientation() != wanted) {
            valueLabel.setNodeOrientation(wanted);
        }
    }

    public void setValue(String value) {
        this.value.set(value);
    }

    /** The delta text shown in the trend badge (e.g. {@code "+14.5%"}). */
    public StringProperty deltaTextProperty() {
        return deltaText;
    }

    public String getDeltaText() {
        return deltaText.get();
    }

    public void setDeltaText(String delta) {
        this.deltaText.set(delta);
    }

    /** Whether the delta is an improvement (positive styling with a ▲ trend arrow). */
    public BooleanProperty deltaPositiveProperty() {
        return deltaPositive;
    }

    public boolean isDeltaPositive() {
        return deltaPositive.get();
    }

    public void setDeltaPositive(boolean positive) {
        this.deltaPositive.set(positive);
    }

    public BooleanProperty trendArrowProperty() {
        return trendArrow;
    }

    public boolean isTrendArrow() {
        return trendArrow.get();
    }

    public void setTrendArrow(boolean show) {
        trendArrow.set(show);
    }

    /** Whether the card glows with a primary halo while hovered. */
    public BooleanProperty glowOnHoverProperty() {
        return glowOnHover;
    }

    public boolean isGlowOnHover() {
        return glowOnHover.get();
    }

    public void setGlowOnHover(boolean glow) {
        this.glowOnHover.set(glow);
    }
}

