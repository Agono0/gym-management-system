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

public final class MemberLifecycle {

    public static final int DEFAULT_FREEZE_DAYS = 7;

    private MemberLifecycle() {
    }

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

    public static MemberStanding standingOf(int customerId)
            throws DatabaseException, ValidationException {
        Customer customer = new CustomerDao().findById(customerId);
        if (customer == null) {
            throw new ValidationException("Customer not found with id: " + customerId);
        }
        List<Membership> agreements = new MembershipDao().findByCustomerId(customerId);
        return MemberStanding.of(customer.getStatus(), agreements, LocalDate.now());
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
