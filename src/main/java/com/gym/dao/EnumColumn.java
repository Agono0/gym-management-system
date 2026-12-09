package com.gym.dao;

import com.gym.exception.DatabaseException;

import java.util.Arrays;
import java.util.stream.Collectors;

final class EnumColumn {

    private EnumColumn() {
    }

    static <E extends Enum<E>> E require(Class<E> type, String value, String column, int rowId)
            throws DatabaseException {
        if (value != null) {
            for (E constant : type.getEnumConstants()) {
                if (constant.name().equals(value)) {
                    return constant;
                }
            }
        }
        throw new DatabaseException(String.format(
                "%s.%s holds %s for row %d; the app knows only %s. Fix the row or add the value — "
                        + "it will not be guessed.",
                tableOf(type), column,
                value == null ? "NULL" : "'" + value + "'", rowId,
                Arrays.stream(type.getEnumConstants()).map(Enum::name).collect(Collectors.joining(", "))));
    }

    private static <E extends Enum<E>> String tableOf(Class<E> type) {
        return switch (type.getSimpleName()) {
            case "PlanType", "MembershipStatus" -> "memberships";
            case "CustomerStatus" -> "customers";
            case "SessionStatus" -> "sessions";
            case "PaymentMethod" -> "payments";
            case "EquipmentCondition", "EquipmentStatus" -> "equipment";
            case "AvailabilityStatus" -> "trainer_availability";
            case "SubscriptionStatus" -> "trainer_subscriptions";
            case "StaffRole" -> "administrators";
            default -> type.getSimpleName();
        };
    }
}
