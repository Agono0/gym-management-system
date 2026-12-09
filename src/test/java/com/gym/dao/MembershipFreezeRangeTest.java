package com.gym.dao;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.gym.exception.ValidationException;
import com.gym.model.Customer;
import com.gym.model.Membership;
import com.gym.model.MembershipStatus;
import com.gym.model.PlanType;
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

class MembershipFreezeRangeTest {

    private static Path tempDir;

    @BeforeAll
    static void bootstrapSeededDatabase() throws Exception {
        tempDir = Files.createTempDirectory("gym-freeze-range-test");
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
    void aFreezeWindowOutsideOneToThreeHundredAndSixtyFiveDaysIsRefused() throws Exception {
        Membership membership = activeAgreement();

        membership.setStatus(MembershipStatus.FROZEN);
        membership.setFrozenDays(400);
        ValidationException tooLong = assertThrows(ValidationException.class,
                () -> new MembershipDao().update(membership),
                "a 400-day freeze is outside the window the dialog offers");
        assertTrue(tooLong.getMessage().contains("365"),
                "the refusal has to name the range, not just go red: " + tooLong.getMessage());
        assertTrue(tooLong.getMessage().contains("400"),
                "the refusal names the value that broke it: " + tooLong.getMessage());

        membership.setFrozenDays(0);
        assertThrows(ValidationException.class, () -> new MembershipDao().update(membership),
                "a zero-day freeze pays back nothing and is not a freeze");

        membership.setFrozenDays(366);
        assertThrows(ValidationException.class, () -> new MembershipDao().update(membership),
                "one day past the window is past the window");

        assertEquals(MembershipStatus.ACTIVE, new MembershipDao().findById(membership.getId()).getStatus(),
                "a refused freeze leaves the agreement as it was");
    }

    @Test
    void aFreezeWindowInsideTheRangeStillSaves() throws Exception {
        Membership membership = activeAgreement();
        membership.setStatus(MembershipStatus.FROZEN);
        membership.setFrozenDays(14);
        new MembershipDao().update(membership);

        Membership stored = new MembershipDao().findById(membership.getId());
        assertEquals(MembershipStatus.FROZEN, stored.getStatus());
        assertEquals(14, stored.getFrozenDays());

        membership.setFrozenDays(365);
        new MembershipDao().update(membership);
        assertEquals(365, new MembershipDao().findById(membership.getId()).getFrozenDays(),
                "the top of the window is inside it");
    }

    private static Membership activeAgreement() throws Exception {
        Customer customer = new CustomerDao().findAll().get(0);
        return new MembershipDao().insert(new Membership(0, customer.getId(), PlanType.MONTHLY,
                new BigDecimal("100.00"), LocalDate.now().toString(),
                LocalDate.now().plusDays(300).toString(), MembershipStatus.ACTIVE, 0));
    }
}
