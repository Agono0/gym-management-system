package io.m3fx.controls.button;

import io.m3fx.controls.common.M3ControlText;
import io.m3fx.controls.icon.M3Icon;
import io.m3fx.controls.iconbutton.IconButtonVariant;
import io.m3fx.controls.iconbutton.M3IconButton;
import io.m3fx.controls.internal.SpringAnimation;
import io.m3fx.controls.menu.M3Menu;
import java.util.Locale;
import javafx.beans.property.ObjectProperty;
import javafx.beans.property.SimpleObjectProperty;
import javafx.beans.property.SimpleStringProperty;
import javafx.beans.property.StringProperty;
import javafx.event.ActionEvent;
import javafx.event.EventHandler;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Region;

@SuppressWarnings("this-escape")
public class M3SplitButton extends HBox {

    public enum SplitButtonSize {
        SMALL(36, 18, 13),
        MEDIUM(40, 20, 14),
        LARGE(48, 24, 16);

        private final double height;
        private final double iconSize;
        private final double fontSize;

        SplitButtonSize(double height, double iconSize, double fontSize) {
            this.height = height;
            this.iconSize = iconSize;
            this.fontSize = fontSize;
        }

        public double getHeight() {
            return height;
        }

        public double getIconSize() {
            return iconSize;
        }

        public double getFontSize() {
            return fontSize;
        }
    }

    private final ObjectProperty<ButtonVariant> variant =
            new SimpleObjectProperty<>(this, "variant", ButtonVariant.FILLED);
    private final ObjectProperty<SplitButtonSize> size =
            new SimpleObjectProperty<>(this, "size", SplitButtonSize.MEDIUM);
    private final StringProperty text = new SimpleStringProperty(this, "text", "");
    private final ObjectProperty<Node> leadingIcon = new SimpleObjectProperty<>(this, "leadingIcon");
    private final ObjectProperty<M3Menu> menu = new SimpleObjectProperty<>(this, "menu");
    private final ObjectProperty<EventHandler<ActionEvent>> onAction =
            new SimpleObjectProperty<>(this, "onAction");

    private final M3Button leadingButton;
    private final Region divider = new Region();
    private final M3IconButton trailingButton;
    private final M3Icon chevronIcon = M3Icon.symbol("arrow_drop_down");

    public M3SplitButton() {
        this("", ButtonVariant.FILLED, null);
    }

    public M3SplitButton(String text, ButtonVariant variant, M3Menu menu) {
        ButtonVariant safeVariant = variant == null ? ButtonVariant.FILLED : variant;
        getStyleClass().addAll("m3-split-button", "m3-split-button-" + safeVariant.name().toLowerCase(Locale.ROOT));
        setAlignment(Pos.CENTER_LEFT);
        setSpacing(0);
        setMinWidth(Region.USE_PREF_SIZE);

        this.leadingButton = new M3Button(text, safeVariant);
        this.leadingButton.getStyleClass().add("m3-split-button-leading");
        this.leadingButton.textProperty().bind(this.text);

        this.divider.getStyleClass().add("m3-split-button-divider");
        this.divider.setMouseTransparent(true);

        IconButtonVariant iconVariant = toIconButtonVariant(safeVariant);
        this.trailingButton = new M3IconButton(chevronIcon, iconVariant);
        this.trailingButton.getStyleClass().add("m3-split-button-trailing");
        this.trailingButton.setAccessibleText(
                M3ControlText.text("control.splitButton.moreOptions", "Open more options"));

        getChildren().addAll(leadingButton, divider, trailingButton);

        setText(text);
        setVariant(safeVariant);
        setMenu(menu);

        leadingIcon.addListener((obs, oldV, newV) -> leadingButton.setGraphic(newV));
        this.variant.addListener((obs, oldV, newV) -> {
            getStyleClass().remove("m3-split-button-" + oldV.name().toLowerCase(Locale.ROOT));
            getStyleClass().add("m3-split-button-" + newV.name().toLowerCase(Locale.ROOT));
            leadingButton.setVariant(newV);
            trailingButton.setVariant(toIconButtonVariant(newV));
        });

        this.size.addListener((obs, oldV, newV) -> updateSize(newV));
        updateSize(getSize());

        trailingButton.setOnAction(e -> toggleMenu());

        this.addEventHandler(ActionEvent.ACTION, event -> {
            if (event.getSource() != this && event.getSource() != leadingButton) {
                return;
            }
            EventHandler<ActionEvent> handler = onAction.get();
            if (handler != null) {
                handler.handle(event);
            }
        });
    }

    public static M3SplitButton filled(String text, M3Menu menu) {
        return new M3SplitButton(text, ButtonVariant.FILLED, menu);
    }

    public static M3SplitButton tonal(String text, M3Menu menu) {
        return new M3SplitButton(text, ButtonVariant.TONAL, menu);
    }

    public static M3SplitButton outlined(String text, M3Menu menu) {
        return new M3SplitButton(text, ButtonVariant.OUTLINED, menu);
    }

    public static M3SplitButton elevated(String text, M3Menu menu) {
        return new M3SplitButton(text, ButtonVariant.ELEVATED, menu);
    }

    private void updateSize(SplitButtonSize s) {
        double h = s.getHeight();
        setMinHeight(h);
        setPrefHeight(h);
        setMaxHeight(h);
        leadingButton.setMinHeight(h);
        leadingButton.setPrefHeight(h);
        leadingButton.setMaxHeight(h);
        trailingButton.setMinHeight(h);
        trailingButton.setPrefHeight(h);
        trailingButton.setMaxHeight(h);
        trailingButton.setMinWidth(h * 0.9);
        trailingButton.setPrefWidth(h * 0.9);
        trailingButton.setMaxWidth(h * 0.9);
    }

    private void toggleMenu() {
        M3Menu m = getMenu();
        if (m == null) {
            return;
        }
        if (m.isShowing()) {
            m.hide();
            SpringAnimation.animate(chevronIcon.rotateProperty(), 0.0, SpringAnimation.DEFAULT, null);
        } else {
            SpringAnimation.animate(chevronIcon.rotateProperty(), 180.0, SpringAnimation.BOUNCY, null);
            m.popup().setOnHidden(e ->
                SpringAnimation.animate(chevronIcon.rotateProperty(), 0.0, SpringAnimation.DEFAULT, null));
            m.showBelow(this);
        }
    }

    private static IconButtonVariant toIconButtonVariant(ButtonVariant v) {
        return switch (v) {
            case FILLED -> IconButtonVariant.FILLED;
            case TONAL -> IconButtonVariant.TONAL;
            case OUTLINED -> IconButtonVariant.OUTLINED;
            case ELEVATED -> IconButtonVariant.FILLED;
            case TEXT -> IconButtonVariant.STANDARD;
            case GLASS -> IconButtonVariant.STANDARD;
            case GLASS_PROMINENT -> IconButtonVariant.TONAL;
        };
    }

    public void setOnAction(EventHandler<ActionEvent> handler) {
        onAction.set(handler);
    }

    public EventHandler<ActionEvent> getOnAction() {
        return onAction.get();
    }

    public ObjectProperty<EventHandler<ActionEvent>> onActionProperty() {
        return onAction;
    }

    public ObjectProperty<ButtonVariant> variantProperty() {
        return variant;
    }

    public ButtonVariant getVariant() {
        return variant.get();
    }

    public void setVariant(ButtonVariant variant) {
        this.variant.set(variant == null ? ButtonVariant.FILLED : variant);
    }

    public ObjectProperty<SplitButtonSize> sizeProperty() {
        return size;
    }

    public SplitButtonSize getSize() {
        return size.get();
    }

    public void setSize(SplitButtonSize size) {
        this.size.set(size);
    }

    public StringProperty textProperty() {
        return text;
    }

    public String getText() {
        return text.get();
    }

    public void setText(String text) {
        this.text.set(text);
    }

    public ObjectProperty<Node> leadingIconProperty() {
        return leadingIcon;
    }

    public Node getLeadingIcon() {
        return leadingIcon.get();
    }

    public void setLeadingIcon(Node icon) {
        this.leadingIcon.set(icon);
    }

    public ObjectProperty<M3Menu> menuProperty() {
        return menu;
    }

    public M3Menu getMenu() {
        return menu.get();
    }

    public void setMenu(M3Menu menu) {
        this.menu.set(menu);
    }

    public M3Button getLeadingButton() {
        return leadingButton;
    }

    public M3IconButton getTrailingButton() {
        return trailingButton;
    }
}

