package com.gym.model;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import com.gym.cli.GymBackupSnapshot;
import java.math.BigDecimal;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;

/**
 * Regression tests for the entity invariants the core audit found broken: a row id is assigned
 * once, equality only compares saved rows, the status defaults belong to the model instead of the
 * DAO, and a backup snapshot cannot be edited through its getters.
 */
class EntityEncapsulationTest {

    @Test
    void idIsAssignedOnceAndNeverReassigned() {
        Customer customer = new Customer();
        customer.setId(7);
        assertEquals(7, customer.getId());
        customer.setId(7); // the same id again is a no-op, not a rewrite
        assertThrows(IllegalStateException.class, () -> customer.setId(8));
        assertEquals(7, customer.getId(), "a refused change must not have been applied");
    }

    @Test
    void unsavedEntitiesAreNotEqualAndDoNotShareOneHashBucket() {
        Customer first = new Customer();
        Customer second = new Customer();
        assertNotEquals(first, second, "two unsaved customers are two different objects");
        assertEquals(first, first);
        Set<Customer> members = new HashSet<>();
        members.add(first);
        members.add(second);
        assertEquals(2, members.size(), "a Set must keep both unsaved customers");
    }

    @Test
    void savedEntitiesCompareByTheirRowId() {
        Customer first = new Customer();
        Customer second = new Customer();
        first.setId(42);
        second.setId(42);
        assertEquals(first, second);
        assertEquals(first.hashCode(), second.hashCode());
    }

    @Test
    void statusDefaultsComeFromTheModelAndCannotBeNulled() {
        assertEquals(CustomerStatus.ACTIVE, new Customer().getStatus());
        assertEquals(MembershipStatus.ACTIVE, new Membership().getStatus());
        assertEquals(SessionStatus.REQUESTED, new Session().getStatus());
        assertEquals(AvailabilityStatus.OPEN, new TrainerAvailability().getStatus());
        assertEquals(SubscriptionStatus.ACTIVE, new TrainerSubscription().getStatus());
        assertEquals(EquipmentStatus.AVAILABLE, new Equipment().getStatus());
        assertEquals(EquipmentCondition.NEW, new Equipment().getCondition());

        assertThrows(IllegalArgumentException.class, () -> new Customer().setStatus(null));
        assertThrows(IllegalArgumentException.class, () -> new Membership().setStatus(null));
        assertThrows(IllegalArgumentException.class, () -> new Session().setStatus(null));
        assertThrows(IllegalArgumentException.class,
                () -> new TrainerAvailability().setStatus(null));
        assertThrows(IllegalArgumentException.class,
                () -> new TrainerSubscription().setStatus(null));
        assertThrows(IllegalArgumentException.class, () -> new Equipment().setStatus(null));
        assertThrows(IllegalArgumentException.class, () -> new Equipment().setCondition(null));
    }

    @Test
    void fullConstructorAppliesTheDefaultWhenHandedNull() {
        Membership membership = new Membership(0, 1, PlanType.MONTHLY, new BigDecimal("60.00"),
                "2026-01-01", "2026-02-01", null, 0);
        assertEquals(MembershipStatus.ACTIVE, membership.getStatus(),
                "the model owns the default the DAO used to invent at insert time");
    }

    @Test
    void snapshotHandsOutUnmodifiableCopies() {
        Customer customer = new Customer();
        customer.setId(1);
        GymBackupSnapshot snapshot = GymBackupSnapshot.builder()
                .createdAt("2026-12-08")
                .createdBy("admin")
                .customers(List.of(customer))
                .build();

        assertEquals(1, snapshot.getCustomers().size());
        assertEquals(1, snapshot.totalRecordsCount());
        assertThrows(UnsupportedOperationException.class,
                () -> snapshot.getCustomers().add(customer));
        assertEquals(1, snapshot.getCustomers().size(), "the snapshot must be unchanged");
    }
}
