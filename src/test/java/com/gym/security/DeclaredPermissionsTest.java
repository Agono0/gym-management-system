package com.gym.security;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.gym.dao.CustomerDao;
import com.gym.dao.SessionDao;
import com.gym.dao.TrainerAvailabilityDao;
import com.gym.exception.PermissionDeniedException;
import com.gym.exception.ValidationException;
import com.gym.model.Customer;
import com.gym.model.Permission;
import com.gym.model.Session;
import com.gym.model.SessionStatus;
import com.gym.model.StaffRole;
import com.gym.model.TrainerAvailability;
import com.gym.settings.SettingsRegistry;
import com.gym.settings.SettingsService;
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
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/**
 * The two permissions the matrix declared and nothing asked for.
 *
 * <p>{@code BOOKING_OVERRIDE} and {@code SETTINGS_WRITE} were in the matrix, in the role editor and
 * in both message bundles, and no write consulted either: a settings write was decided by a
 * comparison written inside {@code SettingsService}, and a booking rule was refused to everybody
 * with no way to override one at all. A permission nobody asks for cannot be wrong, which is what
 * makes it decoration rather than a rule.
 *
 * <p>Both now answer through the matrix. The booking override is an explicit act with a reason, so
 * an admin never breaks capacity by accident; a settings write needs both the role the caller names
 * and the operator actually signed in.
 */
class DeclaredPermissionsTest {

    private static Path tempDir;

    @BeforeAll
    static void bootstrapSeededDatabase() throws Exception {
        tempDir = Files.createTempDirectory("gym-declared-permissions");
        DatabaseConnection.setDbUrl("jdbc:sqlite:"
                + tempDir.resolve("gym.db").toAbsolutePath().toString().replace('\\', '/'));
        Data.ensureReady();
    }

    @AfterAll
    static void cleanUp() throws Exception {
        SessionContext.signedOut();
        DatabaseConnection.resetDbUrl();
        try (var paths = Files.walk(tempDir)) {
            paths.sorted(Comparator.reverseOrder()).forEach(p -> p.toFile().delete());
        }
    }

    // ---------------------------------------------------------------- settings

    /**
     * A staff operator cannot write a setting by naming an admin: before this, the role argument was
     * the only thing the service looked at, so the caller's claim was the whole decision.
     */
    @Test
    void aSettingsWriteNeedsTheSignedInOperatorAndNotTheCallersClaim() {
        String before = SettingsService.get().currencyCode();

        SessionContext.signedIn("desk", StaffRole.STAFF);
        assertThrows(ValidationException.class, () -> SettingsService.get()
                .set(SettingsRegistry.CURRENCY_CODE, "SAR", StaffRole.ADMIN));

        assertEquals(before, SettingsService.get().currencyCode(),
                "a staff operator changed a setting by claiming to be an admin");
    }

    /** Every role, signed in as itself, gets the matrix's answer for SETTINGS_WRITE. */
    @Test
    void everyRoleWritesSettingsExactlyWhenTheMatrixAllowsIt() {
        for (StaffRole role : new StaffRole[] {null, StaffRole.STAFF, StaffRole.MANAGER,
                StaffRole.ADMIN}) {
            if (role == null) {
                SessionContext.signedOut();
            } else {
                SessionContext.signedIn("settings " + role, role);
            }
            String value = "Gym " + (role == null ? "nobody" : role.name());
            boolean allowed = attempt(() -> SettingsService.get()
                    .set(SettingsRegistry.GYM_NAME, value, role)) == null;
            assertEquals(Permissions.allows(role, Permission.SETTINGS_WRITE), allowed,
                    "SETTINGS_WRITE for " + role + ": the service and the matrix disagree");
        }
    }

    // ---------------------------------------------------------------- booking overrides

    /** A published slot for one member, far enough out that no other fixture can collide. */
    private static TrainerAvailability oneMemberSlot(int daysAhead) {
        TrainerAvailability slot = new TrainerAvailability();
        slot.setTrainerId(1);
        slot.setDate(LocalDate.now().plusDays(daysAhead).toString());
        slot.setStartTime("06:00");
        slot.setEndTime("07:00");
        slot.setMaxCustomers(1);
        return slot;
    }

    private static Session inSlot(int slotId, int customerId, int daysAhead) {
        return new Session(0, customerId, 1, LocalDate.now().plusDays(daysAhead).toString(),
                "06:00", 60, SessionStatus.CONFIRMED, slotId, null, BigDecimal.ZERO, null, null);
    }

    private static Session adHoc(int customerId, int daysAhead) {
        return new Session(0, customerId, 1, LocalDate.now().plusDays(daysAhead).toString(),
                "07:00", 60, SessionStatus.CONFIRMED, null, null, BigDecimal.ZERO, null, null);
    }

    private static List<Customer> customers() throws Exception {
        List<Customer> customers = new CustomerDao().findAll();
        assertTrue(customers.size() > 1, "seeded customers expected");
        return customers;
    }

    /**
     * Rule 17 refuses the second booking in a one-member slot to everyone; the override is how an
     * admin accepts it anyway, and the reason is what makes that an act rather than an accident.
     */
    @Test
    void aFullSlotIsRefusedUntilAnAdminSaysWhyItIsNot() throws Exception {
        List<Customer> customers = customers();
        SessionContext.signedIn("fixture", StaffRole.ADMIN);
        int slotId = new TrainerAvailabilityDao().insert(oneMemberSlot(300)).getId();
        new SessionDao().insert(inSlot(slotId, customers.get(0).getId(), 300));

        // The desk cannot book past the cap, with or without a reason.
        SessionContext.signedIn("desk", StaffRole.STAFF);
        ValidationException full = assertThrows(ValidationException.class,
                () -> new SessionDao().insert(inSlot(slotId, customers.get(1).getId(), 300)));
        assertTrue(full.getMessage().contains("Slot #" + slotId + " is full"), full.getMessage());

        PermissionDeniedException refused = assertThrows(PermissionDeniedException.class,
                () -> new SessionDao().insert(inSlot(slotId, customers.get(1).getId(), 300),
                        "member asked twice and the slot was kept open"));
        assertEquals(Permission.BOOKING_OVERRIDE, refused.permission());
        assertTrue(refused.getMessage().contains("override a booking rule"), refused.getMessage());

        // An admin may, and the booking lands.
        SessionContext.signedIn("owner", StaffRole.ADMIN);
        Session accepted = new SessionDao().insert(inSlot(slotId, customers.get(1).getId(), 300),
                "member asked twice and the slot was kept open");
        assertTrue(accepted.getId() > 0, "the admin override is saved");
    }

    /** Rule 20 is the other rule the permission names: one coach, one place at a time. */
    @Test
    void aCoachAlreadyBookedIsOnlyOverriddenByAnAdmin() throws Exception {
        List<Customer> customers = customers();
        SessionContext.signedIn("fixture", StaffRole.ADMIN);
        new SessionDao().insert(adHoc(customers.get(0).getId(), 400));

        SessionContext.signedIn("desk", StaffRole.STAFF);
        PermissionDeniedException refused = assertThrows(PermissionDeniedException.class,
                () -> new SessionDao().insert(adHoc(customers.get(1).getId(), 400),
                        "walk-in member, coach agreed to double up"));
        assertEquals(Permission.BOOKING_OVERRIDE, refused.permission());

        SessionContext.signedIn("owner", StaffRole.ADMIN);
        Session accepted = new SessionDao().insert(adHoc(customers.get(1).getId(), 400),
                "walk-in member, coach agreed to double up");
        assertTrue(accepted.getId() > 0, "the admin override is saved");
    }

    /** A booking with no override asked for is still refused by the rule itself. */
    @Test
    void aClashWithNoOverrideIsStillRefusedForAnAdmin() throws Exception {
        List<Customer> customers = customers();
        SessionContext.signedIn("owner", StaffRole.ADMIN);
        new SessionDao().insert(adHoc(customers.get(0).getId(), 500));

        ValidationException clash = assertThrows(ValidationException.class,
                () -> new SessionDao().insert(adHoc(customers.get(1).getId(), 500)));
        assertTrue(clash.getMessage().contains("Trainer #1 is already booked at that time"),
                clash.getMessage());
    }

    /** Runs a write and reports whether it was allowed, without failing on a refusal. */
    private static Object attempt(org.junit.jupiter.api.function.Executable write) {
        try {
            write.execute();
            return null;
        } catch (ValidationException refused) {
            return refused;
        } catch (Throwable other) {
            throw new IllegalStateException("the write failed for a reason other than permission: "
                    + other, other);
        }
    }
}
