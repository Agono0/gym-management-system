package com.gym.model;

import java.math.BigDecimal;
import java.util.Map;
import java.util.Optional;

public final class PlanCatalogue {

    private static final Map<PlanType, BigDecimal> LIST_PRICES = Map.of(
            PlanType.MONTHLY, new BigDecimal("60.00"),
            PlanType.QUARTERLY, new BigDecimal("150.00"),
            PlanType.YEARLY, new BigDecimal("500.00"));

    private PlanCatalogue() {
    }

    public static Optional<BigDecimal> priceOf(PlanType plan) {
        BigDecimal price = plan == null ? null : LIST_PRICES.get(plan);
        return price == null || price.signum() <= 0 ? Optional.empty() : Optional.of(price);
    }
}
