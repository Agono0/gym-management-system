package com.gym.model;

import java.io.Serializable;
import java.math.BigDecimal;
import java.util.Objects;

/**
 * Represents a gym trainer or coach.
 */
public class Trainer implements Serializable {

    private static final long serialVersionUID = 1L;

    private int id;
    private String fullName;
    private String phone;
    private String email;
    private String specialization;
    private int experienceYears;
    private String certifications;
    private String hireDate;
    private BigDecimal hourlyRate;

    public Trainer() {
    }

    public Trainer(int id, String fullName, String phone, String email, String specialization,
                   int experienceYears, String certifications, String hireDate, BigDecimal hourlyRate) {
        this.id = id;
        this.fullName = fullName;
        this.phone = phone;
        this.email = email;
        this.specialization = specialization;
        this.experienceYears = experienceYears;
        this.certifications = certifications;
        this.hireDate = hireDate;
        this.hourlyRate = hourlyRate;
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
            throw new IllegalStateException("Trainer id is already " + this.id
                    + " and cannot be changed to " + id);
        }
        this.id = id;
    }

    public String getFullName() {
        return fullName;
    }

    public void setFullName(String fullName) {
        this.fullName = fullName;
    }

    public String getPhone() {
        return phone;
    }

    public void setPhone(String phone) {
        this.phone = phone;
    }

    public String getEmail() {
        return email;
    }

    public void setEmail(String email) {
        this.email = email;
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
        this.hireDate = hireDate;
    }

    public BigDecimal getHourlyRate() {
        return hourlyRate;
    }

    public void setHourlyRate(BigDecimal hourlyRate) {
        this.hourlyRate = hourlyRate;
    }

    /**
     * Identity equality: two entities are the same row only once both are saved. An unsaved
     * entity has no key yet, so it equals itself alone - comparing unsaved rows by their
     * shared id 0 made every new Trainer equal to every other one, and a Set or Map silently
     * collapsed them into a single entry.
     */
    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (o == null || getClass() != o.getClass()) return false;
        Trainer trainer = (Trainer) o;
        return id != 0 && id == trainer.id;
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
        return "Trainer{" +
                "id=" + id +
                ", fullName='" + fullName + '\'' +
                ", specialization='" + specialization + '\'' +
                ", experienceYears=" + experienceYears +
                ", hourlyRate=" + hourlyRate +
                '}';
    }
}
