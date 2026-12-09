package com.gym.ui;

import com.gym.dao.CustomerDao;
import com.gym.exception.DatabaseException;
import com.gym.exception.ValidationException;
import com.gym.model.Customer;
import io.m3fx.controls.icon.M3Icon;
import io.m3fx.controls.list.M3ListItem;
import io.m3fx.controls.overlay.M3Overlay;
import io.m3fx.controls.textfield.M3TextField;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.function.Consumer;
import java.util.function.Function;
import javafx.scene.Node;
import javafx.scene.layout.Pane;
import javafx.scene.layout.VBox;

/**
 * The typeahead the app puts on a customer lookup field.
 *
 * <p>As the user types, the field filters the customer directory by name, by member id or by phone
 * number, and the matches open as a list anchored under the field, in the same panel and row
 * styling the app's search field uses. A query of digits filters the id and the phone at once, so a
 * half-typed number and a half-typed id both narrow; anything else filters the name.
 *
 * <p>Picking a row fills the field with the text {@code fillText} produces and hands the customer to
 * {@code onPick}. The page keeps its own lookup and its own actions: this only saves the user from
 * typing a whole id, phone number or name.
 *
 * <p>The list is the library's anchored panel rather than a popup, so it is part of the scene (and
 * therefore appears in a capture). The name and the id sit in separate nodes, so an Arabic name
 * cannot reorder the id.
 *
 * <p>Must be installed and used on the JavaFX Application Thread.
 */
public final class CustomerTypeahead {

    /** How many matches the list shows before it stops. */
    private static final int LIMIT = 5;

    private final M3TextField field;
    private final M3Overlay overlay;
    private final Function<Customer, String> fillText;
    private final Consumer<Customer> onPick;
    private final List<Customer> directory = new ArrayList<>();
    private VBox panel;
    /** True once the directory has been asked for, so it is loaded once per page. */
    private boolean requested;
    /** Suppresses the rebuild while a picked row fills the field. */
    private boolean filling;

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
     * @param overlay the page's overlay, which hosts the anchored list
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
        return typeahead;
    }

    /** Closes the list, for a page that runs its own lookup from the field. */
    public void hide() {
        if (panel != null && panel.getScene() != null) {
            overlay.getLayer().hideAnchored();
        }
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
     * Capture seam: types the prefix, then picks the first row the way a click on it does, so a
     * still can show the field filled from a suggestion and the page carrying on from the pick.
     * Not part of the page's behaviour.
     *
     * @param query the partial text to put in the field first
     * @return true when there was a suggestion to pick
     */
    public boolean pickFirstSuggestionForCapture(String query) {
        showSuggestionsForCapture(query);
        List<Customer> found = matches(query == null ? "" : query.trim());
        if (found.isEmpty()) {
            return false;
        }
        pick(found.get(0));
        return true;
    }

    /** Capture probe: what the typeahead holds, for a still that has to prove the list opens. */
    public String probeForCapture() {
        String query = field.getText() == null ? "" : field.getText().trim();
        String panelState = panel == null ? "none" : (panel.getScene() == null ? "detached" : "shown");
        String bounds = "-";
        if (panel != null && panel.getScene() != null) {
            javafx.geometry.Bounds b = panel.localToScene(panel.getBoundsInLocal());
            bounds = Math.round(b.getMinY()) + "x" + Math.round(b.getHeight());
        }
        System.out.println("SHOW-PROBE " + showLog + " panel=" + panelState
                + " panelParent=" + parentName(panel) + " matches=" + matches(query).size()
                + " fieldWindow=" + (field.getScene() != null && field.getScene().getWindow() != null));
        return "mk" + (hostMarked ? 1 : 0) + "-" + showLog
                + "-m" + matches(query).size() + "-b" + bounds + "-pan" + sceneFlag(panel);
    }

    /** Rebuilds the suggestion list for the text in the field, and shows or hides it. */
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
            panel = new VBox();
            panel.getStyleClass().add("m3-search-panel");
        }
        List<Node> rows = new ArrayList<>();
        for (Customer customer : matches) {
            rows.add(row(customer));
        }
        panel.getChildren().setAll(rows);
        show();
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

    /** One suggestion row: the member's name over their id and phone. */
    private Node row(Customer customer) {
        String phone = customer.getPhone() == null ? "" : customer.getPhone();
        String supporting = String.format("M-%04d", customer.getId())
                + (phone.isBlank() ? "" : "   " + phone);
        M3ListItem item = new M3ListItem(customer.getFullName(), supporting, M3ListItem.TWO_LINES);
        item.setLeading(M3Icon.symbol("person"));
        item.setOnMouseClicked(e -> pick(customer));
        return item;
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

    /** Capture probe: what the last show saw, step by step. */
    private final StringBuilder showLog = new StringBuilder("noshow");
    /** Capture probe: true once the hosting method was entered at all. */
    private boolean hostMarked;

    /** Anchors the list under the field, or leaves the open one to refresh its rows. */
    private void show() {
        if (panel == null || panel.getScene() != null) {
            showLog.setLength(0);
            showLog.append("skipped-").append(panel == null ? "nopanel" : "panelonscene");
            return;
        }
        if (field.getScene() == null || field.getScene().getWindow() == null) {
            showLog.setLength(0);
            showLog.append("early-s").append(sceneFlag(field)).append("-w")
                    .append(field.getScene() != null && field.getScene().getWindow() != null ? "1" : "0");
            return; // nothing to anchor a panel to (headless preview)
        }
        showLog.setLength(0);
        showLog.append("r").append(nodeName(field.getScene().getRoot()));
        hostOverlayInScene();
        overlay.getLayer().showAnchored(field, panel, null);
        showLog.append("-par").append(parentName(panel))
                .append("-pars").append(panel.getParent() != null && panel.getParent().getScene() != null ? "1" : "0")
                .append("-pan").append(sceneFlag(panel));
        // The anchored panel takes the focus; typing has to keep working while it is open.
        field.getInput().requestFocus();
    }

    /**
     * Puts the page's overlay on the scene before the list goes into it.
     *
     * <p>The pages hand their overlay over from a scene listener, and an overlay added to a root
     * while that root is still being attached to its scene stays off the scene. Everything drawn
     * inside it is then invisible: the list is built, the matches are found, the panel is anchored,
     * and the field on screen never shows a suggestion. Re-homing the overlay on the scene root
     * first means the list appears whether the page is the window's own root or a screen inside
     * the shell.
     */
    private void hostOverlayInScene() {
        hostMarked = true;
        System.out.println("HOST-MARK enter overlayScene=" + sceneFlag(overlay)
                + " overlayParent=" + parentName(overlay)
                + " root=" + nodeName(field.getScene() == null ? null : field.getScene().getRoot()));
        showLog.append("-ov").append(sceneFlag(overlay));
        if (overlay.getScene() != null) {
            System.out.println("HOST-MARK kept: the overlay is already on the scene");
            return;
        }
        Pane host = hostPane();
        System.out.println("HOST-MARK host=" + (host == null ? "none" : host.getClass().getName()));
        if (host == null) {
            return;
        }
        if (overlay.getParent() instanceof Pane current) {
            current.getChildren().remove(overlay);
        }
        host.getChildren().add(overlay);
        showLog.append("-oa").append(sceneFlag(overlay));
        System.out.println("HOST-MARK added overlayScene=" + sceneFlag(overlay)
                + " overlayParent=" + parentName(overlay));
    }

    /** Capture probe: a node's class and identity, so two runs can be told apart. */
    private static String nodeName(Node node) {
        return node == null ? "none"
                : node.getClass().getSimpleName() + Integer.toHexString(System.identityHashCode(node));
    }

    /** Capture probe: whether a node is on a scene. */
    private static String sceneFlag(Node node) {
        return node != null && node.getScene() != null ? "1" : "0";
    }

    /** Capture probe: the class of a node's parent, or none. */
    private static String parentName(Node node) {
        return node == null || node.getParent() == null ? "none"
                : node.getParent().getClass().getSimpleName();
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
