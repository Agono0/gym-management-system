package io.m3fx.controls.layout;

import static org.junit.jupiter.api.Assertions.*;

import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import javafx.application.Platform;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import io.m3fx.controls.nav.M3NavDestination;
import io.m3fx.controls.nav.M3NavigationBar;
import io.m3fx.controls.nav.M3NavigationDrawer;
import io.m3fx.controls.nav.M3NavigationRail;
import java.util.List;
import javafx.scene.layout.Region;

/** The scaffold picks bar/rail/drawer from its width and keeps the selection in sync. */
class M3AdaptiveScaffoldTest {

    private static List<M3NavDestination> dests() {
        return List.of(
                new M3NavDestination("A", Region::new, Region::new),
                new M3NavDestination("B", Region::new, Region::new),
                new M3NavDestination("C", Region::new, Region::new));
    }

    @Test
    void widthSelectsSizeClassAndNavigationPlacement() throws Throwable {
        onFx(() -> {
            M3AdaptiveScaffold s = new M3AdaptiveScaffold();
            s.setDestinations(dests());
            s.resize(1000, 700);
            assertEquals(WindowSizeClass.EXPANDED, s.getSizeClass());
            assertInstanceOf(M3NavigationDrawer.class, s.getLeft());
            s.resize(700, 700);
            assertEquals(WindowSizeClass.MEDIUM, s.getSizeClass());
            assertInstanceOf(M3NavigationRail.class, s.getLeft());
            assertNull(s.getBottom());
            s.resize(400, 700);
            assertEquals(WindowSizeClass.COMPACT, s.getSizeClass());
            assertInstanceOf(M3NavigationBar.class, s.getBottom());
            assertNull(s.getLeft());
        });
    }

    @Test
    void selectedIndexSurvivesLayoutSwitchAndFollowsTheNav() throws Throwable {
        onFx(() -> {
            M3AdaptiveScaffold s = new M3AdaptiveScaffold();
            s.setDestinations(dests());
            s.resize(1000, 700);
            s.setSelectedIndex(2);
            s.resize(400, 700);
            M3NavigationBar bar = (M3NavigationBar) s.getBottom();
            assertEquals(2, bar.getSelectedIndex(), "selection carried into the new nav");
            bar.setSelectedIndex(1);
            assertEquals(1, s.getSelectedIndex(), "nav writes back to the scaffold");
        });
    }

    @Test
    void emptyDestinationsShowNoNavAndNullListIsSafe() throws Throwable {
        onFx(() -> {
            M3AdaptiveScaffold s = new M3AdaptiveScaffold();
            s.resize(400, 700);
            assertNull(s.getBottom());
            s.setDestinations(dests());
            assertNotNull(s.getBottom());
            s.setDestinations(null);
            assertNull(s.getBottom());
            assertTrue(s.getDestinations().isEmpty());
        });
    }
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

    private interface Body {
        void run() throws Exception;
    }

    private static void onFx(Body b) throws Throwable {
        CountDownLatch l = new CountDownLatch(1);
        Throwable[] err = new Throwable[1];
        Platform.runLater(() -> {
            try {
                b.run();
            } catch (Throwable x) {
                err[0] = x;
            } finally {
                l.countDown();
            }
        });
        assertTrue(l.await(20, TimeUnit.SECONDS));
        if (err[0] != null) {
            throw err[0];
        }
    }
}
