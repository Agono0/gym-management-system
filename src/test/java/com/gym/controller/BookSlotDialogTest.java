package com.gym.controller;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.gym.dao.TrainerAvailabilityDao;
import com.gym.dao.TrainerDao;
import com.gym.model.AvailabilityStatus;
import com.gym.model.StaffRole;
import com.gym.model.Trainer;
import com.gym.model.TrainerAvailability;
import com.gym.ui.I18n;
import com.gym.ui.SessionContext;
import com.gym.util.DatabaseConnection;
import java.math.BigDecimal;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import java.util.function.BooleanSupplier;
import java.util.function.Supplier;
import javafx.application.Platform;
import javafx.event.Event;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.Label;
import javafx.scene.input.MouseButton;
import javafx.scene.input.MouseEvent;
import javafx.stage.Stage;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class BookSlotDialogTest {

    private Path databaseFile;
    private final LocalDate monday = LocalDate.now().with(DayOfWeek.MONDAY);

    @BeforeAll
    static void startToolkit() throws Exception {
        CompletableFuture<Void> started = new CompletableFuture<>();
        try {
            Platform.setImplicitExit(false);
            Platform.startup(() -> started.complete(null));
        } catch (IllegalStateException alreadyRunning) {
            started.complete(null);
        }
        started.get(30, TimeUnit.SECONDS);
    }

    @BeforeEach
    void freshDatabase() throws Exception {
        databaseFile = Files.createTempFile("book-slot-", ".db");
        DatabaseConnection.setDbUrl("jdbc:sqlite:" + databaseFile);
        DatabaseConnection.initializeDatabase();
        SessionContext.signedIn("Nour El-Sayed", StaffRole.ADMIN);
        I18n.setLocale(java.util.Locale.ENGLISH);
    }

    @AfterEach
    void dropDatabase() throws Exception {
        SessionContext.signedOut();
        DatabaseConnection.resetDbUrl();
        Files.deleteIfExists(databaseFile);
    }

    private static <T> T fx(Supplier<T> action) throws Exception {
        CompletableFuture<T> result = new CompletableFuture<>();
        Platform.runLater(() -> {
            try {
                result.complete(action.get());
            } catch (Throwable failure) {
                result.completeExceptionally(failure);
            }
        });
        return result.get(30, TimeUnit.SECONDS);
    }

    private static void await(BooleanSupplier condition, String message) throws Exception {
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(30);
        while (System.nanoTime() < deadline) {
            if (fx(condition::getAsBoolean)) {
                return;
            }
            Thread.sleep(50);
        }
        throw new AssertionError(message);
    }

    private record Open(ScheduleController controller, Parent root, Stage stage,
                        TrainerAvailability closedSlot) {

        Node body() {
            return root.lookup("#slotPickerBody");
        }

        Node coachRow() {
            return root.lookup("#slotPickerCoaches");
        }

        Node dayRow() {
            return root.lookup("#slotPickerDays");
        }

        Node rows() {
            return root.lookup("#slotPickerRows");
        }

        io.m3fx.controls.textfield.M3TextField search() {
            return (io.m3fx.controls.textfield.M3TextField) root.lookup("#slotPickerSearch");
        }

        List<String> rowIds() {
            List<String> ids = new ArrayList<>();
            Node container = rows();
            if (container instanceof javafx.scene.Parent parent) {
                for (Node child : parent.getChildrenUnmodifiable()) {
                    if (child.getId() != null && child.getId().startsWith("slotPickerRow")) {
                        ids.add(child.getId());
                    }
                }
            }
            return ids;
        }

        void close() {
            stage.hide();
        }
    }

    private List<TrainerAvailability> seedTheWeek() throws Exception {
        com.gym.ui.Data.ensureReady();
        List<Trainer> trainers = new TrainerDao().findAll();
        Trainer host = trainers.get(0);
        TrainerAvailabilityDao dao = new TrainerAvailabilityDao();
        TrainerAvailability closed = dao.insert(new TrainerAvailability(0, host.getId(),
                monday.toString(), "06:00", "06:30", 2, AvailabilityStatus.CLOSED));
        new TrainerDao().insert(new Trainer(0, "Karim Adel", "01000000012",
                "", "Mobility", 2, "", monday.minusYears(1).toString(), new BigDecimal("150")));
        List<TrainerAvailability> seeded = new ArrayList<>();
        seeded.add(closed);
        return seeded;
    }

    private Open openTheChooser(String typedSearch) throws Exception {
        List<TrainerAvailability> slots = seedTheWeek();
        ScheduleController controller = fx(() -> (ScheduleController) Screen.SCHEDULE.create());
        Parent root = controller.getRoot();
        Stage stage = fx(() -> {
            Stage window = new Stage();
            window.setScene(new Scene(root, 1400, 900));
            window.show();
            return window;
        });
        await(() -> root.lookup("#actionSplitButton") != null, "the schedule screen is up");
        await(() -> !controller.getTrainerListView().getItems().isEmpty(),
                "the week's coaches and slots are loaded before anything is booked");
        fx(() -> {
            controller.openSlotPickerForCapture(typedSearch);
            return null;
        });
        await(() -> root.lookup("#slotPickerBody") != null, "Book Slot opens the chooser");
        fx(() -> {
            root.applyCss();
            root.layout();
            return null;
        });
        return new Open(controller, root, stage, slots.get(0));
    }

    private static List<String> chipLabels(Node row) {
        List<String> names = new ArrayList<>();
        if (row instanceof javafx.scene.Parent parent) {
            for (Node child : parent.getChildrenUnmodifiable()) {
                if (child instanceof javafx.scene.control.Labeled labeled
                        && labeled.getText() != null) {
                    names.add(labeled.getText());
                }
            }
        }
        return names;
    }

    private static List<String> popupMenuLabels() {
        List<String> labels = new ArrayList<>();
        for (javafx.stage.Window window : javafx.stage.Window.getWindows()) {
            if (!window.isShowing() || window.getScene() == null) {
                continue;
            }
            Node menu = window.getScene().getRoot().lookup(".m3-menu");
            if (menu instanceof javafx.scene.Parent parent) {
                for (Node node : parent.lookupAll(".label")) {
                    if (node instanceof Label label && label.getText() != null) {
                        labels.add(label.getText());
                    }
                }
            }
        }
        return labels;
    }

    private static void clickRow(Open open, String id) throws Exception {
        Node row = fx(() -> open.root().lookup("#" + id));
        assertNotNull(row, "the row " + id + " is on screen");
        fx(() -> {
            Event.fireEvent(row, new MouseEvent(MouseEvent.MOUSE_CLICKED, 5, 5, 5, 5,
                    MouseButton.PRIMARY, 1, false, false, false, false, true, false, false,
                    true, false, false, null));
            return null;
        });
        Thread.sleep(200);
    }

    @Test
    void theChooserAsksForTheCoachThenTheDayAndHidesCoachesWithNothingOpen() throws Exception {
        Open open = openTheChooser(null);
        try {
            List<String> coachLabels = fx(() -> chipLabels(open.coachRow()));
            assertFalse(coachLabels.isEmpty(), "the chooser offers the coaches who have room");
            assertTrue(!coachLabels.contains("Karim Adel"),
                    "the coach with nothing bookable is not offered, got: " + coachLabels);
            assertTrue(fx(() -> !chipLabels(open.dayRow()).isEmpty()),
                    "the days offered are the days that coach still has room on");

            List<String> ids = fx(open::rowIds);
            assertFalse(ids.isEmpty(), "the first day shows the times that are left");
            assertTrue(!ids.contains("slotPickerRow" + open.closedSlot().getId()),
                    "a closed slot is never offered, got: " + ids);

            Label fill = fx(() -> (Label) ((javafx.scene.Parent) open.rows().lookup(".slot-picker-row")
                    .lookup(".body-small")));
            assertTrue(fill.getText().contains("of ") && fill.getText().contains("spots booked"),
                    "the fill is written in words, got: " + fill.getText());
        } finally {
            fx(() -> {
                open.close();
                return null;
            });
        }
    }

    @Test
    void theSearchNarrowsWhatIsLeftByTimeAndByCoach() throws Exception {
        Open open = openTheChooser(null);
        try {
            List<String> before = fx(open::rowIds);
            String firstRow = before.get(0);
            Node row = fx(() -> open.root().lookup("#" + firstRow));
            String time = fx(() -> ((Label) row.lookup(".title-medium")).getText());

            fx(() -> {
                open.search().setText(time);
                return null;
            });
            Thread.sleep(150);
            assertEquals(List.of(firstRow), fx(open::rowIds),
                    "typing a time leaves only that time");

            fx(() -> {
                open.search().setText("zzz no such thing");
                return null;
            });
            Thread.sleep(150);
            assertTrue(fx(open::rowIds).isEmpty(), "a search that matches nothing empties the list");

            List<String> coachNames = fx(() -> chipLabels(open.coachRow()));
            assertTrue(coachNames.size() > 1, "the chooser offers more than one coach here");
            String otherCoach = coachNames.get(1);
            fx(() -> {
                open.search().setText(otherCoach);
                return null;
            });
            Thread.sleep(150);
            List<String> afterCoach = fx(open::rowIds);
            assertFalse(afterCoach.isEmpty(),
                    "typing a coach's name moves the chooser to that coach, got: " + afterCoach);
            String shownCoach = fx(() -> ((Label) open.root().lookup("#" + afterCoach.get(0))
                    .lookup(".body-small")).getText());
            assertTrue(shownCoach.startsWith(otherCoach),
                    "the rows are that coach's times, got: " + shownCoach);

            fx(() -> {
                open.search().setText("");
                return null;
            });
            Thread.sleep(150);
            assertFalse(fx(open::rowIds).isEmpty(),
                    "clearing the search brings the times back");
        } finally {
            fx(() -> {
                open.close();
                return null;
            });
        }
    }

    @Test
    void aChosenRowClosesTheChooserAndOpensTheMemberField() throws Exception {
        Open open = openTheChooser(null);
        try {
            String firstRow = fx(open::rowIds).get(0);
            clickRow(open, firstRow);
            await(() -> open.body() == null, "choosing a time closes the chooser");
            await(() -> open.root().lookup("#bookingMemberSearch") != null,
                    "the member is chosen from a search field");
            assertTrue(fx(() -> open.root().lookupAll("#bookingMemberMatches .slot-picker-row")
                    .size()) > 0, "the field lists members to pick from");
        } finally {
            fx(() -> {
                open.close();
                return null;
            });
        }
    }

    @Test
    void theMemberFieldSearchesByNameAndPhoneAndEnterBooks() throws Exception {
        Open open = openTheChooser(null);
        try {
            clickRow(open, fx(open::rowIds).get(0));
            await(() -> open.root().lookup("#bookingMemberSearch") != null,
                    "the member step has its search field");
            io.m3fx.controls.textfield.M3TextField field =
                    fx(() -> (io.m3fx.controls.textfield.M3TextField)
                            open.root().lookup("#bookingMemberSearch"));

            String name = fx(() -> ((Label) open.root()
                    .lookupAll("#bookingMemberMatches .slot-picker-row").iterator().next()
                    .lookup(".body-medium")).getText());
            String phone = fx(() -> ((Label) open.root()
                    .lookupAll("#bookingMemberMatches .slot-picker-row").iterator().next()
                    .lookup(".body-small")).getText());

            fx(() -> {
                field.setText(name);
                return null;
            });
            Thread.sleep(150);
            assertTrue(fx(() -> open.root().lookupAll("#bookingMemberMatches .slot-picker-row")
                    .size()) >= 1, "a name finds its member");

            fx(() -> {
                field.setText(phone);
                return null;
            });
            Thread.sleep(150);
            assertTrue(fx(() -> open.root().lookupAll("#bookingMemberMatches .slot-picker-row")
                    .size()) >= 1, "a phone number finds its member");

            fx(() -> {
                field.setText("nobody called this");
                return null;
            });
            Thread.sleep(150);
            assertTrue(fx(() -> open.root().lookupAll("#bookingMemberMatches .slot-picker-row")
                    .isEmpty()), "a search that matches nothing lists nothing");
            assertTrue(fx(() -> open.root().lookup("#bookingMemberMatches").lookup(".body-small")
                    != null), "and it says so instead of showing a blank box");

            fx(() -> {
                ((io.m3fx.controls.iconbutton.M3IconButton) open.root()
                        .lookup("#bookingMemberClear")).activate();
                return null;
            });
            Thread.sleep(150);
            assertTrue(fx(() -> field.getText().isEmpty()), "the clear button empties the field");
            assertTrue(fx(() -> open.root().lookupAll("#bookingMemberMatches .slot-picker-row")
                    .size()) > 0, "and the members come back");

            fx(() -> {
                field.setText(name);
                return null;
            });
            Thread.sleep(150);
            fx(() -> {
                field.getInput().fireEvent(new javafx.scene.input.KeyEvent(
                        javafx.scene.input.KeyEvent.KEY_PRESSED, "", "",
                        javafx.scene.input.KeyCode.ENTER, false, false, false, false));
                return null;
            });
            Thread.sleep(300);
            assertNull(fx(() -> open.root().lookup("#bookingMemberSearch")),
                    "Enter on a match moves on to the booking");
            await(() -> open.root().lookup("#bookingDateField") != null,
                    "the booking dialog is what opens next");
        } finally {
            fx(() -> {
                open.close();
                return null;
            });
        }
    }
}
