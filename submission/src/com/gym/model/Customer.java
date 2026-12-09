package com.gym.model;

import com.gym.exception.InvalidFieldException;
import com.gym.util.FieldRules;
import com.gym.util.PhoneUtil;

import java.io.IOException;
import java.io.ObjectInputStream;
import java.time.LocalDate;

public class Customer extends Person {

    private static final long serialVersionUID = 1L;

    private String address;
    private String dateOfBirth;
    private String gender;
    private String emergencyName;
    private String emergencyPhone;
    private CustomerStatus status = CustomerStatus.ACTIVE;
    private String joinDate;
    private Integer trainerId;

    public Customer() {
    }

    public Customer(int id, String fullName, String phone, String email, String address,
                    String dateOfBirth, String gender, String emergencyName, String emergencyPhone,
                    CustomerStatus status, String joinDate, Integer trainerId) {
        super(id, fullName, phone, email);
        setAddress(address);
        setDateOfBirth(dateOfBirth);
        setGender(gender);
        setEmergencyName(emergencyName);
        setEmergencyPhone(emergencyPhone);
        setStatus(status == null ? CustomerStatus.ACTIVE : status);
        setJoinDate(joinDate);
        setTrainerId(trainerId);
    }

    public String getAddress() {
        return address;
    }

    public void setAddress(String address) {
        this.address = address;
    }

    public String getDateOfBirth() {
        return dateOfBirth;
    }

    public void setDateOfBirth(String dateOfBirth) {
        FieldRules.requireOptionalIsoDate(dateOfBirth, "Customer.dateOfBirth");
        if (dateOfBirth != null && !dateOfBirth.trim().isEmpty()
                && LocalDate.parse(dateOfBirth.trim()).isAfter(LocalDate.now())) {
            throw new InvalidFieldException("Customer.dateOfBirth cannot be in the future (got: "
                    + dateOfBirth.trim() + ")");
        }
        this.dateOfBirth = dateOfBirth == null ? null : dateOfBirth.trim();
    }

    public String getGender() {
        return gender;
    }

    public void setGender(String gender) {
        this.gender = gender;
    }

    public String getEmergencyName() {
        return emergencyName;
    }

    public void setEmergencyName(String emergencyName) {
        this.emergencyName = emergencyName;
    }

    public String getEmergencyPhone() {
        return emergencyPhone;
    }

    public void setEmergencyPhone(String emergencyPhone) {
        if (!PhoneUtil.isValid(emergencyPhone)) {
            if (emergencyPhone == null || emergencyPhone.trim().isEmpty()) {
                throw new InvalidFieldException("Customer.emergencyPhone is required");
            }
            throw new InvalidFieldException("Customer.emergencyPhone must be a valid Egyptian mobile "
                    + "number: 11 digits starting with 010, 011, 012 or 015 (got: "
                    + emergencyPhone.trim() + ")");
        }
        this.emergencyPhone = emergencyPhone.trim();
    }

    public CustomerStatus getStatus() {
        return status;
    }

    public void setStatus(CustomerStatus status) {
        if (status == null) {
            throw new InvalidFieldException("Customer.status cannot be null; a new member starts as "
                    + CustomerStatus.ACTIVE);
        }
        this.status = status;
    }

    public String getJoinDate() {
        return joinDate;
    }

    public void setJoinDate(String joinDate) {
        FieldRules.requireOptionalIsoDate(joinDate, "Customer.joinDate");
        this.joinDate = joinDate == null ? null : joinDate.trim();
    }

    public Integer getTrainerId() {
        return trainerId;
    }

    public void setTrainerId(Integer trainerId) {
        if (trainerId != null && trainerId.intValue() <= 0) {
            throw new InvalidFieldException("Customer.trainerId must be a positive id when it is set "
                    + "(got: " + trainerId + ")");
        }
        this.trainerId = trainerId;
    }

    private void readObject(ObjectInputStream in) throws IOException, ClassNotFoundException {
        in.defaultReadObject();
        if (status == null) {
            status = CustomerStatus.ACTIVE;
        }
    }

    @Override
    public String getDisplayName() {
        return getFullName();
    }

    @Override
    public String toString() {
        return "Customer{" +
                "id=" + getId() +
                ", fullName='" + getFullName() + '\'' +
                ", phone='" + getPhone() + '\'' +
                ", email='" + getEmail() + '\'' +
                ", status=" + status +
                ", joinDate='" + joinDate + '\'' +
                ", trainerId=" + trainerId +
                '}';
    }
}
