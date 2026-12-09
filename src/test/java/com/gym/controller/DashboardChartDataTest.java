package com.gym.controller;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.gym.model.Customer;
import com.gym.model.CustomerStatus;
import com.gym.model.Membership;
import com.gym.model.MembershipStatus;
import io.m3fx.controls.chart.M3DataSeries;
import java.time.LocalDate;
import java.util.List;
import org.junit.jupiter.api.Test;

/**
 * The dashboard's chart series carry the metric and the axis their cards claim: the traffic
 * spline is labelled with the hours its buckets stand for, and the sparkline under ACTIVE
 * MEMBERS plots members, not check-ins.
 */
class DashboardChartDataTest {

    private static Customer member(int id, CustomerStatus status) {
        Customer customer = new Customer();
        customer.setId(id);
        customer.setStatus(status);
        return customer;
    }

    private static Membership plan(int id, int customerId, String start, String end,
            MembershipStatus status) {
        Membership membership = new Membership();
        membership.setId(id);
        membership.setCustomerId(customerId);
        membership.setStartDate(start);
        membership.setEndDate(end);
        membership.setStatus(status);
        return membership;
    }

    @Test
    void checkInsBucketIntoTheOpeningHours() {
        assertEquals(0, DashboardController.hourBucket("06:05"));
        assertEquals(4, DashboardController.hourBucket("10:45"));
        assertEquals(15, DashboardController.hourBucket("21:00"));
        // Outside the 06:00-21:00 window a check-in clamps to the nearest plotted hour.
        assertEquals(0, DashboardController.hourBucket("05:30"));
        assertEquals(15, DashboardController.hourBucket("23:10"));
        assertEquals(0, DashboardController.hourBucket("not a time"));
    }

    @Test
    void hourlySeriesLabelsItsAxisWithHoursNotPointIndices() {
        assertEquals(16, DashboardController.CHART_HOURS);
        String[] labels = DashboardController.hourLabels();
        assertEquals("06:00", labels[0]);
        assertEquals("21:00", labels[15]);

        M3DataSeries series = DashboardController.hourlySeries("Today", new double[] {1, 2, 3});
        assertEquals(3, series.getData().size());
        assertEquals("06:00", series.getData().get(0).getLabel());
        assertEquals("07:00", series.getData().get(1).getLabel());
        assertEquals("08:00", series.getData().get(2).getLabel());
        assertEquals(3.0, series.getData().get(2).getValue());
    }

    @Test
    void memberTrendCountsMembersNotCheckIns() {
        LocalDate today = LocalDate.of(2026, 12, 9);
        List<Customer> customers = List.of(member(1, CustomerStatus.ACTIVE),
                member(2, CustomerStatus.ACTIVE));
        List<Membership> memberships = List.of(
                plan(1, 1, "2026-11-01", "2027-01-01", MembershipStatus.ACTIVE),
                plan(2, 2, "2026-12-09", "2027-01-09", MembershipStatus.ACTIVE));

        double[] trend = DashboardController.activeMembersTrend(customers, memberships, today);

        assertEquals(14, trend.length);
        // 13 days ago only the first plan had started; today both cover the day.
        assertEquals(1.0, trend[0]);
        assertEquals(1.0, trend[12]);
        assertEquals(2.0, trend[13]);
    }

    @Test
    void memberTrendCountsACustomerOnceAndSkipsCancelledPlans() {
        LocalDate today = LocalDate.of(2026, 12, 9);
        List<Customer> customers = List.of(member(1, CustomerStatus.ACTIVE),
                member(2, CustomerStatus.ACTIVE), member(3, CustomerStatus.INACTIVE));
        List<Membership> memberships = List.of(
                // Two overlapping plans for one member: one member, not two.
                plan(1, 1, "2026-06-01", "2027-06-01", MembershipStatus.ACTIVE),
                plan(2, 1, "2026-12-01", "2027-01-01", MembershipStatus.ACTIVE),
                // Cancelled: the member is not on a live plan.
                plan(3, 2, "2026-11-01", "2027-01-01", MembershipStatus.CANCELLED),
                // Inactive member: the roster filter keeps them out, matching the KPI.
                plan(4, 3, "2026-11-01", "2027-01-01", MembershipStatus.ACTIVE));

        double[] trend = DashboardController.activeMembersTrend(customers, memberships, today);

        assertEquals(1.0, trend[13]);
    }

    @Test
    void memberTrendIsAllZeroWithoutPlans() {
        double[] trend = DashboardController.activeMembersTrend(List.of(), List.of(),
                LocalDate.of(2026, 12, 9));
        assertEquals(14, trend.length);
        for (double point : trend) {
            assertEquals(0.0, point);
        }
        assertTrue(trend[13] == 0.0);
    }
}
