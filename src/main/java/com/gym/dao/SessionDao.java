package com.gym.dao;

import com.gym.data.MemberLifecycle;
import com.gym.data.MemberStanding;
import com.gym.model.Permission;
import com.gym.security.Permissions;
import com.gym.exception.DatabaseException;
import com.gym.exception.ValidationException;
import com.gym.model.Session;
import com.gym.model.SessionStatus;
import com.gym.util.DatabaseConnection;

import java.math.BigDecimal;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.sql.Types;
import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;

// Database operations for personal training sessions
public class SessionDao {

    private static final Pattern HH_MM = Pattern.compile("([01][0-9]|2[0-3]):[0-5][0-9]");

    /** Rule 10: a cancellation is free when it is made at least two hours before the start. */
    public static final int FREE_CANCEL_MINUTES = 120;

    /**
     * Rule 10: minutes between {@code now} and the session start. Negative once the session has
     * started, so a caller can tell "late" from "already past" if it wants to.
     *
     * The CLI helper and the schedule screen both compute this inline today, which is why the rule
     * lived in two places and was tested in neither. This is the one implementation.
     */
    public long cancelNoticeMinutes(Session session, LocalDateTime now) throws ValidationException {
        if (session == null || session.getDate() == null || session.getStartTime() == null) {
            throw new ValidationException("Session date and start time are required to work out cancellation notice");
        }
        String date = session.getDate().trim();
        String time = session.getStartTime().trim();
        if (!isValidDate(date) || !isValidTime(time)) {
            throw new ValidationException("Session date and start time must be yyyy-MM-dd and HH:mm");
        }
        LocalDateTime start = LocalDateTime.of(LocalDate.parse(date), LocalTime.parse(time));
        return Duration.between(now, start).toMinutes();
    }

    /** Rule 10: a late cancellation is still allowed, it is just not free. */
    public boolean isFreeCancellation(Session session, LocalDateTime now) throws ValidationException {
        return cancelNoticeMinutes(session, now) >= FREE_CANCEL_MINUTES;
    }

    public Session insert(Session session) throws DatabaseException, ValidationException {
        return insert(session, null);
    }

    /**
     * Books a session, optionally overriding a booking rule on purpose.
     *
     * <p>Rule 17 (a slot at its capacity) and rule 20 (a coach already holding that time) refuse a
     * booking for everyone. Passing a reason asks to break one of them, which the matrix allows
     * only with {@link Permission#BOOKING_OVERRIDE}, and the reason has to be given: the override
     * is then an act somebody chose and can be named afterwards, never a rule that quietly stopped
     * applying because the operator happened to outrank it.
     *
     * @param session the session to book
     * @param overrideReason why a booking rule is being overridden, or null to obey every rule
     * @return the saved session
     * @throws ValidationException when a rule refuses the booking, or the override is not allowed
     * @throws DatabaseException when the row cannot be written
     */
    public Session insert(Session session, String overrideReason)
            throws DatabaseException, ValidationException {
        Permissions.require(Permission.BOOKING_WRITE);
        boolean override = requireOverride(overrideReason);
        validate(session, false, override);
        if (session.getId() != 0) {
            throw new ValidationException("Session #" + session.getId()
                    + " is already saved; update it instead of inserting it again.");
        }
        String sql = "INSERT INTO sessions (customer_id, trainer_id, session_date, start_time, duration_min, "
                + "status, availability_id, subscription_id, price, cancel_reason, session_notes) "
                + "VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)";

        try (Connection conn = DatabaseConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {

            ps.setInt(1, session.getCustomerId());
            ps.setInt(2, session.getTrainerId());
            ps.setString(3, session.getDate());
            ps.setString(4, session.getStartTime());
            ps.setInt(5, session.getDurationMin());
            ps.setString(6, session.getStatus().name());
            if (session.getAvailabilityId() != null) {
                ps.setInt(7, session.getAvailabilityId());
            } else {
                ps.setNull(7, Types.INTEGER);
            }
            if (session.getSubscriptionId() != null) {
                ps.setInt(8, session.getSubscriptionId());
            } else {
                ps.setNull(8, Types.INTEGER);
            }
            if (session.getPrice() != null) {
                ps.setBigDecimal(9, session.getPrice());
            } else {
                ps.setNull(9, Types.NUMERIC);
            }
            ps.setString(10, session.getCancelReason());
            ps.setString(11, session.getSessionNotes());

            ps.executeUpdate();
            try (ResultSet rs = ps.getGeneratedKeys()) {
                if (rs.next()) {
                    session.setId(rs.getInt(1));
                }
            }
            return session;
        } catch (SQLException e) {
            throw new DatabaseException("Failed to insert session", e);
        }
    }

    public void update(Session session) throws DatabaseException, ValidationException {
        update(session, null);
    }

    /**
     * Changes a session, optionally overriding a booking rule on purpose.
     *
     * @param session the session as it should be saved
     * @param overrideReason why a booking rule is being overridden, or null to obey every rule
     * @throws ValidationException when a rule refuses the change, or the override is not allowed
     * @throws DatabaseException when the row cannot be written
     */
    public void update(Session session, String overrideReason)
            throws DatabaseException, ValidationException {
        Permissions.require(Permission.BOOKING_WRITE);
        boolean override = requireOverride(overrideReason);
        Session stored = findById(session.getId());
        if (stored != null && priceMoved(stored, session)) {
            Permissions.require(Permission.PAYMENT_REPRICE);
        }
        validate(session, true, override);
        String sql = "UPDATE sessions SET customer_id = ?, trainer_id = ?, session_date = ?, start_time = ?, "
                + "duration_min = ?, status = ?, availability_id = ?, subscription_id = ?, "
                + "price = ?, cancel_reason = ?, session_notes = ? WHERE id = ?";

        try (Connection conn = DatabaseConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {

            ps.setInt(1, session.getCustomerId());
            ps.setInt(2, session.getTrainerId());
            ps.setString(3, session.getDate());
            ps.setString(4, session.getStartTime());
            ps.setInt(5, session.getDurationMin());
            ps.setString(6, session.getStatus().name());
            if (session.getAvailabilityId() != null) {
                ps.setInt(7, session.getAvailabilityId());
            } else {
                ps.setNull(7, Types.INTEGER);
            }
            if (session.getSubscriptionId() != null) {
                ps.setInt(8, session.getSubscriptionId());
            } else {
                ps.setNull(8, Types.INTEGER);
            }
            if (session.getPrice() != null) {
                ps.setBigDecimal(9, session.getPrice());
            } else {
                ps.setNull(9, Types.NUMERIC);
            }
            ps.setString(10, session.getCancelReason());
            ps.setString(11, session.getSessionNotes());
            ps.setInt(12, session.getId());

            int rows = ps.executeUpdate();
            if (rows == 0) {
                throw new ValidationException("No session found with id: " + session.getId());
            }
        } catch (SQLException e) {
            throw new DatabaseException("Failed to update session with id: " + session.getId(), e);
        }
    }

    public void delete(int id) throws DatabaseException, ValidationException {
        Permissions.require(Permission.BOOKING_WRITE);
        String sql = "DELETE FROM sessions WHERE id = ?";
        try (Connection conn = DatabaseConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, id);
            int rows = ps.executeUpdate();
            if (rows == 0) {
                throw new ValidationException("No session found with id: " + id);
            }
        } catch (SQLException e) {
            throw new DatabaseException("Failed to delete session with id: " + id, e);
        }
    }

    public Session findById(int id) throws DatabaseException {
        String sql = "SELECT * FROM sessions WHERE id = ?";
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
            throw new DatabaseException("Failed to find session with id: " + id, e);
        }
    }

    public List<Session> findByTrainerId(int trainerId) throws DatabaseException {
        List<Session> list = new ArrayList<>();
        String sql = "SELECT * FROM sessions WHERE trainer_id = ? ORDER BY session_date DESC, start_time ASC";
        try (Connection conn = DatabaseConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, trainerId);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    list.add(mapRow(rs));
                }
            }
            return list;
        } catch (SQLException e) {
            throw new DatabaseException("Failed to load sessions for trainer: " + trainerId, e);
        }
    }

    public List<Session> findOn(LocalDate day) throws DatabaseException {
        List<Session> list = new ArrayList<>();
        String sql = "SELECT * FROM sessions WHERE session_date = ? ORDER BY start_time ASC, id ASC";
        try (Connection conn = DatabaseConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, day.toString());
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    list.add(mapRow(rs));
                }
            }
            return list;
        } catch (SQLException e) {
            throw new DatabaseException("Failed to load sessions on " + day, e);
        }
    }

    public java.util.Map<Integer, Integer> confirmedCountBySlot() throws DatabaseException {
        java.util.Map<Integer, Integer> counts = new java.util.HashMap<>();
        String sql = "SELECT availability_id, COUNT(*) FROM sessions WHERE status = 'CONFIRMED' "
                + "AND availability_id IS NOT NULL GROUP BY availability_id";
        try (Connection conn = DatabaseConnection.getConnection();
             Statement stmt = conn.createStatement();
             ResultSet rs = stmt.executeQuery(sql)) {
            while (rs.next()) {
                counts.put(rs.getInt(1), rs.getInt(2));
            }
            return counts;
        } catch (SQLException e) {
            throw new DatabaseException("Failed to count confirmed sessions per slot", e);
        }
    }

    public List<Session> findAll() throws DatabaseException {
        List<Session> list = new ArrayList<>();
        String sql = "SELECT * FROM sessions ORDER BY id ASC";
        try (Connection conn = DatabaseConnection.getConnection();
             Statement stmt = conn.createStatement();
             ResultSet rs = stmt.executeQuery(sql)) {
            while (rs.next()) {
                list.add(mapRow(rs));
            }
            return list;
        } catch (SQLException e) {
            throw new DatabaseException("Failed to load sessions", e);
        }
    }

    private Session mapRow(ResultSet rs) throws SQLException, com.gym.exception.DatabaseException {
        Session s = new Session();
        s.setId(rs.getInt("id"));
        s.setCustomerId(rs.getInt("customer_id"));
        s.setTrainerId(rs.getInt("trainer_id"));
        s.setDate(rs.getString("session_date"));
        s.setStartTime(rs.getString("start_time"));
        s.setDurationMin(rs.getInt("duration_min"));
        s.setStatus(EnumColumn.require(SessionStatus.class, rs.getString("status"), "status", rs.getInt("id")));
        int availId = rs.getInt("availability_id");
        s.setAvailabilityId(rs.wasNull() ? null : availId);
        int subId = rs.getInt("subscription_id");
        s.setSubscriptionId(rs.wasNull() ? null : subId);
        s.setPrice(rs.getBigDecimal("price"));
        s.setCancelReason(rs.getString("cancel_reason"));
        s.setSessionNotes(rs.getString("session_notes"));
        return s;
    }

    /**
     * Whether this write asks to override a booking rule, and if so whether the operator may.
     *
     * @param overrideReason the reason the caller gave, or null for no override
     * @return true when a rule may be overridden for this write
     * @throws ValidationException when an override is asked for and the operator may not make one
     */
    private boolean requireOverride(String overrideReason) throws ValidationException {
        if (overrideReason == null || overrideReason.isBlank()) {
            return false;
        }
        Permissions.require(Permission.BOOKING_OVERRIDE);
        return true;
    }

    private static boolean priceMoved(Session stored, Session requested) {
        BigDecimal before = stored.getPrice();
        BigDecimal after = requested.getPrice();
        if (before == null || after == null) {
            return !java.util.Objects.equals(before, after);
        }
        return before.compareTo(after) != 0;
    }

    private void validate(Session s, boolean isUpdate, boolean override)
            throws ValidationException, DatabaseException {
        if (s == null) {
            throw new ValidationException("Session cannot be null");
        }
        if (s.getCustomerId() <= 0 || !recordExists("customers", s.getCustomerId())) {
            throw new ValidationException("Customer does not exist with id: " + s.getCustomerId());
        }
        if (s.getTrainerId() <= 0 || !recordExists("trainers", s.getTrainerId())) {
            throw new ValidationException("Trainer does not exist with id: " + s.getTrainerId());
        }
        if (!isUpdate) {
            MemberStanding standing = MemberLifecycle.standingOf(s.getCustomerId());
            if (!standing.allowsBooking()) {
                throw new ValidationException("A session cannot be booked for this member: their "
                        + "standing is " + standing + " and " + standing.bookingRefusal() + ".");
            }
        }
        if (s.getDate() == null || !isValidDate(s.getDate())) {
            throw new ValidationException("Session date must be in yyyy-MM-dd format (got: " + s.getDate() + ")");
        }
        if (s.getStartTime() == null || !isValidTime(s.getStartTime())) {
            throw new ValidationException("Session start time must be in HH:mm format (got: " + s.getStartTime() + ")");
        }
        if (!isUpdate && LocalDate.parse(s.getDate().trim()).isBefore(LocalDate.now())
                && s.getStatus() != SessionStatus.COMPLETED
                && s.getStatus() != SessionStatus.NO_SHOW
                && s.getStatus() != SessionStatus.CANCELLED) {
            throw new ValidationException("A session cannot be booked for "
                    + s.getDate().trim() + "; only a completed, no-show or cancelled session may carry a past date");
        }
        if (s.getDurationMin() <= 0) {
            throw new ValidationException("Session durationMin must be greater than zero");
        }
        if (s.getPrice() != null && s.getPrice().compareTo(BigDecimal.ZERO) < 0) {
            throw new ValidationException("Session price cannot be negative");
        }
        requireAtMostTwoDecimals(s.getPrice(), "Session price");
        if (s.getSubscriptionId() != null) {
            verifySubscriptionMatch(s.getSubscriptionId().intValue(), s.getCustomerId(), s.getTrainerId());
            if (s.getPrice() != null && s.getPrice().compareTo(BigDecimal.ZERO) != 0) {
                throw new ValidationException("Session #" + s.getId() + " is covered by subscription #" + s.getSubscriptionId()
                        + ", so its price must be 0 (got: " + s.getPrice().toPlainString() + ")");
            }
        }
        if (s.getAvailabilityId() != null) {
            int slotId = s.getAvailabilityId().intValue();
            if (!recordExists("trainer_availability", slotId)) {
                throw new ValidationException("Availability slot does not exist with id: " + slotId);
            }
            // Rule 17: occupancy counts CONFIRMED sessions only, so a CONFIRMED booking must not
            // push the slot past its maxCustomers. A REQUESTED session is outside the cap.
            SessionStatus status = s.getStatus();
            if (status == SessionStatus.CONFIRMED && !override) {
                requireSlotHasRoom(slotId, s.getId());
            }
        }
        // Rule 20: an ad-hoc session may not land on a coach who is already taken at that time,
        // and the member it books may not already be in a session that holds the same hour.
        if (!override) {
            requireTrainerIsFree(s);
            requireCustomerIsFree(s);
        }
        if (isUpdate) {
            Session existing = findById(s.getId());
            SessionStatus newStatus = s.getStatus();
            if (existing != null && existing.getStatus() != newStatus) {
                validateTransition(existing.getStatus(), newStatus);
            }
        }
    }

    /**
     * Rule 18: the transition table lives on {@link SessionStatus#canTransitionTo(SessionStatus)},
     * so the lifecycle is written once and the DAO asks it rather than restating it. This method
     * only keeps the booking-specific wording of the refusal.
     */
    private void validateTransition(SessionStatus oldStatus, SessionStatus newStatus) throws ValidationException {
        if (oldStatus == null) {
            throw new ValidationException("Cannot change the status of a session whose "
                    + "stored status is missing");
        }
        if (oldStatus.canTransitionTo(newStatus)) {
            return;
        }
        if (newStatus == SessionStatus.CONFIRMED) {
            throw new ValidationException("Only a REQUESTED session can be confirmed");
        }
        if (newStatus == SessionStatus.COMPLETED || newStatus == SessionStatus.NO_SHOW) {
            throw new ValidationException("Only a CONFIRMED session can become " + newStatus);
        }
        if (newStatus == SessionStatus.CANCELLED) {
            throw new ValidationException("Only CONFIRMED or REQUESTED sessions may become CANCELLED");
        }
        throw new ValidationException("A session cannot go back to REQUESTED");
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

    /**
     * Rule 17: a slot is full when its CONFIRMED sessions reach maxCustomers. The row being
     * edited is left out of the count, so re-saving a confirmed session does not count twice.
     */
    private void requireSlotHasRoom(int availabilityId, int selfId) throws ValidationException, DatabaseException {
        String sql = "SELECT max_customers FROM trainer_availability WHERE id = ?";
        int maxCustomers;
        try (Connection conn = DatabaseConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, availabilityId);
            try (ResultSet rs = ps.executeQuery()) {
                if (!rs.next()) {
                    throw new ValidationException("Availability slot does not exist with id: " + availabilityId);
                }
                maxCustomers = rs.getInt(1);
            }
        } catch (SQLException e) {
            throw new DatabaseException("Failed to read the capacity of slot: " + availabilityId, e);
        }
        int booked = countConfirmedInSlot(availabilityId, selfId);
        if (booked >= maxCustomers) {
            throw new ValidationException("Slot #" + availabilityId + " is full ("
                    + booked + " of " + maxCustomers + " places booked)");
        }
    }

    private int countConfirmedInSlot(int availabilityId, int excludeSessionId) throws DatabaseException {
        String sql = "SELECT COUNT(*) FROM sessions WHERE availability_id = ? AND status = 'CONFIRMED' AND id <> ?";
        try (Connection conn = DatabaseConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, availabilityId);
            ps.setInt(2, excludeSessionId);
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) {
                    return rs.getInt(1);
                }
            }
            return 0;
        } catch (SQLException e) {
            throw new DatabaseException("Failed to count confirmed sessions in slot: " + availabilityId, e);
        }
    }

    /**
     * Rule 20: a coach takes one session at a time. An ad-hoc session (one with no published slot)
     * is refused when it overlaps a session that already holds the same coach, and the refusal
     * names the sessions that block it, the way {@link TrainerAvailabilityDao#delete(int)} names the
     * bookings that block a slot.
     *
     * <p>What holds the coach: {@code CONFIRMED}, {@code COMPLETED} and {@code NO_SHOW}. A confirmed
     * session has the time reserved, and a completed or no-show one used it. What does not:
     * {@code REQUESTED} is only an ask (rule 18: nothing is reserved until a coach confirms), so two
     * members may ask for the same hour and the second one is refused at the moment it is confirmed;
     * {@code CANCELLED} gives the time back (rule 17).</p>
     *
     * <p>Published-slot bookings are left to rule 17: several members share one slot up to its
     * {@code maxCustomers}, so {@link #requireSlotHasRoom} is their guard, and a slot booking is not
     * the "two places at once" case this rule refuses.</p>
     */
    private void requireTrainerIsFree(Session s) throws ValidationException, DatabaseException {
        if (s.getAvailabilityId() != null || !holdsTrainer(s.getStatus())) {
            return;
        }
        List<String> blockers = sessionsHoldingTrainer(s);
        if (!blockers.isEmpty()) {
            throw new ValidationException("Trainer #" + s.getTrainerId()
                    + " is already booked at that time: " + String.join(", ", blockers)
                    + ". Move or cancel that session before saving another one at the same time.");
        }
    }

    /**
     * Rule 20, the member's half: a person is in one place at a time. A session that overlaps one
     * the member already holds is refused, and the refusal names the coach they are booked with,
     * because "conflict" leaves the operator hunting for which of two bookings to move.
     *
     * <p>Two rows in the same published slot are the same class, which rule 17 already governs by
     * its capacity, so they are left to it. Everything else holds the member's hour.</p>
     */
    private void requireCustomerIsFree(Session s) throws ValidationException, DatabaseException {
        if (!holdsTrainer(s.getStatus())) {
            return;
        }
        List<String> blockers = sessionsHoldingCustomer(s);
        if (!blockers.isEmpty()) {
            throw new ValidationException(customerLabel(s.getCustomerId())
                    + " is already booked at that time: " + String.join(", ", blockers)
                    + ". Move or cancel that session before booking the member again.");
        }
    }

    /** The member's name for a refusal, falling back to the id the ledger still has. */
    private String customerLabel(int customerId) throws DatabaseException {
        String sql = "SELECT full_name FROM customers WHERE id = ?";
        try (Connection conn = DatabaseConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, customerId);
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) {
                    String name = rs.getString("full_name");
                    if (name != null && !name.isBlank()) {
                        return name.trim();
                    }
                }
            }
        } catch (SQLException e) {
            throw new DatabaseException("Failed to read the member on session: " + customerId, e);
        }
        return "Member #" + customerId;
    }

    /**
     * Rule 20: the sessions this member already holds on the day that overlap the one being
     * saved, labelled "Session #12 (CONFIRMED, 2026-12-10 10:00-11:00, coach Karim Adel)" so the
     * refusal names the other coach. The row being saved is left out by id, and a row in the same
     * published slot is left to rule 17.
     */
    private List<String> sessionsHoldingCustomer(Session s) throws DatabaseException {
        List<String> blockers = new ArrayList<>();
        LocalDate day = LocalDate.parse(s.getDate().trim());
        LocalDateTime start = LocalDateTime.of(day, LocalTime.parse(s.getStartTime().trim()));
        LocalDateTime end = start.plusMinutes(s.getDurationMin());
        // The day before and the day after are read too: a 23:30 session and a 00:15 one are the
        // same clash, and a single-day query cannot see the second half of it.
        String sql = "SELECT s.id, s.session_date, s.start_time, s.duration_min, s.status, "
                + "s.availability_id, t.full_name AS coach FROM sessions s "
                + "LEFT JOIN trainers t ON t.id = s.trainer_id "
                + "WHERE s.customer_id = ? AND s.session_date IN (?, ?, ?) AND s.id <> ? "
                + "AND s.status IN ('CONFIRMED', 'COMPLETED', 'NO_SHOW') ORDER BY s.session_date, "
                + "s.start_time ASC";
        try (Connection conn = DatabaseConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, s.getCustomerId());
            ps.setString(2, day.minusDays(1).toString());
            ps.setString(3, day.toString());
            ps.setString(4, day.plusDays(1).toString());
            ps.setInt(5, s.getId());
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    Object otherSlot = rs.getObject("availability_id");
                    if (s.getAvailabilityId() != null && otherSlot != null
                            && s.getAvailabilityId().intValue() == ((Number) otherSlot).intValue()) {
                        continue;
                    }
                    String otherStartText = rs.getString("start_time");
                    if (!isValidTime(otherStartText)) {
                        continue;
                    }
                    String otherDate = rs.getString("session_date");
                    if (otherDate == null || otherDate.isBlank()) {
                        continue;
                    }
                    LocalDate otherDay = LocalDate.parse(otherDate.trim());
                    LocalDateTime otherStart = LocalDateTime.of(otherDay,
                            LocalTime.parse(otherStartText.trim()));
                    LocalDateTime otherEnd = otherStart.plusMinutes(rs.getInt("duration_min"));
                    if (start.isBefore(otherEnd) && otherStart.isBefore(end)) {
                        String coach = rs.getString("coach");
                        String coachLabel = coach == null || coach.isBlank()
                                ? "a coach no longer on the roster" : "coach " + coach.trim();
                        blockers.add("Session #" + rs.getInt("id") + " (" + rs.getString("status")
                                + ", " + otherDay + " " + otherStart.toLocalTime() + "-"
                                + otherEnd.toLocalTime() + ", " + coachLabel + ")");
                    }
                }
            }
        } catch (SQLException e) {
            throw new DatabaseException("Failed to check the member's sessions on " + day, e);
        }
        return blockers;
    }

    /** Rule 20: the statuses in which a session keeps the coach's time. */
    private boolean holdsTrainer(SessionStatus status) {
        return status == SessionStatus.CONFIRMED
                || status == SessionStatus.COMPLETED
                || status == SessionStatus.NO_SHOW;
    }

    /**
     * Rule 20: the sessions for this coach on this day that overlap the one being saved, labelled
     * "Session #12 (CONFIRMED, 2026-12-10 10:00-11:00)" so a refusal can point at them. The row
     * being saved is left out by id.
     */
    private List<String> sessionsHoldingTrainer(Session s) throws DatabaseException {
        List<String> blockers = new ArrayList<>();
        LocalDate day = LocalDate.parse(s.getDate().trim());
        LocalDateTime start = LocalDateTime.of(day, LocalTime.parse(s.getStartTime().trim()));
        LocalDateTime end = start.plusMinutes(s.getDurationMin());
        String sql = "SELECT id, session_date, start_time, duration_min, status FROM sessions "
                + "WHERE trainer_id = ? AND session_date IN (?, ?, ?) AND id <> ? "
                + "AND status IN ('CONFIRMED', 'COMPLETED', 'NO_SHOW') ORDER BY start_time ASC";
        try (Connection conn = DatabaseConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, s.getTrainerId());
            ps.setString(2, day.minusDays(1).toString());
            ps.setString(3, day.toString());
            ps.setString(4, day.plusDays(1).toString());
            ps.setInt(5, s.getId());
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    String otherStartText = rs.getString("start_time");
                    String otherDayText = rs.getString("session_date");
                    if (!isValidTime(otherStartText) || !isValidDate(otherDayText)) {
                        continue;
                    }
                    LocalDateTime otherStart = LocalDateTime.of(LocalDate.parse(otherDayText.trim()),
                            LocalTime.parse(otherStartText.trim()));
                    LocalDateTime otherEnd = otherStart.plusMinutes(rs.getInt("duration_min"));
                    if (start.isBefore(otherEnd) && otherStart.isBefore(end)) {
                        blockers.add("Session #" + rs.getInt("id") + " (" + rs.getString("status")
                                + ", " + otherStart.toLocalDate() + " " + otherStart.toLocalTime() + "-"
                                + otherEnd.toLocalTime() + ")");
                    }
                }
            }
        } catch (SQLException e) {
            throw new DatabaseException("Failed to check the trainer's sessions on " + day, e);
        }
        return blockers;
    }

    private void verifySubscriptionMatch(int subId, int customerId, int trainerId) throws ValidationException, DatabaseException {
        String sql = "SELECT customer_id, trainer_id FROM trainer_subscriptions WHERE id = ?";
        try (Connection conn = DatabaseConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, subId);
            try (ResultSet rs = ps.executeQuery()) {
                if (!rs.next()) {
                    throw new ValidationException("Trainer subscription does not exist with id: " + subId);
                }
                if (rs.getInt("customer_id") != customerId || rs.getInt("trainer_id") != trainerId) {
                    throw new ValidationException("Session's customer #" + customerId + " and trainer #" + trainerId
                            + " do not match subscription #" + subId);
                }
            }
        } catch (SQLException e) {
            throw new DatabaseException("Failed to verify trainer subscription id: " + subId, e);
        }
    }

    private boolean recordExists(String table, int id) throws DatabaseException {
        String sql = "SELECT 1 FROM " + table + " WHERE id = ?";
        try (Connection conn = DatabaseConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, id);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next();
            }
        } catch (SQLException e) {
            throw new DatabaseException("Failed to verify record in " + table + " for id: " + id, e);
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

    /**
     * Rule 9: session times are HH:mm exactly. LocalTime.parse alone would also accept
     * "09:00:30", which then sorts and compares as a different value in the SQLite text column.
     */
    private boolean isValidTime(String value) {
        return value != null && HH_MM.matcher(value.trim()).matches();
    }
}
