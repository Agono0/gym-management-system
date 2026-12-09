package com.gym.dao;

import com.gym.model.Permission;
import com.gym.security.Permissions;
import com.gym.exception.DatabaseException;
import com.gym.exception.ValidationException;
import com.gym.model.AvailabilityStatus;
import com.gym.model.TrainerAvailability;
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

// Database operations for trainer availability slots
public class TrainerAvailabilityDao {

    private static final Pattern HH_MM = Pattern.compile("([01][0-9]|2[0-3]):[0-5][0-9]");

    public TrainerAvailability insert(TrainerAvailability slot) throws DatabaseException, ValidationException {
        Permissions.require(Permission.AVAILABILITY_WRITE);
        validate(slot);
        if (slot.getId() != 0) {
            throw new ValidationException("TrainerAvailability #" + slot.getId()
                    + " is already saved; update it instead of inserting it again.");
        }
        String sql = "INSERT INTO trainer_availability (trainer_id, slot_date, start_time, end_time, max_customers, status) "
                + "VALUES (?, ?, ?, ?, ?, ?)";

        try (Connection conn = DatabaseConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {

            ps.setInt(1, slot.getTrainerId());
            ps.setString(2, slot.getDate());
            ps.setString(3, slot.getStartTime());
            ps.setString(4, slot.getEndTime());
            ps.setInt(5, slot.getMaxCustomers());
            ps.setString(6, slot.getStatus().name());

            ps.executeUpdate();
            try (ResultSet rs = ps.getGeneratedKeys()) {
                if (rs.next()) {
                    slot.setId(rs.getInt(1));
                }
            }
            return slot;
        } catch (SQLException e) {
            throw new DatabaseException("Failed to insert trainer availability", e);
        }
    }

    public void update(TrainerAvailability slot) throws DatabaseException, ValidationException {
        Permissions.require(Permission.AVAILABILITY_WRITE);
        validate(slot);
        String sql = "UPDATE trainer_availability SET trainer_id = ?, slot_date = ?, start_time = ?, "
                + "end_time = ?, max_customers = ?, status = ? WHERE id = ?";

        try (Connection conn = DatabaseConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {

            ps.setInt(1, slot.getTrainerId());
            ps.setString(2, slot.getDate());
            ps.setString(3, slot.getStartTime());
            ps.setString(4, slot.getEndTime());
            ps.setInt(5, slot.getMaxCustomers());
            ps.setString(6, slot.getStatus().name());
            ps.setInt(7, slot.getId());

            int rows = ps.executeUpdate();
            if (rows == 0) {
                throw new ValidationException("No availability slot found with id: " + slot.getId());
            }
        } catch (SQLException e) {
            throw new DatabaseException("Failed to update trainer availability with id: " + slot.getId(), e);
        }
    }

    /**
     * Deletes a slot. Rule 4's shape: a row something else still depends on refuses to go. A
     * CONFIRMED session standing in the slot is that dependency - it is a member's booking, and
     * cancelling it is not a side effect of editing a coach's hours - so the delete names the
     * sessions that block it instead of leaving them pointing at a slot that no longer exists
     * (which then fails every later status change on that session).
     */
    public void delete(int id) throws DatabaseException, ValidationException {
        Permissions.require(Permission.AVAILABILITY_WRITE);
        List<String> blockers = confirmedSessionsIn(id);
        if (!blockers.isEmpty()) {
            throw new ValidationException("Slot #" + id + " still holds " + blockers.size()
                    + " CONFIRMED session(s): " + String.join(", ", blockers)
                    + ". Cancel or move them before deleting the slot.");
        }
        String sql = "DELETE FROM trainer_availability WHERE id = ?";
        try (Connection conn = DatabaseConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, id);
            int rows = ps.executeUpdate();
            if (rows == 0) {
                throw new ValidationException("No availability slot found with id: " + id);
            }
        } catch (SQLException e) {
            throw new DatabaseException("Failed to delete trainer availability with id: " + id, e);
        }
    }

    public TrainerAvailability findById(int id) throws DatabaseException {
        String sql = "SELECT * FROM trainer_availability WHERE id = ?";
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
            throw new DatabaseException("Failed to find trainer availability with id: " + id, e);
        }
    }

    public List<TrainerAvailability> findByTrainerId(int trainerId) throws DatabaseException {
        List<TrainerAvailability> list = new ArrayList<>();
        String sql = "SELECT * FROM trainer_availability WHERE trainer_id = ? ORDER BY slot_date ASC, start_time ASC";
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
            throw new DatabaseException("Failed to load availability for trainer: " + trainerId, e);
        }
    }

    public List<TrainerAvailability> findAll() throws DatabaseException {
        List<TrainerAvailability> list = new ArrayList<>();
        String sql = "SELECT * FROM trainer_availability ORDER BY id ASC";
        try (Connection conn = DatabaseConnection.getConnection();
             Statement stmt = conn.createStatement();
             ResultSet rs = stmt.executeQuery(sql)) {
            while (rs.next()) {
                list.add(mapRow(rs));
            }
            return list;
        } catch (SQLException e) {
            throw new DatabaseException("Failed to load trainer availability", e);
        }
    }

    private TrainerAvailability mapRow(ResultSet rs) throws SQLException, com.gym.exception.DatabaseException {
        TrainerAvailability s = new TrainerAvailability();
        s.setId(rs.getInt("id"));
        s.setTrainerId(rs.getInt("trainer_id"));
        s.setDate(rs.getString("slot_date"));
        s.setStartTime(rs.getString("start_time"));
        s.setEndTime(rs.getString("end_time"));
        s.setMaxCustomers(rs.getInt("max_customers"));
        s.setStatus(EnumColumn.require(AvailabilityStatus.class, rs.getString("status"), "status", rs.getInt("id")));
        return s;
    }

    private void validate(TrainerAvailability s) throws ValidationException, DatabaseException {
        if (s == null) {
            throw new ValidationException("Trainer availability cannot be null");
        }
        if (s.getTrainerId() <= 0 || !trainerExists(s.getTrainerId())) {
            throw new ValidationException("Trainer does not exist with id: " + s.getTrainerId());
        }
        if (s.getDate() == null || s.getDate().trim().isEmpty() || !isValidDate(s.getDate())) {
            throw new ValidationException("Slot date must be in yyyy-MM-dd format");
        }
        if (s.getStartTime() == null || !isValidTime(s.getStartTime())) {
            throw new ValidationException("Slot start time must be in HH:mm format");
        }
        if (s.getEndTime() == null || !isValidTime(s.getEndTime())) {
            throw new ValidationException("Slot end time must be in HH:mm format");
        }
        LocalTime start = LocalTime.parse(s.getStartTime().trim());
        LocalTime end = LocalTime.parse(s.getEndTime().trim());
        if (!start.isBefore(end)) {
            throw new ValidationException("A slot's start time (" + start + ") must be before its end time (" + end + ")");
        }
        // A coach cannot publish two slots that overlap on the same day
        List<TrainerAvailability> sameCoach = findByTrainerId(s.getTrainerId());
        for (int i = 0; i < sameCoach.size(); i++) {
            TrainerAvailability other = sameCoach.get(i);
            if (other.getId() == s.getId() || other.getDate() == null
                    || !other.getDate().trim().equals(s.getDate().trim())
                    || !isValidTime(other.getStartTime()) || !isValidTime(other.getEndTime())) {
                continue;
            }
            LocalTime otherStart = LocalTime.parse(other.getStartTime().trim());
            LocalTime otherEnd = LocalTime.parse(other.getEndTime().trim());
            if (start.isBefore(otherEnd) && otherStart.isBefore(end)) {
                throw new ValidationException("Coach #" + s.getTrainerId() + " already has slot #" + other.getId()
                        + " on " + other.getDate() + " from " + other.getStartTime() + " to " + other.getEndTime());
            }
        }
        if (s.getMaxCustomers() <= 0) {
            throw new ValidationException("A slot's capacity must be greater than zero (got: " + s.getMaxCustomers() + ")");
        }
        // When editing a slot, capacity cannot drop below the sessions already CONFIRMED in it
        if (s.getId() > 0) {
            int confirmed = countConfirmedSessions(s.getId());
            if (s.getMaxCustomers() < confirmed) {
                throw new ValidationException("Slot #" + s.getId() + " already has " + confirmed
                        + " CONFIRMED session(s); maxCustomers cannot be lower than that");
            }
        }
    }

    /** The CONFIRMED sessions standing in a slot, labelled "id (member #n, date time)". */
    private List<String> confirmedSessionsIn(int availabilityId) throws DatabaseException {
        List<String> sessions = new ArrayList<>();
        String sql = "SELECT id, customer_id, session_date, start_time FROM sessions "
                + "WHERE availability_id = ? AND status = 'CONFIRMED' "
                + "ORDER BY session_date ASC, start_time ASC";
        try (Connection conn = DatabaseConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, availabilityId);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    sessions.add("#" + rs.getInt("id") + " (member #" + rs.getInt("customer_id")
                            + ", " + rs.getString("session_date") + " " + rs.getString("start_time") + ")");
                }
            }
            return sessions;
        } catch (SQLException e) {
            throw new DatabaseException("Failed to list the sessions in slot: " + availabilityId, e);
        }
    }

    private int countConfirmedSessions(int availabilityId) throws DatabaseException {
        String sql = "SELECT COUNT(*) FROM sessions WHERE availability_id = ? AND status = 'CONFIRMED'";
        try (Connection conn = DatabaseConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, availabilityId);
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

    private boolean trainerExists(int trainerId) throws DatabaseException {
        String sql = "SELECT 1 FROM trainers WHERE id = ?";
        try (Connection conn = DatabaseConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, trainerId);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next();
            }
        } catch (SQLException e) {
            throw new DatabaseException("Failed to verify trainer id: " + trainerId, e);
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
     * Rule 9: slot times are HH:mm exactly. A "09:00:30" would compare as a different string
     * from "09:00" and break the overlap check below.
     */
    private boolean isValidTime(String value) {
        return value != null && HH_MM.matcher(value.trim()).matches();
    }
}
