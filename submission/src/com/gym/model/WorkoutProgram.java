package com.gym.model;

import com.gym.exception.InvalidFieldException;
import com.gym.util.FieldRules;

import java.io.Serializable;
import java.util.Objects;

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

    public void setCustomerId(int customerId) {
        FieldRules.requirePositive(customerId, "WorkoutProgram.customerId");
        this.customerId = customerId;
    }

    public int getCreatorTrainerId() {
        return creatorTrainerId;
    }

    public void setCreatorTrainerId(int creatorTrainerId) {
        FieldRules.requirePositive(creatorTrainerId, "WorkoutProgram.creatorTrainerId");
        this.creatorTrainerId = creatorTrainerId;
    }

    public String getName() {
        return name;
    }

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

    public void setCreatedDate(String createdDate) {
        FieldRules.requireOptionalIsoDate(createdDate, "WorkoutProgram.createdDate");
        this.createdDate = createdDate == null ? null : createdDate.trim();
    }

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
