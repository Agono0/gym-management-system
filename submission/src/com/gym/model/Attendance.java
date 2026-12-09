package com.gym.model;

import com.gym.exception.InvalidFieldException;
import com.gym.util.FieldRules;

import java.io.Serializable;
import java.time.LocalTime;
import java.util.Objects;

public class Attendance implements Serializable {

    private static final long serialVersionUID = 1L;

    private int id;
    private int customerId;
    private String date;
    private String checkIn;
    private String checkOut;

    public Attendance() {
    }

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

    public void setCustomerId(int customerId) {
        FieldRules.requirePositive(customerId, "Attendance.customerId");
        this.customerId = customerId;
    }

    public String getDate() {
        return date;
    }

    public void setDate(String date) {
        FieldRules.requireIsoDate(date, "Attendance.date");
        this.date = date.trim();
    }

    public String getCheckIn() {
        return checkIn;
    }

    public void setCheckIn(String checkIn) {
        FieldRules.requireIsoTime(checkIn, "Attendance.checkIn");
        this.checkIn = checkIn.trim();
    }

    public String getCheckOut() {
        return checkOut;
    }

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
