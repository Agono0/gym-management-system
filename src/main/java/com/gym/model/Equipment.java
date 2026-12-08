package com.gym.model;

import com.gym.exception.InvalidFieldException;
import com.gym.util.FieldRules;

import java.io.IOException;
import java.io.ObjectInputStream;
import java.io.Serializable;
import java.time.LocalDate;
import java.util.Objects;

/**
 * Represents a piece of gym equipment.
 *
 * <p>Equipment is a standalone aggregate: it takes no foreign key and no other entity joins to it
 * (see the scope notes in {@code docs/UML.md}). The setters check the values it owns: a name, ISO
 * dates in a sensible order, and a condition and status that are never null.
 */
public class Equipment implements Serializable {

    private static final long serialVersionUID = 1L;

    private int id;
    private String name;
    private String category;
    private String purchaseDate;
    /**
     * Never null: a new item starts as NEW, the default the DAO used to invent at insert time.
     */
    private EquipmentCondition condition = EquipmentCondition.NEW;
    /**
     * Never null: a new item starts as AVAILABLE, the default the DAO used to invent at insert time.
     */
    private EquipmentStatus status = EquipmentStatus.AVAILABLE;
    private String lastMaintenance;

    public Equipment() {
    }

    /**
     * Builds an equipment item from every field, through the setters.
     *
     * @throws InvalidFieldException when a required value is missing or a format is wrong
     */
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
            throw new IllegalStateException("Equipment id is already " + this.id
                    + " and cannot be changed to " + id);
        }
        this.id = id;
    }

    public String getName() {
        return name;
    }

    /**
     * Sets the item's name.
     *
     * @throws InvalidFieldException when the value is missing or blank
     */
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

    /**
     * Sets the purchase date, which is optional.
     *
     * @throws InvalidFieldException when a non-blank value is not a yyyy-MM-dd date or lies in the
     *     future
     */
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

    /**
     * Sets the condition of the item.
     *
     * @throws InvalidFieldException when the value is null
     */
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

    /**
     * Sets the inventory status of the item.
     *
     * @throws InvalidFieldException when the value is null
     */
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

    /**
     * Sets the day of the last maintenance, which is optional and cannot precede the purchase date
     * once both are known.
     *
     * @throws InvalidFieldException when a non-blank value is not a yyyy-MM-dd date or is earlier
     *     than the purchase date
     */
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

    /**
     * Restores the state defaults when an older snapshot deserializes with a null condition or
     * status, so a restored item cannot reach a DAO without a state.
     */
    private void readObject(ObjectInputStream in) throws IOException, ClassNotFoundException {
        in.defaultReadObject();
        if (condition == null) {
            condition = EquipmentCondition.NEW;
        }
        if (status == null) {
            status = EquipmentStatus.AVAILABLE;
        }
    }

    /**
     * Identity equality: two entities are the same row only once both are saved, so an unsaved item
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
