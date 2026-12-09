package com.gym.model;

import com.gym.exception.InvalidFieldException;
import com.gym.util.FieldRules;
import com.gym.util.PhoneUtil;

import java.io.Serializable;
import java.util.Objects;

public abstract class Person implements Serializable {

    private static final long serialVersionUID = 1L;

    private int id;
    private String fullName;
    private String phone;
    private String email;

    protected Person() {
    }

    protected Person(int id, String fullName, String phone, String email) {
        setId(id);
        setFullName(fullName);
        setPhone(phone);
        setEmail(email);
    }

    public int getId() {
        return id;
    }

    public void setId(int id) {
        if (this.id == id) {
            return;
        }
        if (this.id != 0) {
            throw new IllegalStateException(getClass().getSimpleName() + " id is already " + this.id
                    + " and cannot be changed to " + id);
        }
        this.id = id;
    }

    public String getFullName() {
        return fullName;
    }

    public void setFullName(String fullName) {
        FieldRules.requireNotBlank(fullName, getClass().getSimpleName() + ".fullName");
        this.fullName = fullName.trim();
    }

    public String getPhone() {
        return phone;
    }

    public void setPhone(String phone) {
        if (!PhoneUtil.isValid(phone)) {
            if (phone == null || phone.trim().isEmpty()) {
                throw new InvalidFieldException(
                        getClass().getSimpleName() + ".phone is required");
            }
            throw new InvalidFieldException(getClass().getSimpleName()
                    + ".phone must be a valid Egyptian mobile number: 11 digits starting with 010, "
                    + "011, 012 or 015 (got: " + phone.trim() + ")");
        }
        this.phone = phone.trim();
    }

    public String getEmail() {
        return email;
    }

    public void setEmail(String email) {
        if (email == null || email.trim().isEmpty()) {
            this.email = email == null ? null : "";
            return;
        }
        FieldRules.requireEmail(email, getClass().getSimpleName() + ".email");
        this.email = email.trim();
    }

    public abstract String getDisplayName();

    @Override
    public final boolean equals(Object o) {
        if (this == o) {
            return true;
        }
        if (o == null || getClass() != o.getClass()) {
            return false;
        }
        Person person = (Person) o;
        return id != 0 && id == person.id;
    }

    @Override
    public final int hashCode() {
        return id == 0 ? System.identityHashCode(this) : Objects.hash(id);
    }
}
