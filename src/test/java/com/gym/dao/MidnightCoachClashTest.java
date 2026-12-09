package com.gym.dao;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.gym.exception.ValidationException;
import com.gym.model.Session;
import com.gym.model.SessionStatus;
import com.gym.ui.Data;
import com.gym.util.DatabaseConnection;
import java.math.BigDecimal;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.Comparator;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

class MidnightCoachClashTest {

    private static Path tempDir;

    @BeforeAll
    static void bootstrapSeededDatabase() throws Exception {
        tempDir = Files.createTempDirectory("gym-midnight-clash-test");
        DatabaseConnection.setDbUrl("jdbc:sqlite:"
                + tempDir.resolve("gym.db").toAbsolutePath().toString().replace('\\', '/'));
        Data.ensureReady();
    }

    @AfterAll
    static void releaseDatabase() throws Exception {
        DatabaseConnection.resetDbUrl();
        try (var files = Files.walk(tempDir)) {
            files.sorted(Comparator.reverseOrder()).forEach(file -> file.toFile().delete());
        }
    }

    private static Session adHoc(SessionDao dao, int customerId, int trainerId, String day,
                                 String start, int minutes) throws Exception {
        return dao.insert(new Session(0, customerId, trainerId, day, start, minutes,
                SessionStatus.CONFIRMED, null, null, new BigDecimal("40.00"), null, "ad-hoc"));
    }

    @Test
    void aLateSessionThatRunsPastMidnightBlocksTheCoachEarlyNextMorning() throws Exception {
        SessionDao dao = new SessionDao();
        int trainerId = new TrainerDao().findAll().get(0).getId();
        int a = new CustomerDao().findAll().get(0).getId();
        int b = new CustomerDao().findAll().get(1).getId();
        LocalDate day = LocalDate.now().plusDays(160);

        Session late = adHoc(dao, a, trainerId, day.toString(), "23:30", 90);

        ValidationException refused = assertThrows(ValidationException.class,
                () -> adHoc(dao, b, trainerId, day.plusDays(1).toString(), "00:15", 60));
        assertTrue(refused.getMessage().contains("Session #" + late.getId()), refused.getMessage());
    }

    @Test
    void anEarlySessionThatEndsAfterTheNextDaysLateOneStartsIsRefusedToo() throws Exception {
        SessionDao dao = new SessionDao();
        int trainerId = new TrainerDao().findAll().get(0).getId();
        int a = new CustomerDao().findAll().get(0).getId();
        int b = new CustomerDao().findAll().get(1).getId();
        LocalDate day = LocalDate.now().plusDays(170);

        adHoc(dao, a, trainerId, day.plusDays(1).toString(), "00:15", 60);

        assertThrows(ValidationException.class,
                () -> adHoc(dao, b, trainerId, day.toString(), "23:30", 90));
    }
}
