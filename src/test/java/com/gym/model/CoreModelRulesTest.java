package com.gym.model;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.gym.exception.InvalidFieldException;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.ObjectInputStream;
import java.io.ObjectOutputStream;
import java.lang.reflect.Field;
import java.math.BigDecimal;
import java.time.LocalDate;
import org.junit.jupiter.api.Test;

/**
 * What the model itself now guarantees: a value is checked when it is assigned, identity is
 * assigned once, a charge knows how to link itself into a payment, the two enums answer for the
 * rules that used to live in the DAO and the helper, and a snapshot written before a status field
 * existed still comes back with a usable state.
 *
 * The DAOs keep their own guards; these cases pin the earlier, model-side refusal that the DAO can
 * no longer be the only one to make.
 */
class CoreModelRulesTest {

    private static final String TODAY = LocalDate.now().toString();

    private static Customer member() {
        return new Customer(0, "Nour Hassan", "01012345678", "nour@example.com", "12 Nile St",
                "1998-04-02", "F", "Sara Hassan", "01112345678", CustomerStatus.ACTIVE,
                TODAY, 1);
    }

    private static Membership membership() {
        return new Membership(41, 7, PlanType.MONTHLY, new BigDecimal("300.00"), TODAY,
                LocalDate.now().plusMonths(1).toString(), MembershipStatus.ACTIVE, 0);
    }

    private static TrainerSubscription subscription() {
        return new TrainerSubscription(52, 7, 3, TODAY,
                LocalDate.now().plusMonths(1).toString(), new BigDecimal("250.00"),
                SubscriptionStatus.ACTIVE);
    }

    private static Session session() {
        return new Session(63, 7, 3, LocalDate.now().plusDays(2).toString(), "10:00", 60,
                SessionStatus.REQUESTED, null, null, new BigDecimal("120.00"), null, null);
    }

    // ---------- identity ----------

    @Test
    void anIdIsAssignedOnceAndNeverReplaced() {
        Customer customer = member();
        customer.setId(9);
        assertEquals(9, customer.getId());
        customer.setId(9); // the same value is not a change
        assertEquals(9, customer.getId());
        IllegalStateException refused = assertThrows(IllegalStateException.class,
                () -> customer.setId(10));
        assertTrue(refused.getMessage().contains("cannot be changed"), refused.getMessage());
        assertEquals(9, customer.getId());
    }

    @Test
    void aLoadedRowCannotBeGivenAnotherRowsId() {
        Membership loaded = membership();
        loaded.setId(41);
        assertThrows(IllegalStateException.class, () -> loaded.setId(42));
    }

    // ---------- person fields ----------

    @Test
    void aPersonNeedsARealNameAndAnEgyptianMobileNumber() {
        Customer customer = member();
        assertThrows(InvalidFieldException.class, () -> customer.setFullName("   "));
        assertEquals("Nour Hassan", customer.getFullName());
        customer.setFullName("  Nour H.  ");
        assertEquals("Nour H.", customer.getFullName());

        assertThrows(InvalidFieldException.class, () -> customer.setPhone("0101234"));
        assertThrows(InvalidFieldException.class, () -> customer.setPhone("03012345678"));
        assertThrows(InvalidFieldException.class, () -> customer.setPhone(null));
        assertEquals("01012345678", customer.getPhone());
    }

    @Test
    void emailIsOptionalButNeverMalformed() {
        Customer customer = member();
        customer.setEmail("  ");
        assertEquals("", customer.getEmail());
        customer.setEmail(null);
        assertEquals(null, customer.getEmail());
        assertThrows(InvalidFieldException.class, () -> customer.setEmail("nour.example.com"));
        assertThrows(InvalidFieldException.class, () -> customer.setEmail("nour@@example.com"));
        customer.setEmail("nour@example.com");
        assertEquals("nour@example.com", customer.getEmail());
    }

    @Test
    void aMemberStartsWithAStateAndRefusesANullOne() {
        Customer customer = new Customer();
        assertEquals(CustomerStatus.ACTIVE, customer.getStatus());
        assertThrows(InvalidFieldException.class, () -> customer.setStatus(null));
    }

    // ---------- charges link themselves ----------

    @Test
    void eachChargeLinksItselfIntoThePayment() {
        Membership membership = membership();
        Payment forMembership = Payment.forBillable(membership, PaymentMethod.CASH, TODAY, "R-1");
        assertEquals(Integer.valueOf(41), forMembership.getMembershipId());
        assertEquals(null, forMembership.getSessionId());
        assertEquals(null, forMembership.getSubscriptionId());
        assertEquals(7, forMembership.getCustomerId());
        assertEquals(0, new BigDecimal("300.00").compareTo(forMembership.getAmount()));

        TrainerSubscription subscription = subscription();
        Payment forSubscription = Payment.forBillable(subscription, PaymentMethod.CARD, TODAY, "R-2");
        assertEquals(Integer.valueOf(52), forSubscription.getSubscriptionId());

        Session session = session();
        Payment forSession = Payment.forBillable(session, PaymentMethod.CASH, TODAY, "R-3");
        assertEquals(Integer.valueOf(63), forSession.getSessionId());
        assertEquals(0, new BigDecimal("120.00").compareTo(forSession.getAmount()));
    }

    @Test
    void aPaymentCarriesOneChargeLinkOnly() {
        Payment payment = new Payment();
        payment.setMembershipId(41);
        assertThrows(InvalidFieldException.class, () -> payment.setSessionId(63));
        assertThrows(InvalidFieldException.class, () -> payment.setSubscriptionId(52));
        assertEquals(Integer.valueOf(41), payment.getMembershipId());
    }

    // ---------- rule 18 on the enum ----------

    @Test
    void theSessionTransitionTableLivesOnTheEnum() {
        assertTrue(SessionStatus.REQUESTED.canTransitionTo(SessionStatus.CONFIRMED));
        assertTrue(SessionStatus.REQUESTED.canTransitionTo(SessionStatus.CANCELLED));
        assertTrue(SessionStatus.CONFIRMED.canTransitionTo(SessionStatus.COMPLETED));
        assertTrue(SessionStatus.CONFIRMED.canTransitionTo(SessionStatus.NO_SHOW));
        assertTrue(SessionStatus.CONFIRMED.canTransitionTo(SessionStatus.CANCELLED));

        assertFalse(SessionStatus.REQUESTED.canTransitionTo(SessionStatus.COMPLETED));
        assertFalse(SessionStatus.REQUESTED.canTransitionTo(SessionStatus.NO_SHOW));
        assertFalse(SessionStatus.COMPLETED.canTransitionTo(SessionStatus.CANCELLED));
        assertFalse(SessionStatus.NO_SHOW.canTransitionTo(SessionStatus.CONFIRMED));
        assertFalse(SessionStatus.CANCELLED.canTransitionTo(SessionStatus.CONFIRMED));
        assertFalse(SessionStatus.CONFIRMED.canTransitionTo(SessionStatus.REQUESTED));

        // Staying in the same status is not a transition.
        assertTrue(SessionStatus.REQUESTED.canTransitionTo(SessionStatus.REQUESTED));
        assertFalse(SessionStatus.REQUESTED.canTransitionTo(null));
    }

    // ---------- rule 13 and 17 on the slot ----------

    @Test
    void onlyFullIsDerivedAndTheSlotRefusesIt() {
        assertTrue(AvailabilityStatus.FULL.isDerived());
        assertFalse(AvailabilityStatus.OPEN.isDerived());
        assertFalse(AvailabilityStatus.CLOSED.isDerived());

        TrainerAvailability slot = new TrainerAvailability(1, 3, TODAY, "09:00", "10:00", 2,
                AvailabilityStatus.OPEN);
        assertThrows(InvalidFieldException.class, () -> slot.setStatus(AvailabilityStatus.FULL));
        assertEquals(AvailabilityStatus.OPEN, slot.getStatus());
        assertFalse(slot.isFull(1));
        assertTrue(slot.isFull(2));
        assertTrue(slot.isFull(3));
    }

    // ---------- rule 11 from both sides ----------

    @Test
    void aCoveredSessionCannotAlsoCarryAPrice() {
        Session covered = new Session(0, 7, 3, LocalDate.now().plusDays(2).toString(), "10:00",
                60, SessionStatus.REQUESTED, null, 5, BigDecimal.ZERO, null, null);
        assertThrows(InvalidFieldException.class, () -> covered.setPrice(new BigDecimal("50.00")));
        assertEquals(0, BigDecimal.ZERO.compareTo(covered.getPrice()));

        Session priced = session();
        assertThrows(InvalidFieldException.class, () -> priced.setSubscriptionId(5));
        assertEquals(null, priced.getSubscriptionId());
    }

    // ---------- the other validated fields ----------

    @Test
    void equipmentRefusesAFuturePurchaseAndMaintenanceBeforeIt() {
        assertThrows(InvalidFieldException.class, () -> new Equipment(0, "Treadmill", "Cardio",
                LocalDate.now().plusDays(3).toString(), EquipmentCondition.NEW,
                EquipmentStatus.AVAILABLE, null));

        Equipment equipment = new Equipment(0, "Treadmill", "Cardio", "2024-05-01",
                EquipmentCondition.NEW, EquipmentStatus.AVAILABLE, null);
        assertThrows(InvalidFieldException.class, () -> equipment.setLastMaintenance("2024-04-30"));
        equipment.setLastMaintenance("2024-05-01");
        assertEquals("2024-05-01", equipment.getLastMaintenance());
        assertThrows(InvalidFieldException.class, () -> equipment.setPurchaseDate("01/05/2024"));
    }

    @Test
    void aProgressRecordNeedsRealMeasurements() {
        ProgressRecord record = new ProgressRecord(0, 7, TODAY, 80.0, 20.0, null, null, null);
        assertThrows(InvalidFieldException.class, () -> record.setWeightKg(Double.NaN));
        assertThrows(InvalidFieldException.class, () -> record.setWeightKg(Double.POSITIVE_INFINITY));
        assertThrows(InvalidFieldException.class, () -> record.setWeightKg(0.0));
        assertThrows(InvalidFieldException.class, () -> record.setBodyFatPct(120.0));
        assertThrows(InvalidFieldException.class, () -> record.setBodyFatPct(Double.NaN));
        assertThrows(InvalidFieldException.class, () -> record.setTargetWeightKg(Double.NaN));
        assertEquals(80.0, record.getWeightKg(), 0.0001);
    }

    @Test
    void staffFieldsAreCheckedAtAssignment() {
        Trainer trainer = new Trainer(0, "Hala Fathy", "01212345678", "hala@example.com",
                "Strength", 5, "NSCA-CSCS", "2022-01-01", new BigDecimal("150.00"));
        assertThrows(InvalidFieldException.class, () -> trainer.setExperienceYears(-1));
        assertThrows(InvalidFieldException.class, () -> trainer.setHourlyRate(new BigDecimal("150.005")));

        Administrator admin = new Administrator();
        admin.setFullName("Mona Adel");
        admin.setPhone("01512345678");
        assertThrows(InvalidFieldException.class, () -> admin.setUsername("ab"));
        assertThrows(InvalidFieldException.class, () -> admin.setUsername("mona adel"));
        assertThrows(InvalidFieldException.class, () -> admin.setPasswordHash("  "));
        admin.setUsername("mona");
        assertEquals("mona", admin.getUsername());
    }

    // ---------- snapshots written before a field existed ----------

    private static <T> T restoredWithNullFields(T entity, String... fieldNames) throws Exception {
        for (String name : fieldNames) {
            Field field = entity.getClass().getDeclaredField(name);
            field.setAccessible(true);
            field.set(entity, null);
        }
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        try (ObjectOutputStream out = new ObjectOutputStream(bytes)) {
            out.writeObject(entity);
        }
        try (ObjectInputStream in = new ObjectInputStream(new ByteArrayInputStream(bytes.toByteArray()))) {
            @SuppressWarnings("unchecked")
            T restored = (T) in.readObject();
            return restored;
        }
    }

    @Test
    void aSnapshotWithANullStateComesBackWithTheEntitysDefault() throws Exception {
        assertEquals(CustomerStatus.ACTIVE,
                restoredWithNullFields(member(), "status").getStatus());
        assertEquals(MembershipStatus.ACTIVE,
                restoredWithNullFields(membership(), "status").getStatus());
        assertEquals(SubscriptionStatus.ACTIVE,
                restoredWithNullFields(subscription(), "status").getStatus());
        assertEquals(SessionStatus.REQUESTED,
                restoredWithNullFields(session(), "status").getStatus());
        assertEquals(AvailabilityStatus.OPEN,
                restoredWithNullFields(new TrainerAvailability(1, 3, TODAY, "09:00", "10:00", 2,
                        AvailabilityStatus.OPEN), "status").getStatus());

        Equipment equipment = restoredWithNullFields(new Equipment(0, "Treadmill", "Cardio",
                "2024-05-01", EquipmentCondition.NEW, EquipmentStatus.AVAILABLE, null),
                "status", "condition");
        assertEquals(EquipmentStatus.AVAILABLE, equipment.getStatus());
        assertEquals(EquipmentCondition.NEW, equipment.getCondition());
    }
}
