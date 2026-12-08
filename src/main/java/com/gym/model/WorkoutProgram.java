package com.gym.model;

import java.io.Serializable;
import java.util.Objects;

/**
 * Represents a workout routine assigned to a customer.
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

    public WorkoutProgram(int id, int customerId, int creatorTrainerId, String name,
                          String exercises, int version, String createdDate) {
        this.id = id;
        this.customerId = customerId;
        this.creatorTrainerId = creatorTrainerId;
        this.name = name;
        this.exercises = exercises;
        this.version = version;
        this.createdDate = createdDate;
    }

    public int getId() {
        return id;
    }

    /**
     * Assigns the row identity, once. An insert hands back the key the database generated and
     * the object adopts it here; a different id afterwards would make this object describe a
     * row other than the one that was saved, so the change is refused. An unsaved entity
     * (id 0) still adopts its key exactly as before.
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

    public void setCustomerId(int customerId) {
        this.customerId = customerId;
    }

    public int getCreatorTrainerId() {
        return creatorTrainerId;
    }

    public void setCreatorTrainerId(int creatorTrainerId) {
        this.creatorTrainerId = creatorTrainerId;
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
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
        this.version = version;
    }

    public String getCreatedDate() {
        return createdDate;
    }

    public void setCreatedDate(String createdDate) {
        this.createdDate = createdDate;
    }

    /**
     * Identity equality: two entities are the same row only once both are saved. An unsaved
     * entity has no key yet, so it equals itself alone - comparing unsaved rows by their
     * shared id 0 made every new WorkoutProgram equal to every other one, and a Set or Map silently
     * collapsed them into a single entry.
     */
    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (o == null || getClass() != o.getClass()) return false;
        WorkoutProgram that = (WorkoutProgram) o;
        return id != 0 && id == that.id;
    }

    /**
     * Matches {@link #equals(Object)}: the saved row's id, and the object's own identity while
     * it is still unsaved, so an unsaved entity never hashes like every other unsaved one.
     */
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
