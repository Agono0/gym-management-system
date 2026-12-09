package com.gym.model;

import com.gym.exception.InvalidFieldException;
import com.gym.util.FieldRules;
import com.gym.util.PhoneUtil;

import java.io.Serializable;
import java.util.Objects;

/**
 * The head of the three people the gym keeps records for: {@link Customer}, {@link Trainer} and
 * {@link Administrator}.
 *
 * <p>Before this class the three declared the same four fields with the same types and the same
 * meaning ({@code id}, {@code fullName}, {@code phone}, {@code email}), and each carried its own
 * copy of the identity {@code equals}/{@code hashCode}. Anything that had to handle "a person"
 * (a name, a phone, an identity) had to be written three times, and no caller could hold a person
 * without knowing which of the three it had. The four fields live here once, so a screen that
 * shows a signed-in name or checks a phone number takes a {@code Person} and never asks what kind
 * it is holding.
 *
 * <p>Every field stays private and every setter checks what the object can know about itself: a
 * required value is present, a phone matches the Egyptian mobile format the project already
 * enforces in {@code PhoneUtil}, an e-mail is well formed. Anything that needs other rows (is this
 * username taken, does this trainer exist) stays in the DAO, which keeps every check it has today.
 *
 * <p>Identity follows {@code docs/DECISIONS.md}: an id is assigned once, by the insert that
 * generated it, and two entities are the same row only once both are saved. {@code equals} and
 * {@code hashCode} are {@code final} here so a subtype cannot answer identity differently from its
 * siblings.
 */
public abstract class Person implements Serializable {

    private static final long serialVersionUID = 1L;

    private int id;
    private String fullName;
    private String phone;
    private String email;

    protected Person() {
    }

    /**
     * Builds a person from the four shared values, through the setters, so a value is checked
     * whether it arrives here or through a setter later.
     *
     * @throws com.gym.exception.InvalidFieldException when a required value is missing or a format
     *     is wrong
     */
    protected Person(int id, String fullName, String phone, String email) {
        setId(id);
        setFullName(fullName);
        setPhone(phone);
        setEmail(email);
    }

    public int getId() {
        return id;
    }

    /**
     * Assigns the row identity, once. An insert hands back the key the database generated and the
     * object adopts it here; a different id afterwards would make this object describe a row other
     * than the one that was saved, so the change is refused. An unsaved entity (id 0) still adopts
     * its key exactly as before.
     *
     * @throws IllegalStateException when the entity already carries a different saved id
     */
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

    /**
     * Sets the name the screens show.
     *
     * @throws com.gym.exception.InvalidFieldException when the name is missing or blank
     */
    public void setFullName(String fullName) {
        FieldRules.requireNotBlank(fullName, getClass().getSimpleName() + ".fullName");
        this.fullName = fullName.trim();
    }

    public String getPhone() {
        return phone;
    }

    /**
     * Sets the contact number, which must be an Egyptian mobile number: 11 digits starting with
     * 010, 011, 012 or 015. The rule is the one {@link PhoneUtil} already enforces for every DAO.
     *
     * @throws com.gym.exception.InvalidFieldException when the number is missing or malformed
     */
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

    /**
     * Sets the e-mail address. It is optional: a member or a coach without an address is a real
     * record, and every DAO already treats the field as optional. When it is present it has to be
     * well formed.
     *
     * @throws com.gym.exception.InvalidFieldException when a non-blank value is malformed
     */
    public void setEmail(String email) {
        if (email == null || email.trim().isEmpty()) {
            this.email = email == null ? null : "";
            return;
        }
        FieldRules.requireEmail(email, getClass().getSimpleName() + ".email");
        this.email = email.trim();
    }

    /**
     * The name a screen shows for this person. Each subtype answers for itself, so a caller holding
     * a {@code Person} never has to test which one it has.
     */
    public abstract String getDisplayName();

    /**
     * Identity equality: two entities are the same row only once both are saved. An unsaved entity
     * has no key yet, so it equals itself alone; comparing unsaved rows by their shared id 0 made
     * every new entity equal to every other one, and a {@code Set} or {@code Map} silently
     * collapsed them into a single entry.
     */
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

    /**
     * Matches {@link #equals(Object)}: the saved row's id, and the object's own identity while it
     * is still unsaved, so an unsaved entity never hashes like every other unsaved one.
     */
    @Override
    public final int hashCode() {
        return id == 0 ? System.identityHashCode(this) : Objects.hash(id);
    }
}
