package ats.controller;

import ats.calendar.AppointmentCalendar;
import ats.calendar.CalendarEvent;
import ats.calendar.CalendarGateway;
import ats.domain.Appointment;
import ats.domain.HealthcareProfessional;
import ats.domain.Patient;
import ats.registry.ActivityLog;
import ats.registry.AppointmentBook;
import ats.registry.PatientRegistry;
import ats.registry.ProfessionalRegistry;

import java.io.IOException;
import java.nio.file.Path;
import java.time.Clock;
import java.time.LocalDate;
import java.util.List;
import java.util.function.Predicate;

/**
 * Use-case controller for UC-23 Export Appointments to Calendar (Iteration III).
 * It selects the appointments and applies the confidentiality rules; writing the
 * iCalendar file is delegated to the {@link CalendarGateway}.
 */
public class CalendarExportController {
    private final PatientRegistry patients;
    private final ProfessionalRegistry professionals;
    private final AppointmentBook appointments;
    private final CalendarGateway gateway;
    private final ActivityLog log;
    private final Clock clock;

    public CalendarExportController(PatientRegistry patients, ProfessionalRegistry professionals,
                                    AppointmentBook appointments, CalendarGateway gateway, ActivityLog log, Clock clock) {
        this.patients = patients;
        this.professionals = professionals;
        this.appointments = appointments;
        this.gateway = gateway;
        this.log = log;
        this.clock = clock;
    }

    /**
     * exportAppointments(selection, value, startDate, targetFile).
     *
     * @param selection what {@code value} identifies: a professional ID, a patient ID or a referral type
     * @param startDate first day to export, or null for today
     * @return the number of appointments written
     */
    public int exportAppointments(ExportSelection selection, String value, LocalDate startDate, Path target)
            throws IOException {
        try {
            if (selection == null || value == null || value.isBlank()) {
                throw new BookingException(FailureReason.INVALID_SELECTION,
                        "Select a professional, a patient or a type of referral");
            }
            String calendarName;
            Predicate<Appointment> selected;
            switch (selection) {
                case PROFESSIONAL -> {
                    HealthcareProfessional professional = professionals.findById(value).orElseThrow(() ->
                            new BookingException(FailureReason.PROFESSIONAL_NOT_FOUND, "No professional " + value));
                    selected = a -> a.getProfessional() == professional;
                    calendarName = "Appointments - " + professional.getFullName();
                }
                case PATIENT -> {
                    Patient patient = patients.findById(value).orElseThrow(() ->
                            new BookingException(FailureReason.PATIENT_NOT_FOUND, "No patient " + value));
                    selected = a -> a.getPatient() == patient;
                    calendarName = "My clinic appointments";
                }
                default -> {
                    String referralType = value.trim();
                    selected = a -> a.getReferral() != null
                            && a.getReferral().getRequestedSpecialty().equalsIgnoreCase(referralType);
                    calendarName = "Referred appointments - " + referralType;
                }
            }
            LocalDate from = startDate == null ? LocalDate.now(clock) : startDate;
            boolean forPatient = selection == ExportSelection.PATIENT;
            List<CalendarEvent> events = appointments.bookedFrom(from).stream()
                    .filter(selected)
                    .map(a -> AppointmentCalendar.toEvent(a, forPatient))
                    .toList();
            gateway.export(calendarName, events, target);
            log.success("exportAppointments", selection + " from " + from + ": " + events.size()
                    + " appointment(s) to " + target.getFileName());
            return events.size();
        } catch (BookingException e) {
            log.failure("exportAppointments", e.getReason().contractName() + ": " + e.getMessage());
            throw e;
        }
    }
}
