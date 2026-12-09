package com.gym.data;

import com.gym.model.CustomerStatus;
import com.gym.model.Membership;
import com.gym.model.MembershipStatus;

import java.time.LocalDate;
import java.util.List;

public enum MemberStanding {

    ACTIVE,

    EXPIRING,

    FROZEN,

    SUSPENDED,

    CANCELLED,

    EXPIRED,

    INACTIVE;

    public static final int EXPIRING_DAYS = 7;

    public static MemberStanding of(CustomerStatus customerStatus, List<Membership> agreements,
                                    LocalDate today) {
        CustomerStatus status = customerStatus == null ? CustomerStatus.ACTIVE : customerStatus;
        if (status == CustomerStatus.INACTIVE) {
            return INACTIVE;
        }
        if (status == CustomerStatus.SUSPENDED) {
            return SUSPENDED;
        }
        if (agreements == null || agreements.isEmpty()) {
            return ACTIVE;
        }
        LocalDate day = today == null ? LocalDate.now() : today;
        Membership running = null;
        Membership newest = null;
        boolean frozen = false;
        for (Membership agreement : agreements) {
            if (agreement == null) {
                continue;
            }
            if (agreement.getStatus() == MembershipStatus.FROZEN) {
                frozen = true;
            }
            if (agreement.getStatus() == MembershipStatus.ACTIVE
                    || agreement.getStatus() == MembershipStatus.FROZEN) {
                if (running == null || runsLater(agreement, running)) {
                    running = agreement;
                }
            }
            if (newest == null || runsLater(agreement, newest)) {
                newest = agreement;
            }
        }
        if (frozen) {
            return FROZEN;
        }
        if (running == null) {
            return newest != null && newest.getStatus() == MembershipStatus.CANCELLED
                    ? CANCELLED : EXPIRED;
        }
        LocalDate end = endOf(running);
        if (end == null) {
            return ACTIVE;
        }
        if (end.isBefore(day)) {
            return EXPIRED;
        }
        return end.isAfter(day.plusDays(EXPIRING_DAYS)) ? ACTIVE : EXPIRING;
    }

    public String i18nKey() {
        return switch (this) {
            case ACTIVE -> "roster.status.active";
            case EXPIRING -> "roster.status.expiring";
            case FROZEN -> "roster.status.frozen";
            case SUSPENDED -> "roster.status.suspended";
            case CANCELLED -> "roster.status.cancelled";
            case EXPIRED -> "roster.status.expired";
            case INACTIVE -> "roster.status.inactive";
        };
    }

    public boolean allowsBooking() {
        return this == ACTIVE || this == EXPIRING;
    }

    public String bookingRefusal() {
        return switch (this) {
            case ACTIVE, EXPIRING -> null;
            case FROZEN -> "their agreement is frozen; unfreeze it before booking them in";
            case SUSPENDED -> "the member is suspended; reinstate them before booking them in";
            case CANCELLED -> "their agreement was cancelled and nothing replaced it; sell them a plan";
            case EXPIRED -> "their agreement ran out; renew it or sell them a plan";
            case INACTIVE -> "the member record is deleted";
        };
    }

    public boolean isRunning() {
        return this == ACTIVE || this == EXPIRING || this == FROZEN;
    }

    private static boolean runsLater(Membership candidate, Membership current) {
        LocalDate a = endOf(candidate);
        LocalDate b = endOf(current);
        if (a == null) {
            return false;
        }
        if (b == null) {
            return true;
        }
        if (!a.equals(b)) {
            return a.isAfter(b);
        }
        return candidate.getId() > current.getId();
    }

    private static LocalDate endOf(Membership agreement) {
        String end = agreement.getEndDate();
        if (end == null || end.isBlank()) {
            return null;
        }
        try {
            return LocalDate.parse(end.trim());
        } catch (java.time.format.DateTimeParseException notADate) {
            return null;
        }
    }
}
