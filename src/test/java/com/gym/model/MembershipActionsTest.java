package com.gym.model;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class MembershipActionsTest {

    @Test
    void activeAgreementFreezesRenewsAndCancels() {
        MembershipActions actions = MembershipActions.of(MembershipStatus.ACTIVE);
        assertTrue(actions.freeze());
        assertFalse(actions.unfreeze());
        assertTrue(actions.renew());
        assertTrue(actions.cancel());
    }

    @Test
    void frozenAgreementUnfreezesInsteadOfFreezing() {
        MembershipActions actions = MembershipActions.of(MembershipStatus.FROZEN);
        assertFalse(actions.freeze());
        assertTrue(actions.unfreeze());
        assertTrue(actions.renew());
        assertTrue(actions.cancel());
    }

    @Test
    void expiredAgreementOnlyRenewsAndCancels() {
        MembershipActions actions = MembershipActions.of(MembershipStatus.EXPIRED);
        assertFalse(actions.freeze());
        assertFalse(actions.unfreeze());
        assertTrue(actions.renew());
        assertTrue(actions.cancel());
    }

    @Test
    void cancelledAgreementStillOffersRenewSoTheDaoCanSayWhy() {
        MembershipActions actions = MembershipActions.of(MembershipStatus.CANCELLED);
        assertFalse(actions.freeze());
        assertFalse(actions.unfreeze());
        assertTrue(actions.renew());
        assertFalse(actions.cancel());
    }

    @Test
    void missingStatusReadsAsActive() {
        assertEquals(MembershipActions.of(MembershipStatus.ACTIVE), MembershipActions.of(null));
    }

    @Test
    void anOperatorWithoutMembershipWriteIsOfferedNothing() {
        for (MembershipStatus status : MembershipStatus.values()) {
            assertEquals(new MembershipActions(false, false, false, false),
                    MembershipActions.of(status).narrowedBy(false),
                    "narrowed " + status);
        }
    }

    @Test
    void anOperatorWithMembershipWriteSeesTheStatusTable() {
        for (MembershipStatus status : MembershipStatus.values()) {
            assertEquals(MembershipActions.of(status),
                    MembershipActions.of(status).narrowedBy(true),
                    "allowed " + status);
        }
    }
}
