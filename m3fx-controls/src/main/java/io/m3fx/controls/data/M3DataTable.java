package io.m3fx.controls.data;

import io.m3fx.controls.common.M3ControlText;
import io.m3fx.controls.icon.M3Icon;
import io.m3fx.controls.iconbutton.IconButtonVariant;
import io.m3fx.controls.iconbutton.M3IconButton;
import io.m3fx.controls.search.M3SearchBar;
import javafx.beans.property.IntegerProperty;
import javafx.beans.property.ObjectProperty;
import javafx.beans.property.SimpleIntegerProperty;
import javafx.beans.property.SimpleObjectProperty;
import javafx.collections.FXCollections;
import javafx.collections.ListChangeListener;
import javafx.collections.ObservableList;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Label;
import javafx.scene.control.ScrollPane;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;

import java.util.Comparator;
import java.util.function.BiFunction;
import java.util.function.Consumer;
import java.util.function.Function;

@SuppressWarnings("this-escape")
public class M3DataTable<T> extends VBox {

    public static final double DEFAULT_MIN_COLUMN_WIDTH = 72.0;

    private static final double H_SCROLLBAR_HEADROOM_PX = 18;

    private static final double SCROLL_BODY_SPACING_PX = 8;

    public static class Column<T> {
        private final String header;
        private final Function<T, String> valueExtractor;
        private BiFunction<T, String, Node> cellFactory;
        private double prefWidth = 120.0;
        private double minWidth = DEFAULT_MIN_COLUMN_WIDTH;

        public Column(String header, Function<T, String> valueExtractor) {
            this.header = header;
            this.valueExtractor = valueExtractor;
        }

        public Column(String header, Function<T, String> valueExtractor, double width) {
            this(header, valueExtractor);
            this.prefWidth = width;
        }

        public Column<T> withCellFactory(BiFunction<T, String, Node> cellFactory) {
            this.cellFactory = cellFactory;
            return this;
        }

        public Column<T> withMinWidth(double minWidth) {
            this.minWidth = minWidth;
            return this;
        }

        public String getHeader() { return header; }

        public Function<T, String> getValueExtractor() { return valueExtractor; }

        public BiFunction<T, String, Node> getCellFactory() { return cellFactory; }

        public double getPrefWidth() { return prefWidth; }

        public double getMinWidth() { return minWidth; }
    }

    private final ObservableList<Column<T>> columns = FXCollections.observableArrayList();
    private final ObservableList<T> masterItems = FXCollections.observableArrayList();
    private final ObservableList<T> filteredItems = FXCollections.observableArrayList();

    private final IntegerProperty pageSize = new SimpleIntegerProperty(this, "pageSize", 8);
    private final IntegerProperty currentPage = new SimpleIntegerProperty(this, "currentPage", 0);
    private final ObjectProperty<Consumer<T>> onRowAction =
            new SimpleObjectProperty<>(this, "onRowAction");

    private int sortColumnIndex = -1;
    private boolean sortAscending = true;

    private static String searchPromptDefault = "Search table data...";
    private static String summaryFormatDefault =
            "Showing {0}-{1} of {2} items (Page {3} of {4})";

    public static void setSearchPromptDefault(String prompt) {
        searchPromptDefault = prompt == null ? "Search table data..." : prompt;
    }

    public static void setSummaryFormatDefault(String format) {
        summaryFormatDefault = format == null
                ? "Showing {0}-{1} of {2} items (Page {3} of {4})" : format;
    }

    private static String emptyDefault = "No items";
    private static String noMatchDefault = "No matching items";
    private String emptyText;

    public static void setEmptyDefaults(String empty, String noMatch) {
        emptyDefault = empty == null ? "No items" : empty;
        noMatchDefault = noMatch == null ? "No matching items" : noMatch;
    }

    public void setEmptyText(String text) {
        this.emptyText = text;
        rebuildRows();
    }

    public String getEmptyText() {
        return emptyText;
    }

    private final M3SearchBar searchBar = new M3SearchBar(searchPromptDefault);
    private final HBox headerRow = new HBox(8);
    private final VBox rowsContainer = new VBox(2);
    private final ScrollPane tableScroller = new ScrollPane();
    private final HBox paginationBar = new HBox(12);
    private final Label pageInfoLabel = new Label();
    private final M3IconButton prevBtn = new M3IconButton(M3Icon.symbol("arrow_back"), IconButtonVariant.STANDARD);
    private final M3IconButton nextBtn = new M3IconButton(M3Icon.symbol("arrow_forward"), IconButtonVariant.STANDARD);

    static final long SEARCH_DEBOUNCE_MILLIS = 200;

    private final javafx.animation.PauseTransition searchDebounce =
            new javafx.animation.PauseTransition(
                    javafx.util.Duration.millis(SEARCH_DEBOUNCE_MILLIS));
    private String pendingQuery = "";
    int rebuildCountForTesting;

    public M3DataTable() {
        getStyleClass().add("m3-data-table");
        setSpacing(8);

        headerRow.getStyleClass().add("m3-data-table-header");
        headerRow.setPadding(new Insets(10, 16, 10, 16));
        headerRow.setMinHeight(56);

        rowsContainer.getStyleClass().add("m3-data-table-rows");

        paginationBar.setAlignment(Pos.CENTER_RIGHT);
        paginationBar.setPadding(new Insets(8, 12, 8, 12));
        pageInfoLabel.getStyleClass().add("m3-data-table-page-info");
        pageInfoLabel.setWrapText(true);

        prevBtn.setOnAction(e -> prevPage());
        nextBtn.setOnAction(e -> nextPage());
        prevBtn.setAccessibleText(
                M3ControlText.text("control.dataTable.previousPage", "Previous page"));
        nextBtn.setAccessibleText(M3ControlText.text("control.dataTable.nextPage", "Next page"));

        Region spacer = new Region();
        HBox.setHgrow(spacer, Priority.ALWAYS);
        paginationBar.getChildren().addAll(pageInfoLabel, spacer, prevBtn, nextBtn);

        tableScroller.getStyleClass().add("m3-data-table-scroller");
        tableScroller.setFitToWidth(true);
        tableScroller.setHbarPolicy(ScrollPane.ScrollBarPolicy.AS_NEEDED);
        tableScroller.setVbarPolicy(ScrollPane.ScrollBarPolicy.AS_NEEDED);
        VBox scrollBody = new VBox(SCROLL_BODY_SPACING_PX, headerRow, rowsContainer);
        scrollBody.getStyleClass().add("m3-data-table-body");
        tableScroller.setContent(scrollBody);
        Runnable updateScrollerMinHeight = () -> tableScroller.setMinHeight(
                headerRow.getMinHeight() + SCROLL_BODY_SPACING_PX
                        + rowsContainer.prefHeight(-1) + H_SCROLLBAR_HEADROOM_PX);
        rowsContainer.getChildren().addListener(
                (javafx.collections.ListChangeListener<Node>) c -> updateScrollerMinHeight.run());
        updateScrollerMinHeight.run();

        getChildren().addAll(searchBar, tableScroller, paginationBar);
        VBox.setVgrow(tableScroller, Priority.ALWAYS);

        searchBar.queryProperty().addListener((obs, o, text) -> scheduleSearch(text));
        searchBar.addEventFilter(KeyEvent.KEY_PRESSED, e -> {
            if (e.getCode() == KeyCode.ENTER) {
                applySearchNow();
            }
        });
        masterItems.addListener((ListChangeListener<T>) c -> filterItems(searchBar.getQuery()));
        columns.addListener((ListChangeListener<Column<T>>) c -> {
            rebuildHeaders();
            rebuildRows();
        });
        currentPage.addListener((obs, o, n) -> rebuildRows());
        pageSize.addListener((obs, o, n) -> {
            clampCurrentPage();
            rebuildRows();
        });
        onRowAction.addListener((obs, o, n) -> rebuildRows());
    }

    public ObservableList<Column<T>> getColumns() {
        return columns;
    }

    public ObservableList<T> getItems() {
        return masterItems;
    }

    public IntegerProperty pageSizeProperty() {
        return pageSize;
    }

    public int getPageSize() {
        return pageSize.get();
    }

    public void setPageSize(int size) {
        this.pageSize.set(size);
    }

    public IntegerProperty currentPageProperty() {
        return currentPage;
    }

    public int getCurrentPage() {
        return currentPage.get();
    }

    public void setCurrentPage(int page) {
        this.currentPage.set(page);
    }

    public ObjectProperty<Consumer<T>> onRowActionProperty() {
        return onRowAction;
    }

    public Consumer<T> getOnRowAction() {
        return onRowAction.get();
    }

    public void setOnRowAction(Consumer<T> handler) {
        this.onRowAction.set(handler);
    }

    public void nextPage() {
        int size = Math.max(1, getPageSize());
        int maxPages = Math.max(1, (int) Math.ceil((double) filteredItems.size() / size));
        if (getCurrentPage() < maxPages - 1) {
            setCurrentPage(getCurrentPage() + 1);
        }
    }

    public void prevPage() {
        if (getCurrentPage() > 0) {
            setCurrentPage(getCurrentPage() - 1);
        }
    }

    private void clampCurrentPage() {
        int size = Math.max(1, getPageSize());
        int maxPages = Math.max(1, (int) Math.ceil((double) filteredItems.size() / size));
        if (getCurrentPage() > maxPages - 1) {
            setCurrentPage(maxPages - 1);
        }
    }

    M3SearchBar searchBarForTesting() {
        return searchBar;
    }

    int visibleItemCountForTesting() {
        return filteredItems.size();
    }

    private void scheduleSearch(String query) {
        pendingQuery = query;
        searchDebounce.setOnFinished(e -> filterItems(pendingQuery));
        searchDebounce.playFromStart();
    }

    private void applySearchNow() {
        searchDebounce.stop();
        filterItems(pendingQuery);
    }

    private void filterItems(String query) {
        filteredItems.clear();
        if (query == null || query.isBlank()) {
            filteredItems.addAll(masterItems);
        } else {
            String q = query.toLowerCase(java.util.Locale.ROOT).trim();
            for (T item : masterItems) {
                boolean matches = false;
                for (Column<T> col : columns) {
                    Function<T, String> extractor = col.getValueExtractor();
                    String val = extractor == null ? null : extractor.apply(item);
                    if (val != null && val.toLowerCase(java.util.Locale.ROOT).contains(q)) {
                        matches = true;
                        break;
                    }
                }
                if (matches) {
                    filteredItems.add(item);
                }
            }
        }
        applySort();
        setCurrentPage(0);
        rebuildRows();
    }

    private void applySort() {
        if (sortColumnIndex < 0 || sortColumnIndex >= columns.size()) {
            return;
        }
        Function<T, String> extractor = columns.get(sortColumnIndex).getValueExtractor();
        if (extractor == null) {
            return;
        }
        Comparator<T> cmp = Comparator.comparing(
                (T item) -> {
                    String s = extractor.apply(item);
                    return s == null ? "" : s.toLowerCase(java.util.Locale.ROOT);
                });
        if (!sortAscending) {
            cmp = cmp.reversed();
        }
        filteredItems.sort(cmp);
    }

    private void rebuildHeaders() {
        headerRow.getChildren().clear();
        for (int i = 0; i < columns.size(); i++) {
            Column<T> col = columns.get(i);
            int colIndex = i;

            Label lbl = new Label();
            lbl.getStyleClass().add("m3-data-table-header-label");
            lbl.setPrefWidth(col.getPrefWidth());
            lbl.setWrapText(true);
            lbl.setMinWidth(col.getMinWidth());

            boolean sortable = col.getValueExtractor() != null;
            if (sortable) {
                lbl.getStyleClass().add("sortable");
                lbl.setCursor(javafx.scene.Cursor.HAND);
                lbl.setFocusTraversable(true);
                Runnable toggleSort = () -> {
                    if (sortColumnIndex == colIndex) {
                        if (sortAscending) {
                            sortAscending = false;
                        } else {
                            sortColumnIndex = -1;
                            refreshHeaderSortMarks();
                            filterItems(searchBar.getQuery());
                            return;
                        }
                    } else {
                        sortColumnIndex = colIndex;
                        sortAscending = true;
                    }
                    refreshHeaderSortMarks();
                    applySort();
                    rebuildRows();
                };
                lbl.setOnMouseClicked(e -> toggleSort.run());
                lbl.setOnKeyPressed(e -> {
                    if (e.getCode() == KeyCode.ENTER || e.getCode() == KeyCode.SPACE) {
                        toggleSort.run();
                        e.consume();
                    }
                });
            }
            lbl.setText(headerText(col, colIndex));
            updateHeaderAccessibleText(lbl, col, colIndex);
            headerRow.getChildren().add(lbl);
        }
    }

    private String headerText(Column<T> col, int colIndex) {
        if (sortColumnIndex == colIndex) {
            return col.getHeader() + (sortAscending ? " \u25B2" : " \u25BC");
        }
        return col.getHeader();
    }

    private void updateHeaderAccessibleText(Label lbl, Column<T> col, int colIndex) {
        if (col.getValueExtractor() == null) {
            return;
        }
        if (sortColumnIndex == colIndex) {
            lbl.setAccessibleText(sortAscending
                    ? M3ControlText.text(
                            "control.dataTable.sortedAscending", "Sorted ascending by {0}", col.getHeader())
                    : M3ControlText.text(
                            "control.dataTable.sortedDescending", "Sorted descending by {0}", col.getHeader()));
        } else {
            lbl.setAccessibleText(
                    M3ControlText.text("control.dataTable.sortBy", "Sort by {0}", col.getHeader()));
        }
    }

    private void refreshHeaderSortMarks() {
        for (int i = 0; i < columns.size() && i < headerRow.getChildren().size(); i++) {
            Node node = headerRow.getChildren().get(i);
            if (node instanceof Label lbl) {
                lbl.setText(headerText(columns.get(i), i));
                updateHeaderAccessibleText(lbl, columns.get(i), i);
            }
        }
    }

    private static double wrappedTextHeight(Label label, double width) {
        javafx.scene.text.Text probe = new javafx.scene.text.Text(label.getText());
        probe.setFont(label.getFont());
        probe.setWrappingWidth(Math.max(1, width));
        probe.setLineSpacing(label.getLineSpacing());
        return probe.getLayoutBounds().getHeight();
    }

    private static void remeasureRowMinHeight(HBox row, javafx.collections.ObservableList<? extends Column<?>> cols) {
        double min = 52;
        int i = 0;
        for (Node n : row.getChildren()) {
            if (n instanceof Label lbl && lbl.isWrapText() && i < cols.size()) {
                double width = lbl.getWidth() < 1 ? cols.get(i).getPrefWidth() : lbl.getWidth();
                min = Math.max(min, wrappedTextHeight(lbl, width)
                        + lbl.getInsets().getTop() + lbl.getInsets().getBottom() + 16);
            }
            i++;
        }
        row.setMinHeight(min);
    }

    private String emptyTextForNow() {
        return masterItems.isEmpty()
                ? (emptyText != null ? emptyText : emptyDefault) : noMatchDefault;
    }

    private void rebuildRows() {
        rebuildCountForTesting++;
        rowsContainer.getChildren().clear();
        int total = filteredItems.size();
        int size = Math.max(1, getPageSize());
        int maxPages = Math.max(1, (int) Math.ceil((double) total / size));
        int page = Math.min(getCurrentPage(), maxPages - 1);

        pageInfoLabel.setText(total == 0
                ? ""
                : java.text.MessageFormat.format(summaryFormatDefault,
                        start(page, size) + 1, Math.min(start(page, size) + size, total),
                        total, page + 1, maxPages));
        prevBtn.setDisable(page <= 0);
        nextBtn.setDisable(page >= maxPages - 1);

        if (total == 0) {
            Label empty = new Label(emptyTextForNow());
            empty.getStyleClass().add("m3-data-table-empty");
            empty.setMaxWidth(Double.MAX_VALUE);
            empty.setAlignment(Pos.CENTER);
            empty.setMinHeight(52);
            empty.setPadding(new Insets(8, 16, 8, 16));
            rowsContainer.getChildren().add(empty);
            return;
        }

        for (int i = start(page, size); i < Math.min(start(page, size) + size, total); i++) {
            T item = filteredItems.get(i);
            HBox row = new HBox(8);
            row.setAlignment(Pos.CENTER_LEFT);
            row.setPadding(new Insets(8, 16, 8, 16));
            row.setMinHeight(52);
            row.getStyleClass().add("m3-data-table-row");

            if ((i - start(page, size)) % 2 == 1) {
                row.getStyleClass().add("alt");
            }

            String firstValue = null;
            double rowMin = 52;
            for (Column<T> col : columns) {
                Function<T, String> extractor = col.getValueExtractor();
                String valStr = extractor == null ? null : extractor.apply(item);
                if (firstValue == null && valStr != null && !valStr.isBlank()) {
                    firstValue = valStr;
                }
                Node cellNode;
                if (col.getCellFactory() != null) {
                    cellNode = col.getCellFactory().apply(item, valStr);
                } else {
                    Label cellLabel = new Label(valStr == null ? "" : valStr);
                    cellLabel.getStyleClass().add("m3-data-table-cell");
                    cellLabel.setWrapText(true);
                    cellLabel.widthProperty().addListener((obs, ow, nw) -> remeasureRowMinHeight(row, columns));
                    cellNode = cellLabel;
                }
                if (cellNode instanceof Label l && l.isWrapText()) {
                    rowMin = Math.max(rowMin, l.prefHeight(col.getPrefWidth()) + 16);
                }
                if (cellNode instanceof Region r) {
                    r.setPrefWidth(col.getPrefWidth());
                    r.setMinWidth(col.getMinWidth());
                }
                row.getChildren().add(cellNode);
            }
            row.setMinHeight(rowMin);
            makeRowAccessible(row, item, firstValue);
            rowsContainer.getChildren().add(row);
        }
    }

    private static int start(int page, int size) {
        return page * size;
    }

    private void makeRowAccessible(HBox row, T item, String firstValue) {
        Consumer<T> action = onRowAction.get();
        if (action == null) {
            row.setCursor(javafx.scene.Cursor.DEFAULT);
            return;
        }
        row.setCursor(javafx.scene.Cursor.HAND);
        row.setFocusTraversable(true);
        row.setAccessibleText(firstValue == null ? "Row" : firstValue);
        row.setOnMouseClicked(e -> action.accept(item));
        row.setOnKeyPressed(e -> {
            if (e.getCode() == KeyCode.ENTER || e.getCode() == KeyCode.SPACE) {
                action.accept(item);
                e.consume();
            }
        });
    }
}
