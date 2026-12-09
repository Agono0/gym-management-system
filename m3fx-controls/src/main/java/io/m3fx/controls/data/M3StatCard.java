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

@SuppressWarnings("this-escape")
public class M3StatCard extends M3Card {

    static final double TITLE_MIN_WIDTH = 72;
    static final double CONTENT_HORIZONTAL_INSETS = 64;
    static final double HEADER_GAP = 8;

    private final StringProperty title = new SimpleStringProperty(this, "title", "");
    private final StringProperty value = new SimpleStringProperty(this, "value", "");
    private final StringProperty deltaText = new SimpleStringProperty(this, "deltaText", "");
    private final BooleanProperty deltaPositive = new SimpleBooleanProperty(this, "deltaPositive", true);
    private final BooleanProperty glowOnHover = new SimpleBooleanProperty(this, "glowOnHover", true);
    private final BooleanProperty autoValueDirection =
            new SimpleBooleanProperty(this, "autoValueDirection", false);

    private final Label titleLabel = new Label();
    private final Label valueLabel = new Label();
    private final HBox deltaBadge = new HBox(4);
    private final Label deltaArrow = new Label();
    private final Label deltaTextLabel = new Label();
    private final HBox headerRow = new HBox(8);
    private final HBox valueRow = new HBox(12);
    private final VBox layoutBox = new VBox(10);
    private M3Sparkline sparkline;

    public M3StatCard() {
        this("", "", "");
    }

    public M3StatCard(String title, String value) {
        this(title, value, "");
    }

    public M3StatCard(String title, String value, String delta) {
        super(CardVariant.ELEVATED);
        getStyleClass().add("m3-stat-card");

        titleLabel.getStyleClass().add("m3-stat-title");
        titleLabel.setMinWidth(javafx.scene.layout.Region.USE_PREF_SIZE);
        titleLabel.textProperty().bind(titleProperty());

        valueLabel.getStyleClass().add("m3-stat-value");
        valueLabel.textProperty().bind(valueProperty());

        deltaBadge.getStyleClass().add("m3-stat-delta");
        deltaArrow.getStyleClass().addAll("m3-stat-delta-label", "m3-stat-delta-arrow");
        deltaArrow.textProperty().bind(Bindings.createStringBinding(
                () -> isDeltaPositive() ? "\u25B2" : "\u25BC",
                deltaPositiveProperty()));
        deltaTextLabel.getStyleClass().addAll("m3-stat-delta-label", "m3-stat-delta-text");
        deltaTextLabel.textProperty().bind(deltaTextProperty());
        deltaBadge.getChildren().setAll(deltaArrow, deltaTextLabel);
        deltaBadge.setAlignment(Pos.CENTER_LEFT);
        deltaBadge.accessibleTextProperty().bind(Bindings.createStringBinding(
                () -> (isDeltaPositive() ? "up " : "down ") + getDeltaText(),
                deltaTextProperty(), deltaPositiveProperty()));
        updateDeltaBadgeStyle(isDeltaPositive());
        deltaPositiveProperty().addListener((obs, o, pos) -> updateDeltaBadgeStyle(pos));

        deltaBadge.managedProperty().bind(deltaBadge.visibleProperty());
        deltaBadge.setMinWidth(javafx.scene.layout.Region.USE_PREF_SIZE);
        deltaBadge.visibleProperty().bind(Bindings.createBooleanBinding(
                () -> {
                    String deltaText = deltaTextProperty().get();
                    return deltaText != null && !deltaText.isEmpty() && deltaBadge.prefWidth(-1)
                            <= Math.max(0, getWidth() - CONTENT_HORIZONTAL_INSETS
                                - titleLabel.prefWidth(-1) - HEADER_GAP);
                },
                deltaTextProperty(), deltaArrow.textProperty(), deltaTextLabel.textProperty(),
                widthProperty(),
                titleLabel.textProperty(), titleLabel.fontProperty(),
                deltaBadge.paddingProperty(), deltaTextLabel.fontProperty(),
                deltaTextLabel.skinProperty(), deltaArrow.fontProperty(),
                deltaArrow.skinProperty()));
        deltaTextProperty().addListener((obs, o, text) ->
                io.m3fx.controls.common.M3Tooltip.install(deltaBadge, text));
        io.m3fx.controls.common.M3Tooltip.install(deltaBadge, getDeltaText());

        headerRow.setAlignment(Pos.CENTER_LEFT);
        HBox.setHgrow(titleLabel, Priority.ALWAYS);
        headerRow.getChildren().addAll(titleLabel, deltaBadge);
        updateTitleTooltip();
        titleProperty().addListener((obs, o, text) -> updateTitleTooltip());
        deltaTextProperty().addListener((obs, o, text) -> updateTitleTooltip());

        valueRow.setAlignment(Pos.CENTER_LEFT);
        valueRow.getChildren().add(valueLabel);

        layoutBox.getChildren().addAll(headerRow, valueRow);
        layoutBox.setPadding(new javafx.geometry.Insets(14, 16, 14, 16));
        setContent(layoutBox);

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

    static final double VALUE_FONT = 26;
    static final double MIN_VALUE_FONT = 14;
    private String lastFamily;
    private String lastFitFragment = "";
    private javafx.scene.control.Tooltip valueTooltip;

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
        String current = valueLabel.getStyle() == null ? "" : valueLabel.getStyle();
        if (!lastFitFragment.isEmpty()) {
            current = current.replace(lastFitFragment, "");
        }
        lastFitFragment = size >= VALUE_FONT ? "" : "-fx-font-size: " + size + "px;";
        String next = current + lastFitFragment;
        if (!next.equals(valueLabel.getStyle())) {
            valueLabel.setStyle(next.isEmpty() ? null : next);
        }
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

    private void updateDeltaBadgeStyle(boolean positive) {
        deltaBadge.getStyleClass().removeAll("positive", "negative");
        deltaBadge.getStyleClass().add(positive ? "positive" : "negative");
    }

    private void updateTitleTooltip() {
        String text = getTitle();
        String delta = getDeltaText();
        if (delta != null && !delta.isEmpty()) {
            text += " — " + delta;
        }
        if (!text.isEmpty()) {
            io.m3fx.controls.common.M3Tooltip.install(titleLabel, text);
        }
    }

    public void setSparkline(double... values) {
        if (sparkline != null) {
            valueRow.getChildren().remove(sparkline);
        }
        sparkline = M3Sparkline.of(values);
        sparkline.setPrefSize(90, 28);
        HBox.setHgrow(sparkline, Priority.ALWAYS);
        valueRow.getChildren().add(sparkline);
    }

    public StringProperty titleProperty() {
        return title;
    }

    public String getTitle() {
        return title.get();
    }

    public void setTitle(String title) {
        this.title.set(title);
    }

    public StringProperty valueProperty() {
        return value;
    }

    public String getValue() {
        return value.get();
    }

    public boolean isAutoValueDirection() {
        return autoValueDirection.get();
    }

    public void setAutoValueDirection(boolean auto) {
        autoValueDirection.set(auto);
    }

    public BooleanProperty autoValueDirectionProperty() {
        return autoValueDirection;
    }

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

    public StringProperty deltaTextProperty() {
        return deltaText;
    }

    public String getDeltaText() {
        return deltaText.get();
    }

    public void setDeltaText(String delta) {
        this.deltaText.set(delta);
    }

    public BooleanProperty deltaPositiveProperty() {
        return deltaPositive;
    }

    public boolean isDeltaPositive() {
        return deltaPositive.get();
    }

    public void setDeltaPositive(boolean positive) {
        this.deltaPositive.set(positive);
    }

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

