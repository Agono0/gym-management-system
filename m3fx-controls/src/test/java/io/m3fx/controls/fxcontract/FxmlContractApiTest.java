package io.m3fx.controls.fxcontract;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.m3fx.controls.chart.*;
import io.m3fx.controls.data.M3StatCard;
import io.m3fx.controls.icon.M3Icon;
import io.m3fx.controls.menu.M3Select;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import javafx.application.Platform;
import javafx.beans.DefaultProperty;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/** Locks the bean-style API FXML needs: no-arg ctors, aliases and default properties. */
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

    @Test
    void modelClassesHaveNoArgConstructors() {
        assertNotNull(new M3DataPoint());
        assertNotNull(new M3DataSeries());
        assertNotNull(new M3FunnelStage());
        assertNotNull(new M3ScatterPoint());
        assertNotNull(new M3ScatterSeries());
    }

    @Test
    void defaultPropertiesAreDeclared() {
        assertEquals("data", M3DataSeries.class.getAnnotation(DefaultProperty.class).value());
        assertEquals("data", M3ScatterSeries.class.getAnnotation(DefaultProperty.class).value());
        assertEquals("stages", M3FunnelChart.class.getAnnotation(DefaultProperty.class).value());
        assertEquals("series", M3BarChart.class.getAnnotation(DefaultProperty.class).value());
        assertEquals("options", M3Select.class.getAnnotation(DefaultProperty.class).value());
    }

    @Test
    void aliasesShareState() throws Throwable {
        CountDownLatch l = new CountDownLatch(1);
        Throwable[] err = new Throwable[1];
        Platform.runLater(() -> {
            try {
                M3StatCard c = new M3StatCard();
                c.setLabel("Members");
                c.setDelta("+4%");
                assertEquals("Members", c.getTitle());
                assertEquals("+4%", c.getBadge());
                M3Icon i = new M3Icon();
                i.setName("no-such-icon-name");
                assertEquals("no-such-icon-name", i.getSymbolName());
                i.setSize(40);
                assertEquals(40, i.getPrefWidth());
                M3Select<String> s = new M3Select<>();
                s.getOptions().add("Monthly");
                assertEquals(1, s.getItems().size());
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

    /** Runs on the FX thread; rethrows failures. */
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
    void statCardAliasPropertiesAreWritableNotifiedAndInSync() throws Throwable {
        fx(() -> {
            M3StatCard c = new M3StatCard();
            int[] fired = new int[3];
            c.titleProperty().addListener((o, a, b) -> fired[0]++);
            c.deltaTextProperty().addListener((o, a, b) -> fired[1]++);
            c.labelProperty().addListener((o, a, b) -> fired[2]++);
            c.setLabel("A");
            assertEquals("A", c.getTitle());
            assertEquals(1, fired[0]);
            assertEquals(1, fired[2]);
            c.setTitle("B");
            assertEquals("B", c.getLabel());
            c.setDelta("+1%");
            assertEquals("+1%", c.getDeltaText());
            assertEquals("+1%", c.getBadge());
            c.setBadge("+2%");
            assertEquals("+2%", c.getDelta());
            assertEquals(2, fired[1]);
            assertSame(c.deltaTextProperty(), c.badgeProperty());
            assertSame(c.deltaTextProperty(), c.deltaProperty());
            assertSame(c.titleProperty(), c.labelProperty());
        });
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
            // unknown names never throw and still notify
            i.setName("no-such-icon");
            assertEquals(3, fired[0]);
            assertEquals("unknown icon: no-such-icon", i.getAccessibleText());
        });
    }

    @Test
    void seriesAliasIsTheSameNotifiedListAndSelectOptionsAreLive() throws Throwable {
        fx(() -> {
            M3BarChart bar = new M3BarChart();
            int[] fired = new int[1];
            bar.getSeriesList().addListener((javafx.collections.ListChangeListener<M3DataSeries>) c -> fired[0]++);
            assertSame(bar.getSeriesList(), bar.getSeries());
            bar.getSeries().add(new M3DataSeries());
            assertEquals(1, fired[0]);
            assertEquals(1, bar.getSeriesList().size());
            for (Object chart : new Object[] {new M3SplineChart(), new M3RadarChart()}) {
                if (chart instanceof M3SplineChart sp) {
                    assertSame(sp.getSeriesList(), sp.getSeries());
                } else if (chart instanceof M3RadarChart ra) {
                    assertSame(ra.getSeriesList(), ra.getSeries());
                }
            }
            M3ScatterPlot sc = new M3ScatterPlot();
            assertSame(sc.getSeriesList(), sc.getSeries());
            M3Select<String> sel = new M3Select<>();
            int[] items = new int[1];
            sel.getItems().addListener((javafx.collections.ListChangeListener<String>) c -> items[0]++);
            sel.getOptions().addAll("Monthly", "Yearly");
            assertEquals(1, items[0]);
            assertSame(sel.getItems(), sel.getOptions());
            M3DataSeries ds = new M3DataSeries();
            ds.getData().add(new M3DataPoint());
            assertFalse(ds.getData().isEmpty());
            M3DataPoint p = new M3DataPoint();
            double[] v = new double[1];
            p.valueProperty().addListener((o, a, b) -> v[0] = b.doubleValue());
            p.setValue(7);
            assertEquals(7, v[0]);
        });
    }
}
