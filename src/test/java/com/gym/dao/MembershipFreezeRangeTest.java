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
import com.gym.ui.I18n;
import com.gym.util.DatabaseConnection;
import java.math.BigDecimal;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.Comparator;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/**
 * Rule 7's freeze window is 1 - 365 days, and the freeze dialog only says so in the supporting
 * text under the box. A trial operator typed 400 and the app took it, because nothing on the
 * write path checked: the dialog's range was copy, not a rule. These pin the rule where every
 * write goes, so the console and a hand-written row hit it too, and pin that the refusal names
 * the range it broke rather than leaving a red outline with no sentence.
 */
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
        // The exact sentence, not a substring: a second cap with its own message once sat in front
        // of this one, and a looser assertion passed on it while this sentence was unreachable.
        assertEquals(I18n.tr("membership.error.freezeRange", 400, MembershipDao.MAX_FROZEN_DAYS),
                tooLong.getMessage(),
                "the refusal has to be the sentence that names the range");

        membership.setFrozenDays(0);
        assertThrows(ValidationException.class, () -> new MembershipDao().update(membership),
                "a zero-day freeze pays back nothing and is not a freeze");

        membership.setFrozenDays(366);
        assertThrows(ValidationException.class, () -> new MembershipDao().update(membership),
                "one day past the window is past the window");

        // The stored row is untouched by the refusals.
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
