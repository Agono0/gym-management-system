package com.gym.model;

import com.gym.exception.InvalidFieldException;
import com.gym.util.FieldRules;

/**
 * Represents a staff member or administrator account.
 *
 * <p>The four fields every person carries ({@code id}, {@code fullName}, {@code phone},
 * {@code email}) live in {@link Person}. The login-specific fields stay here unchanged. Whether a
 * username is already taken, and whether a password matches, are questions about other rows and
 * about hashing, so they stay in {@code AdministratorDao} and {@code Passwords}; the setters check
 * only the shape of the value.
 */
public class Administrator extends Person {

    private static final long serialVersionUID = 1L;

    private String username;
    private String passwordHash;
    private StaffRole role;
    private boolean active;
    private String createdDate;

    public Administrator() {
    }

    /**
     * Builds a staff account from every field, through the setters.
     *
     * @throws InvalidFieldException when a required value is missing or a format is wrong
     */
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

    /**
     * Sets the sign-in name: at least three characters, no spaces. Uniqueness is checked by the DAO,
     * which is the only place that can see the other rows.
     *
     * @throws InvalidFieldException when the name is missing, shorter than three characters, or
     *     contains a space
     */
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

    /**
     * Sets the stored password hash. The value is already hashed by {@code Passwords}; the setter
     * only refuses an empty hash, so an account can never be saved without a credential.
     *
     * @throws InvalidFieldException when the value is missing or blank
     */
    public void setPasswordHash(String passwordHash) {
        FieldRules.requireNotBlank(passwordHash, "Administrator.passwordHash");
        this.passwordHash = passwordHash.trim();
    }

    public StaffRole getRole() {
        return role;
    }

    /**
     * Sets the staff role.
     *
     * @throws InvalidFieldException when the value is null
     */
    public void setRole(StaffRole role) {
        if (role == null) {
            throw new InvalidFieldException("Administrator.role is required");
        }
        this.role = role;
    }

    public boolean isActive() {
        return active;
    }

    /**
     * Sets whether the account may sign in. Rule 16's gate reads this flag, so the setter accepts
     * either value; refusing a sign-in is the login path's job, not the flag's.
     */
    public void setActive(boolean active) {
        this.active = active;
    }

    public String getCreatedDate() {
        return createdDate;
    }

    /**
     * Sets the date the account was created, which is optional.
     *
     * @throws InvalidFieldException when a non-blank value is not a yyyy-MM-dd date
     */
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
