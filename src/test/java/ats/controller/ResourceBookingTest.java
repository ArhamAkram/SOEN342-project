package ats.controller;

import ats.domain.Appointment;
import ats.domain.AppointmentStatus;
import ats.domain.BookingChannel;
import ats.domain.ResourceAllocation;
import ats.domain.TimeSlot;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** B6 and the OCL rule "no resources may be double booked". */
class ResourceBookingTest {
    private Iteration3Fixture f;
    private TimeSlot nineWithFirstDoctor;
    private TimeSlot nineWithSecondDoctor;

    @BeforeEach
    void setUp() {
        f = new Iteration3Fixture();
        nineWithFirstDoctor = f.slot(f.familyDoctor, Iteration3Fixture.DAY, 9);
        nineWithSecondDoctor = f.slot(f.secondFamilyDoctor, Iteration3Fixture.DAY, 9);
    }

    @Test
    void confirmingAllocatesWhatTheServiceNeeds() {
        Appointment a = f.book(f.emilie, nineWithFirstDoctor, "MINOR-PROC");

        List<ResourceAllocation> held = f.clinic.getResourceSchedule().forAppointment(a);
        assertEquals(2, held.size(), "a procedure room and an assisting nurse");
        assertTrue(held.stream().anyMatch(x -> x.getResource() != null
                && x.getResourceType().getCode().equals("PROC-ROOM")));
        assertTrue(held.stream().anyMatch(x -> x.getResource() == null
                && x.getResourceType().getCode().equals("NURSE")));
    }

    @Test
    void aRequestedAppointmentHoldsNoResource() {
        f.clinic.booking().requestAppointment(f.emilie.getPatientId(), nineWithFirstDoctor.getSlotId(),
                BookingChannel.PHONE, "ECG");

        assertTrue(f.clinic.getResourceSchedule().all().isEmpty());
    }

    @Test
    void theOnlyEcgMachineCannotBeDoubleBooked() {
        f.book(f.emilie, nineWithFirstDoctor, "ECG");

        BookingException e = assertThrows(BookingException.class,
                () -> f.book(f.olivier, nineWithSecondDoctor, "ECG"));

        assertEquals(FailureReason.RESOURCE_UNAVAILABLE, e.getReason());
        assertEquals(1, f.clinic.getResourceSchedule().all().size());
    }

    @Test
    void twoProcedureRoomsServeTwoOverlappingAppointmentsWithDifferentRooms() {
        Appointment first = f.book(f.emilie, nineWithFirstDoctor, "MINOR-PROC");
        Appointment second = f.book(f.olivier, nineWithSecondDoctor, "MINOR-PROC");

        assertNotSame(room(first), room(second));
    }

    @Test
    void aRoleIsLimitedByItsCapacity() {
        f.book(f.emilie, nineWithFirstDoctor, "MINOR-PROC");
        f.book(f.olivier, nineWithSecondDoctor, "MINOR-PROC");
        TimeSlot third = f.slot(f.cardiologist, Iteration3Fixture.DAY, 9);
        f.clinic.booking().recordReferral(f.nadia.getPatientId(), "Cardiology", "Dr. Referrer", "Palpitations");

        BookingException e = assertThrows(BookingException.class, () -> f.book(f.nadia, third, "MINOR-PROC"));

        assertEquals(FailureReason.RESOURCE_UNAVAILABLE, e.getReason());
    }

    @Test
    void backToBackAppointmentsDoNotConflict() {
        TimeSlot nineThirty = f.clinic.getAvailability().addSlot(f.secondFamilyDoctor, Iteration3Fixture.DAY,
                java.time.LocalTime.of(9, 30), java.time.LocalTime.of(10, 0));
        f.book(f.emilie, nineWithFirstDoctor, "ECG");

        Appointment next = f.book(f.olivier, nineThirty, "ECG");

        assertEquals(AppointmentStatus.CONFIRMED, next.getStatus());
    }

    @Test
    void cancellingReleasesTheResources() {
        Appointment a = f.book(f.emilie, nineWithFirstDoctor, "ECG");
        f.clinic.booking().cancelAppointment(a.getAppointmentId());

        Appointment other = f.book(f.olivier, nineWithSecondDoctor, "ECG");

        assertEquals(AppointmentStatus.CONFIRMED, other.getStatus());
        assertTrue(f.clinic.getResourceSchedule().forAppointment(a).isEmpty());
    }

    @Test
    void aSecondRequestLosesAtConfirmationWhenTheResourceWasTakenMeanwhile() {
        Appointment first = f.clinic.booking().requestAppointment(f.emilie.getPatientId(),
                nineWithFirstDoctor.getSlotId(), BookingChannel.PHONE, "ECG");
        Appointment second = f.clinic.booking().requestAppointment(f.olivier.getPatientId(),
                nineWithSecondDoctor.getSlotId(), BookingChannel.PHONE, "ECG");
        f.clinic.booking().confirmAppointment(first.getAppointmentId());

        BookingException e = assertThrows(BookingException.class,
                () -> f.clinic.booking().confirmAppointment(second.getAppointmentId()));

        assertEquals(FailureReason.RESOURCE_UNAVAILABLE, e.getReason());
        assertEquals(AppointmentStatus.CANCELLED, second.getStatus());
    }

    private Object room(Appointment appointment) {
        return f.clinic.getResourceSchedule().forAppointment(appointment).stream()
                .filter(x -> x.getResource() != null).findFirst().orElseThrow().getResource();
    }
}
