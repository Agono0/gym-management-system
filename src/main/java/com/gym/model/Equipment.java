package com.gym.model;

import com.gym.exception.InvalidFieldException;
import com.gym.util.FieldRules;

import java.io.IOException;
import java.io.ObjectInputStream;
import java.io.Serializable;
import java.time.LocalDate;
import java.util.Objects;

public class Equipment implements Serializable {

    private static final long serialVersionUID = 1L;

    private int id;
    private String name;
    private String category;
    private String purchaseDate;
    private EquipmentCondition condition = EquipmentCondition.NEW;
    private EquipmentStatus status = EquipmentStatus.AVAILABLE;
    private String lastMaintenance;

    public Equipment() {
    }

    public Equipment(int id, String name, String category, String purchaseDate,
                     EquipmentCondition condition, EquipmentStatus status, String lastMaintenance) {
        setId(id);
        setName(name);
        setCategory(category);
        setPurchaseDate(purchaseDate);
        setCondition(condition == null ? EquipmentCondition.NEW : condition);
        setStatus(status == null ? EquipmentStatus.AVAILABLE : status);
        setLastMaintenance(lastMaintenance);
    }

    public int getId() {
        return id;
    }

    public void setId(int id) {
        if (this.id == id) {
            return;
        }
        if (this.id != 0) {
            throw new IllegalStateException("Equipment id is already " + this.id
                    + " and cannot be changed to " + id);
        }
        this.id = id;
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        FieldRules.requireNotBlank(name, "Equipment.name");
        this.name = name.trim();
    }

    public String getCategory() {
        return category;
    }

    public void setCategory(String category) {
        this.category = category;
    }

    public String getPurchaseDate() {
        return purchaseDate;
    }

    public void setPurchaseDate(String purchaseDate) {
        FieldRules.requireOptionalIsoDate(purchaseDate, "Equipment.purchaseDate");
        if (purchaseDate != null && !purchaseDate.trim().isEmpty()
                && LocalDate.parse(purchaseDate.trim()).isAfter(LocalDate.now())) {
            throw new InvalidFieldException("Equipment.purchaseDate cannot be in the future (got: "
                    + purchaseDate.trim() + ")");
        }
        this.purchaseDate = purchaseDate == null ? null : purchaseDate.trim();
    }

    public EquipmentCondition getCondition() {
        return condition;
    }

    public void setCondition(EquipmentCondition condition) {
        if (condition == null) {
            throw new InvalidFieldException("Equipment.condition cannot be null; a new item starts as "
                    + EquipmentCondition.NEW);
        }
        this.condition = condition;
    }

    public EquipmentStatus getStatus() {
        return status;
    }

    public void setStatus(EquipmentStatus status) {
        if (status == null) {
            throw new InvalidFieldException("Equipment.status cannot be null; a new item starts as "
                    + EquipmentStatus.AVAILABLE);
        }
        this.status = status;
    }

    public String getLastMaintenance() {
        return lastMaintenance;
    }

    public void setLastMaintenance(String lastMaintenance) {
        if (lastMaintenance == null || lastMaintenance.trim().isEmpty()) {
            this.lastMaintenance = lastMaintenance;
            return;
        }
        FieldRules.requireIsoDate(lastMaintenance, "Equipment.lastMaintenance");
        if (purchaseDate != null && !purchaseDate.isEmpty()
                && LocalDate.parse(lastMaintenance.trim()).isBefore(LocalDate.parse(purchaseDate))) {
            throw new InvalidFieldException("Equipment.lastMaintenance (" + lastMaintenance.trim()
                    + ") cannot be earlier than Equipment.purchaseDate (" + purchaseDate + ")");
        }
        this.lastMaintenance = lastMaintenance.trim();
    }

    private void readObject(ObjectInputStream in) throws IOException, ClassNotFoundException {
        in.defaultReadObject();
        if (condition == null) {
            condition = EquipmentCondition.NEW;
        }
        if (status == null) {
            status = EquipmentStatus.AVAILABLE;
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
        Equipment equipment = (Equipment) o;
        return id != 0 && id == equipment.id;
    }

    @Override
    public int hashCode() {
        return id == 0 ? System.identityHashCode(this) : Objects.hash(id);
    }

    @Override
    public String toString() {
        return "Equipment{" +
                "id=" + id +
                ", name='" + name + '\'' +
                ", category='" + category + '\'' +
                ", condition=" + condition +
                ", status=" + status +
                ", lastMaintenance='" + lastMaintenance + '\'' +
                '}';
    }
}
