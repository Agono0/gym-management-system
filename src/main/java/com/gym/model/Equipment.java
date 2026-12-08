package com.gym.model;

import java.io.Serializable;
import java.util.Objects;

/**
 * Represents a piece of gym equipment.
 */
public class Equipment implements Serializable {

    private static final long serialVersionUID = 1L;

    private int id;
    private String name;
    private String category;
    private String purchaseDate;
    /**
     * Never null: a new equipment starts as NEW, the default the DAO used to invent
     * at insert time. Owning it here means the object in memory and the row in the
     * database can no longer disagree about the state of an unsaved record.
     */
    private EquipmentCondition condition = EquipmentCondition.NEW;
    /**
     * Never null: a new equipment starts as AVAILABLE, the default the DAO used to invent
     * at insert time. Owning it here means the object in memory and the row in the
     * database can no longer disagree about the state of an unsaved record.
     */
    private EquipmentStatus status = EquipmentStatus.AVAILABLE;
    private String lastMaintenance;

    public Equipment() {
    }

    public Equipment(int id, String name, String category, String purchaseDate,
                     EquipmentCondition condition, EquipmentStatus status, String lastMaintenance) {
        this.id = id;
        this.name = name;
        this.category = category;
        this.purchaseDate = purchaseDate;
        this.condition = condition == null ? EquipmentCondition.NEW : condition;
        this.status = status == null ? EquipmentStatus.AVAILABLE : status;
        this.lastMaintenance = lastMaintenance;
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
            throw new IllegalStateException("Equipment id is already " + this.id
                    + " and cannot be changed to " + id);
        }
        this.id = id;
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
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
        this.purchaseDate = purchaseDate;
    }

    public EquipmentCondition getCondition() {
        return condition;
    }

    public void setCondition(EquipmentCondition condition) {
        if (condition == null) {
            throw new IllegalArgumentException("Equipment.condition cannot be null; a new "
                    + "equipment starts as EquipmentCondition.NEW");
        }
        this.condition = condition;
    }

    public EquipmentStatus getStatus() {
        return status;
    }

    public void setStatus(EquipmentStatus status) {
        if (status == null) {
            throw new IllegalArgumentException("Equipment.status cannot be null; a new "
                    + "equipment starts as EquipmentStatus.AVAILABLE");
        }
        this.status = status;
    }

    public String getLastMaintenance() {
        return lastMaintenance;
    }

    public void setLastMaintenance(String lastMaintenance) {
        this.lastMaintenance = lastMaintenance;
    }

    /**
     * Identity equality: two entities are the same row only once both are saved. An unsaved
     * entity has no key yet, so it equals itself alone - comparing unsaved rows by their
     * shared id 0 made every new Equipment equal to every other one, and a Set or Map silently
     * collapsed them into a single entry.
     */
    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (o == null || getClass() != o.getClass()) return false;
        Equipment equipment = (Equipment) o;
        return id != 0 && id == equipment.id;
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
