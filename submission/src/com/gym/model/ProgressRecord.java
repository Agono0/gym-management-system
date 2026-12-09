package com.gym.model;

import com.gym.exception.InvalidFieldException;
import com.gym.util.FieldRules;

import java.io.Serializable;
import java.util.Objects;

/**
 * Represents a customer's physical progress measurement.
 *
 * <p>Weight and body fat are {@code double} on this entity, which means {@code NaN} and infinity are
 * assignable values in Java. The setters refuse them, the same way {@code ProgressRecordDao} does, so
 * a measurement cannot enter the object as a number that is not a number.
 */
public class ProgressRecord implements Serializable {

    private static final long serialVersionUID = 1L;

    private int id;
    private int customerId;
    private String date;
    private double weightKg;
    private double bodyFatPct;
    private String measurements;
    private Double targetWeightKg;
    private String notes;

    public ProgressRecord() {
    }

    /**
     * Builds a measurement from every field, through the setters.
     *
     * @throws InvalidFieldException when a required value is missing, a number is not real, or a
     *     format is wrong
     */
    public ProgressRecord(int id, int customerId, String date, double weightKg,
                          double bodyFatPct, String measurements, Double targetWeightKg, String notes) {
        setId(id);
        setCustomerId(customerId);
        setDate(date);
        setWeightKg(weightKg);
        setBodyFatPct(bodyFatPct);
        setMeasurements(measurements);
        setTargetWeightKg(targetWeightKg);
        setNotes(notes);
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
            throw new IllegalStateException("ProgressRecord id is already " + this.id
                    + " and cannot be changed to " + id);
        }
        this.id = id;
    }

    public int getCustomerId() {
        return customerId;
    }

    /**
     * Sets the member the measurement belongs to.
     *
     * @throws InvalidFieldException when the id is not positive
     */
    public void setCustomerId(int customerId) {
        FieldRules.requirePositive(customerId, "ProgressRecord.customerId");
        this.customerId = customerId;
    }

    public String getDate() {
        return date;
    }

    /**
     * Sets the day of the measurement.
     *
     * @throws InvalidFieldException when the value is missing or not a yyyy-MM-dd date
     */
    public void setDate(String date) {
        FieldRules.requireIsoDate(date, "ProgressRecord.date");
        this.date = date.trim();
    }

    public double getWeightKg() {
        return weightKg;
    }

    /**
     * Sets the measured weight in kilograms.
     *
     * @throws InvalidFieldException when the value is not a real number above zero, including
     *     {@code NaN} and infinity
     */
    public void setWeightKg(double weightKg) {
        if (Double.isNaN(weightKg) || Double.isInfinite(weightKg) || weightKg <= 0) {
            throw new InvalidFieldException("ProgressRecord.weightKg must be a real number greater "
                    + "than zero (got: " + weightKg + ")");
        }
        this.weightKg = weightKg;
    }

    public double getBodyFatPct() {
        return bodyFatPct;
    }

    /**
     * Sets the measured body-fat percentage.
     *
     * @throws InvalidFieldException when the value is not a real number between 0 and 100
     */
    public void setBodyFatPct(double bodyFatPct) {
        if (Double.isNaN(bodyFatPct) || bodyFatPct < 0 || bodyFatPct > 100) {
            throw new InvalidFieldException("ProgressRecord.bodyFatPct must be between 0 and 100 "
                    + "(got: " + bodyFatPct + ")");
        }
        this.bodyFatPct = bodyFatPct;
    }

    public String getMeasurements() {
        return measurements;
    }

    public void setMeasurements(String measurements) {
        this.measurements = measurements;
    }

    public Double getTargetWeightKg() {
        return targetWeightKg;
    }

    /**
     * Sets the target weight, which is optional.
     *
     * @throws InvalidFieldException when a value is present but is not a real number above zero
     */
    public void setTargetWeightKg(Double targetWeightKg) {
        if (targetWeightKg != null) {
            double target = targetWeightKg.doubleValue();
            if (Double.isNaN(target) || Double.isInfinite(target) || target <= 0) {
                throw new InvalidFieldException("ProgressRecord.targetWeightKg must be a real number "
                        + "greater than zero when it is set (got: " + targetWeightKg + ")");
            }
        }
        this.targetWeightKg = targetWeightKg;
    }

    public String getNotes() {
        return notes;
    }

    public void setNotes(String notes) {
        this.notes = notes;
    }

    /**
     * Identity equality: two entities are the same row only once both are saved, so an unsaved
     * measurement never equals every other unsaved one.
     */
    @Override
    public boolean equals(Object o) {
        if (this == o) {
            return true;
        }
        if (o == null || getClass() != o.getClass()) {
            return false;
        }
        ProgressRecord that = (ProgressRecord) o;
        return id != 0 && id == that.id;
    }

    @Override
    public int hashCode() {
        return id == 0 ? System.identityHashCode(this) : Objects.hash(id);
    }

    @Override
    public String toString() {
        return "ProgressRecord{" +
                "id=" + id +
                ", customerId=" + customerId +
                ", date='" + date + '\'' +
                ", weightKg=" + weightKg +
                ", bodyFatPct=" + bodyFatPct +
                ", targetWeightKg=" + targetWeightKg +
                '}';
    }
}
