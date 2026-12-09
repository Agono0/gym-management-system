package io.m3fx.controls.search;

import io.m3fx.controls.icon.M3Icon;
import io.m3fx.controls.overlay.OverlayHost;
import io.m3fx.core.token.MotionTokens;
import javafx.animation.PauseTransition;
import javafx.beans.property.ObjectProperty;
import javafx.beans.property.SimpleObjectProperty;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.ListView;
import javafx.scene.control.TextField;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;
import javafx.stage.Popup;

@SuppressWarnings("this-escape")
public class M3SearchBar extends VBox {

    private final TextField input = new TextField();
    private final HBox bar = new HBox(8);
    private final ObservableList<String> masterSuggestions = FXCollections.observableArrayList();
    private final ObservableList<String> displayedSuggestions = FXCollections.observableArrayList();
    private final Popup suggestionsPopup = new Popup();
    private final ListView<String> suggestionsView = new ListView<>(displayedSuggestions);
    private final VBox suggestionsPanel = new VBox();
    private final ObjectProperty<OverlayHost> overlay =
            new SimpleObjectProperty<>(this, "overlay");
    private final javafx.animation.AnimationTimer popupTracker =
            new javafx.animation.AnimationTimer() {
                @Override
                public void handle(long now) {
                    applyPopupAnchor();
                }
            };
    private final PauseTransition focusLostHide =
            new PauseTransition(javafx.util.Duration.millis(MotionTokens.DURATION_SHORT_2));

    public M3SearchBar() {
        this("Search");
    }

    public M3SearchBar(String prompt) {
        getStyleClass().add("m3-search-bar");
        bar.getStyleClass().add("m3-search-field");
        bar.setAlignment(Pos.CENTER_LEFT);
        M3Icon searchIcon = M3Icon.symbol("search");
        input.setPromptText(prompt == null ? "" : prompt);
        input.getStyleClass().add("m3-search-input");
        HBox.setHgrow(input, Priority.ALWAYS);
        bar.getChildren().addAll(searchIcon, input);
        getChildren().add(bar);
        suggestionsView.getStyleClass().add("m3-search-suggestions");
        suggestionsView.setPrefHeight(240);
        suggestionsView.setFocusTraversable(false);
        suggestionsPanel.getStyleClass().add("m3-search-panel");
        suggestionsPanel.getChildren().add(suggestionsView);
        suggestionsPopup.getContent().add(suggestionsPanel);
        suggestionsPopup.setAutoHide(true);
        focusLostHide.setOnFinished(e -> {
            boolean popupHasFocus =
                    suggestionsPopup.isShowing()
                            && suggestionsPopup.getScene() != null
                            && suggestionsPopup.getScene().getWindow() != null
                            && suggestionsPopup.getScene().getWindow().isFocused();
            if (!popupHasFocus) {
                hideSuggestions();
            }
        });
        input.textProperty().addListener((obs, oldV, newV) -> showSuggestions(newV));
        input.addEventFilter(javafx.scene.input.KeyEvent.KEY_PRESSED, event -> {
            if (event.getCode() == javafx.scene.input.KeyCode.ESCAPE) {
                hideSuggestions();
            }
        });
        input.focusedProperty().addListener((obs, oldV, focused) -> {
            if (focused) {
                focusLostHide.stop();
                showSuggestions(input.getText());
            } else {
                focusLostHide.playFromStart();
            }
        });
        masterSuggestions.addListener((javafx.collections.ListChangeListener<String>) c -> {
            if (input.isFocused()) {
                showSuggestions(input.getText());
            } else {
                displayedSuggestions.setAll(masterSuggestions);
            }
        });
        suggestionsView.setOnMouseClicked(e -> {
            String selected = suggestionsView.getSelectionModel().getSelectedItem();
            if (selected != null) {
                input.setText(selected);
                hideSuggestions();
            }
        });
        setFocusTraversable(false);
    }

    public ObjectProperty<OverlayHost> overlayProperty() {
        return overlay;
    }

    public OverlayHost getOverlay() {
        return overlay.get();
    }

    public void setOverlay(OverlayHost overlay) {
        this.overlay.set(overlay);
    }

    public javafx.beans.property.StringProperty queryProperty() {
        return input.textProperty();
    }

    public String getQuery() {
        return input.getText();
    }

    public void setQuery(String query) {
        input.setText(query);
    }

    public ObservableList<String> getSuggestions() {
        return masterSuggestions;
    }

    private final ObjectProperty<Node> trailing = new SimpleObjectProperty<>(this, "trailing");

    public ObjectProperty<Node> trailingProperty() {
        return trailing;
    }

    public Node getTrailing() {
        return trailing.get();
    }

    public void setTrailing(Node trailing) {
        this.trailing.set(trailing);
        bar.getChildren().removeIf(n -> "m3-search-trailing".equals(n.getId()));
        if (trailing != null) {
            trailing.setId("m3-search-trailing");
            bar.getChildren().add(trailing);
        }
    }

    private void showSuggestions(String query) {
        if (masterSuggestions.isEmpty() || !input.isFocused()) {
            hideSuggestions();
            return;
        }
        if (query == null || query.isBlank()) {
            hideSuggestions();
            return;
        }
        if (query != null && !query.isEmpty()) {
            displayedSuggestions.setAll(
                    masterSuggestions.stream()
                            .filter(s -> s.toLowerCase(java.util.Locale.ROOT)
                                    .contains(query.toLowerCase(java.util.Locale.ROOT)))
                            .toList());
        } else {
            displayedSuggestions.setAll(masterSuggestions);
        }
        if (getOverlay() != null) {
            if (suggestionsPanel.getScene() == null) {
                getOverlay().showAnchored(bar, suggestionsPanel, null);
                input.requestFocus();
            }
            return;
        }
        if (getScene() == null || getScene().getWindow() == null) {
            return;
        }
        if (!suggestionsPopup.getContent().contains(suggestionsPanel)) {
            suggestionsPopup.getContent().setAll(suggestionsPanel);
        }
        javafx.geometry.Bounds bounds = bar.localToScreen(bar.getBoundsInLocal());
        if (bounds == null) {
            return;
        }
        suggestionsPanel.setMinWidth(bounds.getWidth());
        suggestionsPanel.setMaxWidth(bounds.getWidth());
        if (suggestionsPopup.isShowing()) {
            suggestionsPopup.setAnchorX(bounds.getMinX());
            suggestionsPopup.setAnchorY(bounds.getMaxY() + 4);
        } else {
            suggestionsPopup.show(input, bounds.getMinX(), bounds.getMaxY() + 4);
            watchPopupAnchor();
        }
    }

    private void watchPopupAnchor() {
        popupTracker.start();
        suggestionsPopup.setOnHidden(event -> {
            popupTracker.stop();
            suggestionsPopup.setOnHidden(null);
        });
    }

    private void applyPopupAnchor() {
        if (!suggestionsPopup.isShowing()) {
            return;
        }
        javafx.geometry.Bounds bounds = bar.localToScreen(bar.getBoundsInLocal());
        if (bounds == null) {
            return;
        }
        if (suggestionsPopup.getX() != bounds.getMinX()) {
            suggestionsPopup.setX(bounds.getMinX());
        }
        if (suggestionsPopup.getY() != bounds.getMaxY() + 4) {
            suggestionsPopup.setY(bounds.getMaxY() + 4);
        }
        if (suggestionsPanel.getMinWidth() != bounds.getWidth()) {
            suggestionsPanel.setMinWidth(bounds.getWidth());
            suggestionsPanel.setMaxWidth(bounds.getWidth());
        }
    }

    private void hideSuggestions() {
        suggestionsPopup.hide();
        if (getOverlay() != null) {
            getOverlay().hideAnchored();
        }
    }
}
