package com.gym.model;

import com.gym.exception.InvalidFieldException;
import com.gym.util.FieldRules;
import com.gym.util.PhoneUtil;

import java.io.Serializable;
import java.util.Objects;

/**
 * Represents a customer's medical and health profile.
 *
 * <p>Rule 3 allows at most one profile per member and rule 15 limits who may read it. Both need other
 * rows, so they stay in {@code MedicalProfileDao}; the setters cover the shape of the values the
 * profile holds, including the doctor's number, which is optional but has to be a real mobile number
 * when it is there.
 */
public class MedicalProfile implements Serializable {

    private static final long serialVersionUID = 1L;

    private int id;
    private int customerId;
    private String bloodType;
    private String conditions;
    private String allergies;
    private String medications;
    private String injuries;
    private String doctorName;
    private String doctorPhone;
    private String notes;
    private String updatedDate;

    public MedicalProfile() {
    }

    /**
     * Builds a medical profile from every field, through the setters.
     *
     * @throws InvalidFieldException when a required value is missing or a format is wrong
     */
    public MedicalProfile(int id, int customerId, String bloodType, String conditions,
                          String allergies, String medications, String injuries,
                          String doctorName, String doctorPhone, String notes, String updatedDate) {
        setId(id);
        setCustomerId(customerId);
        setBloodType(bloodType);
        setConditions(conditions);
        setAllergies(allergies);
        setMedications(medications);
        setInjuries(injuries);
        setDoctorName(doctorName);
        setDoctorPhone(doctorPhone);
        setNotes(notes);
        setUpdatedDate(updatedDate);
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
            throw new IllegalStateException("MedicalProfile id is already " + this.id
                    + " and cannot be changed to " + id);
        }
        this.id = id;
    }

    public int getCustomerId() {
        return customerId;
    }

    /**
     * Sets the member the profile describes.
     *
     * @throws InvalidFieldException when the id is not positive
     */
    public void setCustomerId(int customerId) {
        FieldRules.requirePositive(customerId, "MedicalProfile.customerId");
        this.customerId = customerId;
    }

    public String getBloodType() {
        return bloodType;
    }

    public void setBloodType(String bloodType) {
        this.bloodType = bloodType;
    }

    public String getConditions() {
        return conditions;
    }

    public void setConditions(String conditions) {
        this.conditions = conditions;
    }

    public String getAllergies() {
        return allergies;
    }

    public void setAllergies(String allergies) {
        this.allergies = allergies;
    }

    public String getMedications() {
        return medications;
    }

    public void setMedications(String medications) {
        this.medications = medications;
    }

    public String getInjuries() {
        return injuries;
    }

    public void setInjuries(String injuries) {
        this.injuries = injuries;
    }

    public String getDoctorName() {
        return doctorName;
    }

    public void setDoctorName(String doctorName) {
        this.doctorName = doctorName;
    }

    public String getDoctorPhone() {
        return doctorPhone;
    }

    /**
     * Sets the doctor's number. The doctor is optional: a member with a condition and no doctor is a
     * real record, so the number is checked only when it is there, which is what the DAO does too.
     *
     * @throws InvalidFieldException when a non-blank value is not an Egyptian mobile number
     */
    public void setDoctorPhone(String doctorPhone) {
        if (doctorPhone == null || doctorPhone.trim().isEmpty()) {
            this.doctorPhone = doctorPhone;
            return;
        }
        if (!PhoneUtil.isValid(doctorPhone)) {
            throw new InvalidFieldException("MedicalProfile.doctorPhone must be a valid Egyptian "
                    + "mobile number: 11 digits starting with 010, 011, 012 or 015 (got: "
                    + doctorPhone.trim() + ")");
        }
        this.doctorPhone = doctorPhone.trim();
    }

    public String getNotes() {
        return notes;
    }

    public void setNotes(String notes) {
        this.notes = notes;
    }

    public String getUpdatedDate() {
        return updatedDate;
    }

    /**
     * Sets the day the profile was last updated, which is optional.
     *
     * @throws InvalidFieldException when a non-blank value is not a yyyy-MM-dd date
     */
    public void setUpdatedDate(String updatedDate) {
        FieldRules.requireOptionalIsoDate(updatedDate, "MedicalProfile.updatedDate");
        this.updatedDate = updatedDate == null ? null : updatedDate.trim();
    }

    /**
     * Identity equality: two entities are the same row only once both are saved, so an unsaved
     * profile never equals every other unsaved one.
     */
    @Override
    public boolean equals(Object o) {
        if (this == o) {
            return true;
        }
        if (o == null || getClass() != o.getClass()) {
            return false;
        }
        MedicalProfile that = (MedicalProfile) o;
        return id != 0 && id == that.id;
    }

    @Override
    public int hashCode() {
        return id == 0 ? System.identityHashCode(this) : Objects.hash(id);
    }

    @Override
    public String toString() {
        return "MedicalProfile{" +
                "id=" + id +
                ", customerId=" + customerId +
                ", bloodType='" + bloodType + '\'' +
                ", doctorName='" + doctorName + '\'' +
                ", updatedDate='" + updatedDate + '\'' +
                '}';
    }
}
