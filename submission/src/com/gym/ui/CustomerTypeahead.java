package com.gym.ui;

import com.gym.dao.CustomerDao;
import com.gym.exception.DatabaseException;
import com.gym.exception.ValidationException;
import com.gym.model.Customer;
import io.m3fx.controls.textfield.M3TextField;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.function.Consumer;
import java.util.function.Function;
import javafx.beans.InvalidationListener;
import javafx.geometry.NodeOrientation;
import javafx.geometry.Point2D;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.Label;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.layout.Pane;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import javafx.scene.text.TextAlignment;
import javafx.stage.Window;

/**
 * The typeahead the app puts on a customer lookup field.
 *
 * <p>As the user types, the field filters the customer directory by name, by member id or by phone
 * number, and the matches open as a list under the field. A query of digits filters the id and the
 * phone at once, so a half-typed number and a half-typed id both narrow; anything else filters the
 * name.
 *
 * <p>Picking a row fills the field with the text {@code fillText} produces and hands the customer to
 * {@code onPick}. The page keeps its own lookup and its own actions: this only saves the user from
 * typing a whole id, phone number or name. The arrow keys move a highlight down and up the list,
 * Enter picks the highlighted row, and runs the page's lookup when nothing is highlighted, so an
 * ambiguous query is never resolved by accident. Escape closes the
 * list without picking.
 *
 * <p>The list is the typeahead's own box of rows. It is a child of the pane the field itself is in,
 * placed under the field by hand in that pane's coordinates, so it is on the same scene as the field
 * and cannot end up somewhere nothing draws. Each row is the member's name, their id and their phone
 * on a line each, so a name and an id cannot reorder each other in an Arabic name.
 *
 * <p>Must be installed and used on the JavaFX Application Thread.
 */
public final class CustomerTypeahead {

    /** How many matches the list shows before it stops; the field narrows the rest. */
    private static final int LIMIT = 6;

    /** Set by {@link #openDirectory()} when the directory is still loading. */
    private boolean openDirectoryOnLoad;

    /** The room the list keeps between the field and its first row. */
    private static final double GAP = 4;

    /** The style a row carries while the arrow keys are on it. */
    private static final String HIGHLIGHTED = "typeahead-row-highlighted";

    private final M3TextField field;
    private final Function<Customer, String> fillText;
    private final Consumer<Customer> onPick;
    private final List<Customer> directory = new ArrayList<>();
    /** The matches on screen, in the order the rows show them. */
    private final List<Customer> shown = new ArrayList<>();
    /** The row nodes, in the same order as {@link #shown}. */
    private final List<Node> rows = new ArrayList<>();
    /** The list itself, built on first use and then reused. */
    private VBox panel;
    /** The pane the list is a child of while it is open. */
    private Pane host;
    /** The window whose size the open list follows. */
    private Window window;
    /** The row the arrow keys are on, or -1 for none. */
    private int highlighted = -1;
    /** True once the directory has been asked for, so it is loaded once per page. */
    private boolean requested;
    /** Suppresses the rebuild while a picked row fills the field. */
    private boolean filling;
    /** True while the list is following the field's position. */
    private boolean watching;
    /** Guards the placement against re-entering itself through its own layout change. */
    private boolean placing;
    /** Keeps the open list under the field while the page lays out, scrolls or resizes. */
    private final InvalidationListener placement = obs -> place();

    private CustomerTypeahead(M3TextField field, Function<Customer, String> fillText,
                              Consumer<Customer> onPick) {
        this.field = field;
        this.fillText = fillText;
        this.onPick = onPick;
    }

    /**
     * Installs the typeahead on a lookup field.
     *
     * @param field the field to watch
     * @param fillText the text a picked row puts in the field (the page's own lookup format)
     * @param onPick what picking a row does after the field is filled, may be {@code null}
     * @return the installed typeahead, so the page can close the list from its own actions
     */
    public static CustomerTypeahead install(M3TextField field,
                                            Function<Customer, String> fillText,
                                            Consumer<Customer> onPick) {
        CustomerTypeahead typeahead = new CustomerTypeahead(field, fillText, onPick);
        field.getInput().textProperty().addListener((obs, oldText, newText) -> {
            if (!typeahead.filling) {
                typeahead.update(newText);
            }
        });
        field.getInput().addEventFilter(KeyEvent.KEY_PRESSED, typeahead::onKeyPressed);
        return typeahead;
    }

    /** Closes the list, for a page that runs its own lookup from the field. */
    public void hide() {
        if (panel != null) {
            panel.setVisible(false);
        }
        watchPlacement(false);
        highlight(-1);
    }

    /**
     * Opens the list for whatever the field already holds, so a button elsewhere on the page can
     * offer the search the field performs without owning a second copy of it.
     */
    public void openList() {
        update(field.getText());
    }

    /**
     * Opens the list on the whole directory, for a page whose empty state offers a lookup before
     * anything has been typed. An empty query has nothing to filter by, so the first
     * {@link #LIMIT} members stand in for it; a field that already holds text filters as usual.
     */
    public void openDirectory() {
        String query = field.getText() == null ? "" : field.getText().trim();
        if (!query.isEmpty()) {
            update(query);
            return;
        }
        if (directory.isEmpty()) {
            openDirectoryOnLoad = true;
            loadOnce();
            return;
        }
        render(directoryHead());
    }

    /** The first {@link #LIMIT} members of the directory, by id: what an empty query offers. */
    private List<Customer> directoryHead() {
        List<Customer> all = new ArrayList<>(directory);
        all.sort(Comparator.comparingInt(Customer::getId));
        return all.size() > LIMIT ? new ArrayList<>(all.subList(0, LIMIT)) : all;
    }

    /**
     * Capture seam: fills the field the way typing does, with the directory already loaded, so a
     * still can show the suggestion list. Not part of the page's behaviour.
     *
     * @param query the partial text to put in the field
     */
    public void showSuggestionsForCapture(String query) {
        try {
            Data.ensureReady();
            directory.clear();
            directory.addAll(new CustomerDao().findAll());
            requested = true;
        } catch (DatabaseException | ValidationException | RuntimeException ex) {
            // A capture still fills the field; without a directory there is simply no list.
        }
        field.setText(query == null ? "" : query);
        // Build from the text directly: a field that already holds it fires no change event, and a
        // capture must not depend on one.
        update(field.getText());
    }

    /**
     * Capture seam: moves the highlight down the open list the way the arrow keys do, so a still
     * can show the keyboard path. Not part of the page's behaviour.
     *
     * @param steps how many rows down to move the highlight
     */
    public void moveHighlightForCapture(int steps) {
        for (int i = 0; i < steps; i++) {
            move(1);
        }
    }

    /**
     * Capture seam: types the prefix, then picks the first row the way a click on it does, so a
     * still can show the field filled from a suggestion and the page carrying on from the pick.
     * Not part of the page's behaviour.
     *
     * @param query the partial text to put in the field first
     * @return true when there was a suggestion to pick
     */
    public boolean pickFirstSuggestionForCapture(String query) {
        showSuggestionsForCapture(query);
        if (shown.isEmpty()) {
            return false;
        }
        pick(shown.get(0));
        return true;
    }

    /** Rebuilds the list for the text in the field, and shows or hides it. */
    private void update(String rawQuery) {
        String query = rawQuery == null ? "" : rawQuery.trim();
        if (query.isEmpty()) {
            hide();
            return;
        }
        loadOnce();
        List<Customer> matches = matches(query);
        if (matches.isEmpty()) {
            hide();
            return;
        }
        render(matches);
    }

    /** Draws the rows for the members the field currently offers. */
    private void render(List<Customer> matches) {
        if (panel == null) {
            panel = buildPanel();
        }
        shown.clear();
        shown.addAll(matches);
        rows.clear();
        List<Node> built = new ArrayList<>();
        for (int i = 0; i < shown.size(); i++) {
            Node row = row(shown.get(i));
            rows.add(row);
            built.add(row);
        }
        panel.getChildren().setAll(built);
        highlighted = -1;
        show();
    }

    /** The list's own box: a column of rows on the app's floating surface. */
    private VBox buildPanel() {
        VBox list = new VBox();
        list.getStyleClass().add("typeahead-list");
        list.setAlignment(Pos.TOP_LEFT);
        // The list is placed by hand, so the pane it lives in must not lay it out or move it.
        list.setManaged(false);
        return list;
    }

    /** The customer directory filtered by the query, at most {@link #LIMIT} rows. */
    private List<Customer> matches(String query) {
        String lowered = query.toLowerCase(Locale.ROOT);
        String digits = lowered.replaceAll("[^0-9]", "");
        boolean idOrPhone = !digits.isEmpty() && lowered.matches("(?i)m?-?[0-9][0-9-]*");
        List<Customer> found = new ArrayList<>();
        for (Customer customer : directory) {
            String name = customer.getFullName() == null ? "" : customer.getFullName();
            String phone = customer.getPhone() == null ? "" : customer.getPhone();
            boolean hit = idOrPhone
                    ? com.gym.ui.MemberLookup.idMatches(customer, digits, lowered)
                            || phone.contains(digits)
                    : name.toLowerCase(Locale.ROOT).contains(lowered);
            if (hit) {
                found.add(customer);
            }
        }
        found.sort(Comparator.comparingInt(Customer::getId));
        if (found.size() > LIMIT) {
            return new ArrayList<>(found.subList(0, LIMIT));
        }
        return found;
    }

    /** One suggestion row: the member's name, then their id, then their phone. */
    private Node row(Customer customer) {
        VBox row = new VBox(
                line(customer.getFullName(), "body-medium"),
                line(String.format("M-%04d", customer.getId()), "label-small"),
                line(customer.getPhone(), "label-small"));
        row.getStyleClass().add("typeahead-row");
        row.setAlignment(Pos.TOP_LEFT);
        row.setNodeOrientation(NodeOrientation.LEFT_TO_RIGHT);
        row.setOnMouseClicked(e -> pick(customer));
        return row;
    }

    /**
     * One line of a row, pinned to the row's left edge.
     *
     * <p>The page is laid out left to right, so every line of every row has to begin at the same
     * left edge. A label that fills the row and carries a right-to-left name lays its text out from
     * the row's right edge, which is why an Arabic name used to sit away from a Latin one. The line
     * therefore asks for left alignment and a left-to-right orientation, and takes only the width
     * its own text needs, so the text block starts where a Latin one starts. The name itself is
     * untouched: it still reads right to left inside its own block.
     */
    private static Label line(String text, String styleClass) {
        Label label = new Label(text == null ? "" : text);
        label.getStyleClass().add(styleClass);
        label.setAlignment(Pos.CENTER_LEFT);
        label.setTextAlignment(TextAlignment.LEFT);
        label.setNodeOrientation(NodeOrientation.LEFT_TO_RIGHT);
        label.setMaxWidth(Region.USE_PREF_SIZE);
        return label;
    }

    /** Fills the field from the picked row and lets the page continue from there. */
    private void pick(Customer customer) {
        hide();
        filling = true;
        try {
            field.setText(fillText == null ? "" : fillText.apply(customer));
        } finally {
            filling = false;
        }
        if (onPick != null) {
            onPick.accept(customer);
        }
    }

    /** Puts the list in the pane the field is in, under the field, and keeps it there. */
    private void show() {
        if (panel == null) {
            return;
        }
        Scene scene = field.getScene();
        if (scene == null || scene.getWindow() == null) {
            return; // nothing to place a list against (headless preview)
        }
        Pane container = hostPane();
        if (container == null) {
            return;
        }
        if (host != container || panel.getParent() != container) {
            watchPlacement(false);
            if (panel.getParent() instanceof Pane previous) {
                previous.getChildren().remove(panel);
            }
            host = container;
            if (!container.getChildren().contains(panel)) {
                container.getChildren().add(panel);
            }
        }
        panel.setVisible(true);
        watchPlacement(true);
        place();
        // Typing has to keep working while the list is open.
        field.getInput().requestFocus();
    }

    /**
     * The pane the list lives in: the page's own root, which is the last thing the window draws, so
     * the list is not buried under the rows that follow the field. Falls back to the field's nearest
     * pane on the scene for a scene whose root is not a pane.
     */
    private Pane hostPane() {
        Scene scene = field.getScene();
        if (scene != null && scene.getRoot() instanceof Pane root) {
            return root;
        }
        for (Node node = field.getParent(); node != null; node = node.getParent()) {
            if (node instanceof Pane pane && pane.getScene() != null) {
                return pane;
            }
        }
        return null;
    }

    /**
     * Puts the list under the field: the field's bottom-left in scene coordinates, read back in the
     * container's own coordinates, and the field's width.
     */
    private void place() {
        if (placing || panel == null || host == null || panel.getParent() != host) {
            return;
        }
        if (field.getScene() == null || host.getScene() == null) {
            return;
        }
        Point2D bottom = field.localToScene(0, field.getBoundsInLocal().getHeight());
        Point2D top = field.localToScene(0, 0);
        if (bottom == null || top == null) {
            return;
        }
        placing = true;
        try {
            panel.applyCss();
            double width = field.getWidth() > 0 ? field.getWidth() : panel.prefWidth(-1);
            double height = panel.prefHeight(width);
            double sceneHeight = field.getScene() == null ? 0 : field.getScene().getHeight();
            double y = bottom.getY() + GAP;
            // Under the field when the list fits there, above it when only the room above fits, and
            // cut to the window when neither does: the list is never drawn off the window.
            if (sceneHeight > 0 && y + height > sceneHeight) {
                double above = top.getY() - GAP - height;
                if (above >= 0) {
                    y = above;
                } else {
                    height = Math.max(0, Math.min(height, sceneHeight - y));
                }
            }
            Point2D at = host.sceneToLocal(bottom.getX(), y);
            if (at == null) {
                return;
            }
            panel.resizeRelocate(at.getX(), at.getY(), width, height);
            // An unmanaged child is not laid out by its parent, so lay the rows out here.
            panel.layout();
        } finally {
            placing = false;
        }
    }

    /** Follows the field while the list is open, and stops when it closes. */
    private void watchPlacement(boolean on) {
        if (on == watching) {
            return;
        }
        watching = on;
        if (on) {
            field.layoutBoundsProperty().addListener(placement);
            field.localToSceneTransformProperty().addListener(placement);
            if (host != null) {
                host.layoutBoundsProperty().addListener(placement);
            }
            Scene scene = field.getScene();
            window = scene == null ? null : scene.getWindow();
            if (window != null) {
                window.widthProperty().addListener(placement);
                window.heightProperty().addListener(placement);
            }
        } else {
            field.layoutBoundsProperty().removeListener(placement);
            field.localToSceneTransformProperty().removeListener(placement);
            if (host != null) {
                host.layoutBoundsProperty().removeListener(placement);
            }
            if (window != null) {
                window.widthProperty().removeListener(placement);
                window.heightProperty().removeListener(placement);
                window = null;
            }
        }
    }

    /** The field's key handling while the list is open. */
    private void onKeyPressed(KeyEvent event) {
        if (panel == null || !panel.isVisible()) {
            return;
        }
        KeyCode code = event.getCode();
        if (code == KeyCode.DOWN) {
            move(1);
            event.consume();
        } else if (code == KeyCode.UP) {
            move(-1);
            event.consume();
        } else if (code == KeyCode.ENTER) {
            if (pickHighlighted()) {
                event.consume();
            }
        } else if (code == KeyCode.ESCAPE) {
            hide();
            event.consume();
        }
    }

    /** Moves the highlight one row, stopping at both ends of the list. */
    private void move(int step) {
        if (rows.isEmpty()) {
            return;
        }
        int next = highlighted + step;
        if (next < 0) {
            next = 0;
        }
        if (next >= rows.size()) {
            next = rows.size() - 1;
        }
        highlight(next);
    }

    /** Marks one row as the highlighted one, and no other. */
    private void highlight(int index) {
        for (int i = 0; i < rows.size(); i++) {
            Node row = rows.get(i);
            if (i == index) {
                if (!row.getStyleClass().contains(HIGHLIGHTED)) {
                    row.getStyleClass().add(HIGHLIGHTED);
                }
            } else {
                row.getStyleClass().remove(HIGHLIGHTED);
            }
        }
        highlighted = index;
    }

    /**
     * Picks the highlighted row. Enter with nothing highlighted is not a pick: with two members
     * sharing a name it would charge whichever row happened to be first, and the page's own
     * lookup answers an ambiguous query by keeping the list open instead.
     */
    private boolean pickHighlighted() {
        if (highlighted < 0 || highlighted >= shown.size()) {
            return false;
        }
        pick(shown.get(highlighted));
        return true;
    }

    /** Loads the customer directory once, so the typeahead can filter it on every keystroke. */
    private void loadOnce() {
        if (requested) {
            return;
        }
        requested = true;
        Data.submit(
                () -> {
                    Data.ensureReady();
                    return new CustomerDao().findAll();
                },
                loaded -> {
                    directory.clear();
                    directory.addAll(loaded);
                    String query = field.getText() == null ? "" : field.getText().trim();
                    if (openDirectoryOnLoad && query.isEmpty()) {
                        openDirectoryOnLoad = false;
                        render(directoryHead());
                        return;
                    }
                    openDirectoryOnLoad = false;
                    update(field.getText());
                },
                error -> {
                    // The page's own lookup still resolves a typed query: a directory that will not
                    // load costs the typeahead, not the lookup.
                    requested = false;
                });
    }

}
