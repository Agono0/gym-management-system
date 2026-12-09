package com.gym.data;

import com.gym.dao.CustomerDao;
import com.gym.dao.MembershipDao;
import com.gym.exception.DatabaseException;
import com.gym.exception.ValidationException;
import com.gym.model.Customer;
import com.gym.model.CustomerStatus;
import com.gym.model.Membership;
import com.gym.model.MembershipStatus;
import com.gym.model.PlanType;
import com.gym.ui.I18n;

import java.time.LocalDate;
import java.util.List;

public final class MemberLifecycle {

    public static final int DEFAULT_FREEZE_DAYS = 7;

    private MemberLifecycle() {
    }

    public static Membership renew(int membershipId) throws DatabaseException, ValidationException {
        MembershipDao memberships = new MembershipDao();
        Membership current = memberships.findById(membershipId);
        if (current == null) {
            throw new ValidationException(I18n.tr("membership.error.gone"));
        }
        for (Membership other : memberships.findByCustomerId(current.getCustomerId())) {
            if (other.getId() != current.getId()
                    && other.getStatus() == MembershipStatus.ACTIVE) {
                throw new ValidationException(I18n.tr("membership.error.renewActive"));
            }
        }
        CustomerDao customers = new CustomerDao();
        Customer customer = customers.findById(current.getCustomerId());
        if (customer == null) {
            throw new ValidationException(
                    I18n.tr("member.error.notFound", current.getCustomerId()));
        }
        CustomerStatus memberStatus = customer.getStatus() == null
                ? CustomerStatus.ACTIVE : customer.getStatus();
        if (memberStatus == CustomerStatus.SUSPENDED) {
            throw new ValidationException(
                    I18n.tr("membership.error.renewSuspended", customer.getFullName()));
        }
        if (memberStatus == CustomerStatus.INACTIVE) {
            customer.setStatus(CustomerStatus.ACTIVE);
            customers.update(customer);
        }
        LocalDate today = LocalDate.now();
        String end = current.getEndDate();
        LocalDate base = current.getStatus() == MembershipStatus.CANCELLED
                || end == null || end.isBlank()
                        ? today
                        : MembershipDao.termBase(LocalDate.parse(end.trim()), today);
        current.setEndDate(base.plusDays(planDays(current.getPlan())).toString());
        current.setStatus(MembershipStatus.ACTIVE);
        memberships.update(current);
        return current;
    }

    private static int planDays(PlanType plan) {
        return switch (plan == null ? PlanType.MONTHLY : plan) {
            case MONTHLY -> 30;
            case QUARTERLY -> 90;
            case YEARLY -> 365;
        };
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

    public static void reinstate(int customerId) throws DatabaseException, ValidationException {
        CustomerDao customers = new CustomerDao();
        Customer customer = customers.findById(customerId);
        if (customer == null) {
            throw new ValidationException("Customer not found with id: " + customerId);
        }
        customer.setStatus(CustomerStatus.ACTIVE);
        customers.update(customer);
    }

    public record StandingCounts(int active, int expiring, int suspended) {
    }

    public static StandingCounts standingCounts(java.util.List<Customer> customers,
                                                java.util.List<Membership> agreements,
                                                LocalDate today) {
        java.util.Map<Integer, java.util.List<Membership>> byCustomer = new java.util.HashMap<>();
        if (agreements != null) {
            for (Membership agreement : agreements) {
                if (agreement != null) {
                    byCustomer.computeIfAbsent(agreement.getCustomerId(),
                            id -> new java.util.ArrayList<>()).add(agreement);
                }
            }
        }
        int active = 0;
        int expiring = 0;
        int suspended = 0;
        if (customers != null) {
            for (Customer customer : customers) {
                MemberStanding standing = MemberStanding.of(customer.getStatus(),
                        byCustomer.get(customer.getId()), today);
                if (standing == MemberStanding.ACTIVE || standing == MemberStanding.EXPIRING) {
                    active++;
                }
                if (standing == MemberStanding.EXPIRING) {
                    expiring++;
                }
                if (standing == MemberStanding.SUSPENDED) {
                    suspended++;
                }
            }
        }
        return new StandingCounts(active, expiring, suspended);
    }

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
