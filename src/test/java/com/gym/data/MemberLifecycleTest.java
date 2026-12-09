package com.gym.data;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.gym.dao.CustomerDao;
import com.gym.dao.MembershipDao;
import com.gym.exception.ValidationException;
import com.gym.model.Customer;
import com.gym.model.CustomerStatus;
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

/**
 * Suspending a member, putting them back, and the two refusals that keep a frozen agreement's
 * days from being dropped on the floor.
 *
 * <p>Rule 14 used to live in the console only, so the screens could not suspend a member at all;
 * renewing a frozen agreement silently set it ACTIVE and left the days it was owed uncredited;
 * and an agreement that had already run out could still be frozen, which let a later unfreeze
 * push a lapsed end date forward and call it live again.
 */
class MemberLifecycleTest {

    private static Path tempDir;

    @BeforeAll
    static void bootstrapSeededDatabase() throws Exception {
        tempDir = Files.createTempDirectory("gym-member-lifecycle-test");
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

    /** A fresh member of this test's own, so no assertion depends on the seeded roster. */
    private static int member(String name, String phone) throws Exception {
        Customer customer = new Customer();
        customer.setFullName(name);
        customer.setPhone(phone);
        customer.setEmergencyName("Emergency " + name);
        customer.setEmergencyPhone(phone);
        customer.setStatus(CustomerStatus.ACTIVE);
        customer.setJoinDate(LocalDate.now().toString());
        return new CustomerDao().insert(customer).getId();
    }

    /** An ACTIVE agreement for the member that ends the given number of days from today. */
    private static Membership agreement(int customerId, int endsInDays) throws Exception {
        LocalDate start = LocalDate.now().minusDays(30);
        LocalDate end = LocalDate.now().plusDays(endsInDays);
        return new MembershipDao().insert(new Membership(0, customerId, PlanType.MONTHLY,
                new BigDecimal("500.00"), start.toString(), end.toString(),
                MembershipStatus.ACTIVE, 0));
    }

    @Test
    void suspendingFreezesTheRunningAgreementAndReinstatingLeavesItFrozen() throws Exception {
        int customerId = member("Suspended One", "01000000701");
        Membership agreement = agreement(customerId, 20);
        assertEquals(MemberStanding.ACTIVE, MemberLifecycle.standingOf(customerId));

        assertEquals(1, MemberLifecycle.suspend(customerId), "one running agreement is frozen");
        assertEquals(CustomerStatus.SUSPENDED, new CustomerDao().findById(customerId).getStatus());
        Membership frozen = new MembershipDao().findById(agreement.getId());
        assertEquals(MembershipStatus.FROZEN, frozen.getStatus());
        assertEquals(MemberLifecycle.DEFAULT_FREEZE_DAYS, frozen.getFrozenDays(),
                "a suspension has to leave a day count behind, because unfreezing credits it");
        assertEquals(MemberStanding.SUSPENDED, MemberLifecycle.standingOf(customerId));

        MemberLifecycle.reinstate(customerId);
        assertEquals(CustomerStatus.ACTIVE, new CustomerDao().findById(customerId).getStatus());
        assertEquals(MembershipStatus.FROZEN,
                new MembershipDao().findById(agreement.getId()).getStatus(),
                "reinstating the member does not unfreeze the agreement");
        assertEquals(MemberStanding.FROZEN, MemberLifecycle.standingOf(customerId));
    }

    @Test
    void unfreezingCreditsTheFrozenDaysAndTheStandingFollows() throws Exception {
        int customerId = member("Frozen Credit", "01000000702");
        Membership agreement = agreement(customerId, 5);
        MemberLifecycle.suspend(customerId);
        MemberLifecycle.reinstate(customerId);

        Membership frozen = new MembershipDao().findById(agreement.getId());
        String endBefore = frozen.getEndDate();
        int days = frozen.getFrozenDays();
        frozen.setEndDate(LocalDate.parse(endBefore).plusDays(days).toString());
        frozen.setFrozenDays(0);
        frozen.setStatus(MembershipStatus.ACTIVE);
        new MembershipDao().update(frozen);

        Membership unfrozen = new MembershipDao().findById(agreement.getId());
        assertEquals(LocalDate.parse(endBefore).plusDays(days).toString(), unfrozen.getEndDate());
        assertEquals(0, unfrozen.getFrozenDays());
        assertEquals(MemberStanding.ACTIVE, MemberLifecycle.standingOf(customerId),
                "the credited days push the end date past the expiring window");
    }

    @Test
    void renewingAFrozenAgreementIsRefusedUntilItIsUnfrozen() throws Exception {
        int customerId = member("Renew Frozen", "01000000703");
        Membership agreement = agreement(customerId, 20);
        MemberLifecycle.suspend(customerId);

        Membership frozen = new MembershipDao().findById(agreement.getId());
        // What both renew paths do: extend the end date and call the agreement ACTIVE.
        // A separate local for the refused attempt: the lambda below cannot capture a variable the
        // second half of this test reassigns.
        Membership refusedRenewal = new MembershipDao().findById(agreement.getId());
        refusedRenewal.setEndDate(
                LocalDate.parse(refusedRenewal.getEndDate()).plusDays(30).toString());
        refusedRenewal.setStatus(MembershipStatus.ACTIVE);
        ValidationException refused = assertThrows(ValidationException.class,
                () -> new MembershipDao().update(refusedRenewal));
        assertTrue(refused.getMessage().toLowerCase().contains("unfreeze"), refused.getMessage());

        // The unfreeze pays the days back and clears the counter, so the renew then lands.
        frozen.setEndDate(LocalDate.parse(frozen.getEndDate())
                .plusDays(frozen.getFrozenDays()).toString());
        frozen.setFrozenDays(0);
        frozen.setStatus(MembershipStatus.ACTIVE);
        new MembershipDao().update(frozen);
        Membership renewal = new MembershipDao().findById(agreement.getId());
        renewal.setEndDate(LocalDate.parse(renewal.getEndDate()).plusDays(30).toString());
        new MembershipDao().update(renewal);
        assertEquals(MembershipStatus.ACTIVE, new MembershipDao().findById(agreement.getId()).getStatus());
    }

    @Test
    void anAgreementThatAlreadyRanOutCannotBeFrozen() throws Exception {
        int customerId = member("Lapsed Freeze", "01000000704");
        Membership lapsed = agreement(customerId, -3);

        Membership toFreeze = new MembershipDao().findById(lapsed.getId());
        toFreeze.setStatus(MembershipStatus.FROZEN);
        toFreeze.setFrozenDays(7);
        ValidationException refused = assertThrows(ValidationException.class,
                () -> new MembershipDao().update(toFreeze));
        assertTrue(refused.getMessage().toLowerCase().contains("ran out"), refused.getMessage());
        assertEquals(MemberStanding.EXPIRED, MemberLifecycle.standingOf(customerId));
    }

    @Test
    void aDeletedMemberCannotBeSoldAPlanUntilTheyAreReinstated() throws Exception {
        int customerId = member("Deleted Buyer", "01000000705");
        Customer customer = new CustomerDao().findById(customerId);
        customer.setStatus(CustomerStatus.INACTIVE);
        new CustomerDao().update(customer);

        ValidationException refused = assertThrows(ValidationException.class,
                () -> MembershipSales.sell(customerId, PlanType.MONTHLY));
        assertTrue(refused.getMessage().toLowerCase().contains("reinstate"), refused.getMessage());

        MemberLifecycle.reinstate(customerId);
        Membership sold = MembershipSales.sell(customerId, PlanType.MONTHLY);
        assertEquals(MembershipStatus.ACTIVE, sold.getStatus());
        assertEquals(MemberStanding.ACTIVE, MemberLifecycle.standingOf(customerId));
    }

    @Test
    void aSuspendedMemberCannotBeSoldAPlan() throws Exception {
        int customerId = member("Suspended Buyer", "01000000706");
        MemberLifecycle.suspend(customerId);

        ValidationException refused = assertThrows(ValidationException.class,
                () -> MembershipSales.sell(customerId, PlanType.MONTHLY));
        assertTrue(refused.getMessage().toLowerCase().contains("reinstate"), refused.getMessage());
    }

    @Test
    void aMemberWhoseAgreementWasCancelledCanBuyANewPlan() throws Exception {
        int customerId = member("Cancelled Buyer", "01000000707");
        Membership cancelled = agreement(customerId, 20);
        cancelled.setStatus(MembershipStatus.CANCELLED);
        new MembershipDao().update(cancelled);
        assertEquals(MemberStanding.CANCELLED, MemberLifecycle.standingOf(customerId));

        Membership sold = MembershipSales.sell(customerId, PlanType.MONTHLY);
        assertEquals(MembershipStatus.ACTIVE, sold.getStatus());
        assertEquals(MemberStanding.ACTIVE, MemberLifecycle.standingOf(customerId),
                "a new agreement is what brings a cancelled member back");
    }

    @Test
    void unfreezingTheLastAgreementBringsTheMemberBack() throws Exception {
        int customerId = member("Back On The Floor", "01000000704");
        Membership agreement = agreement(customerId, 20);
        MemberLifecycle.suspend(customerId);
        assertEquals(MemberStanding.SUSPENDED, MemberLifecycle.standingOf(customerId));

        Membership frozen = new MembershipDao().findById(agreement.getId());
        frozen.setEndDate(LocalDate.parse(frozen.getEndDate())
                .plusDays(frozen.getFrozenDays()).toString());
        frozen.setFrozenDays(0);
        frozen.setStatus(MembershipStatus.ACTIVE);
        new MembershipDao().update(frozen);
        assertTrue(MemberLifecycle.reinstateWhenNothingIsFrozen(customerId));

        assertEquals(CustomerStatus.ACTIVE, new CustomerDao().findById(customerId).getStatus(),
                "unfreezing the agreement clears the suspension it came from");
        assertEquals(MemberStanding.ACTIVE, MemberLifecycle.standingOf(customerId));
    }

    @Test
    void aSecondFrozenAgreementKeepsTheMemberSuspended() throws Exception {
        int customerId = member("Still Paused", "01000000705");
        Membership first = agreement(customerId, 20);
        Membership second = agreement(customerId, 40);
        MemberLifecycle.suspend(customerId);

        Membership unfrozen = new MembershipDao().findById(first.getId());
        unfrozen.setEndDate(LocalDate.parse(unfrozen.getEndDate())
                .plusDays(unfrozen.getFrozenDays()).toString());
        unfrozen.setFrozenDays(0);
        unfrozen.setStatus(MembershipStatus.ACTIVE);
        new MembershipDao().update(unfrozen);
        assertTrue(!MemberLifecycle.reinstateWhenNothingIsFrozen(customerId));

        assertEquals(CustomerStatus.SUSPENDED, new CustomerDao().findById(customerId).getStatus());
        assertEquals(MembershipStatus.FROZEN,
                new MembershipDao().findById(second.getId()).getStatus());
    }
}
