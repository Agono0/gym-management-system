package com.gym.model;

import com.gym.exception.InvalidFieldException;
import com.gym.util.FieldRules;

import java.io.Serializable;
import java.util.Objects;

/**
 * Represents a workout routine assigned to a customer.
 *
 * <p>Version numbers are unique per customer, which the DAO enforces because it is the only place
 * that can see the other rows; the setter keeps the version a positive number and the name present.
 */
public class WorkoutProgram implements Serializable {

    private static final long serialVersionUID = 1L;

    private int id;
    private int customerId;
    private int creatorTrainerId;
    private String name;
    private String exercises;
    private int version;
    private String createdDate;

    public WorkoutProgram() {
    }

    /**
     * Builds a program from every field, through the setters.
     *
     * @throws InvalidFieldException when a required value is missing or a format is wrong
     */
    public WorkoutProgram(int id, int customerId, int creatorTrainerId, String name,
                          String exercises, int version, String createdDate) {
        setId(id);
        setCustomerId(customerId);
        setCreatorTrainerId(creatorTrainerId);
        setName(name);
        setExercises(exercises);
        setVersion(version);
        setCreatedDate(createdDate);
    }

    public int getId() {
        return id;
    }

    /**
     * Assigns the row identity, once. An insert hands back the key the database generated and the
     * object adopts it here; a different id afterwards would make this object describe a row other
     * than the one that was saved, so the change is refused.
     *
     * @throws IllegalStateException when the entity already carries a different saved id
     */
    public void setId(int id) {
        if (this.id == id) {
            return;
        }
        if (this.id != 0) {
            throw new IllegalStateException("WorkoutProgram id is already " + this.id
                    + " and cannot be changed to " + id);
        }
        this.id = id;
    }

    public int getCustomerId() {
        return customerId;
    }

    /**
     * Sets the member the program is written for.
     *
     * @throws InvalidFieldException when the id is not positive
     */
    public void setCustomerId(int customerId) {
        FieldRules.requirePositive(customerId, "WorkoutProgram.customerId");
        this.customerId = customerId;
    }

    public int getCreatorTrainerId() {
        return creatorTrainerId;
    }

    /**
     * Sets the coach who wrote the program.
     *
     * @throws InvalidFieldException when the id is not positive
     */
    public void setCreatorTrainerId(int creatorTrainerId) {
        FieldRules.requirePositive(creatorTrainerId, "WorkoutProgram.creatorTrainerId");
        this.creatorTrainerId = creatorTrainerId;
    }

    public String getName() {
        return name;
    }

    /**
     * Sets the program's name.
     *
     * @throws InvalidFieldException when the value is missing or blank
     */
    public void setName(String name) {
        FieldRules.requireNotBlank(name, "WorkoutProgram.name");
        this.name = name.trim();
    }

    public String getExercises() {
        return exercises;
    }

    public void setExercises(String exercises) {
        this.exercises = exercises;
    }

    public int getVersion() {
        return version;
    }

    /**
     * Sets the program version, which starts at 1 and is unique per member in the DAO.
     *
     * @throws InvalidFieldException when the value is below 1
     */
    public void setVersion(int version) {
        if (version < 1) {
            throw new InvalidFieldException("WorkoutProgram.version must be at least 1 (got: "
                    + version + ")");
        }
        this.version = version;
    }

    public String getCreatedDate() {
        return createdDate;
    }

    /**
     * Sets the day the program was written, which is optional.
     *
     * @throws InvalidFieldException when a non-blank value is not a yyyy-MM-dd date
     */
    public void setCreatedDate(String createdDate) {
        FieldRules.requireOptionalIsoDate(createdDate, "WorkoutProgram.createdDate");
        this.createdDate = createdDate == null ? null : createdDate.trim();
    }

    /**
     * Identity equality: two entities are the same row only once both are saved, so an unsaved
     * program never equals every other unsaved one.
     */
    @Override
    public boolean equals(Object o) {
        if (this == o) {
            return true;
        }
        if (o == null || getClass() != o.getClass()) {
            return false;
        }
        WorkoutProgram that = (WorkoutProgram) o;
        return id != 0 && id == that.id;
    }

    @Override
    public int hashCode() {
        return id == 0 ? System.identityHashCode(this) : Objects.hash(id);
    }

    @Override
    public String toString() {
        return "WorkoutProgram{" +
                "id=" + id +
                ", customerId=" + customerId +
                ", creatorTrainerId=" + creatorTrainerId +
                ", name='" + name + '\'' +
                ", version=" + version +
                ", createdDate='" + createdDate + '\'' +
                '}';
    }
}
