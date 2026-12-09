package com.gym.data;

import com.gym.dao.CustomerDao;
import com.gym.dao.MembershipDao;
import com.gym.exception.DatabaseException;
import com.gym.exception.ValidationException;
import com.gym.model.Customer;
import com.gym.model.CustomerStatus;
import com.gym.model.Membership;
import com.gym.model.MembershipStatus;

import java.time.LocalDate;
import java.util.List;

/**
 * The two decisions about a member as a person: suspending them (rule 14) and putting them back.
 *
 * <p>Both entry points go through here, so the console and the screens cannot drift: suspending
 * a member freezes every agreement that is still running, and reinstating a member clears the
 * member's own status while leaving a frozen agreement frozen, which the desk then unfreezes
 * deliberately so the credited days are visible.
 *
 * <p>Everything else about an agreement (freeze, unfreeze, renew, cancel) is a rule about the
 * agreement itself and stays in {@code MembershipDao}, where the row is written.
 */
public final class MemberLifecycle {

    /**
     * The days a suspension freezes for when the agreement carries no frozen-day count yet. Rule
     * 14 freezes the agreement; the count is what unfreezing later credits back, so a suspension
     * has to leave one behind.
     */
    public static final int DEFAULT_FREEZE_DAYS = 7;

    private MemberLifecycle() {
    }

    /**
     * Rule 14: suspends the member and freezes every agreement that is still running.
     *
     * @param customerId the member to suspend
     * @return how many agreements the suspension froze
     * @throws DatabaseException when a row cannot be read or written
     * @throws ValidationException when the member does not exist
     */
    public static int suspend(int customerId) throws DatabaseException, ValidationException {
        CustomerDao customers = new CustomerDao();
        Customer customer = customers.findById(customerId);
        if (customer == null) {
            throw new ValidationException("Customer not found with id: " + customerId);
        }
        customer.setStatus(CustomerStatus.SUSPENDED);
        customers.update(customer);

        MembershipDao memberships = new MembershipDao();
        int frozen = 0;
        for (Membership agreement : memberships.findByCustomerId(customerId)) {
            if (agreement.getStatus() != MembershipStatus.ACTIVE) {
                continue;
            }
            if (LocalDate.parse(agreement.getEndDate().trim()).isBefore(LocalDate.now())) {
                continue;
            }
            agreement.setStatus(MembershipStatus.FROZEN);
            if (agreement.getFrozenDays() <= 0) {
                agreement.setFrozenDays(DEFAULT_FREEZE_DAYS);
            }
            memberships.update(agreement);
            frozen++;
        }
        return frozen;
    }

    /**
     * Puts a suspended or soft-deleted member back to ACTIVE. Agreements are left exactly as they
     * are: a frozen one stays frozen until the desk unfreezes it, so the days it credits are a
     * decision somebody made rather than a side effect of reinstating.
     *
     * @param customerId the member to reinstate
     * @throws DatabaseException when a row cannot be read or written
     * @throws ValidationException when the member does not exist
     */
    public static void reinstate(int customerId) throws DatabaseException, ValidationException {
        CustomerDao customers = new CustomerDao();
        Customer customer = customers.findById(customerId);
        if (customer == null) {
            throw new ValidationException("Customer not found with id: " + customerId);
        }
        customer.setStatus(CustomerStatus.ACTIVE);
        customers.update(customer);
    }

    /**
     * The member's standing today, read from the member row and every agreement they hold.
     *
     * @param customerId the member
     * @return the standing
     * @throws DatabaseException when a row cannot be read
     * @throws ValidationException when the member does not exist
     */
    public static MemberStanding standingOf(int customerId)
            throws DatabaseException, ValidationException {
        Customer customer = new CustomerDao().findById(customerId);
        if (customer == null) {
            throw new ValidationException("Customer not found with id: " + customerId);
        }
        List<Membership> agreements = new MembershipDao().findByCustomerId(customerId);
        return MemberStanding.of(customer.getStatus(), agreements, LocalDate.now());
    }

    public static Membership unfreeze(int membershipId) throws DatabaseException, ValidationException {
        MembershipDao memberships = new MembershipDao();
        Membership current = memberships.findById(membershipId);
        if (current == null) {
            throw new ValidationException("No agreement found with id: " + membershipId);
        }
        if (current.getStatus() != MembershipStatus.FROZEN) {
            throw new ValidationException("Only a frozen agreement can be unfrozen; #" + membershipId
                    + " is " + current.getStatus() + ".");
        }
        LocalDate newEnd = LocalDate.parse(current.getEndDate())
                .plusDays(Math.min(current.getFrozenDays(), MembershipDao.MAX_FROZEN_DAYS));
        current.setEndDate(newEnd.toString());
        current.setFrozenDays(0);
        current.setStatus(MembershipStatus.ACTIVE);
        memberships.update(current);
        reinstateWhenNothingIsFrozen(current.getCustomerId());
        return current;
    }

    public static boolean reinstateWhenNothingIsFrozen(int customerId)
            throws DatabaseException, ValidationException {
        for (Membership agreement : new MembershipDao().findByCustomerId(customerId)) {
            if (agreement.getStatus() == MembershipStatus.FROZEN) {
                return false;
            }
        }
        CustomerDao customers = new CustomerDao();
        Customer customer = customers.findById(customerId);
        if (customer == null || customer.getStatus() != CustomerStatus.SUSPENDED) {
            return false;
        }
        customer.setStatus(CustomerStatus.ACTIVE);
        customers.update(customer);
        return true;
    }
}
