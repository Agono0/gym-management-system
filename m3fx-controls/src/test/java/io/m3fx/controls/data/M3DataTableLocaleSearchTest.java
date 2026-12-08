package io.m3fx.controls.data;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Locale;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;
import javafx.application.Platform;
import javafx.scene.Scene;
import javafx.scene.layout.StackPane;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/**
 * Search has to match regardless of the JVM's default locale. Lower-casing without a locale
 * follows it: under Turkish, "INFO" lowers to "ınfo" with a dotless i while a typed "info" stays
 * "info", so the row the user is looking at stops matching its own name.
 */
class M3DataTableLocaleSearchTest {

    @BeforeAll
    static void startToolkit() throws Exception {
        CountDownLatch latch = new CountDownLatch(1);
        try {
            Platform.startup(latch::countDown);
        } catch (IllegalStateException alreadyRunning) {
            latch.countDown();
        }
        assertTrue(latch.await(10, TimeUnit.SECONDS), "JavaFX toolkit must start");
        Platform.setImplicitExit(false);
    }

    private static void onFx(Runnable body) throws Exception {
        CountDownLatch latch = new CountDownLatch(1);
        AtomicReference<Throwable> error = new AtomicReference<>();
        Platform.runLater(() -> {
            try {
                body.run();
            } catch (Throwable t) {
                error.set(t);
            } finally {
                latch.countDown();
            }
        });
        assertTrue(latch.await(30, TimeUnit.SECONDS), "FX body must finish");
        if (error.get() != null) {
            throw new AssertionError(error.get());
        }
    }

    private static int matchesFor(String query, Locale locale) throws Exception {
        AtomicReference<M3DataTable<String>> holder = new AtomicReference<>();
        Locale saved = Locale.getDefault();
        try {
            onFx(() -> {
                Locale.setDefault(locale);
                M3DataTable<String> table = new M3DataTable<>();
                table.getColumns().add(new M3DataTable.Column<String>("Name", s -> s));
                table.getItems().addAll("INFO", "Members");
                new Scene(new StackPane(table));
                holder.set(table);
                table.searchBarForTesting().setQuery(query);
            });
            Thread.sleep(M3DataTable.SEARCH_DEBOUNCE_MILLIS + 250);
            AtomicReference<Integer> visible = new AtomicReference<>();
            onFx(() -> visible.set(holder.get().visibleItemCountForTesting()));
            return visible.get();
        } finally {
            onFx(() -> Locale.setDefault(saved));
        }
    }

    @Test
    void lowercaseQueryFindsAnUppercaseValueInEveryDefaultLocale() throws Exception {
        for (String tag : new String[] {"en-GB", "tr-TR", "az-Latn-AZ", "ar-EG"}) {
            assertEquals(1, matchesFor("info", Locale.forLanguageTag(tag)),
                    "searching \"info\" must find the row \"INFO\" with default locale " + tag);
        }
    }
}
