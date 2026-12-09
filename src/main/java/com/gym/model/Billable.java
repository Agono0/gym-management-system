package com.gym.model;

import java.math.BigDecimal;

public interface Billable {

    int customerId();

    BigDecimal amountDue();

    String billingLabel();

    void linkInto(Payment payment);
}
