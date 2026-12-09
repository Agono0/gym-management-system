package io.m3fx.controls.appbar;

import java.util.Locale;
import javafx.beans.property.ObjectProperty;
import javafx.beans.property.SimpleObjectProperty;
import javafx.beans.property.SimpleStringProperty;
import javafx.beans.property.StringProperty;
import javafx.collections.ListChangeListener;
import javafx.scene.AccessibleRole;
import javafx.scene.Node;
import javafx.scene.control.Label;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;

@SuppressWarnings("this-escape")
public class M3TopAppBar extends VBox {

    static final double HEIGHT_SMALL = 64;
    static final double HEIGHT_MEDIUM = 112;
    static final double HEIGHT_LARGE = 152;

    private final ObjectProperty<TopAppBarVariant> variant =
            new SimpleObjectProperty<>(this, "variant", TopAppBarVariant.SMALL);
    private final StringProperty title = new SimpleStringProperty(this, "title", "");

    private final Label titleLabel = new Label();
    private final Label headlineLabel = new Label();
    private final HBox row = new HBox(8);
    private final HBox leadingBox = new HBox();
    private final HBox trailingBox = new HBox(8);
    private final Region leftSpacer = new Region();
    private final Region rightSpacer = new Region();

    public M3TopAppBar() {
        this("", TopAppBarVariant.SMALL);
    }

    public M3TopAppBar(String title, TopAppBarVariant variant) {
        getStyleClass().add("m3-top-app-bar");
        titleLabel.getStyleClass().add("m3-top-app-bar-title");
        titleLabel.textProperty().bind(titleProperty());
        headlineLabel.getStyleClass().add("m3-top-app-bar-headline");
        headlineLabel.textProperty().bind(titleProperty());
        headlineLabel.setWrapText(true);
        leadingBox.setAlignment(javafx.geometry.Pos.CENTER_LEFT);
        trailingBox.setAlignment(javafx.geometry.Pos.CENTER_RIGHT);
        row.getStyleClass().add("m3-top-app-bar-row");
        row.getChildren().addAll(leadingBox, leftSpacer, titleLabel, rightSpacer, trailingBox);
        setTitle(title);
        setVariant(variant);
        variantProperty().addListener((obs, oldV, newV) -> rebuild(oldV, newV));
        rebuild(null, getVariant());
        setAccessibleRole(AccessibleRole.TOOL_BAR);
        setFocusTraversable(false);
        titleProperty().addListener((obs, oldV, newV) -> refreshAccessibleText());
        leadingBox.getChildren().addListener(
                (ListChangeListener<Node>) c -> refreshAccessibleText());
        trailingBox.getChildren().addListener(
                (ListChangeListener<Node>) c -> refreshAccessibleText());
        refreshAccessibleText();
    }

    private void refreshAccessibleText() {
        String title = getTitle().strip();
        StringBuilder announcement =
                new StringBuilder(title.isEmpty() ? "Toolbar" : title + " toolbar");
        int navItems = leadingBox.getChildren().size();
        if (navItems > 0) {
            announcement.append(", ").append(navItems).append(" navigation item")
                    .append(navItems > 1 ? "s" : "");
        }
        int actions = trailingBox.getChildren().size();
        if (actions > 0) {
            announcement.append(", ").append(actions).append(" action")
                    .append(actions > 1 ? "s" : "");
        }
        setAccessibleText(announcement.toString());
    }

    public StringProperty titleProperty() {
        return title;
    }

    public String getTitle() {
        return title.get();
    }

    public void setTitle(String title) {
        this.title.set(title == null ? "" : title);
    }

    public ObjectProperty<TopAppBarVariant> variantProperty() {
        return variant;
    }

    public TopAppBarVariant getVariant() {
        return variant.get();
    }

    public void setVariant(TopAppBarVariant variant) {
        TopAppBarVariant old = this.variant.get();
        this.variant.set(variant == null ? TopAppBarVariant.SMALL : variant);
        rebuild(old, this.variant.get());
    }

    private final ObjectProperty<Node> navigationIcon =
            new SimpleObjectProperty<>(this, "navigationIcon");

    public ObjectProperty<Node> navigationIconProperty() {
        return navigationIcon;
    }

    public Node getNavigationIcon() {
        return navigationIcon.get();
    }

    public void setNavigationIcon(Node icon) {
        navigationIcon.set(icon);
        leadingBox.getChildren().clear();
        if (icon != null) {
            if (icon.getId() == null || icon.getId().isBlank()) {
                icon.setId("m3-appbar-nav");
            }
            leadingBox.getChildren().add(icon);
        }
    }

    public void setActions(Node... actions) {
        trailingBox.getChildren().clear();
        for (Node action : actions) {
            if (action != null) {
                action.setId("m3-appbar-action");
                trailingBox.getChildren().add(action);
            }
        }
    }

    private void rebuild(TopAppBarVariant oldV, TopAppBarVariant newV) {
        if (oldV != null) {
            getStyleClass().remove("m3-top-app-bar-" + oldV.name().toLowerCase(Locale.ROOT).replace('_', '-'));
        }
        if (newV != null) {
            String cls = "m3-top-app-bar-" + newV.name().toLowerCase(Locale.ROOT).replace('_', '-');
            if (!getStyleClass().contains(cls)) {
                getStyleClass().add(cls);
            }
        }
        getChildren().setAll(row);
        if (newV == TopAppBarVariant.MEDIUM || newV == TopAppBarVariant.LARGE) {
            getChildren().add(headlineLabel);
        }
        if (newV != null) {
            switch (newV) {
                case MEDIUM -> {
                    setMinHeight(HEIGHT_MEDIUM);
                    setPrefHeight(HEIGHT_MEDIUM);
                }
                case LARGE -> {
                    setMinHeight(HEIGHT_LARGE);
                    setPrefHeight(HEIGHT_LARGE);
                }
                default -> {
                    setMinHeight(HEIGHT_SMALL);
                    setPrefHeight(HEIGHT_SMALL);
                }
            }
            row.setMinHeight(HEIGHT_SMALL);
            row.setPrefHeight(HEIGHT_SMALL);
        }

        if (newV == TopAppBarVariant.CENTER_ALIGNED) {
            HBox.setHgrow(leftSpacer, Priority.ALWAYS);
            leftSpacer.setMinWidth(0);
            leftSpacer.setPrefWidth(Region.USE_COMPUTED_SIZE);
            leftSpacer.setMaxWidth(Double.MAX_VALUE);
            HBox.setHgrow(rightSpacer, Priority.ALWAYS);
            rightSpacer.setMinWidth(0);
            rightSpacer.setPrefWidth(Region.USE_COMPUTED_SIZE);
            rightSpacer.setMaxWidth(Double.MAX_VALUE);
            row.setAlignment(javafx.geometry.Pos.CENTER);
        } else {
            HBox.setHgrow(leftSpacer, Priority.NEVER);
            leftSpacer.setMinWidth(0);
            leftSpacer.setPrefWidth(0);
            leftSpacer.setMaxWidth(0);
            HBox.setHgrow(rightSpacer, Priority.ALWAYS);
            rightSpacer.setMinWidth(0);
            rightSpacer.setPrefWidth(Region.USE_COMPUTED_SIZE);
            rightSpacer.setMaxWidth(Double.MAX_VALUE);
            row.setAlignment(javafx.geometry.Pos.CENTER_LEFT);
        }
    }
}
