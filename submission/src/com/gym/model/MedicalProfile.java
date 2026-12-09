package com.gym.model;

import com.gym.exception.InvalidFieldException;
import com.gym.util.FieldRules;
import com.gym.util.PhoneUtil;

import java.io.Serializable;
import java.util.Objects;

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

    public void setUpdatedDate(String updatedDate) {
        FieldRules.requireOptionalIsoDate(updatedDate, "MedicalProfile.updatedDate");
        this.updatedDate = updatedDate == null ? null : updatedDate.trim();
    }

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
