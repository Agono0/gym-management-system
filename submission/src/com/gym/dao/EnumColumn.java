package com.gym.dao;

import com.gym.exception.DatabaseException;

import java.util.Arrays;
import java.util.stream.Collectors;

/**
 * Strict reads of an enum stored as its {@code name()} in a TEXT column.
 *
 * <p>The DAOs used to catch {@link IllegalArgumentException} and substitute a plausible default:
 * an unrecognised membership plan became {@code MONTHLY}, an unrecognised customer status became
 * {@code ACTIVE}. That turns one bad or renamed row into a wrong number that looks like a real
 * one — five annual agreements read as monthly inflated the monthly average to $3,166.67 and left
 * the yearly card claiming no agreements had ever been sold.
 *
 * <p>A default is never the right answer here. An unrecognised value means the data and the enum
 * disagree, and the only safe response is to say so, by name, with the row and the accepted
 * values. The message reaches the screen: the screens render load failures through
 * {@code UiKit.errorState}, so a bad row is visible and fixable instead of silent.
 */
final class EnumColumn {

    private EnumColumn() {
    }

    /**
     * Reads one enum value, or throws naming the column, the row and the accepted values.
     *
     * @param type     the enum the column stores
     * @param value    the raw column value (may be null)
     * @param column   the column name, for the message
     * @param rowId    the row's id, for the message
     */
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

    /** The table a value of this enum comes from, so the message names where to look. */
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
