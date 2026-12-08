package com.gym.dao;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.gym.exception.ValidationException;
import com.gym.model.AvailabilityStatus;
import com.gym.model.Customer;
import com.gym.model.Session;
import com.gym.model.SessionStatus;
import com.gym.model.Trainer;
import com.gym.model.TrainerAvailability;
import com.gym.ui.Data;
import com.gym.util.DatabaseConnection;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.Comparator;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/**
 * A slot a member is booked into refuses to be deleted, and says who is booked.
 *
 * The delete used to be a plain {@code DELETE}: the sessions kept their {@code availability_id},
 * pointed at a slot that no longer existed, and every later status change on them failed in
 * {@code SessionDao.requireSlotHasRoom}. Rule 4's shape - a row something else still depends on
 * refuses to go - now covers this too, and the refusal names the sessions so the operator knows
 * what to cancel or move. Cancelling a member's session is not a side effect of editing a coach's
 * hours, so the delete is refused rather than cascaded.
 */
class AvailabilitySlotDeleteGuardTest {

    private static Path tempDir;

    @BeforeAll
    static void bootstrapSeededDatabase() throws Exception {
        tempDir = Files.createTempDirectory("gym-slot-delete-guard-test");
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

    @Test
    void aSlotHoldingConfirmedSessionsRefusesToBeDeleted() throws Exception {
        Customer customer = new CustomerDao().findAll().get(0);
        Trainer trainer = new TrainerDao().findAll().get(0);
        String day = LocalDate.now().plusDays(7).toString();
        TrainerAvailabilityDao slots = new TrainerAvailabilityDao();
        TrainerAvailability slot = slots.insert(new TrainerAvailability(0, trainer.getId(),
                day, "09:00", "11:00", 3, AvailabilityStatus.OPEN));
        Session booked = new SessionDao().insert(new Session(0, customer.getId(), trainer.getId(),
                day, "09:00", 60, SessionStatus.CONFIRMED, slot.getId(), null, null, null, null));

        ValidationException refusal = assertThrows(ValidationException.class,
                () -> slots.delete(slot.getId()));
        assertTrue(refusal.getMessage().contains("CONFIRMED"), refusal.getMessage());
        assertTrue(refusal.getMessage().contains("#" + booked.getId()),
                "the refusal names the session that blocks it: " + refusal.getMessage());
        assertTrue(refusal.getMessage().contains("member #" + customer.getId()),
                "the refusal says whose booking it is: " + refusal.getMessage());
        assertNotNull(slots.findById(slot.getId()), "the slot stays while a booking stands in it");

        booked.setStatus(SessionStatus.CANCELLED);
        booked.setCancelReason("member called ahead");
        new SessionDao().update(booked);

        slots.delete(slot.getId());
        assertNull(slots.findById(slot.getId()), "with no live booking the slot can go");
        assertEquals(SessionStatus.CANCELLED,
                new SessionDao().findById(booked.getId()).getStatus(),
                "the session itself is untouched by the slot delete");
    }
}
