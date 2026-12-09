package com.gym.model;

import com.gym.exception.InvalidFieldException;
import com.gym.util.FieldRules;

import java.io.Serializable;
import java.time.LocalTime;
import java.util.Objects;

/**
 * Represents a customer's check-in and check-out record.
 *
 * <p>Rule 5 keeps one row per member per day and asks the DAO to reuse it; the setters here cover
 * what the row knows on its own: an ISO date, {@code HH:mm} times, and a check-out that cannot
 * precede the check-in.
 */
public class Attendance implements Serializable {

    private static final long serialVersionUID = 1L;

    private int id;
    private int customerId;
    private String date;
    private String checkIn;
    private String checkOut;

    public Attendance() {
    }

    /**
     * Builds an attendance row from every field, through the setters.
     *
     * @throws InvalidFieldException when a required value is missing or a format is wrong
     */
    public Attendance(int id, int customerId, String date, String checkIn, String checkOut) {
        setId(id);
        setCustomerId(customerId);
        setDate(date);
        setCheckIn(checkIn);
        setCheckOut(checkOut);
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
            throw new IllegalStateException("Attendance id is already " + this.id
                    + " and cannot be changed to " + id);
        }
        this.id = id;
    }

    public int getCustomerId() {
        return customerId;
    }

    /**
     * Sets the member who checked in.
     *
     * @throws InvalidFieldException when the id is not positive
     */
    public void setCustomerId(int customerId) {
        FieldRules.requirePositive(customerId, "Attendance.customerId");
        this.customerId = customerId;
    }

    public String getDate() {
        return date;
    }

    /**
     * Sets the day of the visit.
     *
     * @throws InvalidFieldException when the value is missing or not a yyyy-MM-dd date
     */
    public void setDate(String date) {
        FieldRules.requireIsoDate(date, "Attendance.date");
        this.date = date.trim();
    }

    public String getCheckIn() {
        return checkIn;
    }

    /**
     * Sets the arrival time.
     *
     * @throws InvalidFieldException when the value is missing or not an HH:mm time
     */
    public void setCheckIn(String checkIn) {
        FieldRules.requireIsoTime(checkIn, "Attendance.checkIn");
        this.checkIn = checkIn.trim();
    }

    public String getCheckOut() {
        return checkOut;
    }

    /**
     * Sets the departure time, which is optional while the member is still inside and cannot precede
     * the check-in once both are known.
     *
     * @throws InvalidFieldException when a non-blank value is not an HH:mm time or is earlier than
     *     the check-in
     */
    public void setCheckOut(String checkOut) {
        if (checkOut == null || checkOut.trim().isEmpty()) {
            this.checkOut = checkOut;
            return;
        }
        FieldRules.requireIsoTime(checkOut, "Attendance.checkOut");
        if (checkIn != null && !checkIn.isEmpty()
                && LocalTime.parse(checkOut.trim()).isBefore(LocalTime.parse(checkIn))
                && !crossesMidnight()) {
            throw new InvalidFieldException("Attendance.checkOut (" + checkOut.trim()
                    + ") cannot precede Attendance.checkIn (" + checkIn + ")");
        }
        this.checkOut = checkOut.trim();
    }

    private boolean crossesMidnight() {
        if (date == null || date.isBlank()) {
            return false;
        }
        try {
            return java.time.LocalDate.parse(date).isBefore(java.time.LocalDate.now());
        } catch (java.time.format.DateTimeParseException notADate) {
            return false;
        }
    }

    /**
     * Identity equality: two entities are the same row only once both are saved, so an unsaved row
     * never equals every other unsaved one.
     */
    @Override
    public boolean equals(Object o) {
        if (this == o) {
            return true;
        }
        if (o == null || getClass() != o.getClass()) {
            return false;
        }
        Attendance that = (Attendance) o;
        return id != 0 && id == that.id;
    }

    @Override
    public int hashCode() {
        return id == 0 ? System.identityHashCode(this) : Objects.hash(id);
    }

    @Override
    public String toString() {
        return "Attendance{" +
                "id=" + id +
                ", customerId=" + customerId +
                ", date='" + date + '\'' +
                ", checkIn='" + checkIn + '\'' +
                ", checkOut='" + checkOut + '\'' +
                '}';
    }
}
