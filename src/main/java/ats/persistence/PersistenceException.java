package ats.persistence;

/** Raised when persisted clinic data cannot be accessed. */
public class PersistenceException extends RuntimeException {
    public PersistenceException(String message, Throwable cause) {
        super(message, cause);
    }
}
