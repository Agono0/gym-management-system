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
import javafx.geometry.Bounds;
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
 * Enter picks the highlighted row (the first one when nothing is highlighted) and Escape closes the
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
                    ? String.valueOf(customer.getId()).contains(digits) || phone.contains(digits)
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
        // Inline, because a stylesheet rule on the label would otherwise win over the setters.
        label.setStyle("-fx-text-alignment: left; -fx-alignment: center-left;");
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
        Point2D origin = host.sceneToLocal(field.localToScene(0, field.getBoundsInLocal().getHeight()));
        if (origin == null) {
            return;
        }
        placing = true;
        try {
            panel.applyCss();
            double width = field.getWidth() > 0 ? field.getWidth() : panel.prefWidth(-1);
            panel.resizeRelocate(origin.getX(), origin.getY() + GAP, width, panel.prefHeight(width));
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

    /** Picks the highlighted row, or the first one when nothing is highlighted. */
    private boolean pickHighlighted() {
        int index = highlighted >= 0 ? highlighted : 0;
        if (index >= shown.size()) {
            return false;
        }
        pick(shown.get(index));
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
                    update(field.getText());
                },
                error -> {
                    // The page's own lookup still resolves a typed query: a directory that will not
                    // load costs the typeahead, not the lookup.
                    requested = false;
                });
    }

    /**
     * Capture proof: where the name line of the first Latin row and of the first Arabic row begins,
     * as the leftmost column that carries ink in the still itself.
     *
     * @param pixels the still's pixels, row-major
     * @param width the still's width
     * @param height the still's height
     * @param offX the scene x the still's first column holds
     * @param offY the scene y the still's first row holds
     * @return the two columns as "l&lt;latin&gt;xa&lt;arabic&gt;", -1 where a row was not found
     */
    public String measureNameColumnsForCapture(int[] pixels, int width, int height,
                                               double offX, double offY) {
        int latin = -1;
        int arabic = -1;
        for (int i = 0; i < rows.size() && (latin < 0 || arabic < 0); i++) {
            if (!(rows.get(i) instanceof VBox row) || row.getChildren().isEmpty()
                    || !(row.getChildren().get(0) instanceof Label name)) {
                continue;
            }
            boolean rightToLeft = isArabic(shown.get(i).getFullName());
            if ((rightToLeft && arabic >= 0) || (!rightToLeft && latin >= 0)) {
                continue;
            }
            int column = leftmostInk(pixels, width, height,
                    row.localToScene(row.getBoundsInLocal()),
                    name.localToScene(name.getBoundsInLocal()), offX, offY);
            if (rightToLeft) {
                arabic = column;
            } else {
                latin = column;
            }
        }
        return "l" + latin + "xa" + arabic;
    }

    /** The leftmost column of a row band that carries ink, measured against the band's own ground. */
    private static int leftmostInk(int[] pixels, int width, int height, Bounds rowBounds,
                                   Bounds lineBounds, double offX, double offY) {
        if (rowBounds == null || lineBounds == null) {
            return -1;
        }
        int x0 = Math.max(0, (int) Math.floor(rowBounds.getMinX() - offX));
        int x1 = Math.min(width, (int) Math.ceil(rowBounds.getMaxX() - offX));
        int y0 = Math.max(0, (int) Math.floor(lineBounds.getMinY() - offY) + 2);
        int y1 = Math.min(height, (int) Math.ceil(lineBounds.getMaxY() - offY) - 2);
        if (x1 <= x0 || y1 <= y0) {
            return -1;
        }
        java.util.Map<Integer, Integer> counts = new java.util.HashMap<>();
        for (int y = y0; y < y1; y++) {
            for (int x = x0; x < x1; x++) {
                counts.merge(pixels[y * width + x] & 0xFFFFFF, 1, Integer::sum);
            }
        }
        int ground = counts.entrySet().stream()
                .max(java.util.Map.Entry.comparingByValue())
                .map(java.util.Map.Entry::getKey).orElse(0);
        for (int x = x0; x < x1; x++) {
            for (int y = y0; y < y1; y++) {
                if (colourDistance(pixels[y * width + x] & 0xFFFFFF, ground) > 60) {
                    return x;
                }
            }
        }
        return -1;
    }

    /** How far apart two packed RGB colours are, summed over the three channels. */
    private static int colourDistance(int a, int b) {
        return Math.abs(((a >> 16) & 0xFF) - ((b >> 16) & 0xFF))
                + Math.abs(((a >> 8) & 0xFF) - ((b >> 8) & 0xFF))
                + Math.abs((a & 0xFF) - (b & 0xFF));
    }

    /** True when the text holds a character from the Arabic block. */
    private static boolean isArabic(String text) {
        if (text == null) {
            return false;
        }
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            if (c >= 0x0600 && c <= 0x06FF) {
                return true;
            }
        }
        return false;
    }

}
