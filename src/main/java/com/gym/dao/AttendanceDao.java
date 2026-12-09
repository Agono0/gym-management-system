package com.gym.dao;

import com.gym.model.Permission;
import com.gym.security.Permissions;
import com.gym.exception.DatabaseException;
import com.gym.exception.ValidationException;
import com.gym.model.Attendance;
import com.gym.model.CustomerStatus;
import com.gym.model.MembershipStatus;
import com.gym.util.DatabaseConnection;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;

// Database operations for attendance check-ins
public class AttendanceDao {

    private static final Pattern HH_MM = Pattern.compile("([01][0-9]|2[0-3]):[0-5][0-9]");

    public Attendance insert(Attendance attendance) throws DatabaseException, ValidationException {
        Permissions.require(Permission.ATTENDANCE_WRITE);
        validate(attendance, false);
        if (attendance.getId() != 0) {
            throw new ValidationException("Attendance #" + attendance.getId()
                    + " is already saved; update it instead of inserting it again.");
        }
        String sql = "INSERT INTO attendance (customer_id, attendance_date, check_in, check_out) VALUES (?, ?, ?, ?)";

        try (Connection conn = DatabaseConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {

            ps.setInt(1, attendance.getCustomerId());
            ps.setString(2, attendance.getDate());
            ps.setString(3, attendance.getCheckIn());
            ps.setString(4, blankToNull(attendance.getCheckOut()));

            ps.executeUpdate();
            try (ResultSet rs = ps.getGeneratedKeys()) {
                if (rs.next()) {
                    attendance.setId(rs.getInt(1));
                }
            }
            return attendance;
        } catch (SQLException e) {
            throw new DatabaseException("Failed to insert attendance record", e);
        }
    }

    public void update(Attendance attendance) throws DatabaseException, ValidationException {
        Permissions.require(Permission.ATTENDANCE_WRITE);
        validate(attendance, true);
        String sql = "UPDATE attendance SET customer_id = ?, attendance_date = ?, check_in = ?, check_out = ? WHERE id = ?";

        try (Connection conn = DatabaseConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {

            ps.setInt(1, attendance.getCustomerId());
            ps.setString(2, attendance.getDate());
            ps.setString(3, attendance.getCheckIn());
            ps.setString(4, blankToNull(attendance.getCheckOut()));
            ps.setInt(5, attendance.getId());

            int rows = ps.executeUpdate();
            if (rows == 0) {
                throw new ValidationException("No attendance record found with id: " + attendance.getId());
            }
        } catch (SQLException e) {
            throw new DatabaseException("Failed to update attendance with id: " + attendance.getId(), e);
        }
    }

    public void delete(int id) throws DatabaseException, ValidationException {
        Permissions.require(Permission.ATTENDANCE_WRITE);
        String sql = "DELETE FROM attendance WHERE id = ?";
        try (Connection conn = DatabaseConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, id);
            int rows = ps.executeUpdate();
            if (rows == 0) {
                throw new ValidationException("No attendance record found with id: " + id);
            }
        } catch (SQLException e) {
            throw new DatabaseException("Failed to delete attendance with id: " + id, e);
        }
    }

    public Attendance findById(int id) throws DatabaseException {
        String sql = "SELECT * FROM attendance WHERE id = ?";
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
            throw new DatabaseException("Failed to find attendance with id: " + id, e);
        }
    }

    public List<Attendance> findByCustomerId(int customerId) throws DatabaseException {
        List<Attendance> list = new ArrayList<>();
        String sql = "SELECT * FROM attendance WHERE customer_id = ? ORDER BY attendance_date DESC, check_in DESC";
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
            throw new DatabaseException("Failed to load attendance for customer: " + customerId, e);
        }
    }

    public List<Attendance> findSince(LocalDate from) throws DatabaseException {
        List<Attendance> list = new ArrayList<>();
        String sql = "SELECT * FROM attendance WHERE attendance_date >= ? ORDER BY id ASC";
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
            throw new DatabaseException("Failed to load attendance records since " + from, e);
        }
    }

    public int countOn(LocalDate day) throws DatabaseException {
        String sql = "SELECT COUNT(*) FROM attendance WHERE attendance_date = ? "
                + "AND check_in IS NOT NULL AND TRIM(check_in) <> ''";
        return countWhere(sql, day);
    }

    public List<Attendance> findOpenVisits() throws DatabaseException {
        List<Attendance> list = new ArrayList<>();
        String sql = "SELECT * FROM attendance "
                + "WHERE check_out IS NULL OR TRIM(check_out) = '' ORDER BY id ASC";
        try (Connection conn = DatabaseConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql);
             ResultSet rs = ps.executeQuery()) {
            while (rs.next()) {
                list.add(mapRow(rs));
            }
            return list;
        } catch (SQLException e) {
            throw new DatabaseException("Failed to read the open attendance visits", e);
        }
    }

    private int countWhere(String sql, LocalDate day) throws DatabaseException {
        try (Connection conn = DatabaseConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, day.toString());
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? rs.getInt(1) : 0;
            }
        } catch (SQLException e) {
            throw new DatabaseException("Failed to count attendance for " + day, e);
        }
    }

    public List<Attendance> findAll() throws DatabaseException {
        List<Attendance> list = new ArrayList<>();
        String sql = "SELECT * FROM attendance ORDER BY id ASC";
        try (Connection conn = DatabaseConnection.getConnection();
             Statement stmt = conn.createStatement();
             ResultSet rs = stmt.executeQuery(sql)) {
            while (rs.next()) {
                list.add(mapRow(rs));
            }
            return list;
        } catch (SQLException e) {
            throw new DatabaseException("Failed to load attendance records", e);
        }
    }

    /**
     * A blank check-out means the member is still inside. Storing "" instead of NULL would make
     * the row look checked out to every caller that tests for null.
     */
    private String blankToNull(String value) {
        if (value == null || value.trim().isEmpty()) {
            return null;
        }
        return value.trim();
    }

    private Attendance mapRow(ResultSet rs) throws SQLException {
        Attendance a = new Attendance();
        a.setId(rs.getInt("id"));
        a.setCustomerId(rs.getInt("customer_id"));
        a.setDate(rs.getString("attendance_date"));
        a.setCheckIn(rs.getString("check_in"));
        a.setCheckOut(rs.getString("check_out"));
        return a;
    }

    private void validate(Attendance a, boolean isUpdate) throws ValidationException, DatabaseException {
        if (a == null) {
            throw new ValidationException("Attendance record cannot be null");
        }
        if (a.getCustomerId() <= 0) {
            throw new ValidationException("Valid customer id is required");
        }
        if (a.getDate() == null || !isValidDate(a.getDate())) {
            throw new ValidationException("Attendance date must be in yyyy-MM-dd format");
        }
        if (LocalDate.parse(a.getDate().trim()).isAfter(LocalDate.now())) {
            throw new ValidationException("Rule 5: attendance date " + a.getDate().trim()
                    + " is in the future; a visit can only be recorded for today or an earlier day");
        }
        if (a.getCheckIn() == null || !isValidTime(a.getCheckIn())) {
            throw new ValidationException("Check-in time must be in HH:mm format");
        }
        if (a.getCheckOut() != null && !a.getCheckOut().trim().isEmpty()) {
            if (!isValidTime(a.getCheckOut())) {
                throw new ValidationException("Check-out time must be in HH:mm format");
            }
            LocalTime inTime = LocalTime.parse(a.getCheckIn().trim());
            LocalTime outTime = LocalTime.parse(a.getCheckOut().trim());
            if (outTime.isBefore(inTime) && !closesAfterMidnight(a.getDate())) {
                throw new ValidationException("Check-out time cannot precede check-in time");
            }
        }
        if (!isUpdate) {
            checkCustomerAndMembershipEligibility(a.getCustomerId(), a.getDate().trim());
            if (sameDayRowExists(a.getCustomerId(), a.getDate().trim(), -1)) {
                throw new ValidationException("This member is already checked in on " + a.getDate());
            }
        } else {
            // Correcting a row must not create a second row for the same member and day
            if (sameDayRowExists(a.getCustomerId(), a.getDate().trim(), a.getId())) {
                throw new ValidationException("Member already has another attendance row on " + a.getDate());
            }
        }
    }

    /**
     * Rule 5, in one place: a check-in for a member who already has a row that day updates that row
     * instead of inserting a second one.
     *
     * The first check-in time is kept, because it is the record of when the member arrived, and a
     * recorded check-out is cleared, because they are inside again. The GUI and the CLI each had
     * their own version of this and disagreed: both overwrote the first arrival time, and only one
     * of them cleared the check-out.
     */
    public Attendance recordCheckIn(int customerId, String date, String time)
            throws DatabaseException, ValidationException {
        String day = date == null ? "" : date.trim();
        String at = time == null ? "" : time.trim();
        if (!isValidDate(day)) {
            throw new ValidationException("Attendance date must be in yyyy-MM-dd format");
        }
        if (!isValidTime(at)) {
            throw new ValidationException("Check-in time must be in HH:mm format");
        }
        checkCustomerAndMembershipEligibility(customerId, day);
        List<Attendance> existingRows = findByCustomerId(customerId);
        for (int i = 0; i < existingRows.size(); i++) {
            Attendance row = existingRows.get(i);
            if (day.equals(row.getDate())) {
                row.setCheckOut(null);
                update(row);
                return findById(row.getId());
            }
        }
        return insert(new Attendance(0, customerId, day, at, null));
    }

    private void checkCustomerAndMembershipEligibility(int customerId, String date)
            throws ValidationException, DatabaseException {
        String custSql = "SELECT status FROM customers WHERE id = ?";
        try (Connection conn = DatabaseConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(custSql)) {
            ps.setInt(1, customerId);
            try (ResultSet rs = ps.executeQuery()) {
                if (!rs.next()) {
                    throw new ValidationException("Customer does not exist with id: " + customerId);
                }
                String status = rs.getString("status");
                if (!CustomerStatus.ACTIVE.name().equals(status)) {
                    throw new ValidationException("Check-in is blocked: the member's status is " + status);
                }
            }
        } catch (SQLException e) {
            throw new DatabaseException("Failed to verify customer status", e);
        }

        String memSql = "SELECT 1 FROM memberships WHERE customer_id = ? AND status = ? AND end_date >= ?";
        try (Connection conn = DatabaseConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(memSql)) {
            ps.setInt(1, customerId);
            ps.setString(2, MembershipStatus.ACTIVE.name());
            ps.setString(3, date);
            try (ResultSet rs = ps.executeQuery()) {
                if (!rs.next()) {
                    throw new ValidationException("Check-in is blocked: no active, unexpired membership on " + date);
                }
            }
        } catch (SQLException e) {
            throw new DatabaseException("Failed to verify active membership", e);
        }
    }

    private boolean sameDayRowExists(int customerId, String date, int excludeId) throws DatabaseException {
        String sql = "SELECT id FROM attendance WHERE customer_id = ? AND attendance_date = ?";
        try (Connection conn = DatabaseConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, customerId);
            ps.setString(2, date);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    if (rs.getInt("id") != excludeId) {
                        return true;
                    }
                }
            }
            return false;
        } catch (SQLException e) {
            throw new DatabaseException("Failed to check existing daily attendance", e);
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
     * Rule 9: attendance times are HH:mm exactly, the same shape the rest of the app stores.
     */
    private static boolean closesAfterMidnight(String date) {
        if (date == null || date.isBlank()) {
            return false;
        }
        try {
            return LocalDate.parse(date.trim()).isBefore(LocalDate.now());
        } catch (DateTimeParseException notADate) {
            return false;
        }
    }

    private boolean isValidTime(String value) {
        return value != null && HH_MM.matcher(value.trim()).matches();
    }
}
