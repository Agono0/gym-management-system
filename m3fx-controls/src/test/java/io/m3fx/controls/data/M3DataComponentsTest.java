package io.m3fx.controls.data;

import static org.junit.jupiter.api.Assertions.*;

import io.m3fx.controls.data.M3Timeline.Status;
import io.m3fx.controls.icon.M3Icon;
import io.m3fx.controls.iconbutton.M3IconButton;
import io.m3fx.controls.search.M3SearchBar;
import javafx.application.Platform;
import javafx.scene.Cursor;
import javafx.scene.Scene;
import javafx.scene.Node;
import javafx.scene.control.Label;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.layout.HBox;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;

class M3DataComponentsTest {

    @BeforeAll
    static void initFx() throws InterruptedException {
        CountDownLatch latch = new CountDownLatch(1);
        try {
            Platform.startup(latch::countDown);
        } catch (IllegalStateException e) {
            latch.countDown();
        }
        assertTrue(latch.await(5, TimeUnit.SECONDS), "JavaFX failed to initialize");
    }

    private static void runOnFx(Runnable action) throws Throwable {
        CountDownLatch latch = new CountDownLatch(1);
        Throwable[] error = new Throwable[1];
        Platform.runLater(() -> {
            try {
                action.run();
            } catch (Throwable t) {
                error[0] = t;
            } finally {
                latch.countDown();
            }
        });
        assertTrue(latch.await(5, TimeUnit.SECONDS), "FX task timed out");
        if (error[0] != null) {
            throw error[0];
        }
    }

    @Test
    void statCardPropertiesAndSparkline() throws Throwable {
        runOnFx(() -> {
            M3StatCard card = new M3StatCard("Monthly Revenue", "$48,250", "+14.5%");
            assertEquals("Monthly Revenue", card.getTitle());
            assertEquals("$48,250", card.getValue());
            assertEquals("+14.5%", card.getDeltaText());
            assertTrue(card.isDeltaPositive());

            card.setDeltaPositive(false);
            assertFalse(card.isDeltaPositive());

            assertDoesNotThrow(() -> card.setSparkline(10, 20, 15, 30, 42));
        });
    }

    @Test
    void statCardHeaderWrapsTitleAndNeverCutsTheBadgeMidWord() throws Throwable {
        AtomicReference<M3StatCard> squeezed = new AtomicReference<>();
        AtomicReference<M3StatCard> roomy = new AtomicReference<>();
        runOnFx(() -> {
            M3StatCard card = new M3StatCard(
                    "TOTAL ACTIVE MEMBERS ON ROSTER", "142", "of 20 members on roster");
            card.resize(240, 100);
            Scene scene = new Scene(new StackPane(card));
            card.applyCss();
            card.resize(240, card.prefHeight(-1));
            card.layout();
            squeezed.set(card);
            M3StatCard wide = new M3StatCard("Monthly Revenue", "$48,250", "+14.5%");
            wide.resize(300, 100);
            Scene wideScene = new Scene(new StackPane(wide));
            wide.applyCss();
            wide.resize(300, wide.prefHeight(-1));
            wide.layout();
            roomy.set(wide);
        });
        runOnFx(() -> {
            M3StatCard card = squeezed.get();
            Label title = (Label) card.lookup(".m3-stat-title");
            javafx.scene.layout.Region badge = (javafx.scene.layout.Region) card.lookup(".m3-stat-delta");
            assertNotNull(title);
            assertNotNull(badge);
            assertTrue(title.getWidth() >= 72,
                    "the title keeps at least the sane minimum width");
            assertTrue(title.getHeight() <= 20,
                    "single-line title, height=" + title.getHeight());
            System.out.println("PROBE cardW=" + card.getWidth() + " badgePref=" + badge.prefWidth(-1)
                    + " visible=" + badge.isVisible() + " managed=" + badge.isManaged()
                    + " parent=" + badge.getParent());
            assertTrue(badge.isVisible(), "a badge that cannot fit truncates instead of hiding");
            assertNotNull(title.getTooltip());
            assertTrue(title.getTooltip().getText().contains("of 20 members on roster"),
                    "title tooltip carries the full delta: " + title.getTooltip().getText());

            M3StatCard wide = roomy.get();
            javafx.scene.layout.Region wideBadge = (javafx.scene.layout.Region) wide.lookup(".m3-stat-delta");
            Label wideTitle = (Label) wide.lookup(".m3-stat-title");
            assertTrue(wideBadge.isVisible(), "a fitting badge stays visible");
            assertTrue(wideBadge.getWidth() + 0.01 >= wideBadge.prefWidth(-1),
                    "the visible badge keeps its full-text width");
        });
    }

    @Test
    void dataTableColumnsAndPagination() throws Throwable {
        record Member(String name, String tier, String status) {}

        runOnFx(() -> {
            M3DataTable<Member> table = new M3DataTable<>();
            table.getColumns().add(new M3DataTable.Column<>("Name", Member::name, 140));
            table.getColumns().add(new M3DataTable.Column<>("Tier", Member::tier, 100));
            table.getColumns().add(new M3DataTable.Column<>("Status", Member::status, 80));

            table.setPageSize(2);

            table.getItems().addAll(
                    new Member("Alice", "VIP", "Active"),
                    new Member("Bob", "Standard", "Active"),
                    new Member("Charlie", "Pro", "Pending")
            );

            assertEquals(0, table.getCurrentPage());
            table.nextPage();
            assertEquals(1, table.getCurrentPage());
            table.prevPage();
            assertEquals(0, table.getCurrentPage());

            javafx.scene.Parent content =
                    (javafx.scene.Parent) table.getChildren().get(table.getChildren().size() - 1);
            javafx.scene.control.Tooltip prevTip = null;
            javafx.scene.control.Tooltip nextTip = null;
            for (javafx.scene.Node child : content.getChildrenUnmodifiable()) {
                if (child instanceof M3IconButton iconButton) {
                    if (prevTip == null) {
                        prevTip = iconButton.getTooltip();
                        assertEquals("Previous page", iconButton.getAccessibleText());
                    } else if (nextTip == null) {
                        nextTip = iconButton.getTooltip();
                        assertEquals("Next page", iconButton.getAccessibleText());
                    }
                }
            }
            assertTrue(prevTip != null && "Previous page".equals(prevTip.getText()),
                    "the previous-page arrow carries its tooltip");
            assertTrue(nextTip != null && "Next page".equals(nextTip.getText()),
                    "the next-page arrow carries its tooltip");
        });
    }

    @Test
    void dataTableHeaderClickSortsRows() throws Throwable {
        record Member(String name, String tier) {}

        runOnFx(() -> {
            M3DataTable<Member> table = new M3DataTable<>();
            table.getColumns().add(new M3DataTable.Column<>("Name", Member::name, 140));
            table.getItems().addAll(
                    new Member("Cara", "Pro"),
                    new Member("Alice", "VIP"),
                    new Member("Bob", "Standard")
            );

            javafx.scene.layout.HBox headerRow = headerRowOf(table);
            javafx.scene.layout.VBox rows = rowsOf(table);

            javafx.scene.control.Label header = (javafx.scene.control.Label) headerRow.getChildren().get(0);
            header.fireEvent(mouseClick());
            assertTrue(header.getText().contains("\u25B2"), "Ascending sort arrow shown");
            assertEquals("Alice", firstCellText(rows));
            assertEquals("Cara", cellText(rows, 2));

            header.fireEvent(mouseClick());
            assertTrue(header.getText().contains("\u25BC"), "Descending sort arrow shown");
            assertEquals("Cara", firstCellText(rows));

            header.fireEvent(mouseClick());
            assertEquals("Name", header.getText());
            assertEquals("Cara", firstCellText(rows));
        });
    }

    @Test
    void dataTableZebraStripingAlternatesWithinPage() throws Throwable {
        record Member(String name) {}

        runOnFx(() -> {
            M3DataTable<Member> table = new M3DataTable<>();
            table.getColumns().add(new M3DataTable.Column<>("Name", Member::name, 140));
            table.setPageSize(5);
            for (int i = 1; i <= 6; i++) {
                table.getItems().add(new Member("M" + i));
            }

            javafx.scene.layout.VBox rows = rowsOf(table);
            assertTrue(rows.getChildren().get(1).getStyleClass().contains("alt"),
                    "Second visible row must be striped");
            assertTrue(rows.getChildren().get(3).getStyleClass().contains("alt"),
                    "Fourth visible row must be striped");
            assertFalse(rows.getChildren().get(0).getStyleClass().contains("alt"));

            table.nextPage();
            rows = rowsOf(table);
            assertFalse(rows.getChildren().get(0).getStyleClass().contains("alt"));
        });
    }

    private static javafx.scene.input.MouseEvent mouseClick() {
        return new javafx.scene.input.MouseEvent(javafx.scene.input.MouseEvent.MOUSE_CLICKED,
                0, 0, 0, 0, javafx.scene.input.MouseButton.PRIMARY, 1,
                false, false, false, false, false, true, false, false, false, false, null);
    }

    private static HBox headerRowOf(M3DataTable<?> table) {
        return (HBox) scrollBodyOf(table).getChildren().get(0);
    }

    private static VBox rowsOf(M3DataTable<?> table) {
        return (VBox) scrollBodyOf(table).getChildren().get(1);
    }

    private static VBox scrollBodyOf(M3DataTable<?> table) {
        javafx.scene.control.ScrollPane scroller =
                (javafx.scene.control.ScrollPane) table.getChildren().get(1);
        return (VBox) scroller.getContent();
    }

    private static String firstCellText(javafx.scene.layout.VBox rows) {
        return cellText(rows, 0);
    }

    private static String cellText(javafx.scene.layout.VBox rows, int row) {
        javafx.scene.layout.HBox rowBox = (javafx.scene.layout.HBox) rows.getChildren().get(row);
        javafx.scene.control.Label cell = (javafx.scene.control.Label) rowBox.getChildren().get(0);
        return cell.getText();
    }

    @Test
    void timelineItemsAndRebuild() throws Throwable {
        runOnFx(() -> {
            M3Timeline timeline = new M3Timeline();
            timeline.addItem("09:00 AM", "Gym Opened", "Staff checked equipment", Status.COMPLETED);
            timeline.addItem("10:30 AM", "HIIT Training Class", "Coach Sarah - Studio A", Status.ACTIVE);
            timeline.addItem("12:00 PM", "Spa Maintenance", "Scheduled sanitation", Status.PENDING);

            assertEquals(3, timeline.getItems().size());
            assertEquals(3, timeline.getChildren().size());

            javafx.scene.layout.HBox firstRow = (javafx.scene.layout.HBox) timeline.getChildren().get(0);
            javafx.scene.layout.VBox nodeCol = (javafx.scene.layout.VBox) firstRow.getChildren().get(0);
            javafx.scene.layout.Region line = (javafx.scene.layout.Region) nodeCol.getChildren().get(1);
            assertTrue(line.getStyleClass().contains("completed"));
        });
    }

    @Test
    void stepperStepNavigation() throws Throwable {
        runOnFx(() -> {
            M3Stepper stepper = new M3Stepper("Profile", "Plan", "Payment", "Confirm");
            assertEquals(4, stepper.getStepTitles().size());
            assertEquals(0, stepper.getCurrentStep());

            stepper.nextStep();
            assertEquals(1, stepper.getCurrentStep());

            stepper.nextStep();
            stepper.nextStep();
            assertEquals(3, stepper.getCurrentStep());

            stepper.nextStep();
            assertEquals(3, stepper.getCurrentStep());

            stepper.prevStep();
            assertEquals(2, stepper.getCurrentStep());
        });
    }

    @Test
    void stepperErrorStateRendersAndRebuilds() throws Throwable {
        runOnFx(() -> {
            M3Stepper stepper = new M3Stepper("Profile", "Plan", "Payment", "Confirm");
            stepper.setCurrentStep(2);

            assertEquals(7, stepper.getChildren().size());

            stepper.getErrorSteps().add(1);
            assertEquals(7, stepper.getChildren().size());

            javafx.scene.layout.VBox stepBox = (javafx.scene.layout.VBox) stepper.getChildren().get(2);
            javafx.scene.layout.StackPane circle = (javafx.scene.layout.StackPane) stepBox.getChildren().get(0);
            javafx.scene.shape.Circle disc = (javafx.scene.shape.Circle) circle.getChildren().get(0);
            assertTrue(disc.getStyleClass().contains("m3-stepper-circle-error"));
            assertTrue(circle.getStyleClass().contains("m3-stepper-clickable"));

            javafx.scene.layout.StackPane band = (javafx.scene.layout.StackPane) stepper.getChildren().get(3);
            javafx.scene.layout.Region line = (javafx.scene.layout.Region) band.getChildren().get(0);
            assertFalse(line.getStyleClass().contains("completed"));
        });
    }

    @Test
    void speedDialActionsAndExpand() throws Throwable {
        runOnFx(() -> {
            M3SpeedDial dial = new M3SpeedDial();
            assertFalse(dial.isExpanded());

            AtomicBoolean actionRun = new AtomicBoolean(false);
            dial.addAction("Add Member", M3Icon.symbol("person"), () -> actionRun.set(true));
            dial.addAction("Add Workout", M3Icon.symbol("star"), () -> {});

            dial.setExpanded(true);
            assertTrue(dial.isExpanded());

            dial.setExpanded(false);
            assertFalse(dial.isExpanded());
        });
    }


    @Test
    void dataTableEmptyStateShowsQuietPlaceholderAndClearsWhenItemsArrive() throws Throwable {
        runOnFx(() -> {
            M3DataTable<String> table = new M3DataTable<>();
            table.getColumns().add(new M3DataTable.Column<>("Name", String::toString, 140));

            VBox rows = rowsOf(table);
            assertEquals(1, rows.getChildren().size(), "Empty table shows one placeholder row");
            Node empty = rows.getChildren().get(0);
            assertTrue(empty.getStyleClass().contains("m3-data-table-empty"),
                    "Placeholder carries the m3-data-table-empty style class");
            assertEquals("No items", ((Label) empty).getText());

            table.getItems().addAll("Alice", "Bob");

            rows = rowsOf(table);
            assertEquals(2, rows.getChildren().size(), "Placeholder is replaced by real rows");
            assertEquals("Alice", cellText(rows, 0));
        });
    }

    @Test
    void dataTableColumnsExposeTheirMinWidths() throws Throwable {
        runOnFx(() -> {
            M3DataTable.Column<String> narrow = new M3DataTable.Column<>("ID", String::toString, 60);
            assertEquals(M3DataTable.DEFAULT_MIN_COLUMN_WIDTH, narrow.getMinWidth(),
                    "Columns default to the readable minimum width");
            M3DataTable.Column<String> tuned = new M3DataTable.Column<>("ID", String::toString, 60)
                    .withMinWidth(96);
            assertEquals(96, tuned.getMinWidth(), "withMinWidth builder sets the minimum");
        });
    }

    @Test
    void squeezedTableKeepsReadableColumnsAndScrollsHorizontally() throws Throwable {
        runOnFx(() -> {
            M3DataTable<String> table = new M3DataTable<>();
            table.getColumns().add(new M3DataTable.Column<>("ID", String::toString, 60));
            table.getColumns().add(new M3DataTable.Column<>("Name", String::toString, 140));
            table.getColumns().add(new M3DataTable.Column<>("Phone", String::toString, 110));
            table.getColumns().add(new M3DataTable.Column<>("Email", String::toString, 130));
            table.getColumns().add(new M3DataTable.Column<>("Status", String::toString, 90));
            table.getItems().addAll("R-0001", "Omar Hassan", "0121110001",
                    "omar.h@mail.com", "Active");
            javafx.scene.Scene scene =
                    new javafx.scene.Scene(new StackPane(table), 240, 300);
            io.m3fx.controls.M3Stylesheets.applyTo(scene,
                    io.m3fx.core.theme.M3Theme.baseline(false));
            table.resize(240, 300);
            table.applyCss();
            table.layout();

            javafx.scene.control.ScrollPane scroller =
                    (javafx.scene.control.ScrollPane) table.getChildren().get(1);
            assertNotNull(scroller, "the squeeze wrapper exists");
            double viewport = scroller.getViewportBounds().getWidth();
            double bodyWidth = scroller.getContent().getBoundsInParent().getWidth();
            assertTrue(bodyWidth > viewport,
                    "table body stays wider than the viewport instead of being squeezed, body="
                            + bodyWidth + " viewport=" + viewport);

            HBox headerRow = headerRowOf(table);
            double headerTotal = headerRow.getChildren().stream()
                    .mapToDouble(node -> node.getBoundsInParent().getWidth()).sum();
            assertTrue(headerTotal > viewport,
                    "content is wider than the viewport (scrollable), header total=" + headerTotal);
            for (javafx.scene.Node node : headerRow.getChildren()) {
                assertTrue(node.getBoundsInParent().getWidth() >= node.minWidth(-1) - 0.01,
                        "header label never shrinks below its full text width");
            }
            HBox firstRow = (HBox) rowsOf(table).getChildren().get(0);
            for (javafx.scene.Node node : firstRow.getChildren()) {
                assertTrue(node.getBoundsInParent().getWidth() >= M3DataTable.DEFAULT_MIN_COLUMN_WIDTH - 0.01,
                        "cells keep the readable minimum width instead of collapsing to ellipsis");
            }
        });
    }

    @Test
    void dataTableFilteredEmptyStateSaysNoMatchingItems() throws Throwable {
        AtomicReference<M3DataTable<String>> tableRef = new AtomicReference<>();
        AtomicReference<M3SearchBar> searchRef = new AtomicReference<>();
        runOnFx(() -> {
            M3DataTable<String> table = new M3DataTable<>();
            table.getColumns().add(new M3DataTable.Column<>("Name", String::toString, 140));
            table.getItems().addAll("Alice", "Bob");
            M3SearchBar search = (M3SearchBar) table.getChildren().get(0);
            search.setQuery("zzz-no-match");
            tableRef.set(table);
            searchRef.set(search);
        });
        Thread.sleep(M3DataTable.SEARCH_DEBOUNCE_MILLIS + 250);
        runOnFx(() -> {
            VBox rows = rowsOf(tableRef.get());
            assertEquals(1, rows.getChildren().size());
            assertEquals("No matching items", ((Label) rows.getChildren().get(0)).getText());
            searchRef.get().setQuery("");
        });
        Thread.sleep(M3DataTable.SEARCH_DEBOUNCE_MILLIS + 250);
        runOnFx(() -> {
            VBox rows = rowsOf(tableRef.get());
            assertEquals(2, rows.getChildren().size(), "Rows return when the filter clears");
        });
    }

    @Test
    void dataTablePageSizeChangeClampsCurrentPage() throws Throwable {
        runOnFx(() -> {
            M3DataTable<String> table = new M3DataTable<>();
            table.getColumns().add(new M3DataTable.Column<>("Name", String::toString, 140));
            table.setPageSize(2);
            for (int i = 1; i <= 5; i++) {
                table.getItems().add("M" + i);
            }

            table.nextPage();
            table.nextPage();
            assertEquals(2, table.getCurrentPage(), "Last page of three reached");

            table.setPageSize(4);
            assertEquals(1, table.getCurrentPage(), "currentPage clamped to the new last page");

            table.setPageSize(10);
            assertEquals(0, table.getCurrentPage(), "Single-page table clamps to page 0");
        });
    }

    @Test
    void dataTableRowActionActivatesByMouseAndKeyboard() throws Throwable {
        runOnFx(() -> {
            M3DataTable<String> table = new M3DataTable<>();
            table.getColumns().add(new M3DataTable.Column<>("Name", String::toString, 140));
            table.getItems().addAll("Alice", "Bob");

            VBox rows = rowsOf(table);
            HBox passiveRow = (HBox) rows.getChildren().get(0);
            assertEquals(Cursor.DEFAULT, passiveRow.getCursor(),
                    "No hand cursor without a row action");
            assertFalse(passiveRow.isFocusTraversable());

            AtomicReference<String> activated = new AtomicReference<>();
            table.setOnRowAction(activated::set);

            rows = rowsOf(table);
            HBox secondRow = (HBox) rows.getChildren().get(1);
            assertEquals(Cursor.HAND, secondRow.getCursor(), "Hand cursor signals interactivity");
            assertTrue(secondRow.isFocusTraversable(), "Row is Tab-reachable");
            assertEquals("Bob", secondRow.getAccessibleText(),
                    "Row exposes its leading value to screen readers");

            secondRow.fireEvent(keyPress(KeyCode.ENTER));
            assertEquals("Bob", activated.get(), "Enter activates the focused row");

            secondRow.fireEvent(keyPress(KeyCode.SPACE));
            assertEquals("Bob", activated.get(), "Space activates the focused row");
        });
    }

    @Test
    void dataTableHeaderSortIsKeyboardOperableAndAnnouncesDirection() throws Throwable {
        runOnFx(() -> {
            M3DataTable<String> table = new M3DataTable<>();
            table.getColumns().add(new M3DataTable.Column<>("Name", String::toString, 140));
            table.getItems().addAll("Cara", "Alice", "Bob");

            HBox headerRow = headerRowOf(table);
            Label header = (Label) headerRow.getChildren().get(0);
            assertTrue(header.isFocusTraversable(), "Sortable header is Tab-reachable");

            header.fireEvent(keyPress(KeyCode.ENTER));
            assertTrue(header.getText().contains("\u25B2"), "Ascending arrow after Enter");
            assertEquals("Sorted ascending by Name", header.getAccessibleText());

            header.fireEvent(keyPress(KeyCode.ENTER));
            assertTrue(header.getText().contains("\u25BC"), "Descending arrow after second Enter");
            assertEquals("Sorted descending by Name", header.getAccessibleText());

            header.fireEvent(keyPress(KeyCode.ENTER));
            assertEquals("Name", header.getText(), "Third Enter clears the sort");
            assertEquals("Sort by Name", header.getAccessibleText());
        });
    }

    @Test
    void stepperOnlyClickableStepsAdvertiseTheButtonRole() throws Throwable {
        runOnFx(() -> {
            M3Stepper stepper = new M3Stepper("Profile", "Plan", "Payment", "Confirm");
            stepper.setCurrentStep(2);

            javafx.scene.layout.StackPane circle0 =
                    circleOf((VBox) stepper.getChildren().get(0));
            javafx.scene.layout.StackPane circle2 =
                    circleOf((VBox) stepper.getChildren().get(4));
            javafx.scene.layout.StackPane circle3 =
                    circleOf((VBox) stepper.getChildren().get(6));

            assertEquals(javafx.scene.AccessibleRole.BUTTON, circle0.getAccessibleRole(),
                    "Completed step is a button");
            assertTrue(circle0.getAccessibleText().contains(", completed"));

            assertNotEquals(javafx.scene.AccessibleRole.BUTTON, circle2.getAccessibleRole(),
                    "Active step is not a fake button");
            assertTrue(circle2.getAccessibleText().contains(", current"));

            assertNotEquals(javafx.scene.AccessibleRole.BUTTON, circle3.getAccessibleRole(),
                    "Pending step is not a fake button");
            assertTrue(circle3.getAccessibleText().startsWith("Step 4: Confirm"));
        });
    }

    @Test
    void speedDialDisabledActionItemCannotActivate() throws Throwable {
        runOnFx(() -> {
            M3SpeedDial dial = new M3SpeedDial();
            AtomicBoolean firstRun = new AtomicBoolean(false);
            AtomicBoolean secondRun = new AtomicBoolean(false);
            dial.addAction("Add Member", M3Icon.symbol("person"), () -> firstRun.set(true));
            dial.addAction("Add Workout", M3Icon.symbol("star"), () -> secondRun.set(true));

            javafx.scene.layout.Pane dialPane = (javafx.scene.layout.Pane) dial.getChildren().get(0);
            javafx.scene.Node firstItem = dialPane.getChildren().get(0);
            assertFalse(firstItem.isDisabled(), "Actions start enabled");

            dial.setActionEnabled(0, false);
            assertTrue(firstItem.isDisabled(), "Disabled action renders a disabled button");
            assertFalse(dial.isExpanded());

            dial.setActionEnabled(1, false);
            dial.setActionEnabled(1, true);
            assertFalse(dialPane.getChildren().get(1).isDisabled(),
                    "Re-enabled action is clickable again");
        });
    }

    private static javafx.scene.layout.StackPane circleOf(VBox stepBox) {
        return (javafx.scene.layout.StackPane) stepBox.getChildren().get(0);
    }

    private static KeyEvent keyPress(KeyCode code) {
        return new KeyEvent(KeyEvent.KEY_PRESSED, KeyEvent.CHAR_UNDEFINED, "", code,
                false, false, false, false);
    }

    @Test
    void speedDialEscCollapsesWhenExpanded() throws Throwable {
        runOnFx(() -> {
            M3SpeedDial dial = new M3SpeedDial();
            dial.addAction("Log", M3Icon.symbol("add"), () -> { });
            new Scene(new StackPane(dial), 200, 200);

            dial.setExpanded(true);
            assertTrue(dial.isExpanded());
            dial.fireEvent(keyPress(KeyCode.ESCAPE));
            assertFalse(dial.isExpanded(), "ESC must collapse an expanded dial");

            KeyEvent second = keyPress(KeyCode.ESCAPE);
            dial.fireEvent(second);
            assertFalse(dial.isExpanded());
            assertFalse(second.isConsumed(), "collapsed dial leaves ESC for other handlers");
        });
    }
}

