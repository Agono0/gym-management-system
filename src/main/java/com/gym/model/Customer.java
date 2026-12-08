package com.gym.model;

import com.gym.exception.InvalidFieldException;
import com.gym.util.FieldRules;
import com.gym.util.PhoneUtil;

import java.io.IOException;
import java.io.ObjectInputStream;
import java.time.LocalDate;

/**
 * Represents a gym member.
 *
 * <p>The four fields every person carries ({@code id}, {@code fullName}, {@code phone},
 * {@code email}) live in {@link Person}; everything that is specific to a member stays here, with
 * the same name, type and meaning it had before. The setters check what a member record can know
 * about itself, and the DAO keeps every check it makes today, including the ones that need other
 * rows (does this trainer exist).
 */
public class Customer extends Person {

    private static final long serialVersionUID = 1L;

    private String address;
    private String dateOfBirth;
    private String gender;
    private String emergencyName;
    private String emergencyPhone;
    /**
     * Never null: a new member starts as ACTIVE, the default the DAO used to invent at insert time.
     * Owning it here means the object in memory and the row in the database can no longer disagree
     * about the state of an unsaved record.
     */
    private CustomerStatus status = CustomerStatus.ACTIVE;
    private String joinDate;
    private Integer trainerId;

    public Customer() {
    }

    /**
     * Builds a member from every field, through the setters, so a value is checked whether it
     * arrives here or through a setter later.
     *
     * @throws InvalidFieldException when a required value is missing or a format is wrong
     */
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

    /**
     * Sets the date of birth, which is optional: a member without one is a real record.
     *
     * @throws InvalidFieldException when a non-blank value is not a yyyy-MM-dd date or lies in the
     *     future
     */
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

    /**
     * Sets the emergency contact number, which every member record carries: the DAO already
     * refuses a member without one.
     *
     * @throws InvalidFieldException when the number is missing or not an Egyptian mobile number
     */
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

    /**
     * Sets the membership state. It is never null: a new member is ACTIVE until a screen or a menu
     * says otherwise, which is the default the DAO used to invent silently.
     *
     * @throws InvalidFieldException when the value is null
     */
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

    /**
     * Sets the date the member joined, which is optional.
     *
     * @throws InvalidFieldException when a non-blank value is not a yyyy-MM-dd date
     */
    public void setJoinDate(String joinDate) {
        FieldRules.requireOptionalIsoDate(joinDate, "Customer.joinDate");
        this.joinDate = joinDate == null ? null : joinDate.trim();
    }

    public Integer getTrainerId() {
        return trainerId;
    }

    /**
     * Sets the assigned trainer, which is optional: a member may train without a coach. Whether the
     * trainer exists is a question about other rows, so it stays in {@code CustomerDao}.
     *
     * @throws InvalidFieldException when the value is present but not a positive id
     */
    public void setTrainerId(Integer trainerId) {
        if (trainerId != null && trainerId.intValue() <= 0) {
            throw new InvalidFieldException("Customer.trainerId must be a positive id when it is set "
                    + "(got: " + trainerId + ")");
        }
        this.trainerId = trainerId;
    }

    /**
     * Restores the state default when an older snapshot deserializes with a null status, so a
     * restored member cannot reach a DAO without a state. The default belongs to the entity, which
     * is why the restore path applies it here rather than in {@code CustomerDao}.
     */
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
