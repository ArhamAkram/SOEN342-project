package ats.controller;

import ats.domain.Appointment;
import ats.domain.AppointmentStatus;
import ats.domain.BookingChannel;
import ats.domain.HealthcareProfessional;
import ats.domain.Patient;
import ats.domain.Referral;
import ats.domain.ServiceType;
import ats.domain.SlotOffer;
import ats.domain.TimeSlot;
import ats.registry.ActivityLog;
import ats.registry.AppointmentBook;
import ats.registry.AvailabilityCatalog;
import ats.registry.PatientRegistry;
import ats.registry.ProfessionalRegistry;
import ats.registry.ReferralRegistry;
import ats.registry.ResourceCatalog;
import ats.registry.ResourceSchedule;
import ats.registry.SlotQuery;
import ats.registry.WaitingList;

import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

/**
 * Use-case controller for UC-02 Book Appointment (and UC-04 Cancel Appointment).
 * Each public method is one system operation from the Iteration I SSDs.
 */
public class BookingController {
    private final PatientRegistry patients;
    private final AvailabilityCatalog availability;
    private final AppointmentBook appointments;
    private final ReferralRegistry referrals;
    private final ProfessionalRegistry professionals;
    private final ResourceCatalog catalog;
    private final ResourceSchedule resources;
    private final WaitingList waitingList;
    private final ActivityLog log;
    private final Clock clock;

    public BookingController(PatientRegistry patients, AvailabilityCatalog availability, AppointmentBook appointments,
                             ReferralRegistry referrals, ProfessionalRegistry professionals, ResourceCatalog catalog,
                             ResourceSchedule resources, WaitingList waitingList, ActivityLog log, Clock clock) {
        this.patients = patients;
        this.availability = availability;
        this.appointments = appointments;
        this.referrals = referrals;
        this.professionals = professionals;
        this.catalog = catalog;
        this.resources = resources;
        this.waitingList = waitingList;
        this.log = log;
        this.clock = clock;
    }

    /** searchPatient(searchCriteria) - contract CO-02-1. Read-only. */
    public List<Patient> searchPatient(String criteria) {
        List<Patient> found = patients.search(criteria);
        log.success("searchPatient", found.size() + " match(es)");
        return found;
    }

    /** registerPatient(...) - UC-01, used when the caller is a new patient. */
    public Patient registerPatient(String firstName, String lastName, String telephone, String ramqNumber) {
        Patient patient = patients.register(firstName, lastName, telephone, ramqNumber);
        log.success("registerPatient", patient.getPatientId());
        return patient;
    }

    /**
     * getProfessionalAvailability(...) - contract CO-02-2. Read-only.
     * Returns free slots in the range that start in the future.
     */
    public List<TimeSlot> getProfessionalAvailability(HealthcareProfessional professional, String specialty,
                                                      LocalDate from, LocalDate to) {
        LocalDateTime now = LocalDateTime.now(clock);
        return availability.search(SlotQuery.freeSlots(professional, specialty, from, to)).stream()
                .filter(s -> s.getStartDateTime().isAfter(now))
                .toList();
    }

    /**
     * requestAppointment(patientId, slotId, channel) - contract CO-02-3.
     * Success: a REQUESTED appointment is created; the slot is NOT booked.
     * Failure: nothing is created and the failure is logged.
     */
    public Appointment requestAppointment(String patientId, String slotId, BookingChannel channel) {
        return requestAppointment(patientId, slotId, channel, ServiceType.GENERAL_CONSULTATION.getCode());
    }

    /**
     * requestAppointment(patientId, slotId, channel, serviceCode) - as above, for a service
     * that may need rooms, equipment or an assisting role (B6). New failure: ResourceUnavailable.
     */
    public Appointment requestAppointment(String patientId, String slotId, BookingChannel channel, String serviceCode) {
        try {
            ServiceType service = catalog.findServiceType(serviceCode)
                    .orElseThrow(() -> new BookingException(FailureReason.SERVICE_NOT_FOUND, "No service type " + serviceCode));
            Patient patient = patients.findById(patientId)
                    .orElseThrow(() -> new BookingException(FailureReason.PATIENT_NOT_FOUND, "No patient " + patientId));
            TimeSlot slot = availability.findById(slotId)
                    .orElseThrow(() -> new BookingException(FailureReason.SLOT_NOT_FOUND, "No time slot " + slotId));
            Referral referral = verifyBookable(patient, slot, service);
            Appointment appointment = appointments.create(patient, slot, channel, referral, service);
            log.success("requestAppointment", appointment.getAppointmentId() + " for " + patient.getPatientId()
                    + " in " + slot.getSlotId());
            return appointment;
        } catch (BookingException e) {
            log.failure("requestAppointment", e.getReason().contractName() + ": " + e.getMessage());
            throw e;
        }
    }

    /**
     * confirmAppointment(appointmentId) - contract CO-02-4.
     * Re-checks everything; success books the slot and sets CONFIRMED.
     * Failure (extension 9a): the appointment becomes CANCELLED and no slot changes.
     */
    public Appointment confirmAppointment(String appointmentId) {
        Appointment appointment = appointments.findById(appointmentId).orElseThrow(() -> {
            log.failure("confirmAppointment", "AppointmentNotFound: " + appointmentId);
            return new BookingException(FailureReason.APPOINTMENT_NOT_FOUND, "No appointment " + appointmentId);
        });
        if (appointment.getStatus() != AppointmentStatus.REQUESTED) {
            log.failure("confirmAppointment", "InvalidStatus: " + appointmentId + " is " + appointment.getStatus());
            throw new BookingException(FailureReason.INVALID_STATUS,
                    "Only a requested appointment can be confirmed; " + appointmentId + " is " + appointment.getStatus());
        }
        try {
            verifyBookable(appointment.getPatient(), appointment.getRequestedSlot(), appointment.getServiceType());
        } catch (BookingException e) {
            appointment.cancel(); // REQUESTED -> CANCELLED; it held no slot, so none is released
            appointments.update(appointment);
            log.failure("confirmAppointment", e.getReason().contractName() + ": " + e.getMessage());
            throw e;
        }
        appointment.confirm();
        resources.allocate(appointment); // B6: resources are held from the moment the slot is booked
        appointments.update(appointment);
        // B3: a booking that comes from an accepted waiting-list offer closes the waiting-list entry.
        Optional<SlotOffer> offer = waitingList.acceptedOffer(appointment.getPatient(), appointment.getRequestedSlot());
        offer.ifPresent(o -> {
            o.leadsTo(appointment);
            o.getEntry().markBooked();
            waitingList.update(o);
            waitingList.update(o.getEntry());
        });
        log.success("confirmAppointment", appointmentId + " booked " + appointment.getRequestedSlot().getSlotId()
                + offer.map(o -> " from waiting-list entry " + o.getEntry().getEntryId()).orElse(""));
        return appointment;
    }

    /**
     * cancelAppointment(appointmentId) - UC-04.
     * @return true if a booked slot was released (Iteration II: waitlisted patients would be offered it)
     */
    public boolean cancelAppointment(String appointmentId) {
        Appointment appointment = appointments.findById(appointmentId)
                .orElseThrow(() -> new BookingException(FailureReason.APPOINTMENT_NOT_FOUND, "No appointment " + appointmentId));
        try {
            boolean released = appointment.cancel();
            resources.release(appointment);
            appointments.update(appointment);
            log.success("cancelAppointment", appointmentId + (released ? " released " + appointment.getRequestedSlot().getSlotId() : ""));
            return released;
        } catch (IllegalStateException e) {
            log.failure("cancelAppointment", "InvalidStatus: " + e.getMessage());
            throw new BookingException(FailureReason.INVALID_STATUS, e.getMessage());
        }
    }

    /** Records a submitted referral so a specialist booking can be made (simplified UC-08). */
    public Referral recordReferral(String patientId, String specialty, String referringProfessionalName, String clinicalReason) {
        Patient patient = patients.findById(patientId)
                .orElseThrow(() -> new BookingException(FailureReason.PATIENT_NOT_FOUND, "No patient " + patientId));
        Referral referral = referrals.record(patient, specialty, referringProfessionalName, clinicalReason, LocalDate.now(clock));
        log.success("recordReferral", referral.getReferralId() + " for " + patientId + " to " + specialty);
        return referral;
    }

    /** Records a referral to one named professional instead of a whole specialty. */
    public Referral recordReferralToProfessional(String patientId, String professionalId,
                                                 String referringProfessionalName, String clinicalReason) {
        Patient patient = patients.findById(patientId)
                .orElseThrow(() -> new BookingException(FailureReason.PATIENT_NOT_FOUND, "No patient " + patientId));
        HealthcareProfessional requested = professionals.findById(professionalId)
                .orElseThrow(() -> new BookingException(FailureReason.PROFESSIONAL_NOT_FOUND, "No professional " + professionalId));
        Referral referral = referrals.record(patient, null, requested, referringProfessionalName, clinicalReason,
                LocalDate.now(clock));
        log.success("recordReferral", referral.getReferralId() + " for " + patientId + " to " + requested.getFullName());
        return referral;
    }

    /**
     * The checks shared by request and confirm: availability (FR-10), scheduling
     * constraints (FR-11, A2), resource availability (B6) and referral requirement (FR-12, A3/A4).
     *
     * @return the referral that makes the booking valid, or null if none is needed
     */
    private Referral verifyBookable(Patient patient, TimeSlot slot, ServiceType service) {
        if (slot.isBooked()) {
            throw new BookingException(FailureReason.PROFESSIONAL_UNAVAILABLE,
                    "Slot " + slot.getSlotId() + " is already booked");
        }
        if (!slot.getStartDateTime().isAfter(LocalDateTime.now(clock))) {
            throw new BookingException(FailureReason.SCHEDULING_CONSTRAINT_VIOLATION,
                    "Slot " + slot.getSlotId() + " is in the past");
        }
        if (appointments.patientHasOverlap(patient, slot)) {
            throw new BookingException(FailureReason.SCHEDULING_CONSTRAINT_VIOLATION,
                    patient.getFullName() + " already has an appointment at that time");
        }
        resources.firstUnavailable(service, slot).ifPresent(type -> {
            throw new BookingException(FailureReason.RESOURCE_UNAVAILABLE,
                    "No " + type.getName() + " is free for " + service.getName() + " at that time");
        });
        HealthcareProfessional professional = slot.getProfessional();
        if (!professional.isSpecialist()) {
            return null;
        }
        return referrals.findValid(patient, professional, slot.getDate())
                .orElseThrow(() -> new BookingException(FailureReason.REFERRAL_REQUIRED,
                        professional.getSpecialty() + " requires a valid referral for " + patient.getFullName()));
    }
}
