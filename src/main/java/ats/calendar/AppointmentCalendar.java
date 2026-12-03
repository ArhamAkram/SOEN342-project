package ats.calendar;

import ats.domain.Appointment;
import ats.domain.TimeSlot;

/**
 * Turns appointments into calendar events and decides what may be shown (Iteration III).
 * Never exported: RAMQ numbers, insurance details, referral reasons, completion notes.
 */
public final class AppointmentCalendar {
    public static final String LOCATION = "Clinic";

    private AppointmentCalendar() {
    }

    /**
     * @param forPatient true for a patient's own calendar, which names the professional;
     *                   false for any other export, which never shows a patient's name
     */
    public static CalendarEvent toEvent(Appointment appointment, boolean forPatient) {
        TimeSlot slot = appointment.getRequestedSlot();
        String service = appointment.getServiceType().getName();
        String summary = forPatient
                ? "Appointment with " + appointment.getProfessional()
                : service + " appointment (" + appointment.getProfessional().getFullName() + ")";
        String description = "Appointment " + appointment.getAppointmentId() + ". Service: " + service + ".";
        return new CalendarEvent(appointment.getAppointmentId() + "@ats.clinic",
                slot.getStartDateTime(), slot.getEndDateTime(), summary, description, LOCATION);
    }
}
