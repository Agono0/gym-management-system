package com.gym.model;

import java.io.Serializable;
import java.util.Objects;

/**
 * Represents a staff member or administrator account.
 */
public class Administrator implements Serializable {

    private static final long serialVersionUID = 1L;

    private int id;
    private String fullName;
    private String username;
    private String passwordHash;
    private StaffRole role;
    private String phone;
    private String email;
    private boolean active;
    private String createdDate;

    public Administrator() {
    }

    public Administrator(int id, String fullName, String username, String passwordHash,
                         StaffRole role, String phone, String email, boolean active, String createdDate) {
        this.id = id;
        this.fullName = fullName;
        this.username = username;
        this.passwordHash = passwordHash;
        this.role = role;
        this.phone = phone;
        this.email = email;
        this.active = active;
        this.createdDate = createdDate;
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
            throw new IllegalStateException("Administrator id is already " + this.id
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

    public String getUsername() {
        return username;
    }

    public void setUsername(String username) {
        this.username = username;
    }

    public String getPasswordHash() {
        return passwordHash;
    }

    public void setPasswordHash(String passwordHash) {
        this.passwordHash = passwordHash;
    }

    public StaffRole getRole() {
        return role;
    }

    public void setRole(StaffRole role) {
        this.role = role;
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
        this.createdDate = createdDate;
    }

    /**
     * Identity equality: two entities are the same row only once both are saved. An unsaved
     * entity has no key yet, so it equals itself alone - comparing unsaved rows by their
     * shared id 0 made every new Administrator equal to every other one, and a Set or Map silently
     * collapsed them into a single entry.
     */
    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (o == null || getClass() != o.getClass()) return false;
        Administrator that = (Administrator) o;
        return id != 0 && id == that.id;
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
        return "Administrator{" +
                "id=" + id +
                ", fullName='" + fullName + '\'' +
                ", username='" + username + '\'' +
                ", role=" + role +
                ", active=" + active +
                ", createdDate='" + createdDate + '\'' +
                '}';
    }
}
