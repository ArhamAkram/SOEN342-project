package ats.domain;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Objects;

/**
 * A patient waiting for a slot with one professional or in one specialty,
 * optionally inside a date range (Iteration II, B1).
 */
public class WaitingListEntry {
    public static final int NORMAL_PRIORITY = 3;

    private final String entryId;
    private final Patient patient;
    private final HealthcareProfessional professional; // exactly one of professional / specialty is set
    private final String specialty;
    private final LocalDate earliestDate; // optional
    private final LocalDate latestDate;   // optional
    private final LocalDateTime requestedOn;
    private int priority; // 1 = highest (B4)
    private WaitlistStatus status;
    private RemovalReason removalReason;

    public WaitingListEntry(String entryId, Patient patient, HealthcareProfessional professional, String specialty,
                            LocalDate earliestDate, LocalDate latestDate, int priority, LocalDateTime requestedOn) {
        boolean hasSpecialty = specialty != null && !specialty.isBlank();
        if ((professional != null) == hasSpecialty) {
            throw new IllegalArgumentException("A waiting-list entry names exactly one target: a professional or a specialty");
        }
        if (earliestDate != null && latestDate != null && latestDate.isBefore(earliestDate)) {
            throw new IllegalArgumentException("The latest date must not be before the earliest date");
        }
        this.entryId = Objects.requireNonNull(entryId);
        this.patient = Objects.requireNonNull(patient);
        this.professional = professional;
        this.specialty = hasSpecialty ? specialty.trim() : null;
        this.earliestDate = earliestDate;
        this.latestDate = latestDate;
        this.requestedOn = Objects.requireNonNull(requestedOn);
        this.status = WaitlistStatus.WAITING;
        setPriority(priority);
    }

    /** Reconstitutes an entry from persisted state. */
    public static WaitingListEntry restore(String entryId, Patient patient, HealthcareProfessional professional,
                                           String specialty, LocalDate earliestDate, LocalDate latestDate, int priority,
                                           LocalDateTime requestedOn, WaitlistStatus status, RemovalReason removalReason) {
        WaitingListEntry entry = new WaitingListEntry(entryId, patient, professional, specialty,
                earliestDate, latestDate, priority, requestedOn);
        entry.status = Objects.requireNonNull(status);
        entry.removalReason = removalReason;
        return entry;
    }

    public String getEntryId() { return entryId; }
    public Patient getPatient() { return patient; }
    public HealthcareProfessional getProfessional() { return professional; }
    public String getSpecialty() { return specialty; }
    public LocalDate getEarliestDate() { return earliestDate; }
    public LocalDate getLatestDate() { return latestDate; }
    public LocalDateTime getRequestedOn() { return requestedOn; }
    public int getPriority() { return priority; }
    public WaitlistStatus getStatus() { return status; }
    public RemovalReason getRemovalReason() { return removalReason; }
    public boolean isWaiting() { return status == WaitlistStatus.WAITING; }

    public void setPriority(int priority) {
        if (priority < 1) {
            throw new IllegalArgumentException("Priority is a positive whole number; 1 is the highest");
        }
        this.priority = priority;
    }

    /** True when both entries wait for the same professional or the same specialty. */
    public boolean hasSameTarget(HealthcareProfessional otherProfessional, String otherSpecialty) {
        if (professional != null) {
            return professional == otherProfessional;
        }
        return otherSpecialty != null && specialty.equalsIgnoreCase(otherSpecialty.trim());
    }

    /** B2 rules 2 and 3: the slot's professional matches the target and its date is inside the range. */
    public boolean matches(TimeSlot slot) {
        boolean target = professional != null
                ? slot.getProfessional() == professional
                : slot.getProfessional().getSpecialty().equalsIgnoreCase(specialty);
        boolean afterEarliest = earliestDate == null || !slot.getDate().isBefore(earliestDate);
        boolean beforeLatest = latestDate == null || !slot.getDate().isAfter(latestDate);
        return target && afterEarliest && beforeLatest;
    }

    public void markBooked() {
        requireWaiting();
        status = WaitlistStatus.BOOKED;
    }

    /** B5: entries are never deleted; removal keeps the reason. */
    public void remove(RemovalReason reason) {
        requireWaiting();
        removalReason = Objects.requireNonNull(reason);
        status = WaitlistStatus.REMOVED;
    }

    private void requireWaiting() {
        if (!isWaiting()) {
            throw new IllegalStateException("Waiting-list entry " + entryId + " is " + status);
        }
    }

    public String targetDescription() {
        return professional != null ? professional.toString() : specialty;
    }

    @Override
    public String toString() {
        return entryId + " P" + priority + " " + status + " " + patient.getFullName() + " -> " + targetDescription()
                + (earliestDate != null || latestDate != null
                        ? " [" + (earliestDate == null ? "" : earliestDate) + ".." + (latestDate == null ? "" : latestDate) + "]"
                        : "")
                + (removalReason != null ? " (" + removalReason + ")" : "");
    }
}
