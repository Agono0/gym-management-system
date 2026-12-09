package com.gym.controller;

import static org.junit.jupiter.api.Assertions.assertEquals;

import com.gym.model.AvailabilityStatus;
import com.gym.model.TrainerAvailability;
import java.time.LocalDate;
import java.util.List;
import org.junit.jupiter.api.Test;

class CoachCapacityGaugeTest {

    private static TrainerAvailability slot(int id, String date, int maxCustomers,
            AvailabilityStatus status) {
        return new TrainerAvailability(id, 1, date, "10:00", "11:00", maxCustomers, status);
    }

    @Test
    void capacityIsTheRestOfThisWeeksPublishedPlaces() {
        LocalDate today = LocalDate.of(2026, 12, 9);
        List<TrainerAvailability> slots = List.of(
                slot(1, "2026-12-07", 4, AvailabilityStatus.OPEN),
                slot(2, "2026-12-09", 8, AvailabilityStatus.CLOSED),
                slot(3, "2026-12-10", 3, AvailabilityStatus.OPEN),
                slot(4, "2026-12-13", 2, AvailabilityStatus.OPEN),
                slot(5, "2026-11-30", 6, AvailabilityStatus.OPEN),
                slot(6, "2026-12-14", 5, AvailabilityStatus.OPEN));

        assertEquals(5, TrainerProfileController.weeklyCapacity(slots, today));
    }

    @Test
    void capacityIsZeroWithoutSlots() {
        LocalDate today = LocalDate.of(2026, 12, 9);
        assertEquals(0, TrainerProfileController.weeklyCapacity(List.of(), today));
        assertEquals(0, TrainerProfileController.weeklyCapacity(null, today));
    }
}
