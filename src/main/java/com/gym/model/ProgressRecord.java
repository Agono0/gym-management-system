package com.gym.model;

import com.gym.exception.InvalidFieldException;
import com.gym.util.FieldRules;

import java.io.Serializable;
import java.util.Objects;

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

    public void setCustomerId(int customerId) {
        FieldRules.requirePositive(customerId, "ProgressRecord.customerId");
        this.customerId = customerId;
    }

    public String getDate() {
        return date;
    }

    public void setDate(String date) {
        FieldRules.requireIsoDate(date, "ProgressRecord.date");
        this.date = date.trim();
    }

    public double getWeightKg() {
        return weightKg;
    }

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
