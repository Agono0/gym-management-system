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

/**
 * Global Spotlight Command Palette (Ctrl+K / Cmd+K) for high-speed operator actions,
 * fuzzy keyword filtering, categorized navigation, and keyboard arrow execution.
 */
// Suppressed this-escape (false positives javac 27 cannot see across the module boundary):
// (1) the JavaFX property-bean idiom new Simple*Property(this, ...) - the property
// constructor only stores the bean reference, exactly like every built-in control;
// (2) constructor calls to JavaFX final methods (getStyleClass(), setAccessibleRole())
// - final, but javac does not honor ACC_FINAL for symbols from another module. This
// class's own overridable methods are never called during construction.
@SuppressWarnings("this-escape")
public class M3CommandPalette extends StackPane {

    /** Action command descriptor. */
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
    /** The results fade band: one full row tall, so a partly visible row dissolves before the edge. */
    private static final double RESULTS_FADE_HEIGHT = 56;
    private final TextField searchField = new TextField();
    private final VBox resultsContainer = new VBox(2);
    private final ScrollPane scrollPane = new ScrollPane(resultsContainer);

    private int selectedIndex = 0;
    /** The rows currently on screen, so selection can move without rebuilding them. */
    private final List<HBox> renderedRows = new ArrayList<>();
    /** Each rendered row's run hint, painted with the selection. */
    private final List<Label> renderedHints = new ArrayList<>();
    private final BooleanProperty open = new SimpleBooleanProperty(this, "open", false);
    private Node previousFocus;

    /** Creates a command palette overlay. */
    public M3CommandPalette() {
        getStyleClass().add("m3-command-palette-overlay");
        setAlignment(Pos.CENTER);
        setVisible(false);
        setManaged(false);

        // Scrim background: two stacked 32% scrim token layers (~54%), styled via the
        // .m3-command-palette-scrim rule in m3fx.css (token lookups, no inline style).
        scrim.getStyleClass().add("m3-command-palette-scrim");
        scrim.addEventHandler(MouseEvent.MOUSE_CLICKED, e -> close());

        // Card Container
        card.getStyleClass().add("m3-command-palette-card");
        card.setMaxWidth(580);
        card.setMaxHeight(420);

        // Header Search Field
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

        // Results Scroll Container. Styled via the .m3-command-palette-results rule: the inline
        // '-fx-background: transparent;' this replaces is the exact construct that triggered a
        // CssStyleHelper ClassCastException, so the stylesheet rule uses only -fx-background-color.
        scrollPane.setFitToWidth(true);
        scrollPane.getStyleClass().add("m3-command-palette-results");
        scrollPane.setPadding(new Insets(8));
        // A little room under the last row so it can scroll clear of the fade.
        resultsContainer.setPadding(new Insets(0, 0, 12, 0));

        // The results region ends on a fade rather than a hard cut: the card's height is fixed and
        // a row is taller than the gap it can leave, so without this the last row was sliced through
        // its title and its icon read as a dot on the card's bottom edge.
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
                // No entrance animation: the palette is an operator tool that has to appear under
                // the cursor the instant Ctrl+K lands, so it shows as it is.
            } else {
                // No exit animation either: it drops out of the layout at once, which also means a
                // re-open can never race a fade that has not finished.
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

    /** Registers a global accelerator on the scene for Ctrl+K / Cmd+K. */
    public static void attachGlobalShortcut(Scene scene, M3CommandPalette palette) {
        scene.addEventFilter(KeyEvent.KEY_PRESSED, e -> {
            if ((e.isControlDown() || e.isMetaDown()) && e.getCode() == KeyCode.K) {
                e.consume();
                palette.toggle();
            }
        });
    }

    /** Toggles visibility of the command palette. */
    public void toggle() {
        if (isOpen()) {
            close();
        } else {
            show();
        }
    }

    /** Opens the command palette. */
    public void show() {
        open.set(true);
    }

    /** Closes the command palette. */
    public void close() {
        open.set(false);
    }

    /** Adds an action to the command palette catalog. */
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

    /** Rebuilds the result rows for the current filter and paints the selection onto them. */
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

            // Category Header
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

            // Screen readers: the row is a plain mouse-driven HBox, so expose the result as
            // "title — subtitle" accessible text instead of unlabeled chrome.
            row.setAccessibleText(act.title
                    + (act.subtitle == null || act.subtitle.isBlank() ? "" : " — " + act.subtitle));

            // Hovering moves the highlight in place. It used to re-render the whole list, which
            // replaced the row under the pointer mid-gesture: the press landed on one row and the
            // release on its replacement, so the click never reached any row and the palette
            // navigated nowhere.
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

    /** Moves the highlight to a row already on screen, without touching the node tree. */
    private void selectRow(int index) {
        if (index == selectedIndex) {
            return;
        }
        selectedIndex = index;
        applySelectionStyles();
    }

    /** Paints the selected style and the run hint onto the rows that are already rendered. */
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

    /**
     * Keeps the arrow-key selection on screen: after layout, scrolls so the selected row is
     * visible (centers it when it fits, clamps at the list ends). No-op for mouse hover, where
     * the row is by definition already visible.
     */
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
                return; // nothing to scroll (not laid out yet, or everything fits)
            }
            double rowTop = selectedRow.getBoundsInParent().getMinY();
            double rowHeight = selectedRow.getBoundsInParent().getHeight();
            double offset = rowTop - (viewHeight - rowHeight) / 2.0;
            double maxOffset = contentHeight - viewHeight;
            offset = Math.max(0, Math.min(maxOffset, offset));
            scrollPane.setVvalue(offset / maxOffset);
        });
    }

    /**
     * Returns the full command catalog, unfiltered.
     *
     * <p>The palette filters this list against the search query; add or remove actions here to
     * change what {@link #registerAction(String, String, String, String, Runnable)} and callers
     * elsewhere have registered.
     *
     * @return the observable list of registered {@link CommandAction}s
     */
    public ObservableList<CommandAction> getMasterActions() {
        return masterActions;
    }

    /**
     * Returns the palette's search input, so hosts can prefill or observe the query text.
     *
     * @return the search text field
     */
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

