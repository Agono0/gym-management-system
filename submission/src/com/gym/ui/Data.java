package com.gym.ui;

import com.gym.dao.AdministratorDao;
import com.gym.exception.DatabaseException;
import com.gym.exception.ValidationException;
import com.gym.model.Administrator;
import com.gym.model.StaffRole;
import com.gym.util.DatabaseConnection;
import javafx.application.Platform;
import javafx.collections.ObservableList;
import javafx.concurrent.Task;
import javafx.scene.Node;
import javafx.scene.layout.Pane;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

public final class Data {

    @FunctionalInterface
    public interface ThrowingSupplier<T> {
        T get() throws Exception;
    }

    private static final String LOAD_GENERATION_KEY = "com.gym.ui.Data.loadGeneration";

    private Data() {
    }

    public static synchronized void ensureReady() throws DatabaseException, ValidationException {
        DatabaseConnection.initializeDatabase();
        boolean bootstrap = SessionContext.role() == null;
        if (bootstrap) {
            SessionContext.signedIn("bootstrap", com.gym.model.StaffRole.ADMIN);
        }
        try {
            DemoSeeder.seedIfEmpty();
            // Every screen that reads sessions passes through here, so this is where the ones
            // that are already over get closed: a confirmed session whose start time plus
            // duration has gone by is completed instead of staying "on" until somebody clicks.
            new com.gym.dao.SessionDao().completeSessionsThatHaveEnded(java.time.LocalDateTime.now());
        } finally {
            if (bootstrap) {
                SessionContext.signedOut();
            }
        }
    }

    public static <T> void loadAsync(Pane contentHost, ThrowingSupplier<T> work,
                                     Consumer<T> onSuccess, Consumer<Exception> onError) {
        if (!Platform.isFxApplicationThread()) {
            throw new IllegalStateException(
                    "Data.loadAsync must be called on the JavaFX Application Thread");
        }
        int generation = nextGeneration(contentHost);
        ObservableList<Node> children = contentHost.getChildren();
        List<Node> saved = new ArrayList<>(children);
        children.setAll(UiKit.loadingState());

        Task<T> task = new Task<>() {
            @Override
            protected T call() throws Exception {
                return work.get();
            }
        };
        task.setOnSucceeded(event -> {
            if (isStale(contentHost, generation)) {
                return;
            }
            children.setAll(saved);
            onSuccess.accept(task.getValue());
        });
        task.setOnFailed(event -> {
            if (isStale(contentHost, generation)) {
                return;
            }
            children.setAll(saved);
            Throwable failure = task.getException();
            onError.accept(failure instanceof Exception exception
                    ? exception : new IllegalStateException(failure));
        });
        Thread thread = new Thread(task, "gym-data-load");
        thread.start();
    }

    public static <T> void loadInPlace(Pane host, ThrowingSupplier<T> work,
                                       Consumer<T> onSuccess, Consumer<Exception> onError) {
        if (!Platform.isFxApplicationThread()) {
            throw new IllegalStateException(
                    "Data.loadInPlace must be called on the JavaFX Application Thread");
        }
        int generation = nextGeneration(host);
        Task<T> task = new Task<>() {
            @Override
            protected T call() throws Exception {
                return work.get();
            }
        };
        task.setOnSucceeded(event -> {
            if (isStale(host, generation)) {
                return;
            }
            onSuccess.accept(task.getValue());
        });
        task.setOnFailed(event -> {
            if (isStale(host, generation)) {
                return;
            }
            Throwable failure = task.getException();
            onError.accept(failure instanceof Exception exception
                    ? exception : new IllegalStateException(failure));
        });
        Thread thread = new Thread(task, "gym-data-load");
        thread.start();
    }

    public static <T> void submit(ThrowingSupplier<T> work, Consumer<T> onSuccess,
                                  Consumer<Exception> onError) {
        if (!Platform.isFxApplicationThread()) {
            throw new IllegalStateException(
                    "Data.submit must be called on the JavaFX Application Thread");
        }
        Task<T> task = new Task<>() {
            @Override
            protected T call() throws Exception {
                return work.get();
            }
        };
        task.setOnSucceeded(event -> onSuccess.accept(task.getValue()));
        task.setOnFailed(event -> {
            Throwable failure = task.getException();
            onError.accept(failure instanceof Exception exception
                    ? exception : new IllegalStateException(failure));
        });
        Thread thread = new Thread(task, "gym-data-write");
        thread.start();
    }

    public record AuthResult(Status kind, String fullName, StaffRole role, String error,
                             Integer administratorId) {

        public AuthResult(Status kind, String fullName, StaffRole role, String error) {
            this(kind, fullName, role, error, null);
        }

        public enum Status { OK, INVALID_CREDENTIALS, INACTIVE }
    }

    public static AuthResult authenticate(String username, String password)
            throws DatabaseException, ValidationException {
        ensureReady();
        String trimmed = username == null ? "" : username.trim();
        if (trimmed.isEmpty() || password == null || password.isEmpty()) {
            return new AuthResult(AuthResult.Status.INVALID_CREDENTIALS, null, null,
                    "Enter your username and password to continue.");
        }
        Administrator admin = new AdministratorDao().findByUsername(trimmed);
        if (admin == null || admin.getPasswordHash() == null) {
            return new AuthResult(AuthResult.Status.INVALID_CREDENTIALS, null, null,
                    "Wrong username or password.");
        }
        String stored = admin.getPasswordHash();
        if (com.gym.util.Passwords.isHashed(stored)) {
            if (!com.gym.util.Passwords.verify(password.toCharArray(), stored)) {
                return new AuthResult(AuthResult.Status.INVALID_CREDENTIALS, null, null,
                        "Wrong username or password.");
            }
        } else {
            if (!stored.equals(password)) {
                return new AuthResult(AuthResult.Status.INVALID_CREDENTIALS, null, null,
                        "Wrong username or password.");
            }
            String upgraded = com.gym.util.Passwords.hash(password.toCharArray());
            new AdministratorDao().upgradeLegacyPasswordHash(admin.getId(), stored, upgraded);
            admin.setPasswordHash(upgraded);
        }
        if (!admin.isActive()) {
            return new AuthResult(AuthResult.Status.INACTIVE, null, admin.getRole(),
                    "This account is inactive, so it cannot sign in (rule 16).");
        }
        return new AuthResult(AuthResult.Status.OK, admin.getFullName(), admin.getRole(), null,
                admin.getId());
    }

    private static int nextGeneration(Pane contentHost) {
        Object current = contentHost.getProperties().get(LOAD_GENERATION_KEY);
        int generation = current instanceof Integer integer ? integer : 0;
        generation++;
        contentHost.getProperties().put(LOAD_GENERATION_KEY, generation);
        return generation;
    }

    private static boolean isStale(Pane contentHost, int generation) {
        Object current = contentHost.getProperties().get(LOAD_GENERATION_KEY);
        return !(current instanceof Integer integer) || integer != generation;
    }
}
