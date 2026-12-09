package com.gym.dao;

import com.gym.model.Permission;
import com.gym.security.Permissions;
import com.gym.exception.DatabaseException;
import com.gym.exception.ValidationException;
import com.gym.model.Membership;
import com.gym.model.MembershipStatus;
import com.gym.model.PlanType;
import com.gym.ui.I18n;
import com.gym.util.DatabaseConnection;

import java.math.BigDecimal;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.List;

// Database operations for memberships
public class MembershipDao {

    /** Rule 7's freeze window: the dialog says 1 - 365, so this is where that is true. */
    static final int MAX_FREEZE_DAYS = 365;


    public static final int MAX_FROZEN_DAYS = 365;

    /**
     * The date a new term runs from: the later of today and the agreement's current expiry.
     *
     * <p>A member who is still in term stacks the new term on what they have left; a member
     * whose agreement has lapsed starts again today. Every path that sells or renews a term
     * asks here, so no screen can eat the remaining days of a live agreement.
     *
     * @param currentEnd the agreement's expiry, or null when there is none
     * @param today the day the term is bought
     * @return the day the new term starts
     */
    public static LocalDate termBase(LocalDate currentEnd, LocalDate today) {
        return currentEnd != null && currentEnd.isAfter(today) ? currentEnd : today;
    }

    public Membership insert(Membership membership) throws DatabaseException, ValidationException {
        Permissions.require(Permission.MEMBERSHIP_SELL);
        validate(membership, false);
        if (membership.getId() != 0) {
            throw new ValidationException("Membership #" + membership.getId()
                    + " is already saved; update it instead of inserting it again.");
        }
        String sql = "INSERT INTO memberships (customer_id, plan, price, start_date, end_date, status, frozen_days) "
                + "VALUES (?, ?, ?, ?, ?, ?, ?)";

        try (Connection conn = DatabaseConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {

            ps.setInt(1, membership.getCustomerId());
            ps.setString(2, membership.getPlan().name());
            ps.setBigDecimal(3, membership.getPrice());
            ps.setString(4, membership.getStartDate());
            ps.setString(5, membership.getEndDate());
            ps.setString(6, membership.getStatus().name());
            ps.setInt(7, membership.getFrozenDays());

            ps.executeUpdate();
            try (ResultSet rs = ps.getGeneratedKeys()) {
                if (rs.next()) {
                    membership.setId(rs.getInt(1));
                }
            }
            return membership;
        } catch (SQLException e) {
            throw new DatabaseException("Failed to insert membership", e);
        }
    }

    public void update(Membership membership) throws DatabaseException, ValidationException {
        Permissions.require(Permission.MEMBERSHIP_WRITE);
        // Freezing, unfreezing, renewing and cancelling are desk work; moving the agreement to
        // another plan or another price is not, so the floor rises when either one moves.
        Membership stored = findById(membership.getId());
        if (stored != null && (stored.getPlan() != membership.getPlan()
                || stored.getPrice().compareTo(membership.getPrice()) != 0)) {
            Permissions.require(Permission.MEMBERSHIP_PLAN_CHANGE);
        }
        validate(membership, true);
        String sql = "UPDATE memberships SET customer_id = ?, plan = ?, price = ?, start_date = ?, "
                + "end_date = ?, status = ?, frozen_days = ? WHERE id = ?";

        try (Connection conn = DatabaseConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {

            ps.setInt(1, membership.getCustomerId());
            ps.setString(2, membership.getPlan().name());
            ps.setBigDecimal(3, membership.getPrice());
            ps.setString(4, membership.getStartDate());
            ps.setString(5, membership.getEndDate());
            ps.setString(6, membership.getStatus().name());
            ps.setInt(7, membership.getFrozenDays());
            ps.setInt(8, membership.getId());

            int rows = ps.executeUpdate();
            if (rows == 0) {
                throw new ValidationException("No membership found with id: " + membership.getId());
            }
        } catch (SQLException e) {
            throw new DatabaseException("Failed to update membership with id: " + membership.getId(), e);
        }
    }

    public void delete(int id) throws DatabaseException, ValidationException {
        Permissions.require(Permission.MEMBERSHIP_WRITE);
        String sql = "DELETE FROM memberships WHERE id = ?";
        try (Connection conn = DatabaseConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, id);
            int rows = ps.executeUpdate();
            if (rows == 0) {
                throw new ValidationException("No membership found with id: " + id);
            }
        } catch (SQLException e) {
            throw new DatabaseException("Failed to delete membership with id: " + id, e);
        }
    }

    public Membership findById(int id) throws DatabaseException {
        String sql = "SELECT * FROM memberships WHERE id = ?";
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
            throw new DatabaseException("Failed to find membership with id: " + id, e);
        }
    }

    public List<Membership> findByCustomerId(int customerId) throws DatabaseException {
        List<Membership> list = new ArrayList<>();
        String sql = "SELECT * FROM memberships WHERE customer_id = ? ORDER BY id DESC";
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
            throw new DatabaseException("Failed to load memberships for customer: " + customerId, e);
        }
    }

    public List<Membership> findAll() throws DatabaseException {
        List<Membership> list = new ArrayList<>();
        String sql = "SELECT * FROM memberships ORDER BY id ASC";
        try (Connection conn = DatabaseConnection.getConnection();
             Statement stmt = conn.createStatement();
             ResultSet rs = stmt.executeQuery(sql)) {
            while (rs.next()) {
                list.add(mapRow(rs));
            }
            return list;
        } catch (SQLException e) {
            throw new DatabaseException("Failed to load memberships", e);
        }
    }

    /**
     * The price this plan was last sold at, or {@code null} when the plan has never been sold.
     * There is no plan-catalogue table: a plan's price lives on the agreements themselves, so the
     * newest recorded agreement for the plan is the only real source for a new sale's price.
     * Ordering is by start date (yyyy-MM-dd text, so it sorts as a date) then id, and rows without
     * a price are skipped.
     */
    public BigDecimal latestPriceForPlan(PlanType plan) throws DatabaseException {
        String sql = "SELECT price FROM memberships WHERE plan = ? AND price IS NOT NULL "
                + "ORDER BY start_date DESC, id DESC LIMIT 1";
        try (Connection conn = DatabaseConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, plan.name());
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? rs.getBigDecimal("price") : null;
            }
        } catch (SQLException e) {
            throw new DatabaseException("Failed to read the recorded price for plan: " + plan, e);
        }
    }

    private Membership mapRow(ResultSet rs) throws SQLException, com.gym.exception.DatabaseException {
        Membership m = new Membership();
        m.setId(rs.getInt("id"));
        m.setCustomerId(rs.getInt("customer_id"));
        m.setPlan(EnumColumn.require(PlanType.class, rs.getString("plan"), "plan", rs.getInt("id")));
        m.setPrice(rs.getBigDecimal("price"));
        m.setStartDate(rs.getString("start_date"));
        m.setEndDate(rs.getString("end_date"));
        m.setStatus(EnumColumn.require(MembershipStatus.class, rs.getString("status"), "status", rs.getInt("id")));
        m.setFrozenDays(rs.getInt("frozen_days"));
        return m;
    }

    private void validate(Membership m, boolean isUpdate) throws ValidationException, DatabaseException {
        if (m == null) {
            throw new ValidationException("Membership cannot be null");
        }
        if (m.getCustomerId() <= 0 || !customerExists(m.getCustomerId())) {
            throw new ValidationException("Customer does not exist with id: " + m.getCustomerId());
        }
        if (m.getPlan() == null) {
            throw new ValidationException("Membership plan type is required");
        }
        if (m.getPrice() == null || m.getPrice().compareTo(BigDecimal.ZERO) < 0) {
            throw new ValidationException("Membership price cannot be negative");
        }
        requireAtMostTwoDecimals(m.getPrice(), "Membership price");
        if (m.getStartDate() == null || m.getStartDate().trim().isEmpty() || !isValidDate(m.getStartDate())) {
            throw new ValidationException("Start date must be in yyyy-MM-dd format");
        }
        if (m.getEndDate() == null || m.getEndDate().trim().isEmpty() || !isValidDate(m.getEndDate())) {
            throw new ValidationException("End date must be in yyyy-MM-dd format");
        }
        LocalDate start = LocalDate.parse(m.getStartDate().trim());
        LocalDate end = LocalDate.parse(m.getEndDate().trim());
        if (end.isBefore(start)) {
            throw new ValidationException("Membership end date cannot precede start date");
        }
        if (m.getFrozenDays() < 0) {
            throw new ValidationException("Frozen days cannot be negative");
        }
        if (m.getFrozenDays() > MAX_FROZEN_DAYS) {
            throw new ValidationException("Rule 7: a freeze cannot exceed " + MAX_FROZEN_DAYS
                    + " days (this membership asks for " + m.getFrozenDays() + ")");
        }
        if (isUpdate) {
            Membership existing = findById(m.getId());
            if (existing != null) {
                validateTransition(existing, m);
            }
            // A frozen agreement carries the days it is owed in frozen_days, and unfreezing is
            // what pays them back by shifting the end date. Going ACTIVE while the counter is
            // still set is a renew (or a hand-written row) that silently drops the credit.
            if (existing != null && existing.getStatus() == MembershipStatus.FROZEN
                    && m.getStatus() == MembershipStatus.ACTIVE && m.getFrozenDays() > 0) {
                throw new ValidationException(I18n.tr("membership.error.renewFrozen",
                        m.getFrozenDays()));
            }
        }
        // An agreement that has already run out cannot be paused: there is nothing left to pause,
        // and unfreezing it later would push a lapsed end date forward and call it live again.
        if (m.getStatus() == MembershipStatus.FROZEN
                && LocalDate.parse(m.getEndDate().trim()).isBefore(LocalDate.now())) {
            throw new ValidationException(I18n.tr("membership.error.freezeExpired",
                    m.getEndDate()));
        }
        // The freeze dialog offers 1 - 365 days, but that range is only the supporting text under
        // the box: nothing on the write path ever checked it, so a typed 400 froze the agreement
        // for 400 days. A cap that lives in a dialog is a cap every other caller walks past, so
        // the window is a rule here, where every write goes, and the refusal names the range.
        if (m.getStatus() == MembershipStatus.FROZEN
                && (m.getFrozenDays() < 1 || m.getFrozenDays() > MAX_FREEZE_DAYS)) {
            throw new ValidationException(I18n.tr("membership.error.freezeRange",
                    m.getFrozenDays(), MAX_FREEZE_DAYS));
        }
    }

    private void validateTransition(Membership existing, Membership next) throws ValidationException {
        MembershipStatus from = existing.getStatus();
        MembershipStatus to = next.getStatus();
        if (from == null || to == null || from == to) {
            return;
        }
        if (from == MembershipStatus.CANCELLED) {
            throw new ValidationException("Rule 7: Cancelled membership cannot be renewed or reactivated");
        }
        if (to == MembershipStatus.FROZEN && from != MembershipStatus.ACTIVE) {
            throw new ValidationException("Rule 7: Only an ACTIVE membership can be frozen (current: " + from + ")");
        }
        if (from == MembershipStatus.FROZEN && to == MembershipStatus.ACTIVE && !extendsTerm(existing, next)) {
            throw new ValidationException("Rule 7: Unfreezing must move the end date forward by the frozen days");
        }
        if (from == MembershipStatus.EXPIRED && to == MembershipStatus.ACTIVE && !extendsTerm(existing, next)) {
            throw new ValidationException("Rule 7: Reactivating an expired membership needs a renewal, "
                    + "which moves the end date forward");
        }
    }

    private static boolean extendsTerm(Membership existing, Membership next) throws ValidationException {
        if (existing.getEndDate() == null || next.getEndDate() == null) {
            return false;
        }
        try {
            return LocalDate.parse(next.getEndDate().trim())
                    .isAfter(LocalDate.parse(existing.getEndDate().trim()));
        } catch (DateTimeParseException notADate) {
            throw new ValidationException("Membership end date must be in yyyy-MM-dd format");
        }
    }

    /**
     * Money keeps at most two decimals. PaymentDao refuses a payment with more, so a price with
     * three would leave a remainder that no payment is allowed to clear (rule 6).
     */
    private void requireAtMostTwoDecimals(BigDecimal amount, String label) throws ValidationException {
        if (amount != null && amount.stripTrailingZeros().scale() > 2) {
            throw new ValidationException(label + " can have at most 2 decimal places: "
                    + amount.toPlainString());
        }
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

    private boolean isValidDate(String value) {
        try {
            LocalDate.parse(value.trim());
            return true;
        } catch (DateTimeParseException e) {
            return false;
        }
    }
}
