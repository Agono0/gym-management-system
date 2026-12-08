package com.gym.model;

import com.gym.exception.InvalidFieldException;
import com.gym.util.FieldRules;

import java.math.BigDecimal;
import java.time.LocalDate;

/**
 * Represents a gym trainer or coach.
 *
 * <p>The four fields every person carries ({@code id}, {@code fullName}, {@code phone},
 * {@code email}) live in {@link Person}. The coach-specific fields stay here unchanged, and their
 * setters check what a coach record can know about itself.
 */
public class Trainer extends Person {

    private static final long serialVersionUID = 1L;

    private String specialization;
    private int experienceYears;
    private String certifications;
    private String hireDate;
    private BigDecimal hourlyRate;

    public Trainer() {
    }

    /**
     * Builds a coach from every field, through the setters.
     *
     * @throws InvalidFieldException when a required value is missing or a format is wrong
     */
    public Trainer(int id, String fullName, String phone, String email, String specialization,
                   int experienceYears, String certifications, String hireDate, BigDecimal hourlyRate) {
        super(id, fullName, phone, email);
        setSpecialization(specialization);
        setExperienceYears(experienceYears);
        setCertifications(certifications);
        setHireDate(hireDate);
        setHourlyRate(hourlyRate);
    }

    public String getSpecialization() {
        return specialization;
    }

    public void setSpecialization(String specialization) {
        this.specialization = specialization;
    }

    public int getExperienceYears() {
        return experienceYears;
    }

    /**
     * Sets how many years the coach has been working.
     *
     * @throws InvalidFieldException when the value is negative
     */
    public void setExperienceYears(int experienceYears) {
        FieldRules.requireNonNegative(experienceYears, "Trainer.experienceYears");
        this.experienceYears = experienceYears;
    }

    public String getCertifications() {
        return certifications;
    }

    public void setCertifications(String certifications) {
        this.certifications = certifications;
    }

    public String getHireDate() {
        return hireDate;
    }

    /**
     * Sets the hire date, which is optional.
     *
     * @throws InvalidFieldException when a non-blank value is not a yyyy-MM-dd date or lies in the
     *     future
     */
    public void setHireDate(String hireDate) {
        FieldRules.requireOptionalIsoDate(hireDate, "Trainer.hireDate");
        if (hireDate != null && !hireDate.trim().isEmpty()
                && LocalDate.parse(hireDate.trim()).isAfter(LocalDate.now())) {
            throw new InvalidFieldException("Trainer.hireDate cannot be in the future (got: "
                    + hireDate.trim() + ")");
        }
        this.hireDate = hireDate == null ? null : hireDate.trim();
    }

    public BigDecimal getHourlyRate() {
        return hourlyRate;
    }

    /**
     * Sets the hourly rate the coach is paid.
     *
     * @throws InvalidFieldException when the value is missing, negative, or carries more than two
     *     decimal places
     */
    public void setHourlyRate(BigDecimal hourlyRate) {
        FieldRules.requireNonNegative(hourlyRate, "Trainer.hourlyRate");
        FieldRules.requireAtMostTwoDecimals(hourlyRate, "Trainer.hourlyRate");
        this.hourlyRate = hourlyRate;
    }

    @Override
    public String getDisplayName() {
        return getFullName();
    }

    @Override
    public String toString() {
        return "Trainer{" +
                "id=" + getId() +
                ", fullName='" + getFullName() + '\'' +
                ", specialization='" + specialization + '\'' +
                ", experienceYears=" + experienceYears +
                ", hourlyRate=" + hourlyRate +
                '}';
    }
}
