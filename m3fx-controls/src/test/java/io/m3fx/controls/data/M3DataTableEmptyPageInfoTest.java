package io.m3fx.controls.data;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.m3fx.controls.M3Stylesheets;
import io.m3fx.core.theme.M3Theme;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import javafx.application.Platform;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.Labeled;
import javafx.scene.layout.VBox;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

class M3DataTableEmptyPageInfoTest {

    @BeforeAll
    static void initFx() throws InterruptedException {
        CountDownLatch latch = new CountDownLatch(1);
        try {
            Platform.startup(latch::countDown);
        } catch (IllegalStateException e) {
            latch.countDown();
        }
        assertTrue(latch.await(5, TimeUnit.SECONDS));
    }

    private static M3DataTable<String[]> table() {
        M3DataTable<String[]> table = new M3DataTable<>();
        table.getColumns().add(new M3DataTable.Column<>("Name", row -> row[0], 200));
        VBox box = new VBox(table);
        box.setPrefWidth(900);
        Scene scene = new Scene(box, 900, 400);
        M3Stylesheets.applyTo(scene, M3Theme.baseline(false));
        box.applyCss();
        box.layout();
        return table;
    }

    private static String textOf(M3DataTable<?> table, String styleClass) {
        for (Node node : table.lookupAll(styleClass)) {
            if (node instanceof Labeled label) {
                return label.getText();
            }
        }
        throw new AssertionError("no " + styleClass + " label on the table");
    }

    private static String pageInfo(M3DataTable<?> table) {
        return textOf(table, ".m3-data-table-page-info");
    }

    private static String placeholder(M3DataTable<?> table) {
        return textOf(table, ".m3-data-table-empty");
    }

    private static int disabledPagerButtons(M3DataTable<?> table) {
        int disabled = 0;
        for (Node node : table.lookupAll(".m3-icon-button")) {
            if (node.isDisabled()) {
                disabled++;
            }
        }
        return disabled;
    }

    @Test
    void anEmptyTableLeavesTheFooterBlankAndSaysItOnceInThePlaceholder() {
        M3DataTable.setEmptyDefaults("No items", "No matching items");
        M3DataTable.setSummaryFormatDefault("Showing {0}-{1} of {2} items (Page {3} of {4})");
        CountDownLatch latch = new CountDownLatch(1);
        Throwable[] error = new Throwable[1];
        String[] text = new String[1];
        String[] centre = new String[1];
        int[] disabled = new int[1];
        Platform.runLater(() -> {
            try {
                M3DataTable<String[]> table = table();
                text[0] = pageInfo(table);
                centre[0] = placeholder(table);
                disabled[0] = disabledPagerButtons(table);
            } catch (Throwable t) {
                error[0] = t;
            } finally {
                latch.countDown();
            }
        });
        await(latch);
        if (error[0] != null) {
            throw new AssertionError(error[0]);
        }
        assertEquals("", text[0], "an empty table renders no footer line at all");
        assertFalse(text[0].contains("0 of 0"), text[0]);
        assertEquals("No items", centre[0], "the centred placeholder carries the sentence");
        assertEquals(2, disabled[0], "both pager arrows are inert on an empty table");
    }

    @Test
    void aSearchThatRemovesEverythingSaysNothingMatchesInThePlaceholderOnly() {
        M3DataTable.setEmptyDefaults("No items", "No matching items");
        M3DataTable.setSummaryFormatDefault("Showing {0}-{1} of {2} items (Page {3} of {4})");
        CountDownLatch latch = new CountDownLatch(1);
        Throwable[] error = new Throwable[1];
        String[] text = new String[1];
        M3DataTable<String[]>[] holder = new M3DataTable[1];
        Platform.runLater(() -> {
            try {
                M3DataTable<String[]> table = table();
                table.getItems().add(new String[] {"Omar Hassan"});
                table.searchBarForTesting().setQuery("zzz");
                holder[0] = table;
            } catch (Throwable t) {
                error[0] = t;
            } finally {
                latch.countDown();
            }
        });
        await(latch);
        if (error[0] != null) {
            throw new AssertionError(error[0]);
        }
        sleepPastDebounce();
        CountDownLatch second = new CountDownLatch(1);
        String[] centre = new String[1];
        Platform.runLater(() -> {
            try {
                text[0] = pageInfo(holder[0]);
                centre[0] = placeholder(holder[0]);
            } catch (Throwable t) {
                error[0] = t;
            } finally {
                second.countDown();
            }
        });
        await(second);
        if (error[0] != null) {
            throw new AssertionError(error[0]);
        }
        assertEquals("", text[0]);
        assertEquals("No matching items", centre[0]);
    }

    @Test
    void aPopulatedTableStillCountsThePage() {
        M3DataTable.setEmptyDefaults("No items", "No matching items");
        M3DataTable.setSummaryFormatDefault("Showing {0}-{1} of {2} items (Page {3} of {4})");
        CountDownLatch latch = new CountDownLatch(1);
        Throwable[] error = new Throwable[1];
        String[] text = new String[1];
        Platform.runLater(() -> {
            try {
                M3DataTable<String[]> table = table();
                table.getItems().add(new String[] {"Omar Hassan"});
                table.getItems().add(new String[] {"Nadia Youssef"});
                text[0] = pageInfo(table);
            } catch (Throwable t) {
                error[0] = t;
            } finally {
                latch.countDown();
            }
        });
        await(latch);
        if (error[0] != null) {
            throw new AssertionError(error[0]);
        }
        assertEquals("Showing 1-2 of 2 items (Page 1 of 1)", text[0]);
    }

    private static void sleepPastDebounce() {
        try {
            Thread.sleep(M3DataTable.SEARCH_DEBOUNCE_MILLIS + 250);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new AssertionError(e);
        }
    }

    private static void await(CountDownLatch latch) {
        try {
            assertTrue(latch.await(10, TimeUnit.SECONDS), "JavaFX thread did not finish");
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new AssertionError(e);
        }
    }
}
