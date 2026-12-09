package com.gym.model;

import java.math.BigDecimal;
import java.util.Map;
import java.util.Optional;

/**
 * What each plan costs: the price the plan itself carries, which is what a sale charges.
 *
 * <p>A sale used to take its price from the newest agreement on the plan, so a comped month or a
 * discounted row became the price of every sale that followed it. The price belongs to the plan,
 * not to whatever sold last, and a plan that carries none cannot be sold.
 */
public final class PlanCatalogue {

    /** The list price of each plan, the number the desk charges and the receipt prints. */
    private static final Map<PlanType, BigDecimal> LIST_PRICES = Map.of(
            PlanType.MONTHLY, new BigDecimal("60.00"),
            PlanType.QUARTERLY, new BigDecimal("150.00"),
            PlanType.YEARLY, new BigDecimal("500.00"));

    private PlanCatalogue() {
    }

    /**
     * The price a plan sells at.
     *
     * @param plan the plan
     * @return its price, or empty when the plan carries none and the sale has to be refused
     */
    public static Optional<BigDecimal> priceOf(PlanType plan) {
        BigDecimal price = plan == null ? null : LIST_PRICES.get(plan);
        return price == null || price.signum() <= 0 ? Optional.empty() : Optional.of(price);
    }
}
