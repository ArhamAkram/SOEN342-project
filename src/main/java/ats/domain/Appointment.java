package ats.domain;

import java.util.Objects;

/**
 * A booked meeting between one patient and one professional (FR-09 to FR-16).
 * It is created REQUESTED (holding no slot) and books its slot only when confirmed.
 */
public class Appointment {
    private final String appointmentId;
    private final Patient patient;
    private final TimeSlot requestedSlot;
    private final BookingChannel channel;
    private final Referral referral; // null when no referral was needed
    private final ServiceType serviceType;
    private AppointmentStatus status;
    private String additionalNotes; // free text recorded when the appointment is completed (Iteration III)

    public Appointment(String appointmentId, Patient patient, TimeSlot requestedSlot, BookingChannel channel, Referral referral) {
        this(appointmentId, patient, requestedSlot, channel, referral, ServiceType.GENERAL_CONSULTATION);
    }

    public Appointment(String appointmentId, Patient patient, TimeSlot requestedSlot, BookingChannel channel,
                       Referral referral, ServiceType serviceType) {
        this.serviceType = Objects.requireNonNull(serviceType);
        this.appointmentId = Objects.requireNonNull(appointmentId);
        this.patient = Objects.requireNonNull(patient);
        this.requestedSlot = Objects.requireNonNull(requestedSlot);
        this.channel = Objects.requireNonNull(channel);
        this.referral = referral;
        this.status = AppointmentStatus.REQUESTED;
    }

    /** Reconstitutes an appointment from persisted state and restores slot occupancy. */
    public static Appointment restore(String appointmentId, Patient patient, TimeSlot requestedSlot,
                                      BookingChannel channel, Referral referral, AppointmentStatus status) {
        return restore(appointmentId, patient, requestedSlot, channel, referral, status,
                ServiceType.GENERAL_CONSULTATION, null);
    }

    /** Reconstitutes an appointment with its service type and completion notes. */
    public static Appointment restore(String appointmentId, Patient patient, TimeSlot requestedSlot,
                                      BookingChannel channel, Referral referral, AppointmentStatus status,
                                      ServiceType serviceType, String additionalNotes) {
        Appointment appointment = new Appointment(appointmentId, patient, requestedSlot, channel, referral, serviceType);
        appointment.additionalNotes = additionalNotes;
        AppointmentStatus restoredStatus = Objects.requireNonNull(status);
        if (restoredStatus.occupiesSlot()) {
            requestedSlot.book(appointment);
        }
        appointment.status = restoredStatus;
        return appointment;
    }

    public String getAppointmentId() { return appointmentId; }
    public Patient getPatient() { return patient; }
    public TimeSlot getRequestedSlot() { return requestedSlot; }
    public HealthcareProfessional getProfessional() { return requestedSlot.getProfessional(); }
    public BookingChannel getChannel() { return channel; }
    public Referral getReferral() { return referral; }
    public ServiceType getServiceType() { return serviceType; }
    public AppointmentStatus getStatus() { return status; }
    public String getAdditionalNotes() { return additionalNotes; }

    /** REQUESTED -> CONFIRMED, booking the requested slot (contract CO-02-4, success). */
    public void confirm() {
        if (status != AppointmentStatus.REQUESTED) {
            throw new IllegalStateException("Only a REQUESTED appointment can be confirmed (was " + status + ")");
        }
        requestedSlot.book(this);
        status = AppointmentStatus.CONFIRMED;
    }

    /** CONFIRMED -> CHECKED_IN: the patient has arrived (UC-05). */
    public void checkIn() {
        requireStatus(AppointmentStatus.CONFIRMED, "checked in");
        status = AppointmentStatus.CHECKED_IN;
    }

    /** CHECKED_IN -> IN_CONSULTATION (UC-06). */
    public void startConsultation() {
        requireStatus(AppointmentStatus.CHECKED_IN, "started");
        status = AppointmentStatus.IN_CONSULTATION;
    }

    /**
     * IN_CONSULTATION -> COMPLETED (UC-06). Since Iteration III, fees, invoices and
     * prescriptions are not tracked; anything of that kind goes in the free-text notes.
     */
    public void complete(String notes) {
        requireStatus(AppointmentStatus.IN_CONSULTATION, "completed");
        additionalNotes = (notes == null || notes.isBlank()) ? null : notes.trim();
        status = AppointmentStatus.COMPLETED;
    }

    private void requireStatus(AppointmentStatus expected, String action) {
        if (status != expected) {
            throw new IllegalStateException("Appointment " + appointmentId + " cannot be " + action
                    + ": it is " + status + ", not " + expected);
        }
    }

    /**
     * Cancels the appointment. A confirmed appointment releases its slot;
     * a requested one never held a slot, so there is nothing to release.
     *
     * @return true if a slot was released (so waitlisted patients could be offered it)
     */
    public boolean cancel() {
        if (status == AppointmentStatus.CANCELLED || status == AppointmentStatus.COMPLETED) {
            throw new IllegalStateException("Appointment " + appointmentId + " cannot be cancelled (it is " + status + ")");
        }
        boolean released = false;
        if (status.occupiesSlot() && requestedSlot.getBookedBy() == this) {
            requestedSlot.release();
            released = true;
        }
        status = AppointmentStatus.CANCELLED;
        return released;
    }

    @Override
    public String toString() {
        return appointmentId + " " + status + " " + patient.getFullName() + " with " + getProfessional().getFullName()
                + " on " + requestedSlot.getDate() + " " + requestedSlot.getStart() + "-" + requestedSlot.getEnd()
                + " (" + channel + ", " + serviceType.getName() + ")";
    }
}
