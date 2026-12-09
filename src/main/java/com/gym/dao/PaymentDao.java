package com.gym.dao;

import com.gym.model.Permission;
import com.gym.security.Permissions;
import com.gym.exception.DatabaseException;
import com.gym.exception.ValidationException;
import com.gym.model.Payment;
import com.gym.model.PaymentMethod;
import com.gym.ui.I18n;
import com.gym.util.DatabaseConnection;

import java.math.BigDecimal;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.sql.Types;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.List;

// Database operations for payments
public class PaymentDao {

    /**
     * Issues the next unique receipt number from the existing rows (REC-####).
     *
     * @param payments the rows already stored
     * @return the next number in the sequence
     */
    public static String nextReceiptNumber(List<Payment> payments) {
        String prefix = com.gym.settings.SettingsService.get().receiptPrefix();
        String shape = java.util.regex.Pattern.quote(prefix) + "-\\d+";
        int max = 1000;
        for (Payment payment : payments) {
            String receipt = payment.getReceiptNo() == null ? "" : payment.getReceiptNo().trim();
            if (receipt.matches(shape)) {
                max = Math.max(max, Integer.parseInt(receipt.substring(prefix.length() + 1)));
            }
        }
        return prefix + "-" + (max + 1);
    }

    /**
     * The day a stored payment is dated, read the way every screen has to read it: trimmed and
     * parsed, {@code null} when the column is blank or malformed.
     *
     * <p>This is one rule because it used to be two. The dashboard trimmed the column and parsed
     * it; the register compared it to today with {@code equals}. The two agreed only because
     * {@link Payment#setDate} normalises what it stores: a reader that took the column raw, or a
     * change to that normalisation, would have split the two screens into two revenue figures for
     * one day. Both ask this now.
     *
     * @param payment the row, or null
     * @return the day it is dated, or null when there is no usable date
     */
    public static LocalDate dayOf(Payment payment) {
        if (payment == null || payment.getDate() == null) {
            return null;
        }
        try {
            return LocalDate.parse(payment.getDate().trim());
        } catch (DateTimeParseException malformed) {
            return null;
        }
    }

    /**
     * True when the DAO refused a row because its receipt number was already taken.
     *
     * @param refusal the validation refusal
     * @return whether the refusal is a duplicate receipt
     */
    public static boolean isDuplicateReceipt(ValidationException refusal) {
        String message = refusal == null ? null : refusal.getMessage();
        return message != null && message.startsWith("Duplicate receipt number");
    }

    public Payment insert(Payment payment) throws DatabaseException, ValidationException {
        Permissions.require(Permission.PAYMENT_WRITE);
        validate(payment, false);
        if (payment.getId() != 0) {
            throw new ValidationException("Payment #" + payment.getId()
                    + " is already saved; update it instead of inserting it again.");
        }
        String sql = "INSERT INTO payments (customer_id, membership_id, subscription_id, session_id, "
                + "amount, method, payment_date, receipt_no, voided, void_reason, voided_date, previous_amount) "
                + "VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)";

        try (Connection conn = DatabaseConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {

            ps.setInt(1, payment.getCustomerId());
            if (payment.getMembershipId() != null) {
                ps.setInt(2, payment.getMembershipId());
            } else {
                ps.setNull(2, Types.INTEGER);
            }
            if (payment.getSubscriptionId() != null) {
                ps.setInt(3, payment.getSubscriptionId());
            } else {
                ps.setNull(3, Types.INTEGER);
            }
            if (payment.getSessionId() != null) {
                ps.setInt(4, payment.getSessionId());
            } else {
                ps.setNull(4, Types.INTEGER);
            }
            ps.setBigDecimal(5, payment.getAmount());
            ps.setString(6, payment.getMethod().name());
            ps.setString(7, payment.getDate());
            ps.setString(8, payment.getReceiptNo().trim());
            ps.setInt(9, payment.isVoided() ? 1 : 0);
            ps.setString(10, payment.getVoidReason());
            ps.setString(11, payment.getVoidedDate());
            if (payment.getPreviousAmount() != null) {
                ps.setBigDecimal(12, payment.getPreviousAmount());
            } else {
                ps.setNull(12, Types.NUMERIC);
            }

            ps.executeUpdate();
            try (ResultSet rs = ps.getGeneratedKeys()) {
                if (rs.next()) {
                    payment.setId(rs.getInt(1));
                }
            }
            return payment;
        } catch (SQLException e) {
            // UNIQUE receipt race: same message as the app-level check
            if (e.getMessage() != null && e.getMessage().contains("UNIQUE")) {
                throw new ValidationException("Duplicate receipt number: " + payment.getReceiptNo().trim());
            }
            throw new DatabaseException("Failed to insert payment", e);
        }
    }

    public void update(Payment payment) throws DatabaseException, ValidationException {
        Permissions.require(Permission.PAYMENT_WRITE);
        // Rule 19 keeps a voided payment as history; who may void one, and who may change what a
        // recorded payment says, are both manager decisions. The link is neither: it is the
        // payment's identity, so it is refused to every role.
        Payment stored = findById(payment.getId());
        if (stored != null) {
            requireLinkUnchanged(stored, payment);
            if (!stored.isVoided() && payment.isVoided()) {
                Permissions.require(Permission.PAYMENT_VOID);
            }
            if (stored.getAmount() != null && payment.getAmount() != null
                    && stored.getAmount().compareTo(payment.getAmount()) != 0) {
                Permissions.require(Permission.PAYMENT_REPRICE);
            }
            if (correctsSettlement(stored, payment)) {
                Permissions.require(Permission.PAYMENT_CORRECT);
            }
        }
        validate(payment, true);
        String sql = "UPDATE payments SET customer_id = ?, membership_id = ?, subscription_id = ?, session_id = ?, "
                + "amount = ?, method = ?, payment_date = ?, receipt_no = ?, voided = ?, "
                + "void_reason = ?, voided_date = ?, previous_amount = ? WHERE id = ?";

        try (Connection conn = DatabaseConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {

            ps.setInt(1, payment.getCustomerId());
            if (payment.getMembershipId() != null) {
                ps.setInt(2, payment.getMembershipId());
            } else {
                ps.setNull(2, Types.INTEGER);
            }
            if (payment.getSubscriptionId() != null) {
                ps.setInt(3, payment.getSubscriptionId());
            } else {
                ps.setNull(3, Types.INTEGER);
            }
            if (payment.getSessionId() != null) {
                ps.setInt(4, payment.getSessionId());
            } else {
                ps.setNull(4, Types.INTEGER);
            }
            ps.setBigDecimal(5, payment.getAmount());
            ps.setString(6, payment.getMethod().name());
            ps.setString(7, payment.getDate());
            ps.setString(8, payment.getReceiptNo().trim());
            ps.setInt(9, payment.isVoided() ? 1 : 0);
            ps.setString(10, payment.getVoidReason());
            ps.setString(11, payment.getVoidedDate());
            if (payment.getPreviousAmount() != null) {
                ps.setBigDecimal(12, payment.getPreviousAmount());
            } else {
                ps.setNull(12, Types.NUMERIC);
            }
            ps.setInt(13, payment.getId());

            int rows = ps.executeUpdate();
            if (rows == 0) {
                throw new ValidationException("No payment found with id: " + payment.getId());
            }
        } catch (SQLException e) {
            throw new DatabaseException("Failed to update payment with id: " + payment.getId(), e);
        }
    }

    /**
     * Refuses an update that moves a saved payment to another member or another target.
     *
     * <p>What a payment is against is what it settled: the member it belongs to and the one
     * membership, subscription or session it paid for. Changing that is not a correction of this
     * payment, it is a different transaction wearing the same row, and the money would move
     * between members with nothing in the ledger to say so. The audit-clean route already exists -
     * rule 19's void plus a replacement payment - so this is refused for every role, admin
     * included, and the refusal names the route.
     *
     * @param stored the row as it is saved
     * @param requested the row as the caller wants it
     * @throws ValidationException naming what changed and how to record it instead
     */
    private void requireLinkUnchanged(Payment stored, Payment requested) throws ValidationException {
        boolean moved = stored.getCustomerId() != requested.getCustomerId()
                || !java.util.Objects.equals(stored.getMembershipId(), requested.getMembershipId())
                || !java.util.Objects.equals(stored.getSubscriptionId(), requested.getSubscriptionId())
                || !java.util.Objects.equals(stored.getSessionId(), requested.getSessionId());
        if (!moved) {
            return;
        }
        throw new ValidationException("Payment #" + stored.getId() + " is recorded against "
                + describeTarget(stored) + " and cannot be moved to " + describeTarget(requested)
                + "; void it and record the new payment instead");
    }

    /** The member and the one target a payment is recorded against, for a refusal that names both. */
    private String describeTarget(Payment payment) {
        String target;
        if (payment.getMembershipId() != null) {
            target = "membership #" + payment.getMembershipId();
        } else if (payment.getSubscriptionId() != null) {
            target = "coach subscription #" + payment.getSubscriptionId();
        } else if (payment.getSessionId() != null) {
            target = "session #" + payment.getSessionId();
        } else {
            target = "no target";
        }
        return "member #" + payment.getCustomerId() + " for " + target;
    }

    /**
     * Whether an update changes how the payment was taken - its method, its receipt number or the
     * day on it - as opposed to its void fields, which rule 19 handles on its own. These are the
     * facts the ledger and the paper receipt are reconciled on, so a change to one is a
     * correction that has to be asked for by someone who may make it.
     */
    private boolean correctsSettlement(Payment stored, Payment requested) {
        if (stored.getMethod() != requested.getMethod()) {
            return true;
        }
        String storedDate = stored.getDate() == null ? "" : stored.getDate().trim();
        String requestedDate = requested.getDate() == null ? "" : requested.getDate().trim();
        if (!storedDate.equals(requestedDate)) {
            return true;
        }
        String storedReceipt = stored.getReceiptNo() == null ? "" : stored.getReceiptNo().trim();
        String requestedReceipt = requested.getReceiptNo() == null ? "" : requested.getReceiptNo().trim();
        return !storedReceipt.equals(requestedReceipt);
    }

    public void delete(int id) throws DatabaseException, ValidationException {
        Permissions.require(Permission.PAYMENT_VOID);
        String sql = "DELETE FROM payments WHERE id = ?";
        try (Connection conn = DatabaseConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, id);
            int rows = ps.executeUpdate();
            if (rows == 0) {
                throw new ValidationException("No payment found with id: " + id);
            }
        } catch (SQLException e) {
            throw new DatabaseException("Failed to delete payment with id: " + id, e);
        }
    }

    public Payment findById(int id) throws DatabaseException {
        String sql = "SELECT * FROM payments WHERE id = ?";
        try (Connection conn = DatabaseConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, id);
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) {
                    return mapRow(rs);
                }
            }
            return null;
        } catch (SQLException e) {
            throw new DatabaseException("Failed to find payment with id: " + id, e);
        }
    }

    public Payment findByReceiptNo(String receiptNo) throws DatabaseException {
        String sql = "SELECT * FROM payments WHERE receipt_no = ?";
        try (Connection conn = DatabaseConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, receiptNo);
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) {
                    return mapRow(rs);
                }
            }
            return null;
        } catch (SQLException e) {
            throw new DatabaseException("Failed to find payment with receipt: " + receiptNo, e);
        }
    }

    public List<Payment> findByCustomerId(int customerId) throws DatabaseException {
        List<Payment> list = new ArrayList<>();
        String sql = "SELECT * FROM payments WHERE customer_id = ? ORDER BY payment_date DESC";
        try (Connection conn = DatabaseConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, customerId);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    list.add(mapRow(rs));
                }
            }
            return list;
        } catch (SQLException e) {
            throw new DatabaseException("Failed to load payments for customer: " + customerId, e);
        }
    }

    public List<Payment> findSince(LocalDate from) throws DatabaseException {
        List<Payment> list = new ArrayList<>();
        String sql = "SELECT * FROM payments WHERE payment_date >= ? ORDER BY id ASC";
        try (Connection conn = DatabaseConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, from.toString());
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    list.add(mapRow(rs));
                }
            }
            return list;
        } catch (SQLException e) {
            throw new DatabaseException("Failed to load payments since " + from, e);
        }
    }

    public List<Payment> findAll() throws DatabaseException {
        List<Payment> list = new ArrayList<>();
        String sql = "SELECT * FROM payments ORDER BY id ASC";
        try (Connection conn = DatabaseConnection.getConnection();
             Statement stmt = conn.createStatement();
             ResultSet rs = stmt.executeQuery(sql)) {
            while (rs.next()) {
                list.add(mapRow(rs));
            }
            return list;
        } catch (SQLException e) {
            throw new DatabaseException("Failed to load payments", e);
        }
    }

    private Payment mapRow(ResultSet rs) throws SQLException, com.gym.exception.DatabaseException {
        Payment p = new Payment();
        p.setId(rs.getInt("id"));
        p.setCustomerId(rs.getInt("customer_id"));
        int memId = rs.getInt("membership_id");
        p.setMembershipId(rs.wasNull() ? null : memId);
        int subId = rs.getInt("subscription_id");
        p.setSubscriptionId(rs.wasNull() ? null : subId);
        int sesId = rs.getInt("session_id");
        p.setSessionId(rs.wasNull() ? null : sesId);
        p.setAmount(rs.getBigDecimal("amount"));
        p.setMethod(EnumColumn.require(PaymentMethod.class, rs.getString("method"), "method", rs.getInt("id")));
        String storedDate = rs.getString("payment_date");
        try {
            p.setDate(storedDate);
        } catch (com.gym.exception.InvalidFieldException unreadable) {
            // A row whose date the model cannot parse is still money that was taken: keep the
            // column as stored so the row loads, and let every figure read it through dayOf.
            p.setStoredDate(storedDate);
        }
        p.setReceiptNo(rs.getString("receipt_no"));
        p.setVoided(rs.getInt("voided") == 1);
        p.setVoidReason(rs.getString("void_reason"));
        p.setVoidedDate(rs.getString("voided_date"));
        p.setPreviousAmount(rs.getBigDecimal("previous_amount"));
        return p;
    }

    private void validate(Payment p, boolean isUpdate) throws ValidationException, DatabaseException {
        if (p == null) {
            throw new ValidationException("Payment cannot be null");
        }
        if (p.getCustomerId() <= 0 || !customerExists(p.getCustomerId())) {
            throw new ValidationException("Customer does not exist with id: " + p.getCustomerId());
        }
        if (p.getAmount() == null || p.getAmount().compareTo(BigDecimal.ZERO) <= 0) {
            throw new ValidationException("Payment amount must be greater than zero");
        }
        if (p.getMethod() == null) {
            throw new ValidationException("Payment method is required");
        }
        if (p.getDate() == null || !isValidDate(p.getDate())) {
            throw new ValidationException("Payment date must be in yyyy-MM-dd format");
        }
        if (p.getVoidedDate() != null && !p.getVoidedDate().trim().isEmpty() && !isValidDate(p.getVoidedDate())) {
            throw new ValidationException("Voided date must be in yyyy-MM-dd format");
        }
        if (p.getReceiptNo() == null || p.getReceiptNo().trim().isEmpty()) {
            throw new ValidationException("Receipt number is required");
        }

        Payment duplicate = findByReceiptNo(p.getReceiptNo().trim());
        if (duplicate != null && (!isUpdate || duplicate.getId() != p.getId())) {
            throw new ValidationException("Duplicate receipt number: " + p.getReceiptNo().trim());
        }

        int links = 0;
        if (p.getMembershipId() != null) {
            links++;
        }
        if (p.getSubscriptionId() != null) {
            links++;
        }
        if (p.getSessionId() != null) {
            links++;
        }
        if (links != 1) {
            throw new ValidationException(I18n.tr("payment.error.oneTarget"));
        }

        if (p.getMembershipId() != null) {
            verifyLinkedOwner("memberships", p.getMembershipId().intValue(), p.getCustomerId());
        } else if (p.getSubscriptionId() != null) {
            verifyLinkedOwner("trainer_subscriptions", p.getSubscriptionId().intValue(), p.getCustomerId());
        } else if (p.getSessionId() != null) {
            verifyLinkedOwner("sessions", p.getSessionId().intValue(), p.getCustomerId());
        }

        // Rule 19: a voided payment is history. It cannot be un-voided and its amount cannot be
        // edited, because the correction is the void fields plus a replacement payment, and a
        // second route to the same end leaves two audit trails that disagree.
        if (isUpdate) {
            Payment existing = findById(p.getId());
            if (existing != null && existing.isVoided()) {
                if (!p.isVoided()) {
                    throw new ValidationException(I18n.tr("payment.error.voidedImmutable",
                            p.getId()));
                }
                if (existing.getAmount() != null && p.getAmount() != null
                        && existing.getAmount().compareTo(p.getAmount()) != 0) {
                    throw new ValidationException(I18n.tr("payment.error.voidedAmount",
                            p.getId(), existing.getAmount().toPlainString()));
                }
                if (correctsSettlement(existing, p)) {
                    throw new ValidationException(I18n.tr("payment.error.voidedSettlement",
                            p.getId()));
                }
            }
        }

        // A voided payment is the record of money that came back, so it has to say why and when:
        // a void with no reason is a row nobody can explain a month later, and the register's
        // dialog asks for both.
        if (p.isVoided()) {
            if (p.getVoidReason() == null || p.getVoidReason().trim().isEmpty()) {
                throw new ValidationException("A voided payment must record why it was voided");
            }
            if (p.getVoidedDate() == null || p.getVoidedDate().trim().isEmpty()) {
                throw new ValidationException("A voided payment must record the day it was voided");
            }
        }

        // The price ceiling holds for every row on its way in, and for a saved row only while it is
        // live: a row is never born voided over the price, and voiding money already taken must not
        // be blocked by a balance the void can no longer change.
        if (!isUpdate || !p.isVoided()) {
            requireWithinRemaining(p, p.getId());
        }
    }

    /**
     * Rule 6 for one membership, as a read: its price minus every live payment linked to it,
     * floored at zero, in {@link BigDecimal}. A cancelled membership owes nothing, and a
     * membership with no price owes nothing - the same reading {@link #requireWithinRemaining}
     * enforces when a payment is recorded. The membership inspector asks this instead of adding
     * the payments up itself in {@code double}, so the balance a screen shows and the balance the
     * write guard enforces cannot disagree.
     */
    public BigDecimal outstandingForMembership(int membershipId) throws DatabaseException {
        String sql = "SELECT m.price, m.status, "
                + "COALESCE((SELECT SUM(p.amount) FROM payments p "
                + "WHERE p.membership_id = m.id AND p.voided = 0), 0) AS paid "
                + "FROM memberships m WHERE m.id = ?";
        try (Connection conn = DatabaseConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, membershipId);
            try (ResultSet rs = ps.executeQuery()) {
                if (!rs.next()) {
                    return BigDecimal.ZERO;
                }
                BigDecimal price = rs.getBigDecimal(1);
                String status = rs.getString(2);
                BigDecimal paid = rs.getBigDecimal(3);
                if (price == null || "CANCELLED".equals(status)) {
                    return BigDecimal.ZERO;
                }
                BigDecimal remaining = price.subtract(paid == null ? BigDecimal.ZERO : paid);
                return remaining.compareTo(BigDecimal.ZERO) > 0 ? remaining : BigDecimal.ZERO;
            }
        } catch (SQLException e) {
            throw new DatabaseException("Failed to total the payments for membership #" + membershipId, e);
        }
    }

    // Rule 6, ported from the submission snapshot: refuses a live payment for a
    // cancelled/unconfirmed item, or one larger than what is still owed. ignorePaymentId is
    // left out of the "already paid" total (the payment itself, or one about to be voided).
    public void requireWithinRemaining(Payment p, int ignorePaymentId) throws ValidationException, DatabaseException {
        if (p.getAmount() != null && p.getAmount().stripTrailingZeros().scale() > 2) {
            throw new ValidationException("Payment amount can have at most 2 decimal places: "
                    + p.getAmount().toPlainString());
        }
        String table;
        String priceColumn;
        String linkColumn;
        String label;
        int targetId;
        if (p.getMembershipId() != null) {
            table = "memberships";
            priceColumn = "price";
            linkColumn = "membership_id";
            label = "membership";
            targetId = p.getMembershipId().intValue();
        } else if (p.getSubscriptionId() != null) {
            table = "trainer_subscriptions";
            priceColumn = "rate_per_period";
            linkColumn = "subscription_id";
            label = "subscription";
            targetId = p.getSubscriptionId().intValue();
        } else if (p.getSessionId() != null) {
            table = "sessions";
            priceColumn = "price";
            linkColumn = "session_id";
            label = "session";
            targetId = p.getSessionId().intValue();
        } else {
            return;
        }

        BigDecimal price;
        String status;
        String itemSql = "SELECT " + priceColumn + ", status FROM " + table + " WHERE id = ?";
        try (Connection conn = DatabaseConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(itemSql)) {
            ps.setInt(1, targetId);
            try (ResultSet rs = ps.executeQuery()) {
                if (!rs.next()) {
                    throw new ValidationException("Linked record does not exist in " + table + " with id " + targetId);
                }
                price = rs.getBigDecimal(1);
                status = rs.getString(2);
            }
        } catch (SQLException e) {
            throw new DatabaseException("Failed to read the price of " + label + " #" + targetId, e);
        }

        if ("CANCELLED".equals(status)) {
            throw new ValidationException("Cannot take a payment for CANCELLED " + label + " #" + targetId);
        }
        if ("sessions".equals(table) && "REQUESTED".equals(status)) {
            throw new ValidationException("Session #" + targetId + " is only REQUESTED - confirm it before taking payment");
        }
        if (price == null || price.compareTo(BigDecimal.ZERO) <= 0) {
            throw new ValidationException("There is nothing to pay for " + label + " #" + targetId + " (price EGP 0)");
        }

        // Sum in Java with BigDecimal, so the total stays exact
        BigDecimal paid = BigDecimal.ZERO;
        String paidSql = "SELECT amount FROM payments WHERE " + linkColumn + " = ? AND voided = 0 AND id <> ? AND id <> ?";
        try (Connection conn = DatabaseConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(paidSql)) {
            ps.setInt(1, targetId);
            ps.setInt(2, p.getId());
            ps.setInt(3, ignorePaymentId);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    BigDecimal amount = rs.getBigDecimal(1);
                    if (amount != null) {
                        paid = paid.add(amount);
                    }
                }
            }
        } catch (SQLException e) {
            throw new DatabaseException("Failed to total the payments for " + label + " #" + targetId, e);
        }

        BigDecimal remaining = price.subtract(paid);
        if (remaining.compareTo(BigDecimal.ZERO) <= 0) {
            throw new ValidationException(capitalize(label) + " #" + targetId + " is already fully paid (EGP "
                    + paid.toPlainString() + " of EGP " + price.toPlainString() + ")");
        }
        if (p.getAmount() != null && p.getAmount().compareTo(remaining) > 0) {
            throw new ValidationException("Payment of EGP " + p.getAmount().toPlainString()
                    + " is more than the remaining EGP " + remaining.toPlainString()
                    + " for " + label + " #" + targetId);
        }
    }

    private String capitalize(String text) {
        return Character.toUpperCase(text.charAt(0)) + text.substring(1);
    }

    private boolean customerExists(int customerId) throws DatabaseException {
        String sql = "SELECT 1 FROM customers WHERE id = ?";
        try (Connection conn = DatabaseConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, customerId);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next();
            }
        } catch (SQLException e) {
            throw new DatabaseException("Failed to verify customer id: " + customerId, e);
        }
    }

    /** What a payment can link to, in the operator's words rather than the table's. */
    private static String targetLabel(String table) {
        return switch (table) {
            case "memberships" -> I18n.tr("payment.target.membership");
            case "trainer_subscriptions" -> I18n.tr("payment.target.subscription");
            case "sessions" -> I18n.tr("payment.target.session");
            default -> I18n.tr("payment.target.item");
        };
    }

    private void verifyLinkedOwner(String table, int targetId, int expectedCustomerId)
            throws ValidationException, DatabaseException {
        String sql = "SELECT customer_id FROM " + table + " WHERE id = ?";
        try (Connection conn = DatabaseConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, targetId);
            try (ResultSet rs = ps.executeQuery()) {
                if (!rs.next()) {
                    throw new ValidationException(I18n.tr("payment.error.targetMissing",
                            targetLabel(table), targetId));
                }
                if (rs.getInt("customer_id") != expectedCustomerId) {
                    throw new ValidationException(I18n.tr("payment.error.ownerMismatch",
                            expectedCustomerId, rs.getInt("customer_id")));
                }
            }
        } catch (SQLException e) {
            throw new DatabaseException("Failed to verify payment target ownership", e);
        }
    }

    private boolean isValidDate(String value) {
        try {
            LocalDate.parse(value.trim());
            return true;
        } catch (DateTimeParseException e) {
            return false;
        }
    }
}
