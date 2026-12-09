package com.gym.model;

import com.gym.exception.InvalidFieldException;
import com.gym.util.FieldRules;

import java.io.IOException;
import java.io.ObjectInputStream;
import java.io.Serializable;
import java.time.LocalTime;
import java.util.Objects;

public class TrainerAvailability implements Serializable {

    private static final long serialVersionUID = 1L;

    private int id;
    private int trainerId;
    private String date;
    private String startTime;
    private String endTime;
    private int maxCustomers;
    private AvailabilityStatus status = AvailabilityStatus.OPEN;

    public TrainerAvailability() {
    }

    public TrainerAvailability(int id, int trainerId, String date, String startTime,
                               String endTime, int maxCustomers, AvailabilityStatus status) {
        setId(id);
        setTrainerId(trainerId);
        setDate(date);
        setStartTime(startTime);
        setEndTime(endTime);
        setMaxCustomers(maxCustomers);
        setStatus(status == null ? AvailabilityStatus.OPEN : status);
    }

    public int getId() {
        return id;
    }

    public void setId(int id) {
        if (this.id == id) {
            return;
        }
        if (this.id != 0) {
            throw new IllegalStateException("TrainerAvailability id is already " + this.id
                    + " and cannot be changed to " + id);
        }
        this.id = id;
    }

    public int getTrainerId() {
        return trainerId;
    }

    public void setTrainerId(int trainerId) {
        FieldRules.requirePositive(trainerId, "TrainerAvailability.trainerId");
        this.trainerId = trainerId;
    }

    public String getDate() {
        return date;
    }

    public void setDate(String date) {
        FieldRules.requireIsoDate(date, "TrainerAvailability.date");
        this.date = date.trim();
    }

    public String getStartTime() {
        return startTime;
    }

    public void setStartTime(String startTime) {
        FieldRules.requireIsoTime(startTime, "TrainerAvailability.startTime");
        this.startTime = startTime.trim();
    }

    public String getEndTime() {
        return endTime;
    }

    public void setEndTime(String endTime) {
        FieldRules.requireIsoTime(endTime, "TrainerAvailability.endTime");
        if (startTime != null && !startTime.isEmpty()
                && !LocalTime.parse(startTime).isBefore(LocalTime.parse(endTime.trim()))) {
            throw new InvalidFieldException("Rule 8: TrainerAvailability.startTime (" + startTime
                    + ") must precede endTime (" + endTime.trim() + ")");
        }
        this.endTime = endTime.trim();
    }

    public int getMaxCustomers() {
        return maxCustomers;
    }

    public void setMaxCustomers(int maxCustomers) {
        FieldRules.requirePositive(maxCustomers, "TrainerAvailability.maxCustomers");
        this.maxCustomers = maxCustomers;
    }

    public AvailabilityStatus getStatus() {
        return status;
    }

    public void setStatus(AvailabilityStatus status) {
        if (status == null) {
            throw new InvalidFieldException("TrainerAvailability.status cannot be null; a new slot "
                    + "starts as " + AvailabilityStatus.OPEN);
        }
        if (status.isDerived()) {
            throw new InvalidFieldException("Rule 13: " + status + " is derived from occupancy and "
                    + "cannot be set by hand; use " + AvailabilityStatus.OPEN + " or "
                    + AvailabilityStatus.CLOSED);
        }
        this.status = status;
    }

    public boolean isFull(int confirmedSessions) {
        return confirmedSessions >= maxCustomers;
    }

    private void readObject(ObjectInputStream in) throws IOException, ClassNotFoundException {
        in.defaultReadObject();
        if (status == null) {
            status = AvailabilityStatus.OPEN;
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
        TrainerAvailability that = (TrainerAvailability) o;
        return id != 0 && id == that.id;
    }

    @Override
    public int hashCode() {
        return id == 0 ? System.identityHashCode(this) : Objects.hash(id);
    }

    @Override
    public String toString() {
        return "TrainerAvailability{" +
                "id=" + id +
                ", trainerId=" + trainerId +
                ", date='" + date + '\'' +
                ", startTime='" + startTime + '\'' +
                ", endTime='" + endTime + '\'' +
                ", maxCustomers=" + maxCustomers +
                ", status=" + status +
                '}';
    }
}
