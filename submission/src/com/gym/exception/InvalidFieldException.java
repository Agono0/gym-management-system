package com.gym.exception;

/**
 * Thrown when an entity setter is handed a value the model refuses.
 *
 * <p>This is the unchecked sibling of {@link ValidationException}. A DAO refuses a row on its way
 * to the database and has to answer with a checked exception, because every caller has to decide
 * what to do with a write that did not happen. A setter refuses a value at assignment, inside the
 * object that owns the field, and that refusal must not force a {@code throws} clause onto every
 * setter, constructor and bean property in the tree: JavaFX and FXML build screens by calling
 * setters through reflection, and a checked exception there would fail the load.
 *
 * <p>Extending {@link IllegalArgumentException} keeps the usual Java contract for a bad argument
 * while giving callers one type to catch when they want to turn a refused value into the same
 * message they already show for a refused row.
 */
public class InvalidFieldException extends IllegalArgumentException {

    private static final long serialVersionUID = 1L;

    public InvalidFieldException(String message) {
        super(message);
    }

    public InvalidFieldException(String message, Throwable cause) {
        super(message, cause);
    }
}
