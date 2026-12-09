package com.gym.controller;

import static org.junit.jupiter.api.Assertions.assertEquals;

import com.gym.model.AvailabilityStatus;
import com.gym.model.TrainerAvailability;
import java.time.LocalDate;
import java.util.List;
import org.junit.jupiter.api.Test;

/**
 * The coach capacity gauge measures the places still published from today to the end of this week
 * (the window the roster screen's saturation uses), not every slot the coach has ever published.
 */
class CoachCapacityGaugeTest {

    private static TrainerAvailability slot(int id, String date, int maxCustomers,
            AvailabilityStatus status) {
        return new TrainerAvailability(id, 1, date, "10:00", "11:00", maxCustomers, status);
    }

    @Test
    void capacityIsTheRestOfThisWeeksPublishedPlaces() {
        // 2026-12-09 is a Wednesday, so the week runs 2026-12-07 to 2026-12-13.
        LocalDate today = LocalDate.of(2026, 12, 9);
        List<TrainerAvailability> slots = List.of(
                slot(1, "2026-12-07", 4, AvailabilityStatus.OPEN),      // already gone
                slot(2, "2026-12-09", 8, AvailabilityStatus.CLOSED),    // closed
                slot(3, "2026-12-10", 3, AvailabilityStatus.OPEN),
                slot(4, "2026-12-13", 2, AvailabilityStatus.OPEN),      // Sunday, still this week
                slot(5, "2026-11-30", 6, AvailabilityStatus.OPEN),      // last week
                slot(6, "2026-12-14", 5, AvailabilityStatus.OPEN));     // next week

        assertEquals(5, TrainerProfileController.weeklyCapacity(slots, today));
    }

    @Test
    void capacityIsZeroWithoutSlots() {
        LocalDate today = LocalDate.of(2026, 12, 9);
        assertEquals(0, TrainerProfileController.weeklyCapacity(List.of(), today));
        assertEquals(0, TrainerProfileController.weeklyCapacity(null, today));
    }
}
