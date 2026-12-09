package io.m3fx.controls.command;

import io.m3fx.controls.common.M3ControlText;
import io.m3fx.controls.icon.M3Icon;
import java.util.Locale;
import javafx.beans.property.BooleanProperty;
import javafx.beans.property.SimpleBooleanProperty;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.Label;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.TextField;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.input.MouseEvent;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;

import java.util.ArrayList;
import java.util.List;

@SuppressWarnings("this-escape")
public class M3CommandPalette extends StackPane {

    public static class CommandAction {
        public final String category;
        public final String title;
        public final String subtitle;
        public final String iconName;
        public final Runnable runAction;

        public CommandAction(String category, String title, String subtitle, String iconName, Runnable runAction) {
            this.category = category;
            this.title = title;
            this.subtitle = subtitle;
            this.iconName = iconName;
            this.runAction = runAction;
        }
    }

    private final ObservableList<CommandAction> masterActions = FXCollections.observableArrayList();
    private final List<CommandAction> filteredActions = new ArrayList<>();

    private final StackPane scrim = new StackPane();
    private final VBox card = new VBox(0);
    private static final double RESULTS_FADE_HEIGHT = 56;
    private final TextField searchField = new TextField();
    private final VBox resultsContainer = new VBox(2);
    private final ScrollPane scrollPane = new ScrollPane(resultsContainer);

    private int selectedIndex = 0;
    private final List<HBox> renderedRows = new ArrayList<>();
    private final List<Label> renderedHints = new ArrayList<>();
    private final BooleanProperty open = new SimpleBooleanProperty(this, "open", false);
    private Node previousFocus;

    public M3CommandPalette() {
        getStyleClass().add("m3-command-palette-overlay");
        setAlignment(Pos.CENTER);
        setVisible(false);
        setManaged(false);

        scrim.getStyleClass().add("m3-command-palette-scrim");
        scrim.addEventHandler(MouseEvent.MOUSE_CLICKED, e -> close());

        card.getStyleClass().add("m3-command-palette-card");
        card.setMaxWidth(580);
        card.setMaxHeight(420);

        searchField.getStyleClass().add("m3-command-palette-input");
        searchField.getStyleClass().add("body-medium");
        searchField.setPromptText(M3ControlText.text(
                "control.commandPalette.searchPrompt",
                "Search commands, members, equipment"));
        HBox.setHgrow(searchField, Priority.ALWAYS);

        M3Icon searchIcon = M3Icon.symbol("search");
        Label escBadge = new Label(M3ControlText.text("control.commandPalette.close", "ESC"));
        escBadge.getStyleClass().add("m3-command-palette-badge");

        HBox searchRow = new HBox(12, searchIcon, searchField, escBadge);
        searchRow.getStyleClass().add("m3-command-palette-header");
        searchRow.setAlignment(Pos.CENTER_LEFT);
        searchRow.setPadding(new Insets(4, 16, 4, 16));

        scrollPane.setFitToWidth(true);
        scrollPane.getStyleClass().add("m3-command-palette-results");
        scrollPane.setPadding(new Insets(8));
        resultsContainer.setPadding(new Insets(0, 0, 12, 0));

        javafx.scene.layout.Region bottomFade = new javafx.scene.layout.Region();
        bottomFade.getStyleClass().add("m3-command-palette-fade");
        bottomFade.setMouseTransparent(true);
        bottomFade.setMinHeight(RESULTS_FADE_HEIGHT);
        bottomFade.setPrefHeight(RESULTS_FADE_HEIGHT);
        bottomFade.setMaxHeight(RESULTS_FADE_HEIGHT);
        StackPane resultsWrap = new StackPane(scrollPane, bottomFade);
        StackPane.setAlignment(bottomFade, Pos.BOTTOM_CENTER);
        VBox.setVgrow(resultsWrap, Priority.ALWAYS);
        card.getChildren().addAll(searchRow, resultsWrap);
        getChildren().addAll(scrim, card);

        initKeyboardControls();

        searchField.textProperty().addListener((obs, o, n) -> filterResults(n));
        open.addListener((obs, o, n) -> {
            if (n) {
                setVisible(true);
                setManaged(true);
                previousFocus = getScene() != null ? getScene().getFocusOwner() : null;
                searchField.setText("");
                filterResults("");
                searchField.requestFocus();
            } else {
                setVisible(false);
                setManaged(false);
                Node owner = previousFocus;
                previousFocus = null;
                if (owner != null && owner.getScene() != null) {
                    owner.requestFocus();
                }
            }
        });
    }

    public static void attachGlobalShortcut(Scene scene, M3CommandPalette palette) {
        scene.addEventFilter(KeyEvent.KEY_PRESSED, e -> {
            if ((e.isControlDown() || e.isMetaDown()) && e.getCode() == KeyCode.K) {
                e.consume();
                palette.toggle();
            }
        });
    }

    public void toggle() {
        if (isOpen()) {
            close();
        } else {
            show();
        }
    }

    public void show() {
        open.set(true);
    }

    public void close() {
        open.set(false);
    }

    public void registerAction(String category, String title, String subtitle, String iconName, Runnable action) {
        masterActions.add(new CommandAction(category, title, subtitle, iconName, action));
    }

    private void initKeyboardControls() {
        searchField.addEventFilter(KeyEvent.KEY_PRESSED, e -> {
            if (e.getCode() == KeyCode.ESCAPE) {
                e.consume();
                close();
            } else if (e.getCode() == KeyCode.DOWN) {
                e.consume();
                moveSelection(1);
            } else if (e.getCode() == KeyCode.UP) {
                e.consume();
                moveSelection(-1);
            } else if (e.getCode() == KeyCode.HOME) {
                e.consume();
                moveSelectionTo(0);
            } else if (e.getCode() == KeyCode.END) {
                e.consume();
                moveSelectionTo(filteredActions.size() - 1);
            } else if (e.getCode() == KeyCode.ENTER) {
                e.consume();
                executeSelected();
            }
        });
    }

    private void moveSelection(int delta) {
        moveSelectionTo(selectedIndex + delta);
    }

    private void moveSelectionTo(int index) {
        if (filteredActions.isEmpty()) {
            return;
        }
        int clamped = Math.max(0, Math.min(filteredActions.size() - 1, index));
        if (clamped != selectedIndex) {
            selectedIndex = clamped;
            applySelectionStyles();
            if (selectedIndex < renderedRows.size()) {
                ensureSelectedVisible(renderedRows.get(selectedIndex));
            }
        }
    }

    private void executeSelected() {
        if (selectedIndex >= 0 && selectedIndex < filteredActions.size()) {
            CommandAction act = filteredActions.get(selectedIndex);
            close();
            if (act.runAction != null) {
                act.runAction.run();
            }
        }
    }

    private void filterResults(String query) {
        filteredActions.clear();
        String q = (query == null) ? "" : query.trim().toLowerCase(Locale.ROOT);

        for (CommandAction a : masterActions) {
            if (q.isEmpty()
                    || a.title.toLowerCase(Locale.ROOT).contains(q)
                    || a.category.toLowerCase(Locale.ROOT).contains(q)
                    || (a.subtitle != null && a.subtitle.toLowerCase(Locale.ROOT).contains(q))) {
                filteredActions.add(a);
            }
        }
        selectedIndex = 0;
        renderResults();
        if (!renderedRows.isEmpty()) {
            ensureSelectedVisible(renderedRows.get(0));
        }
    }

    private void renderResults() {
        resultsContainer.getChildren().clear();
        renderedRows.clear();
        renderedHints.clear();

        if (filteredActions.isEmpty()) {
            Label empty = new Label(M3ControlText.text(
                    "control.commandPalette.empty", "No matching commands found"));
            empty.getStyleClass().add("m3-command-palette-empty");
            resultsContainer.getChildren().add(empty);
            return;
        }

        String currentCat = "";

        for (int i = 0; i < filteredActions.size(); i++) {
            CommandAction act = filteredActions.get(i);

            if (!act.category.equalsIgnoreCase(currentCat)) {
                currentCat = act.category;
                Label catHeader = new Label(currentCat.toUpperCase());
                catHeader.getStyleClass().add("m3-command-palette-cat-header");
                resultsContainer.getChildren().add(catHeader);
            }

            final int actionIndex = i;

            HBox row = new HBox(12);
            row.setAlignment(Pos.CENTER_LEFT);
            row.setPadding(new Insets(8, 12, 8, 12));
            row.getStyleClass().add("m3-command-palette-row");

            M3Icon icon = M3Icon.symbol(act.iconName != null ? act.iconName : "arrow_forward");

            VBox textCol = new VBox(2);
            Label title = new Label(act.title);
            title.getStyleClass().add("m3-command-palette-title");

            Label sub = new Label(act.subtitle);
            sub.getStyleClass().add("m3-command-palette-sub");

            textCol.getChildren().addAll(title, sub);
            HBox.setHgrow(textCol, Priority.ALWAYS);

            Label runHint = new Label();
            runHint.getStyleClass().add("m3-command-palette-run-hint");

            row.getChildren().addAll(icon, textCol, runHint);

            row.setAccessibleText(act.title
                    + (act.subtitle == null || act.subtitle.isBlank() ? "" : " — " + act.subtitle));

            row.addEventHandler(MouseEvent.MOUSE_ENTERED, e -> selectRow(actionIndex));

            row.addEventHandler(MouseEvent.MOUSE_CLICKED, e -> {
                selectedIndex = actionIndex;
                executeSelected();
            });

            resultsContainer.getChildren().add(row);
            renderedRows.add(row);
            renderedHints.add(runHint);
        }
        applySelectionStyles();
    }

    private void selectRow(int index) {
        if (index == selectedIndex) {
            return;
        }
        selectedIndex = index;
        applySelectionStyles();
    }

    private void applySelectionStyles() {
        for (int i = 0; i < renderedRows.size(); i++) {
            boolean isSelected = i == selectedIndex;
            HBox row = renderedRows.get(i);
            if (isSelected && !row.getStyleClass().contains("selected")) {
                row.getStyleClass().add("selected");
            } else if (!isSelected) {
                row.getStyleClass().remove("selected");
            }
            renderedHints.get(i).setText(isSelected ? "↵" : "");
        }
    }

    private void ensureSelectedVisible(HBox selectedRow) {
        if (selectedRow == null) {
            return;
        }
        javafx.application.Platform.runLater(() -> {
            if (selectedRow.getScene() == null) {
                return;
            }
            double contentHeight = resultsContainer.getHeight();
            double viewHeight = scrollPane.getViewportBounds().getHeight();
            if (contentHeight <= 0 || viewHeight <= 0 || contentHeight <= viewHeight) {
                return;
            }
            double rowTop = selectedRow.getBoundsInParent().getMinY();
            double rowHeight = selectedRow.getBoundsInParent().getHeight();
            double offset = rowTop - (viewHeight - rowHeight) / 2.0;
            double maxOffset = contentHeight - viewHeight;
            offset = Math.max(0, Math.min(maxOffset, offset));
            scrollPane.setVvalue(offset / maxOffset);
        });
    }

    public ObservableList<CommandAction> getMasterActions() {
        return masterActions;
    }

    public TextField getSearchField() {
        return searchField;
    }

    public BooleanProperty openProperty() {
        return open;
    }

    public boolean isOpen() {
        return open.get();
    }
}

