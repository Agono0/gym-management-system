package com.gym.model;

import com.gym.exception.InvalidFieldException;
import com.gym.util.FieldRules;

import java.math.BigDecimal;
import java.time.LocalDate;

public class Trainer extends Person {

    private static final long serialVersionUID = 1L;

    private String specialization;
    private int experienceYears;
    private String certifications;
    private String hireDate;
    private BigDecimal hourlyRate;

    public Trainer() {
    }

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
