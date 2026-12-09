import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.security.CodeSource;
import java.util.Arrays;

/**
 * نقطة تشغيل التطبيق: اضغط Run على هذا الملف من أي IDE.
 *
 * <p>The application itself is a JavaFX program ({@code com.gym.GymApp}), and a class that
 * extends {@code Application} cannot be started directly from a plain classpath ("JavaFX
 * runtime components are missing"). This launcher is a plain class, so
 * {@code Application.launch(...)} from here starts the real app with the JavaFX jars in
 * {@code lib/} as ordinary classpath libraries: no module path, no VM options, no Gradle.
 */
public class main {

    public static void main(String[] args) {
        try {
            Class.forName("javafx.application.Application");
        } catch (ClassNotFoundException missing) {
            System.out.println("JavaFX is not on the classpath.");
            System.out.println("Add every jar in submission/lib to the project's libraries "
                    + "(IntelliJ / Eclipse / VS Code project files are included).");
            return;
        }
        pinDatabase();
        // The real entry point asks for the splash and the sign-in gate through this argument;
        // the launcher passes it so pressing Run opens the same sign-in screen as the Gradle run.
        String[] launched = Arrays.copyOf(args, args.length + 1);
        launched[args.length] = "--launch-gates";
        javafx.application.Application.launch(com.gym.GymApp.class, launched);
    }

    /**
     * Keeps {@code gym.db} next to this file whatever working directory the IDE starts the
     * program in, so the seeded demo database is the one that opens. Falls back to the working
     * directory when this file is not found beside the compiled classes.
     */
    private static void pinDatabase() {
        try {
            CodeSource source = main.class.getProtectionDomain().getCodeSource();
            if (source == null || source.getLocation() == null) {
                return;
            }
            Path dir = Paths.get(source.getLocation().toURI());
            for (int up = 0; up < 6 && dir != null; up++) {
                if (Files.exists(dir.resolve("main.java")) || Files.exists(dir.resolve("gym.db"))) {
                    Path db = dir.resolve("gym.db").toAbsolutePath();
                    com.gym.util.DatabaseConnection.setDbUrl("jdbc:sqlite:" + db);
                    System.out.println("[gym] database: " + db);
                    return;
                }
                dir = dir.getParent();
            }
        } catch (Exception ignored) {
            // Any surprise here just leaves the default working-directory gym.db in place.
        }
    }
}
