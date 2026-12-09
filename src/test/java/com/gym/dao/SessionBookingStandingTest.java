package com.gym.dao;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.gym.data.MemberLifecycle;
import com.gym.data.MemberStanding;
import com.gym.exception.ValidationException;
import com.gym.model.Customer;
import com.gym.model.CustomerStatus;
import com.gym.model.Membership;
import com.gym.model.MembershipStatus;
import com.gym.model.PlanType;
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

class SessionBookingStandingTest {

    private static Path tempDir;
    private static int trainerId;
    private static int sequence;

    @BeforeAll
    static void bootstrapSeededDatabase() throws Exception {
        tempDir = Files.createTempDirectory("gym-booking-standing-test");
        DatabaseConnection.setDbUrl("jdbc:sqlite:"
                + tempDir.resolve("gym.db").toAbsolutePath().toString().replace('\\', '/'));
        Data.ensureReady();
        SessionContext.signedIn("desk", StaffRole.STAFF);
        List<Trainer> trainers = new TrainerDao().findAll();
        trainerId = trainers.isEmpty() ? 1 : trainers.get(0).getId();
    }

    @AfterAll
    static void releaseDatabase() throws Exception {
        SessionContext.signedOut();
        DatabaseConnection.resetDbUrl();
        try (var files = Files.walk(tempDir)) {
            files.sorted(Comparator.reverseOrder()).forEach(file -> file.toFile().delete());
        }
    }

    @AfterEach
    void keepTheDeskSignedIn() {
        SessionContext.signedIn("desk", StaffRole.STAFF);
    }

    private static int member() throws Exception {
        sequence++;
        Customer customer = new Customer();
        customer.setFullName("Booking Member " + sequence);
        customer.setPhone("0100000" + (1000 + sequence));
        customer.setEmergencyName("Emergency");
        customer.setEmergencyPhone("01000000000");
        customer.setStatus(CustomerStatus.ACTIVE);
        customer.setJoinDate(LocalDate.now().toString());
        return new CustomerDao().insert(customer).getId();
    }

    private static Membership agreement(int customerId, int endsInDays) throws Exception {
        LocalDate start = LocalDate.now().minusDays(30);
        LocalDate end = LocalDate.now().plusDays(endsInDays);
        return new MembershipDao().insert(new Membership(0, customerId, PlanType.MONTHLY,
                new BigDecimal("500.00"), start.toString(), end.toString(),
                MembershipStatus.ACTIVE, 0));
    }

    private static Session booking(int customerId) {
        return new Session(0, customerId, trainerId, LocalDate.now().plusDays(2).toString(),
                "10:00", 60, SessionStatus.REQUESTED, null, null, new BigDecimal("250.00"),
                null, null);
    }

    @Test
    void aSuspendedMemberCannotBeBooked() throws Exception {
        int customerId = member();
        agreement(customerId, 20);
        MemberLifecycle.suspend(customerId);

        ValidationException refused = assertThrows(ValidationException.class,
                () -> new SessionDao().insert(booking(customerId)));
        assertTrue(refused.getMessage().contains("SUSPENDED"), refused.getMessage());
        assertTrue(refused.getMessage().contains("reinstate"), refused.getMessage());
    }

    @Test
    void aFrozenMemberCannotBeBooked() throws Exception {
        int customerId = member();
        agreement(customerId, 20);
        MemberLifecycle.suspend(customerId);
        MemberLifecycle.reinstate(customerId);
        assertEquals(MemberStanding.FROZEN, MemberLifecycle.standingOf(customerId));

        ValidationException refused = assertThrows(ValidationException.class,
                () -> new SessionDao().insert(booking(customerId)));
        assertTrue(refused.getMessage().contains("FROZEN"), refused.getMessage());
        assertTrue(refused.getMessage().contains("unfreeze"), refused.getMessage());
    }

    @Test
    void aMemberWhoseAgreementRanOutCannotBeBooked() throws Exception {
        int customerId = member();
        Membership lapsed = agreement(customerId, 20);
        lapsed.setEndDate(LocalDate.now().minusDays(1).toString());
        new MembershipDao().update(lapsed);
        assertEquals(MemberStanding.EXPIRED, MemberLifecycle.standingOf(customerId));

        ValidationException refused = assertThrows(ValidationException.class,
                () -> new SessionDao().insert(booking(customerId)));
        assertTrue(refused.getMessage().contains("EXPIRED"), refused.getMessage());
    }

    @Test
    void anExpiringMemberIsStillBooked() throws Exception {
        int customerId = member();
        agreement(customerId, 3);
        assertEquals(MemberStanding.EXPIRING, MemberLifecycle.standingOf(customerId));

        assertDoesNotThrow(() -> new SessionDao().insert(booking(customerId)));
    }

    @Test
    void anActiveMemberIsStillBooked() throws Exception {
        int customerId = member();
        agreement(customerId, 20);
        assertEquals(MemberStanding.ACTIVE, MemberLifecycle.standingOf(customerId));

        assertDoesNotThrow(() -> new SessionDao().insert(booking(customerId)));
    }
}
