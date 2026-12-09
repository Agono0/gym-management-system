package com.gym.controller;

import static org.junit.jupiter.api.Assertions.assertEquals;

import com.gym.model.AvailabilityStatus;
import com.gym.model.TrainerAvailability;
import java.time.LocalDate;
import java.util.List;
import org.junit.jupiter.api.Test;

/**
 * The coach capacity gauge measures the places published in the current week, the same window its
 * weekly heatmap plots, instead of every slot the coach has ever published.
 */
class CoachCapacityGaugeTest {

    private static TrainerAvailability slot(int id, String date, int maxCustomers,
            AvailabilityStatus status) {
        return new TrainerAvailability(id, 1, date, "10:00", "11:00", maxCustomers, status);
    }

    @Test
    void capacityIsThisWeeksPublishedPlaces() {
        // 2026-12-09 is a Wednesday, so the week runs 2026-12-07 to 2026-12-13.
        LocalDate today = LocalDate.of(2026, 12, 9);
        List<TrainerAvailability> slots = List.of(
                slot(1, "2026-12-07", 4, AvailabilityStatus.OPEN),
                slot(2, "2026-12-13", 2, AvailabilityStatus.OPEN),
                slot(3, "2026-12-09", 8, AvailabilityStatus.CLOSED),
                slot(4, "2026-11-30", 6, AvailabilityStatus.OPEN),
                slot(5, "2026-12-14", 5, AvailabilityStatus.OPEN));

        assertEquals(6, TrainerProfileController.weeklyCapacity(slots, today));
    }

    @Test
    void capacityIsZeroWithoutSlots() {
        LocalDate today = LocalDate.of(2026, 12, 9);
        assertEquals(0, TrainerProfileController.weeklyCapacity(List.of(), today));
        assertEquals(0, TrainerProfileController.weeklyCapacity(null, today));
    }
}
