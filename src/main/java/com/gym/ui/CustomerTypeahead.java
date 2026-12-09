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

public final class CustomerTypeahead {

    private static final int LIMIT = 6;

    private boolean openDirectoryOnLoad;

    private static final double GAP = 4;

    private static final String HIGHLIGHTED = "typeahead-row-highlighted";

    private final M3TextField field;
    private final Function<Customer, String> fillText;
    private final Consumer<Customer> onPick;
    private final List<Customer> directory = new ArrayList<>();
    private final List<Customer> shown = new ArrayList<>();
    private final List<Node> rows = new ArrayList<>();
    private VBox panel;
    private Pane host;
    private Window window;
    private int highlighted = -1;
    private boolean requested;
    private boolean filling;
    private boolean watching;
    private boolean placing;
    private final InvalidationListener placement = obs -> place();

    private CustomerTypeahead(M3TextField field, Function<Customer, String> fillText,
                              Consumer<Customer> onPick) {
        this.field = field;
        this.fillText = fillText;
        this.onPick = onPick;
    }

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

    public void hide() {
        if (panel != null) {
            panel.setVisible(false);
        }
        watchPlacement(false);
        highlight(-1);
    }

    public void openList() {
        update(field.getText());
    }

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

    private List<Customer> directoryHead() {
        List<Customer> all = new ArrayList<>(directory);
        all.sort(Comparator.comparingInt(Customer::getId));
        return all.size() > LIMIT ? new ArrayList<>(all.subList(0, LIMIT)) : all;
    }

    public void showSuggestionsForCapture(String query) {
        try {
            Data.ensureReady();
            directory.clear();
            directory.addAll(new CustomerDao().findAll());
            requested = true;
        } catch (DatabaseException | ValidationException | RuntimeException ex) {
        }
        field.setText(query == null ? "" : query);
        update(field.getText());
    }

    public void moveHighlightForCapture(int steps) {
        for (int i = 0; i < steps; i++) {
            move(1);
        }
    }

    public boolean pickFirstSuggestionForCapture(String query) {
        showSuggestionsForCapture(query);
        if (shown.isEmpty()) {
            return false;
        }
        pick(shown.get(0));
        return true;
    }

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

    private VBox buildPanel() {
        VBox list = new VBox();
        list.getStyleClass().add("typeahead-list");
        list.setAlignment(Pos.TOP_LEFT);
        list.setManaged(false);
        return list;
    }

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

    private static Label line(String text, String styleClass) {
        Label label = new Label(text == null ? "" : text);
        label.getStyleClass().add(styleClass);
        label.setAlignment(Pos.CENTER_LEFT);
        label.setTextAlignment(TextAlignment.LEFT);
        label.setNodeOrientation(NodeOrientation.LEFT_TO_RIGHT);
        label.setMaxWidth(Region.USE_PREF_SIZE);
        return label;
    }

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

    private void show() {
        if (panel == null) {
            return;
        }
        Scene scene = field.getScene();
        if (scene == null || scene.getWindow() == null) {
            return;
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
        field.getInput().requestFocus();
    }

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
            panel.layout();
        } finally {
            placing = false;
        }
    }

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

    private boolean pickHighlighted() {
        if (highlighted < 0 || highlighted >= shown.size()) {
            return false;
        }
        pick(shown.get(highlighted));
        return true;
    }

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
                    requested = false;
                });
    }

}
