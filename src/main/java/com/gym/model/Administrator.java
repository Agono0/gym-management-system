package com.gym.model;

import com.gym.exception.InvalidFieldException;
import com.gym.util.FieldRules;

public class Administrator extends Person {

    private static final long serialVersionUID = 1L;

    private String username;
    private String passwordHash;
    private StaffRole role;
    private boolean active;
    private String createdDate;

    public Administrator() {
    }

    public Administrator(int id, String fullName, String username, String passwordHash,
                         StaffRole role, String phone, String email, boolean active, String createdDate) {
        super(id, fullName, phone, email);
        setUsername(username);
        setPasswordHash(passwordHash);
        setRole(role);
        setActive(active);
        setCreatedDate(createdDate);
    }

    public String getUsername() {
        return username;
    }

    public void setUsername(String username) {
        FieldRules.requireNotBlank(username, "Administrator.username");
        String trimmed = username.trim();
        if (trimmed.length() < 3) {
            throw new InvalidFieldException("Administrator.username must be at least 3 characters "
                    + "(got: " + trimmed + ")");
        }
        if (trimmed.contains(" ")) {
            throw new InvalidFieldException("Administrator.username cannot contain spaces (got: "
                    + trimmed + ")");
        }
        this.username = trimmed;
    }

    public String getPasswordHash() {
        return passwordHash;
    }

    public void setPasswordHash(String passwordHash) {
        FieldRules.requireNotBlank(passwordHash, "Administrator.passwordHash");
        this.passwordHash = passwordHash.trim();
    }

    public StaffRole getRole() {
        return role;
    }

    public void setRole(StaffRole role) {
        if (role == null) {
            throw new InvalidFieldException("Administrator.role is required");
        }
        this.role = role;
    }

    public boolean isActive() {
        return active;
    }

    public void setActive(boolean active) {
        this.active = active;
    }

    public String getCreatedDate() {
        return createdDate;
    }

    public void setCreatedDate(String createdDate) {
        FieldRules.requireOptionalIsoDate(createdDate, "Administrator.createdDate");
        this.createdDate = createdDate == null ? null : createdDate.trim();
    }

    @Override
    public String getDisplayName() {
        return getFullName();
    }

    @Override
    public String toString() {
        return "Administrator{" +
                "id=" + getId() +
                ", fullName='" + getFullName() + '\'' +
                ", username='" + username + '\'' +
                ", role=" + role +
                ", active=" + active +
                ", createdDate='" + createdDate + '\'' +
                '}';
    }
}
