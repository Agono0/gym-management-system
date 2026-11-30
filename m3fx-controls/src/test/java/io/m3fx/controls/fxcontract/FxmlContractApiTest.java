package io.m3fx.controls.fxcontract;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.m3fx.controls.card.M3Card;
import io.m3fx.controls.icon.M3Icon;
import io.m3fx.controls.menu.M3Select;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import javafx.application.Platform;
import javafx.beans.DefaultProperty;
import javafx.scene.control.Label;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/** Locks the writable, notified behavior of the API additions (M3Icon, M3Select, M3Card). */
class FxmlContractApiTest {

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

    private static void fx(Runnable r) throws Throwable {
        CountDownLatch l = new CountDownLatch(1);
        Throwable[] err = new Throwable[1];
        Platform.runLater(() -> {
            try {
                r.run();
            } catch (Throwable t) {
                err[0] = t;
            } finally {
                l.countDown();
            }
        });
        assertTrue(l.await(10, TimeUnit.SECONDS));
        if (err[0] != null) {
            throw err[0];
        }
    }

    @Test
    void defaultPropertiesAreDeclared() {
        assertEquals("options", M3Select.class.getAnnotation(DefaultProperty.class).value());
        assertEquals("content", M3Card.class.getAnnotation(DefaultProperty.class).value());
    }

    @Test
    void iconNameAndSizePropertiesAreNotifiedAndInSync() throws Throwable {
        fx(() -> {
            M3Icon i = new M3Icon();
            int[] fired = new int[2];
            i.symbolNameProperty().addListener((o, a, b) -> fired[0]++);
            i.sizeProperty().addListener((o, a, b) -> fired[1]++);
            i.setName("menu");
            assertEquals("menu", i.getSymbolName());
            assertEquals(1, fired[0]);
            i.setSymbolName("check");
            assertEquals("check", i.getName());
            assertSame(i.symbolNameProperty(), i.nameProperty());
            i.setSize(40);
            assertEquals(1, fired[1]);
            assertEquals(40, i.getSize());
            assertEquals(40, i.getMinWidth());
            assertEquals(40, i.getMaxHeight());
            i.setName("no-such-icon");
            assertEquals(3, fired[0]);
            assertEquals("unknown icon: no-such-icon", i.getAccessibleText());
        });
    }

    @Test
    void selectOptionsAreALiveNotifiedViewOfItems() throws Throwable {
        fx(() -> {
            M3Select<String> sel = new M3Select<>();
            int[] items = new int[1];
            sel.getItems().addListener((javafx.collections.ListChangeListener<String>) c -> items[0]++);
            sel.getOptions().addAll("Monthly", "Yearly");
            assertEquals(1, items[0]);
            assertSame(sel.getItems(), sel.getOptions());
        });
    }

    @Test
    void cardContentIsWritableAndNotified() throws Throwable {
        fx(() -> {
            M3Card card = new M3Card();
            int[] fired = new int[1];
            card.contentProperty().addListener((o, a, b) -> fired[0]++);
            Label l = new Label("x");
            card.setContent(l);
            assertEquals(1, fired[0]);
            assertSame(l, card.getContent());
        });
    }

    @Test
    void iconSizeAppliesToEveryChildKind() throws Throwable {
        fx(() -> {
            M3Icon svg = M3Icon.symbol("menu");
            svg.setSize(48);
            assertEquals(2.0, svg.getChildren().get(0).getScaleX());
            M3Icon glyph = M3Icon.ofGlyph("A");
            glyph.setSize(48);
            assertEquals(2.0, glyph.getChildren().get(0).getScaleX());
            assertEquals(2.0, glyph.getChildren().get(0).getScaleY());
            M3Icon custom = new M3Icon();
            custom.setSize(12);
            Label own = new Label("x");
            custom.getChildren().add(own); // added after the size was set
            assertEquals(0.5, own.getScaleX());
            custom.setSize(24);
            assertEquals(1.0, own.getScaleX());
            // re-rendering keeps the size
            svg.setName("check");
            assertEquals(2.0, svg.getChildren().get(0).getScaleX());
        });
    }
}
