package ats.controller;

import ats.domain.Appointment;
import ats.domain.AppointmentStatus;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

/** UC-05 / UC-06: arrival, consultation and completion with free-text notes (Iteration III). */
class VisitControllerTest {
    private Iteration3Fixture f;
    private Appointment appointment;

    @BeforeEach
    void setUp() {
        f = new Iteration3Fixture();
        appointment = f.book(f.emilie, f.slot(f.familyDoctor, Iteration3Fixture.DAY, 9));
    }

    @Test
    void anAppointmentIsCompletedWithAdditionalNotes() {
        String id = appointment.getAppointmentId();
        f.clinic.visits().registerArrival(id);
        assertEquals(AppointmentStatus.CHECKED_IN, appointment.getStatus());
        f.clinic.visits().startConsultation(id);
        assertEquals(AppointmentStatus.IN_CONSULTATION, appointment.getStatus());

        f.clinic.visits().completeAppointment(id, "  Uninsured form filled: 40 $ paid at the desk.  ");

        assertEquals(AppointmentStatus.COMPLETED, appointment.getStatus());
        assertEquals("Uninsured form filled: 40 $ paid at the desk.", appointment.getAdditionalNotes());
    }

    @Test
    void notesAreOptional() {
        String id = appointment.getAppointmentId();
        f.clinic.visits().registerArrival(id);
        f.clinic.visits().startConsultation(id);
        f.clinic.visits().completeAppointment(id, " ");

        assertNull(appointment.getAdditionalNotes());
    }

    @Test
    void stepsCannotBeSkipped() {
        BookingException e = assertThrows(BookingException.class,
                () -> f.clinic.visits().completeAppointment(appointment.getAppointmentId(), "notes"));

        assertEquals(FailureReason.INVALID_STATUS, e.getReason());
        assertEquals(AppointmentStatus.CONFIRMED, appointment.getStatus());
        assertNull(appointment.getAdditionalNotes());
    }

    @Test
    void theNotesAreNotCopiedIntoTheActivityLog() {
        String id = appointment.getAppointmentId();
        f.clinic.visits().registerArrival(id);
        f.clinic.visits().startConsultation(id);
        f.clinic.visits().completeAppointment(id, "confidential detail");

        assertEquals(0, f.clinic.getActivityLog().entries().stream()
                .filter(entry -> entry.detail().contains("confidential")).count());
    }
}
