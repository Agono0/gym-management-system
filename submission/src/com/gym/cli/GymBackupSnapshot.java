package com.gym.cli;

import com.gym.model.Administrator;
import com.gym.model.Attendance;
import com.gym.model.Customer;
import com.gym.model.Equipment;
import com.gym.model.MedicalProfile;
import com.gym.model.Membership;
import com.gym.model.Payment;
import com.gym.model.ProgressRecord;
import com.gym.model.Session;
import com.gym.model.Trainer;
import com.gym.model.TrainerAvailability;
import com.gym.model.TrainerSubscription;
import com.gym.model.WorkoutProgram;

import java.io.Serializable;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Serializable snapshot of all 13 database tables for binary .ser backup and restore.
 *
 * <p>The snapshot is immutable once built: every list is copied in and its fields are final, so
 * a caller that receives a snapshot (or loads one back from disk) can read it but cannot change
 * what the backup holds. It is assembled through {@link #builder()} because it carries thirteen
 * tables; the builder copies each list, so later changes to the DAO results cannot reach a
 * snapshot that has already been taken.
 */
public class GymBackupSnapshot implements Serializable {

    private static final long serialVersionUID = 1L;

    private final String createdAt;
    private final String createdBy;
    private final ArrayList<Administrator> administrators;
    private final ArrayList<Trainer> trainers;
    private final ArrayList<Customer> customers;
    private final ArrayList<Membership> memberships;
    private final ArrayList<WorkoutProgram> workoutPrograms;
    private final ArrayList<TrainerAvailability> trainerAvailabilities;
    private final ArrayList<TrainerSubscription> trainerSubscriptions;
    private final ArrayList<Session> sessions;
    private final ArrayList<Equipment> equipment;
    private final ArrayList<Attendance> attendanceRecords;
    private final ArrayList<Payment> payments;
    private final ArrayList<ProgressRecord> progressRecords;
    private final ArrayList<MedicalProfile> medicalProfiles;

    private GymBackupSnapshot(Builder builder) {
        this.createdAt = builder.createdAt;
        this.createdBy = builder.createdBy;
        this.administrators = copy(builder.administrators);
        this.trainers = copy(builder.trainers);
        this.customers = copy(builder.customers);
        this.memberships = copy(builder.memberships);
        this.workoutPrograms = copy(builder.workoutPrograms);
        this.trainerAvailabilities = copy(builder.trainerAvailabilities);
        this.trainerSubscriptions = copy(builder.trainerSubscriptions);
        this.sessions = copy(builder.sessions);
        this.equipment = copy(builder.equipment);
        this.attendanceRecords = copy(builder.attendanceRecords);
        this.payments = copy(builder.payments);
        this.progressRecords = copy(builder.progressRecords);
        this.medicalProfiles = copy(builder.medicalProfiles);
    }

    /** Defensive copy: the snapshot owns its rows, so a later DAO result cannot alter it. */
    private static <T> ArrayList<T> copy(List<T> rows) {
        return rows == null ? new ArrayList<>() : new ArrayList<>(rows);
    }

    /** An unmodifiable copy, so a caller holding a snapshot cannot edit the backup's contents. */
    private static <T> List<T> readOnly(List<T> rows) {
        return Collections.unmodifiableList(copy(rows));
    }

    public static Builder builder() {
        return new Builder();
    }

    public String getCreatedAt() {
        return createdAt;
    }

    public String getCreatedBy() {
        return createdBy;
    }

    public List<Administrator> getAdministrators() {
        return readOnly(administrators);
    }

    public List<Trainer> getTrainers() {
        return readOnly(trainers);
    }

    public List<Customer> getCustomers() {
        return readOnly(customers);
    }

    public List<Membership> getMemberships() {
        return readOnly(memberships);
    }

    public List<WorkoutProgram> getWorkoutPrograms() {
        return readOnly(workoutPrograms);
    }

    public List<TrainerAvailability> getTrainerAvailabilities() {
        return readOnly(trainerAvailabilities);
    }

    public List<TrainerSubscription> getTrainerSubscriptions() {
        return readOnly(trainerSubscriptions);
    }

    public List<Session> getSessions() {
        return readOnly(sessions);
    }

    public List<Equipment> getEquipment() {
        return readOnly(equipment);
    }

    public List<Attendance> getAttendanceRecords() {
        return readOnly(attendanceRecords);
    }

    public List<Payment> getPayments() {
        return readOnly(payments);
    }

    public List<ProgressRecord> getProgressRecords() {
        return readOnly(progressRecords);
    }

    public List<MedicalProfile> getMedicalProfiles() {
        return readOnly(medicalProfiles);
    }

    public int totalRecordsCount() {
        return size(administrators) + size(trainers) + size(customers) + size(memberships)
                + size(workoutPrograms) + size(trainerAvailabilities) + size(trainerSubscriptions)
                + size(sessions) + size(equipment) + size(attendanceRecords) + size(payments)
                + size(progressRecords) + size(medicalProfiles);
    }

    private static int size(List<?> rows) {
        return rows == null ? 0 : rows.size();
    }

    /** Collects the thirteen table reads and hands back one immutable snapshot. */
    public static final class Builder {

        private String createdAt;
        private String createdBy;
        private List<Administrator> administrators;
        private List<Trainer> trainers;
        private List<Customer> customers;
        private List<Membership> memberships;
        private List<WorkoutProgram> workoutPrograms;
        private List<TrainerAvailability> trainerAvailabilities;
        private List<TrainerSubscription> trainerSubscriptions;
        private List<Session> sessions;
        private List<Equipment> equipment;
        private List<Attendance> attendanceRecords;
        private List<Payment> payments;
        private List<ProgressRecord> progressRecords;
        private List<MedicalProfile> medicalProfiles;

        private Builder() {
        }

        public Builder createdAt(String createdAt) {
            this.createdAt = createdAt;
            return this;
        }

        public Builder createdBy(String createdBy) {
            this.createdBy = createdBy;
            return this;
        }

        public Builder administrators(List<Administrator> administrators) {
            this.administrators = administrators;
            return this;
        }

        public Builder trainers(List<Trainer> trainers) {
            this.trainers = trainers;
            return this;
        }

        public Builder customers(List<Customer> customers) {
            this.customers = customers;
            return this;
        }

        public Builder memberships(List<Membership> memberships) {
            this.memberships = memberships;
            return this;
        }

        public Builder workoutPrograms(List<WorkoutProgram> workoutPrograms) {
            this.workoutPrograms = workoutPrograms;
            return this;
        }

        public Builder trainerAvailabilities(List<TrainerAvailability> trainerAvailabilities) {
            this.trainerAvailabilities = trainerAvailabilities;
            return this;
        }

        public Builder trainerSubscriptions(List<TrainerSubscription> trainerSubscriptions) {
            this.trainerSubscriptions = trainerSubscriptions;
            return this;
        }

        public Builder sessions(List<Session> sessions) {
            this.sessions = sessions;
            return this;
        }

        public Builder equipment(List<Equipment> equipment) {
            this.equipment = equipment;
            return this;
        }

        public Builder attendanceRecords(List<Attendance> attendanceRecords) {
            this.attendanceRecords = attendanceRecords;
            return this;
        }

        public Builder payments(List<Payment> payments) {
            this.payments = payments;
            return this;
        }

        public Builder progressRecords(List<ProgressRecord> progressRecords) {
            this.progressRecords = progressRecords;
            return this;
        }

        public Builder medicalProfiles(List<MedicalProfile> medicalProfiles) {
            this.medicalProfiles = medicalProfiles;
            return this;
        }

        public GymBackupSnapshot build() {
            return new GymBackupSnapshot(this);
        }
    }
}
