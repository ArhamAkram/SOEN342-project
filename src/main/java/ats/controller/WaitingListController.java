package ats.controller;

import ats.domain.HealthcareProfessional;
import ats.domain.OfferOutcome;
import ats.domain.Patient;
import ats.domain.RemovalReason;
import ats.domain.SlotOffer;
import ats.domain.TimeSlot;
import ats.domain.WaitingListEntry;
import ats.registry.ActivityLog;
import ats.registry.AppointmentBook;
import ats.registry.AvailabilityCatalog;
import ats.registry.PatientRegistry;
import ats.registry.ProfessionalRegistry;
import ats.registry.SlotQuery;
import ats.registry.WaitingList;

import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

/**
 * Use-case controller for the waiting-list use cases UC-19 to UC-22.
 * Each public method is one system operation from the Iteration II SSDs.
 */
public class WaitingListController {
    private final PatientRegistry patients;
    private final ProfessionalRegistry professionals;
    private final AvailabilityCatalog availability;
    private final AppointmentBook appointments;
    private final WaitingList waitingList;
    private final ActivityLog log;
    private final Clock clock;

    public WaitingListController(PatientRegistry patients, ProfessionalRegistry professionals,
                                 AvailabilityCatalog availability, AppointmentBook appointments,
                                 WaitingList waitingList, ActivityLog log, Clock clock) {
        this.patients = patients;
        this.professionals = professionals;
        this.availability = availability;
        this.appointments = appointments;
        this.waitingList = waitingList;
        this.log = log;
        this.clock = clock;
    }

    /**
     * addToWaitingList(patientId, professionalId, specialty, earliestDate, latestDate, priority) - UC-19.
     * Exactly one of professionalId / specialty is given; the dates and the priority are optional (B1, B4).
     * Failure reasons: PatientNotFound, ProfessionalNotFound, InvalidTarget, AlreadyWaiting, SlotAvailable.
     */
    public WaitingListEntry addToWaitingList(String patientId, String professionalId, String specialty,
                                             LocalDate earliestDate, LocalDate latestDate, Integer priority) {
        try {
            Patient patient = patients.findById(patientId)
                    .orElseThrow(() -> new BookingException(FailureReason.PATIENT_NOT_FOUND, "No patient " + patientId));
            boolean hasProfessional = professionalId != null && !professionalId.isBlank();
            boolean hasSpecialty = specialty != null && !specialty.isBlank();
            if (hasProfessional == hasSpecialty) {
                throw new BookingException(FailureReason.INVALID_TARGET,
                        "Give exactly one target: a professional or a specialty");
            }
            if (earliestDate != null && latestDate != null && latestDate.isBefore(earliestDate)) {
                throw new BookingException(FailureReason.INVALID_TARGET, "The latest date is before the earliest date");
            }
            if (priority != null && priority < 1) {
                throw new BookingException(FailureReason.INVALID_TARGET, "Priority is a positive whole number; 1 is the highest");
            }
            HealthcareProfessional professional = null;
            if (hasProfessional) {
                professional = professionals.findById(professionalId).orElseThrow(() ->
                        new BookingException(FailureReason.PROFESSIONAL_NOT_FOUND, "No professional " + professionalId));
            } else if (professionals.all().stream().noneMatch(p -> p.getSpecialty().equalsIgnoreCase(specialty.trim()))) {
                throw new BookingException(FailureReason.INVALID_TARGET, "No professional has the specialty " + specialty);
            }
            if (waitingList.isWaitingFor(patient, professional, specialty)) {
                throw new BookingException(FailureReason.ALREADY_WAITING,
                        patient.getFullName() + " is already waiting for that target");
            }
            if (hasFreeSlot(professional, specialty, earliestDate, latestDate)) {
                throw new BookingException(FailureReason.SLOT_AVAILABLE,
                        "A slot is available for that target: book it instead of waiting");
            }
            WaitingListEntry entry = waitingList.add(patient, professional, hasSpecialty ? specialty : null,
                    earliestDate, latestDate, priority == null ? WaitingListEntry.NORMAL_PRIORITY : priority,
                    LocalDateTime.now(clock));
            log.success("addToWaitingList", entry.getEntryId() + " " + patientId + " -> " + entry.targetDescription()
                    + ", priority " + entry.getPriority());
            return entry;
        } catch (BookingException e) {
            log.failure("addToWaitingList", e.getReason().contractName() + ": " + e.getMessage());
            throw e;
        }
    }

    /** getWaitingList(professionalId, specialty) - read-only; both null lists everyone who is waiting. */
    public List<WaitingListEntry> getWaitingList(String professionalId, String specialty) {
        HealthcareProfessional professional = professionalId == null || professionalId.isBlank() ? null
                : professionals.findById(professionalId).orElseThrow(() ->
                        new BookingException(FailureReason.PROFESSIONAL_NOT_FOUND, "No professional " + professionalId));
        return waitingList.waiting(professional, specialty);
    }

    /**
     * getEligibleEntries(slotId) - UC-20, read-only. The waiting entries that could take this
     * freed slot, in priority order (B2). Empty if the slot is booked or in the past.
     */
    public List<WaitingListEntry> getEligibleEntries(String slotId) {
        TimeSlot slot = findSlot(slotId);
        if (slot.isBooked() || !slot.getStartDateTime().isAfter(LocalDateTime.now(clock))) {
            return List.of();
        }
        return waitingList.waitingFor(slot).stream()
                .filter(e -> !appointments.patientHasOverlap(e.getPatient(), slot))
                .toList();
    }

    /**
     * recordOfferOutcome(entryId, slotId, outcome) - UC-20. Records the phone call.
     * Nothing is booked or held (B3): an accepted offer is booked with the normal UC-02 operations.
     */
    public SlotOffer recordOfferOutcome(String entryId, String slotId, OfferOutcome outcome) {
        WaitingListEntry entry = findEntry("recordOfferOutcome", entryId);
        TimeSlot slot = findSlot(slotId);
        if (!entry.isWaiting()) {
            log.failure("recordOfferOutcome", "InvalidStatus: " + entryId + " is " + entry.getStatus());
            throw new BookingException(FailureReason.INVALID_STATUS, "Entry " + entryId + " is " + entry.getStatus());
        }
        SlotOffer offer = waitingList.recordOffer(entry, slot, LocalDateTime.now(clock), outcome);
        log.success("recordOfferOutcome", offer.getOfferId() + " " + entryId + " " + slotId + " " + outcome);
        return offer;
    }

    /** changePriority(entryId, newPriority) - UC-21. The old and new values are logged (B4). */
    public WaitingListEntry changePriority(String entryId, int newPriority) {
        WaitingListEntry entry = findEntry("changePriority", entryId);
        if (!entry.isWaiting() || newPriority < 1) {
            String reason = newPriority < 1 ? "priority must be 1 or more" : entryId + " is " + entry.getStatus();
            log.failure("changePriority", "InvalidStatus: " + reason);
            throw new BookingException(FailureReason.INVALID_STATUS, "Priority not changed: " + reason);
        }
        int old = entry.getPriority();
        entry.setPriority(newPriority);
        waitingList.update(entry);
        log.success("changePriority", entryId + " " + old + " -> " + newPriority);
        return entry;
    }

    /** removeFromWaitingList(entryId, reason) - UC-22. The entry is kept with status Removed (B5). */
    public WaitingListEntry removeFromWaitingList(String entryId, RemovalReason reason) {
        WaitingListEntry entry = findEntry("removeFromWaitingList", entryId);
        try {
            entry.remove(reason);
        } catch (IllegalStateException e) {
            log.failure("removeFromWaitingList", "InvalidStatus: " + e.getMessage());
            throw new BookingException(FailureReason.INVALID_STATUS, e.getMessage());
        }
        waitingList.update(entry);
        log.success("removeFromWaitingList", entryId + " " + reason);
        return entry;
    }

    /** B1: is there a free slot in the future for this target (inside the date range, if any)? */
    private boolean hasFreeSlot(HealthcareProfessional professional, String specialty, LocalDate earliest, LocalDate latest) {
        LocalDateTime now = LocalDateTime.now(clock);
        LocalDate from = earliest == null || earliest.isBefore(now.toLocalDate()) ? now.toLocalDate() : earliest;
        LocalDate to = latest == null ? LocalDate.MAX : latest;
        if (to.isBefore(from)) {
            return false;
        }
        return availability.search(SlotQuery.freeSlots(professional, professional == null ? specialty : null, from, to))
                .stream().anyMatch(s -> s.getStartDateTime().isAfter(now));
    }

    private WaitingListEntry findEntry(String operation, String entryId) {
        return waitingList.findById(entryId).orElseThrow(() -> {
            log.failure(operation, "EntryNotFound: " + entryId);
            return new BookingException(FailureReason.ENTRY_NOT_FOUND, "No waiting-list entry " + entryId);
        });
    }

    private TimeSlot findSlot(String slotId) {
        return availability.findById(slotId)
                .orElseThrow(() -> new BookingException(FailureReason.SLOT_NOT_FOUND, "No time slot " + slotId));
    }
}
