package com.gym.tools;

import com.gym.controller.Screen;
import com.gym.controller.ScreenController;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.PropertyResourceBundle;
import java.util.concurrent.CountDownLatch;
import javafx.application.Platform;

/**
 * Developer tool: {@code FxmlExportMain <outDir> [screenKey...]} writes the FXML of each live
 * screen, plus a warnings report listing everything the exporter could not express.
 */
public final class FxmlExportMain {

    private FxmlExportMain() {
    }

    public static void main(String[] args) throws Exception {
        Path out = Path.of(args[0]);
        Files.createDirectories(out);
        List<Screen> screens = new ArrayList<>();
        if (args.length == 1) {
            screens.addAll(List.of(Screen.values()));
        } else {
            for (int i = 1; i < args.length; i++) {
                screens.add(Screen.byKey(args[i]));
            }
        }
        Map<String, String> keys;
        try (InputStream in = FxmlExportMain.class.getClassLoader()
                .getResourceAsStream("com/gym/i18n/messages.properties")) {
            keys = FxmlExporter.reverseKeys(new PropertyResourceBundle(in));
        }
        Platform.setImplicitExit(false);
        Platform.startup(() -> { });
        StringBuilder report = new StringBuilder();
        for (Screen screen : screens) {
            CountDownLatch done = new CountDownLatch(1);
            Platform.runLater(() -> {
                try {
                    ScreenController controller = screen.create();
                    FxmlExporter ex = new FxmlExporter(controller, keys);
                    String xml = ex.export(controller.getRoot(),
                            controller.getClass().getName());
                    Files.writeString(out.resolve(screen.key() + ".fxml"), xml, StandardCharsets.UTF_8);
                    report.append("== ").append(screen.key()).append(": ")
                            .append(ex.fxIds().size()).append(" fx:ids, ")
                            .append(ex.warnings().size()).append(" warnings\n");
                    for (String w : new java.util.TreeSet<>(ex.warnings())) {
                        report.append("   ").append(w).append('\n');
                    }
                } catch (Throwable t) {
                    report.append("== ").append(screen.key()).append(": FAILED ").append(t).append('\n');
                } finally {
                    done.countDown();
                }
            });
            done.await();
        }
        Files.writeString(out.resolve("EXPORT_REPORT.txt"), report.toString(), StandardCharsets.UTF_8);
        System.out.print(report);
        Platform.exit();
    }
}
