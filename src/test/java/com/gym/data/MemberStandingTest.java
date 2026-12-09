package com.gym.data;

import static org.junit.jupiter.api.Assertions.assertEquals;

import com.gym.model.CustomerStatus;
import com.gym.model.Membership;
import com.gym.model.MembershipStatus;
import com.gym.model.PlanType;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import org.junit.jupiter.api.Test;

class MemberStandingTest {

    private static final LocalDate TODAY = LocalDate.of(2026, 12, 9);

    private static Membership agreement(int id, MembershipStatus status, LocalDate end) {
        return new Membership(id, 1, PlanType.MONTHLY, new BigDecimal("500.00"),
                TODAY.minusDays(30).toString(), end == null ? null : end.toString(), status, 0);
    }

    @Test
    void aDeletedMemberReadsInactiveWhateverTheAgreementSays() {
        assertEquals(MemberStanding.INACTIVE, MemberStanding.of(CustomerStatus.INACTIVE,
                List.of(agreement(1, MembershipStatus.ACTIVE, TODAY.plusDays(40))), TODAY));
    }

    @Test
    void aSuspendedMemberReadsSuspendedEvenWhileAnAgreementRuns() {
        assertEquals(MemberStanding.SUSPENDED, MemberStanding.of(CustomerStatus.SUSPENDED,
                List.of(agreement(1, MembershipStatus.ACTIVE, TODAY.plusDays(40))), TODAY));
    }

    @Test
    void aFrozenAgreementReadsFrozen() {
        assertEquals(MemberStanding.FROZEN, MemberStanding.of(CustomerStatus.ACTIVE,
                List.of(agreement(1, MembershipStatus.FROZEN, TODAY.plusDays(40))), TODAY));
    }

    @Test
    void aFrozenAgreementWinsOverARunningOne() {
        assertEquals(MemberStanding.FROZEN, MemberStanding.of(CustomerStatus.ACTIVE,
                List.of(agreement(1, MembershipStatus.FROZEN, TODAY.plusDays(10)),
                        agreement(2, MembershipStatus.ACTIVE, TODAY.plusDays(200))), TODAY));
    }

    @Test
    void anAgreementInsideTheExpiringWindowReadsExpiring() {
        assertEquals(MemberStanding.EXPIRING, MemberStanding.of(CustomerStatus.ACTIVE,
                List.of(agreement(1, MembershipStatus.ACTIVE,
                        TODAY.plusDays(MemberStanding.EXPIRING_DAYS))), TODAY));
    }

    @Test
    void anAgreementPastTheExpiringWindowReadsActive() {
        assertEquals(MemberStanding.ACTIVE, MemberStanding.of(CustomerStatus.ACTIVE,
                List.of(agreement(1, MembershipStatus.ACTIVE,
                        TODAY.plusDays(MemberStanding.EXPIRING_DAYS + 1))), TODAY));
    }

    @Test
    void aLapsedAgreementReadsExpired() {
        assertEquals(MemberStanding.EXPIRED, MemberStanding.of(CustomerStatus.ACTIVE,
                List.of(agreement(1, MembershipStatus.ACTIVE, TODAY.minusDays(1))), TODAY));
    }

    @Test
    void aCancelledAgreementWithNothingAfterItReadsCancelled() {
        assertEquals(MemberStanding.CANCELLED, MemberStanding.of(CustomerStatus.ACTIVE,
                List.of(agreement(1, MembershipStatus.CANCELLED, TODAY.plusDays(40))), TODAY));
    }

    @Test
    void aCancelledAgreementFollowedByANewSaleReadsActive() {
        assertEquals(MemberStanding.ACTIVE, MemberStanding.of(CustomerStatus.ACTIVE,
                List.of(agreement(1, MembershipStatus.CANCELLED, TODAY.minusDays(20)),
                        agreement(2, MembershipStatus.ACTIVE, TODAY.plusDays(40))), TODAY));
    }

    @Test
    void aMemberWithNoAgreementReadsActive() {
        assertEquals(MemberStanding.ACTIVE, MemberStanding.of(CustomerStatus.ACTIVE, List.of(), TODAY));
        assertEquals(MemberStanding.ACTIVE, MemberStanding.of(null, null, TODAY));
    }
}
