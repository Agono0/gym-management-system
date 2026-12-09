package com.gym.ui;

import com.gym.dao.CustomerDao;
import com.gym.exception.DatabaseException;
import com.gym.exception.ValidationException;
import com.gym.model.Customer;
import io.m3fx.controls.overlay.M3Overlay;
import io.m3fx.controls.textfield.M3TextField;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.function.Consumer;
import java.util.function.Function;
import javafx.beans.InvalidationListener;
import javafx.geometry.Bounds;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Label;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.layout.Pane;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;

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
 * <p>The list is the typeahead's own box of rows, added to the page overlay it is given and placed
 * under the field, so it is part of the scene and appears in a capture. Each row is the member's
 * name, their id and their phone on a line each, so a name and an id cannot reorder each other in
 * an Arabic name.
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
    private final M3Overlay overlay;
    private final Function<Customer, String> fillText;
    private final Consumer<Customer> onPick;
    private final List<Customer> directory = new ArrayList<>();
    /** The matches on screen, in the order the rows show them. */
    private final List<Customer> shown = new ArrayList<>();
    /** The row nodes, in the same order as {@link #shown}. */
    private final List<Node> rows = new ArrayList<>();
    /** The list itself, built on first use and then reused. */
    private VBox panel;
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
    /** Keeps the open list under the field while the page lays out or scrolls. */
    private final InvalidationListener placement = obs -> place();

    private CustomerTypeahead(M3TextField field, M3Overlay overlay,
                              Function<Customer, String> fillText, Consumer<Customer> onPick) {
        this.field = field;
        this.overlay = overlay;
        this.fillText = fillText;
        this.onPick = onPick;
    }

    /**
     * Installs the typeahead on a lookup field.
     *
     * @param field the field to watch
     * @param overlay the page's overlay, which carries the list over the page
     * @param fillText the text a picked row puts in the field (the page's own lookup format)
     * @param onPick what picking a row does after the field is filled, may be {@code null}
     * @return the installed typeahead, so the page can close the list from its own actions
     */
    public static CustomerTypeahead install(M3TextField field, M3Overlay overlay,
                                            Function<Customer, String> fillText,
                                            Consumer<Customer> onPick) {
        CustomerTypeahead typeahead = new CustomerTypeahead(field, overlay, fillText, onPick);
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

    /** Capture probe: the list's parent chain, every node's scene, and what the list holds. */
    public String probeForCapture() {
        StringBuilder chain = new StringBuilder();
        int nodes = 0;
        boolean all = true;
        for (Node node = panel; node != null; node = node.getParent()) {
            nodes++;
            boolean onScene = node.getScene() != null;
            all = all && onScene;
            chain.append(node.getClass().getSimpleName())
                    .append(onScene ? "[scene]" : "[off]").append(" > ");
        }
        boolean visible = panel != null && panel.isVisible();
        System.out.println("LIST-PROBE chain=" + chain + "rows=" + shown.size()
                + " visible=" + visible + " highlighted=" + highlighted);
        String bounds = "-";
        if (panel != null && panel.getScene() != null) {
            Bounds b = panel.localToScene(panel.getBoundsInLocal());
            bounds = Math.round(b.getMinY()) + "x" + Math.round(b.getHeight());
        }
        return "n" + nodes + "all" + (all ? 1 : 0) + "-rows" + shown.size()
                + "-vis" + (visible ? 1 : 0) + "-hl" + highlighted + "-b" + bounds;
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
        // The list keeps its own size and place inside the overlay instead of filling it.
        list.setMaxSize(Region.USE_PREF_SIZE, Region.USE_PREF_SIZE);
        StackPane.setAlignment(list, Pos.TOP_LEFT);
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
        String phone = customer.getPhone() == null ? "" : customer.getPhone();
        Label name = new Label(customer.getFullName() == null ? "" : customer.getFullName());
        name.getStyleClass().add("body-medium");
        Label id = new Label(String.format("M-%04d", customer.getId()));
        id.getStyleClass().add("label-small");
        Label contact = new Label(phone);
        contact.getStyleClass().add("label-small");
        VBox row = new VBox(name, id, contact);
        row.getStyleClass().add("typeahead-row");
        row.setOnMouseClicked(e -> pick(customer));
        return row;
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

    /** Puts the list on the page under the field. */
    private void show() {
        if (panel == null) {
            return;
        }
        if (field.getScene() == null || field.getScene().getWindow() == null) {
            return; // nothing to anchor a list to (headless preview)
        }
        hostOverlayInScene();
        if (panel.getParent() != overlay) {
            overlay.getChildren().add(panel);
        }
        panel.setVisible(true);
        watchPlacement(true);
        place();
        // Typing has to keep working while the list is open.
        field.getInput().requestFocus();
    }

    /**
     * Puts the page's overlay on the scene before the list goes into it.
     *
     * <p>A page hands its overlay over from a scene listener, and the overlay can end up off the
     * scene: the list is then built, the matches are found, and the field on screen never shows a
     * suggestion, because everything inside the overlay is invisible. Hosting the overlay on the
     * scene root here means the list appears whether the page is the window's own root or a screen
     * inside the shell.
     */
    private void hostOverlayInScene() {
        if (overlay.getScene() != null) {
            return;
        }
        Pane host = hostPane();
        if (host == null) {
            return;
        }
        if (overlay.getParent() instanceof Pane current) {
            current.getChildren().remove(overlay);
        }
        host.getChildren().add(overlay);
    }

    /** The pane that should carry the overlay: the scene root, else the field's nearest pane. */
    private Pane hostPane() {
        if (field.getScene() != null && field.getScene().getRoot() instanceof Pane root) {
            return root;
        }
        for (Node node = field.getParent(); node != null; node = node.getParent()) {
            if (node instanceof Pane pane && pane.getScene() != null) {
                return pane;
            }
        }
        return null;
    }

    /** Keeps the list's width and place on the field, in the overlay's own coordinates. */
    private void place() {
        if (placing || panel == null || panel.getParent() == null) {
            return;
        }
        if (field.getScene() == null || panel.getScene() == null) {
            return;
        }
        Bounds inOverlay = overlay.sceneToLocal(field.localToScene(field.getBoundsInLocal()));
        if (inOverlay == null) {
            return;
        }
        placing = true;
        try {
            panel.setPrefWidth(inOverlay.getWidth());
            panel.setTranslateX(inOverlay.getMinX());
            panel.setTranslateY(inOverlay.getMaxY() + GAP);
        } finally {
            placing = false;
        }
    }

    /** Follows the field's position while the list is open, and stops when it closes. */
    private void watchPlacement(boolean on) {
        if (on == watching) {
            return;
        }
        watching = on;
        if (on) {
            field.localToSceneTransformProperty().addListener(placement);
            field.layoutBoundsProperty().addListener(placement);
            overlay.layoutBoundsProperty().addListener(placement);
        } else {
            field.localToSceneTransformProperty().removeListener(placement);
            field.layoutBoundsProperty().removeListener(placement);
            overlay.layoutBoundsProperty().removeListener(placement);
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
}
