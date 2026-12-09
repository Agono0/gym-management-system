package com.gym.dao;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.gym.exception.PermissionDeniedException;
import com.gym.model.Customer;
import com.gym.model.Permission;
import com.gym.model.Session;
import com.gym.model.SessionStatus;
import com.gym.model.StaffRole;
import com.gym.model.Trainer;
import com.gym.ui.Data;
import com.gym.ui.SessionContext;
import com.gym.util.DatabaseConnection;
import java.math.BigDecimal;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.Comparator;
import java.util.List;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

class SessionPriceGuardTest {

    private static Path tempDir;

    @BeforeAll
    static void bootstrapSeededDatabase() throws Exception {
        tempDir = Files.createTempDirectory("gym-session-price-test");
        DatabaseConnection.setDbUrl("jdbc:sqlite:"
                + tempDir.resolve("gym.db").toAbsolutePath().toString().replace('\\', '/'));
        Data.ensureReady();
    }

    @AfterEach
    void restoreAdminSession() {
        SessionContext.signedIn("test", StaffRole.ADMIN);
    }

    @AfterAll
    static void releaseDatabase() throws Exception {
        DatabaseConnection.resetDbUrl();
        try (var files = Files.walk(tempDir)) {
            files.sorted(Comparator.reverseOrder()).forEach(file -> file.toFile().delete());
        }
    }

    private static int firstCustomerId() throws Exception {
        List<Customer> customers = new CustomerDao().findAll();
        assertTrue(!customers.isEmpty(), "seeded customers expected");
        return customers.get(0).getId();
    }

    private static int firstTrainerId() throws Exception {
        List<Trainer> trainers = new TrainerDao().findAll();
        assertTrue(!trainers.isEmpty(), "seeded trainers expected");
        return trainers.get(0).getId();
    }

    private static Session bookAtSlotRate(BigDecimal price) throws Exception {
        LocalDate day = LocalDate.now().plusDays(30);
        Session session = new Session(0, firstCustomerId(), firstTrainerId(), day.toString(),
                "07:15", 60, SessionStatus.REQUESTED, null, null, price, null, null);
        return new SessionDao().insert(session);
    }

    @Test
    void theDeskBooksASessionAtTheRateItTypes() throws Exception {
        SessionContext.signedIn("staff member", StaffRole.STAFF);
        BigDecimal rate = new BigDecimal("150.00");
        Session booked = assertDoesNotThrow(() -> bookAtSlotRate(rate));
        assertEquals(0, rate.compareTo(booked.getPrice()), "the booking keeps the rate the desk typed");
        assertEquals(rate.stripTrailingZeros(), new SessionDao().findById(booked.getId())
                .getPrice().stripTrailingZeros());
    }

    @Test
    void staffMayNotMoveThePriceOfASessionAlreadyBooked() throws Exception {
        Session booked = bookAtSlotRate(new BigDecimal("150.00"));
        SessionContext.signedIn("staff member", StaffRole.STAFF);

        Session loaded = new SessionDao().findById(booked.getId());
        loaded.setPrice(new BigDecimal("50.00"));
        PermissionDeniedException refused = assertThrows(PermissionDeniedException.class,
                () -> new SessionDao().update(loaded));
        assertEquals(Permission.PAYMENT_REPRICE, refused.permission());
        assertEquals(0, new BigDecimal("150.00").compareTo(
                new SessionDao().findById(booked.getId()).getPrice()),
                "the refused update must leave the booked price alone");
    }

    @Test
    void staffMayStillChangeASessionWithoutTouchingItsPrice() throws Exception {
        Session booked = bookAtSlotRate(new BigDecimal("150.00"));
        SessionContext.signedIn("staff member", StaffRole.STAFF);

        Session loaded = new SessionDao().findById(booked.getId());
        loaded.setSessionNotes("knee strapped");
        assertDoesNotThrow(() -> new SessionDao().update(loaded));
        assertEquals("knee strapped", new SessionDao().findById(booked.getId()).getSessionNotes());
    }

    @Test
    void aManagerMayMoveThePrice() throws Exception {
        Session booked = bookAtSlotRate(new BigDecimal("150.00"));
        SessionContext.signedIn("manager", StaffRole.MANAGER);

        Session loaded = new SessionDao().findById(booked.getId());
        loaded.setPrice(new BigDecimal("120.00"));
        assertDoesNotThrow(() -> new SessionDao().update(loaded));
        assertEquals(0, new BigDecimal("120.00").compareTo(
                new SessionDao().findById(booked.getId()).getPrice()));
    }
}
