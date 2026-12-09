package com.gym.controller;

import static org.junit.jupiter.api.Assertions.assertEquals;

import com.gym.model.AvailabilityStatus;
import com.gym.model.TrainerAvailability;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

/**
 * The availability density heatmap aggregates every slot that shares a weekday-hour cell: two
 * coaches publishing a slot in the same hour must add up, not overwrite each other.
 */
class AvailabilityDensityTest {

    private static TrainerAvailability slot(int id, String date, String start, int maxCustomers,
            AvailabilityStatus status) {
        String end = java.time.LocalTime.parse(start).plusHours(1).toString();
        return new TrainerAvailability(id, 1, date, start, end, maxCustomers, status);
    }

    @Test
    void heatmapCellAddsEverySlotInTheHour() {
        // 2026-12-07 is a Monday.
        List<TrainerAvailability> slots = List.of(
                slot(1, "2026-12-07", "10:00", 2, AvailabilityStatus.OPEN),
                slot(2, "2026-12-07", "10:00", 2, AvailabilityStatus.OPEN),
                slot(3, "2026-12-07", "13:00", 4, AvailabilityStatus.CLOSED));
        Map<Integer, Integer> confirmed = Map.of(1, 1, 2, 1, 3, 2);

        AvailabilityController.DensityGrid grid =
                AvailabilityController.slotDensity(slots, confirmed);

        // Two slots in one hour: 2 booked out of 4 places. Writing the cells slot by slot used
        // to leave whichever slot came last (50%), and the peak read the same way.
        assertEquals(0.5, grid.intensity()[0][4]);
        // The closed slot contributes no capacity and no confirmed occupancy.
        assertEquals(2, grid.confirmed());
        assertEquals(4, grid.capacity());
        assertEquals(0, grid.peakRow());
        assertEquals(4, grid.peakCol());
    }

    @Test
    void bookedHoursOutsideTheGridAreNotPlotted() {
        List<TrainerAvailability> slots = List.of(
                slot(1, "2026-12-07", "05:00", 4, AvailabilityStatus.OPEN),
                slot(2, "2026-12-07", "22:00", 4, AvailabilityStatus.OPEN));

        AvailabilityController.DensityGrid grid =
                AvailabilityController.slotDensity(slots, Map.of(1, 2, 2, 2));

        assertEquals(0, grid.capacity());
        assertEquals(-1, grid.peakRow());
        assertEquals(0.0, grid.intensity()[0][0]);
    }

    @Test
    void emptyWeekHasNoPeak() {
        AvailabilityController.DensityGrid grid =
                AvailabilityController.slotDensity(List.of(), Map.of());
        assertEquals(0, grid.capacity());
        assertEquals(0, grid.confirmed());
        assertEquals(-1, grid.peakRow());
    }
}
