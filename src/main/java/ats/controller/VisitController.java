package ats.controller;

import ats.domain.Appointment;
import ats.registry.ActivityLog;
import ats.registry.AppointmentBook;

/**
 * Use-case controller for UC-05 Register Patient Arrival and UC-06 Conduct Consultation.
 * Since Iteration III the clinic does not track fees, invoices or prescriptions:
 * staff record such details as free-text notes when the appointment is completed.
 */
public class VisitController {
    private final AppointmentBook appointments;
    private final ActivityLog log;

    public VisitController(AppointmentBook appointments, ActivityLog log) {
        this.appointments = appointments;
        this.log = log;
    }

    /** registerArrival(appointmentId) - CONFIRMED -> CHECKED_IN. */
    public Appointment registerArrival(String appointmentId) {
        return change("registerArrival", appointmentId, Appointment::checkIn);
    }

    /** startConsultation(appointmentId) - CHECKED_IN -> IN_CONSULTATION. */
    public Appointment startConsultation(String appointmentId) {
        return change("startConsultation", appointmentId, Appointment::startConsultation);
    }

    /** completeAppointment(appointmentId, additionalNotes) - IN_CONSULTATION -> COMPLETED, keeping the notes. */
    public Appointment completeAppointment(String appointmentId, String additionalNotes) {
        return change("completeAppointment", appointmentId, a -> a.complete(additionalNotes));
    }

    private Appointment change(String operation, String appointmentId, java.util.function.Consumer<Appointment> step) {
        Appointment appointment = appointments.findById(appointmentId).orElseThrow(() -> {
            log.failure(operation, "AppointmentNotFound: " + appointmentId);
            return new BookingException(FailureReason.APPOINTMENT_NOT_FOUND, "No appointment " + appointmentId);
        });
        try {
            step.accept(appointment);
        } catch (IllegalStateException e) {
            log.failure(operation, "InvalidStatus: " + e.getMessage());
            throw new BookingException(FailureReason.INVALID_STATUS, e.getMessage());
        }
        appointments.update(appointment);
        // The notes may hold confidential details, so only the outcome is logged.
        log.success(operation, appointment.getAppointmentId() + " is " + appointment.getStatus());
        return appointment;
    }
}
