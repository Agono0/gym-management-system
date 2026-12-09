package com.gym.dao;

import com.gym.exception.DatabaseException;
import com.gym.exception.PermissionDeniedException;
import com.gym.exception.ValidationException;
import com.gym.model.MedicalProfile;
import com.gym.model.Permission;
import com.gym.model.StaffRole;
import com.gym.security.Permissions;
import com.gym.util.DatabaseConnection;
import com.gym.util.PhoneUtil;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.List;

// Database operations for medical profiles
public class MedicalProfileDao {

    /**
     * Rule 15: records a member's medical profile for a caller the rule lets write it. Seeding and
     * the standalone tools pass {@link StaffRole#ADMIN} because they run as the system, not as an
     * operator sitting at a screen.
     *
     * @throws ValidationException when the caller may not write medical data, or the row itself
     *         breaks a DAO rule (rule 3 duplicates included)
     */
    public MedicalProfile insert(MedicalProfile profile, StaffRole caller)
            throws DatabaseException, ValidationException {
        requireOperatorMayWrite(caller, profile == null ? 0 : profile.getCustomerId());
        validate(profile, false);
        if (profile.getId() != 0) {
            throw new ValidationException("MedicalProfile #" + profile.getId()
                    + " is already saved; update it instead of inserting it again.");
        }
        String sql = "INSERT INTO medical_profiles (customer_id, blood_type, conditions, allergies, "
                + "medications, injuries, doctor_name, doctor_phone, notes, updated_date) "
                + "VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?)";

        try (Connection conn = DatabaseConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {

            ps.setInt(1, profile.getCustomerId());
            ps.setString(2, profile.getBloodType());
            ps.setString(3, profile.getConditions());
            ps.setString(4, profile.getAllergies());
            ps.setString(5, profile.getMedications());
            ps.setString(6, profile.getInjuries());
            ps.setString(7, profile.getDoctorName());
            ps.setString(8, profile.getDoctorPhone());
            ps.setString(9, profile.getNotes());
            ps.setString(10, profile.getUpdatedDate());

            ps.executeUpdate();
            try (ResultSet rs = ps.getGeneratedKeys()) {
                if (rs.next()) {
                    profile.setId(rs.getInt(1));
                }
            }
            return profile;
        } catch (SQLException e) {
            throw new DatabaseException("Failed to insert medical profile", e);
        }
    }

    /**
     * Rule 15: writes a medical profile for a caller the rule lets write it (same gate as
     * {@link #insert(MedicalProfile, StaffRole)}).
     *
     * @throws ValidationException when the caller may not write medical data, or the row breaks a
     *         DAO rule
     */
    public void update(MedicalProfile profile, StaffRole caller)
            throws DatabaseException, ValidationException {
        requireOperatorMayWrite(caller, profile == null ? 0 : profile.getCustomerId());
        validate(profile, true);
        String sql = "UPDATE medical_profiles SET customer_id = ?, blood_type = ?, conditions = ?, allergies = ?, "
                + "medications = ?, injuries = ?, doctor_name = ?, doctor_phone = ?, notes = ?, updated_date = ? "
                + "WHERE id = ?";

        try (Connection conn = DatabaseConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {

            ps.setInt(1, profile.getCustomerId());
            ps.setString(2, profile.getBloodType());
            ps.setString(3, profile.getConditions());
            ps.setString(4, profile.getAllergies());
            ps.setString(5, profile.getMedications());
            ps.setString(6, profile.getInjuries());
            ps.setString(7, profile.getDoctorName());
            ps.setString(8, profile.getDoctorPhone());
            ps.setString(9, profile.getNotes());
            ps.setString(10, profile.getUpdatedDate());
            ps.setInt(11, profile.getId());

            int rows = ps.executeUpdate();
            if (rows == 0) {
                throw new ValidationException("No medical profile found with id: " + profile.getId());
            }
        } catch (SQLException e) {
            throw new DatabaseException("Failed to update medical profile with id: " + profile.getId(), e);
        }
    }

    /**
     * Rule 16: deleting a medical profile is an ADMIN action — the rule that governs admin
     * overrides, and the medical screen's own contract (docs/ui/members/MEDICAL_PROFILE_UI.md
     * 6.4) which restricts the console's Delete Record action to {@link StaffRole#ADMIN}.
     *
     * @throws ValidationException when the caller is not an ADMIN
     */
    public void delete(int id, StaffRole caller) throws DatabaseException, ValidationException {
        requireOperatorMayDelete(caller, id);
        String sql = "DELETE FROM medical_profiles WHERE id = ?";
        try (Connection conn = DatabaseConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, id);
            int rows = ps.executeUpdate();
            if (rows == 0) {
                throw new ValidationException("No medical profile found with id: " + id);
            }
        } catch (SQLException e) {
            throw new DatabaseException("Failed to delete medical profile with id: " + id, e);
        }
    }

    /**
     * Rule 15: whether a signed-in operator may read medical profiles at all. The rule makes the
     * member's assigned trainer the authority for medical access
     * ({@link #findByCustomerIdForTrainer}), and the medical screen's own contract
     * (docs/ui/members/MEDICAL_PROFILE_UI.md 6.4) lets an ADMIN or MANAGER operator read any
     * profile. STAFF, and a session with no operator signed in, read none.
     */
    public static boolean operatorMayRead(StaffRole role) {
        return role == StaffRole.ADMIN || role == StaffRole.MANAGER;
    }

    /**
     * Rule 15: whether a caller may write a medical profile. Writing is access to the same record
     * the read gate protects, so it answers with the same set: an ADMIN or MANAGER operator. No
     * trainer-facing write path exists in this tree — the trainer's clinical sheet is read-only —
     * so the assigned-trainer branch has nothing to guard here yet; a caller that adds one has to
     * answer {@link #findByCustomerIdForTrainer}'s assignment check as well.
     */
    public static boolean operatorMayWrite(StaffRole role) {
        // The matrix is the answer, not a second copy of it: a row that nothing reads, disagreeing
        // with the guard that actually runs, is how an access rule drifts without anyone noticing.
        return Permissions.allows(role, Permission.MEDICAL_WRITE);
    }

    /** Rule 16: only an ADMIN deletes a medical profile. */
    public static boolean operatorMayDelete(StaffRole role) {
        return Permissions.allows(role, Permission.MEDICAL_DELETE);
    }

    /**
     * Rule 15: one member's medical profile as their assigned trainer may read it — the trainer
     * the member's {@code trainerId} points at, and nobody else. This is the read the CLI's
     * {@code GymRulesHelper.getMedicalProfileForTrainer} answers with, so the CLI and the JavaFX
     * screens go through one check instead of two.
     *
     * @throws ValidationException when the member does not exist, or when the trainer is not the
     *         member's assigned trainer
     */
    public MedicalProfile findByCustomerIdForTrainer(int customerId, int trainerId)
            throws DatabaseException, ValidationException {
        TrainerAssignment assignment = findTrainerAssignment(customerId);
        if (!assignment.exists()) {
            throw new ValidationException("Customer not found with id: " + customerId);
        }
        if (assignment.trainerId() == null || assignment.trainerId().intValue() != trainerId) {
            throw new ValidationException("Rule 15: Access denied - trainer #" + trainerId
                    + " is not the assigned trainer for customer #" + customerId);
        }
        return findByCustomerId(customerId);
    }

    /**
     * Rule 15: one member's medical profile as an operator may read it
     * ({@link #operatorMayRead}).
     *
     * @throws ValidationException when the operator's role may not read medical data
     */
    public MedicalProfile findByCustomerIdForOperator(int customerId, StaffRole role)
            throws DatabaseException, ValidationException {
        requireOperatorMayRead(role, " of customer #" + customerId);
        return findByCustomerId(customerId);
    }

    /**
     * Rule 15: every medical profile on file, for an operator allowed to read them
     * ({@link #operatorMayRead}) — the medical console's bulk load.
     *
     * @throws ValidationException when the operator's role may not read medical data
     */
    public List<MedicalProfile> findAllForOperator(StaffRole role)
            throws DatabaseException, ValidationException {
        requireOperatorMayRead(role, "");
        return findAll();
    }

    /** Refuses a read when the signed-in operator's role may not see medical data (rule 15). */
    private static void requireOperatorMayRead(StaffRole role, String subject)
            throws ValidationException {
        if (operatorMayRead(role)) {
            return;
        }
        throw new ValidationException("Rule 15: Access denied - " + describe(role)
                + " may not read the medical profile" + (subject.isEmpty() ? "s" : subject));
    }

    /**
     * Refuses a write when the caller's role may not write medical data (rule 15). The sentence
     * stays for logs, the console and the tests; the action and the role travel as fields so the
     * screen can say the same thing in the operator's own language.
     */
    private static void requireOperatorMayWrite(StaffRole role, int customerId)
            throws ValidationException {
        if (operatorMayWrite(role)) {
            return;
        }
        throw new PermissionDeniedException("Rule 15: Access denied - " + describe(role)
                + " may not write the medical profile of customer #" + customerId,
                Permission.MEDICAL_WRITE, Permission.MEDICAL_WRITE.minimumRole(), role);
    }

    /** Refuses a delete when the caller may not delete medical data (rule 16). */
    private static void requireOperatorMayDelete(StaffRole role, int id)
            throws ValidationException {
        if (operatorMayDelete(role)) {
            return;
        }
        throw new PermissionDeniedException("Rule 16: Access denied - " + describe(role)
                + " may not delete medical profile #" + id,
                Permission.MEDICAL_DELETE, Permission.MEDICAL_DELETE.minimumRole(), role);
    }

    /** How a refused caller is named in a rule message. */
    private static String describe(StaffRole role) {
        return role == null ? "no operator is signed in" : "role " + role;
    }

    /** The member's row as rule 15 needs it: whether they exist, and which trainer is assigned. */
    private record TrainerAssignment(boolean exists, Integer trainerId) {
    }

    /** Reads the member's assigned trainer id (rule 15) without loading the whole customer. */
    private TrainerAssignment findTrainerAssignment(int customerId) throws DatabaseException {
        String sql = "SELECT trainer_id FROM customers WHERE id = ?";
        try (Connection conn = DatabaseConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, customerId);
            try (ResultSet rs = ps.executeQuery()) {
                if (!rs.next()) {
                    return new TrainerAssignment(false, null);
                }
                int trainerId = rs.getInt("trainer_id");
                return new TrainerAssignment(true, rs.wasNull() ? null : trainerId);
            }
        } catch (SQLException e) {
            throw new DatabaseException(
                    "Failed to read the assigned trainer for customer: " + customerId, e);
        }
    }

    public MedicalProfile findById(int id) throws DatabaseException {
        String sql = "SELECT * FROM medical_profiles WHERE id = ?";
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
            throw new DatabaseException("Failed to find medical profile with id: " + id, e);
        }
    }

    /**
     * The plain read, with no access check: rule 15's callers use
     * {@link #findByCustomerIdForTrainer} or {@link #findByCustomerIdForOperator} instead.
     */
    public MedicalProfile findByCustomerId(int customerId) throws DatabaseException {
        String sql = "SELECT * FROM medical_profiles WHERE customer_id = ?";
        try (Connection conn = DatabaseConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, customerId);
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) {
                    return mapRow(rs);
                }
            }
            return null;
        } catch (SQLException e) {
            throw new DatabaseException("Failed to load medical profile for customer: " + customerId, e);
        }
    }

    /**
     * The plain bulk read, with no access check: rule 15's callers use
     * {@link #findAllForOperator} instead.
     */
    public List<MedicalProfile> findAll() throws DatabaseException {
        List<MedicalProfile> list = new ArrayList<>();
        String sql = "SELECT * FROM medical_profiles ORDER BY id ASC";
        try (Connection conn = DatabaseConnection.getConnection();
             Statement stmt = conn.createStatement();
             ResultSet rs = stmt.executeQuery(sql)) {
            while (rs.next()) {
                list.add(mapRow(rs));
            }
            return list;
        } catch (SQLException e) {
            throw new DatabaseException("Failed to load medical profiles", e);
        }
    }

    private MedicalProfile mapRow(ResultSet rs) throws SQLException {
        MedicalProfile mp = new MedicalProfile();
        mp.setId(rs.getInt("id"));
        mp.setCustomerId(rs.getInt("customer_id"));
        mp.setBloodType(rs.getString("blood_type"));
        mp.setConditions(rs.getString("conditions"));
        mp.setAllergies(rs.getString("allergies"));
        mp.setMedications(rs.getString("medications"));
        mp.setInjuries(rs.getString("injuries"));
        mp.setDoctorName(rs.getString("doctor_name"));
        mp.setDoctorPhone(rs.getString("doctor_phone"));
        mp.setNotes(rs.getString("notes"));
        mp.setUpdatedDate(rs.getString("updated_date"));
        return mp;
    }

    private void validate(MedicalProfile mp, boolean isUpdate) throws ValidationException, DatabaseException {
        if (mp == null) {
            throw new ValidationException("Medical profile cannot be null");
        }
        if (mp.getCustomerId() <= 0 || !customerExists(mp.getCustomerId())) {
            throw new ValidationException("Customer does not exist with id: " + mp.getCustomerId());
        }
        // The doctor is optional: a member with a condition but no doctor is a real member, and
        // requiring the phone meant that member could not have a medical profile at all. The
        // number is checked when it is there, and left alone when it is not.
        if (mp.getDoctorPhone() != null && !mp.getDoctorPhone().trim().isEmpty()) {
            PhoneUtil.requireValid(mp.getDoctorPhone(), "Doctor phone");
        }
        if (mp.getUpdatedDate() != null && !mp.getUpdatedDate().trim().isEmpty() && !isValidDate(mp.getUpdatedDate())) {
            throw new ValidationException("Updated date must be in yyyy-MM-dd format");
        }
        MedicalProfile existing = findByCustomerId(mp.getCustomerId());
        if (existing != null && (!isUpdate || existing.getId() != mp.getId())) {
            throw new ValidationException("Rule 3: Customer " + mp.getCustomerId() + " already has a medical profile");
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
