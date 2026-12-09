package com.gym.data;

import com.gym.model.CustomerStatus;
import com.gym.model.Membership;
import com.gym.model.MembershipStatus;

import java.time.LocalDate;
import java.util.List;

/**
 * The standing one member has today, worked out from the member row and their agreements.
 *
 * <p>The Members list used to read {@code customers.status} alone, so a frozen or cancelled
 * agreement never showed there and a suspended member read "Suspended" whatever the desk did to
 * the plan. This is the one answer every screen reads, so the list, the profile and the Plans
 * table cannot disagree about the same member.
 *
 * <p>Order of precedence, and why:
 * <ul>
 *   <li>a soft-deleted member is {@link #INACTIVE} and a suspended member is {@link #SUSPENDED},
 *       because those are decisions about the person, not about a plan;</li>
 *   <li>a frozen agreement is {@link #FROZEN}, because something is paused and the desk has to
 *       see it;</li>
 *   <li>otherwise the agreement that is running decides: {@link #EXPIRED} once its end date has
 *       passed, {@link #EXPIRING} inside {@link #EXPIRING_DAYS}, else {@link #ACTIVE};</li>
 *   <li>with no running agreement, the newest one is what the member last held, so a cancelled
 *       agreement reads {@link #CANCELLED} and a lapsed one {@link #EXPIRED};</li>
 *   <li>a member who never held an agreement reads {@link #ACTIVE}: they are a member, with
 *       nothing to run out.</li>
 * </ul>
 */
public enum MemberStanding {

    /** In term, nothing expiring and nothing paused. */
    ACTIVE,

    /** In term, but the end date falls inside the expiring window. */
    EXPIRING,

    /** The agreement is paused (rule 7). */
    FROZEN,

    /** The member is suspended (rule 14). */
    SUSPENDED,

    /** The agreement was cancelled (rule 7) and nothing replaced it. */
    CANCELLED,

    /** The agreement ran out. */
    EXPIRED,

    /** The member is soft-deleted (rule 4). */
    INACTIVE;

    /** How many days before the end date a member reads as expiring soon. */
    public static final int EXPIRING_DAYS = 7;

    /**
     * The standing for one member.
     *
     * @param customerStatus the member row's own status, null treated as ACTIVE
     * @param agreements every agreement the member holds, in any order
     * @param today the day the standing is read on
     * @return the standing, never null
     */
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

    /** The i18n key that names this standing on a screen, the same copy the chips use. */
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

    /** Why this standing keeps a member off the booking sheet, or null when it does not. */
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

    /** Whether the agreement still runs on the given day (used by the KPI strip). */
    public boolean isRunning() {
        return this == ACTIVE || this == EXPIRING || this == FROZEN;
    }

    /**
     * Whether one agreement runs later than another: the later end date, and the higher id when
     * the dates match (a sale on the same day replaces the one before it).
     */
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

    /** The agreement's end date, or null when it is missing or unreadable. */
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
