package ats.controller;

import ats.domain.Appointment;
import ats.domain.OfferOutcome;
import ats.domain.RemovalReason;
import ats.domain.TimeSlot;
import ats.domain.WaitingListEntry;
import ats.domain.WaitlistStatus;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** UC-19 to UC-22 (Iteration II assumptions B1 to B5). */
class WaitingListControllerTest {
    private Iteration3Fixture f;
    private WaitingListController waiting;
    private TimeSlot onlySlot;
    private Appointment booked;
    private String doctorId;

    @BeforeEach
    void setUp() {
        f = new Iteration3Fixture();
        waiting = f.clinic.waitingList();
        doctorId = f.familyDoctor.getProfessionalId();
        onlySlot = f.slot(f.familyDoctor, Iteration3Fixture.DAY, 9);
        booked = f.book(f.emilie, onlySlot); // the professional now has no free slot
    }

    @Test
    void aPatientJoinsWhenTheProfessionalHasNoFreeSlot() {
        WaitingListEntry entry = waiting.addToWaitingList(f.olivier.getPatientId(), doctorId, null, null, null, null);

        assertEquals(WaitlistStatus.WAITING, entry.getStatus());
        assertEquals(WaitingListEntry.NORMAL_PRIORITY, entry.getPriority());
        assertFalse(onlySlot.getBookedBy() != booked, "joining the list books nothing");
    }

    @Test
    void joiningIsRefusedWhileASlotIsAvailable() {
        f.slot(f.familyDoctor, Iteration3Fixture.DAY, 10);

        BookingException e = assertThrows(BookingException.class,
                () -> waiting.addToWaitingList(f.olivier.getPatientId(), doctorId, null, null, null, null));

        assertEquals(FailureReason.SLOT_AVAILABLE, e.getReason());
        assertTrue(f.clinic.getWaitingList().entries().isEmpty());
    }

    @Test
    void exactlyOneTargetIsRequired() {
        assertEquals(FailureReason.INVALID_TARGET, assertThrows(BookingException.class,
                () -> waiting.addToWaitingList(f.olivier.getPatientId(), null, null, null, null, null)).getReason());
        assertEquals(FailureReason.INVALID_TARGET, assertThrows(BookingException.class,
                () -> waiting.addToWaitingList(f.olivier.getPatientId(), doctorId, "Family Medicine", null, null, null))
                .getReason());
    }

    @Test
    void aPatientCannotWaitTwiceForTheSameTarget() {
        waiting.addToWaitingList(f.olivier.getPatientId(), doctorId, null, null, null, null);

        BookingException e = assertThrows(BookingException.class,
                () -> waiting.addToWaitingList(f.olivier.getPatientId(), doctorId, null, null, null, null));

        assertEquals(FailureReason.ALREADY_WAITING, e.getReason());
    }

    @Test
    void eligibleEntriesAreListedByPriorityThenByRequestOrder() {
        WaitingListEntry normalFirst = waiting.addToWaitingList(f.olivier.getPatientId(), doctorId, null, null, null, null);
        WaitingListEntry urgent = waiting.addToWaitingList(f.nadia.getPatientId(), doctorId, null, null, null, 1);
        f.clinic.booking().cancelAppointment(booked.getAppointmentId());

        List<WaitingListEntry> eligible = waiting.getEligibleEntries(onlySlot.getSlotId());

        assertEquals(List.of(urgent, normalFirst), eligible);
    }

    @Test
    void anEntryOutsideItsDateRangeOrForAnotherTargetIsNotEligible() {
        LocalDate later = Iteration3Fixture.DAY.plusDays(7);
        waiting.addToWaitingList(f.olivier.getPatientId(), doctorId, null, later, null, null);
        waiting.addToWaitingList(f.nadia.getPatientId(), null, "Cardiology", null, null, null);
        f.clinic.booking().cancelAppointment(booked.getAppointmentId());

        assertTrue(waiting.getEligibleEntries(onlySlot.getSlotId()).isEmpty());
    }

    @Test
    void aSpecialtyEntryMatchesAnyProfessionalOfThatSpecialty() {
        TimeSlot other = f.slot(f.secondFamilyDoctor, Iteration3Fixture.DAY, 11);
        Appointment otherBooking = f.book(f.nadia, other);
        WaitingListEntry entry = waiting.addToWaitingList(f.olivier.getPatientId(), null, "family medicine", null, null, null);
        f.clinic.booking().cancelAppointment(otherBooking.getAppointmentId());

        assertEquals(List.of(entry), waiting.getEligibleEntries(other.getSlotId()));
    }

    @Test
    void anAcceptedOfferBookedThroughTheNormalOperationsClosesTheEntry() {
        WaitingListEntry entry = waiting.addToWaitingList(f.olivier.getPatientId(), doctorId, null, null, null, null);
        f.clinic.booking().cancelAppointment(booked.getAppointmentId());
        var offer = waiting.recordOfferOutcome(entry.getEntryId(), onlySlot.getSlotId(), OfferOutcome.ACCEPTED);
        assertFalse(onlySlot.isBooked(), "an offer holds nothing");

        Appointment fromOffer = f.book(f.olivier, onlySlot);

        assertEquals(WaitlistStatus.BOOKED, entry.getStatus());
        assertSame(fromOffer, offer.getAppointment());
        assertSame(fromOffer, onlySlot.getBookedBy());
    }

    @Test
    void aDeclinedOfferLeavesTheEntryWaitingUntilStaffRemoveIt() {
        WaitingListEntry entry = waiting.addToWaitingList(f.olivier.getPatientId(), doctorId, null, null, null, null);
        f.clinic.booking().cancelAppointment(booked.getAppointmentId());
        waiting.recordOfferOutcome(entry.getEntryId(), onlySlot.getSlotId(), OfferOutcome.DECLINED);
        assertEquals(WaitlistStatus.WAITING, entry.getStatus());

        waiting.removeFromWaitingList(entry.getEntryId(), RemovalReason.DECLINED);

        assertEquals(WaitlistStatus.REMOVED, entry.getStatus());
        assertEquals(RemovalReason.DECLINED, entry.getRemovalReason());
        assertTrue(waiting.getEligibleEntries(onlySlot.getSlotId()).isEmpty());
        assertEquals(1, f.clinic.getWaitingList().entries().size(), "removed entries are kept for the record");
    }

    @Test
    void priorityCanBeChangedAndTheChangeIsLogged() {
        WaitingListEntry entry = waiting.addToWaitingList(f.olivier.getPatientId(), doctorId, null, null, null, null);

        waiting.changePriority(entry.getEntryId(), 1);

        assertEquals(1, entry.getPriority());
        assertTrue(f.clinic.getActivityLog().entries().stream()
                .anyMatch(x -> x.operation().equals("changePriority") && x.detail().contains("3 -> 1")));
        assertEquals(FailureReason.INVALID_STATUS, assertThrows(BookingException.class,
                () -> waiting.changePriority(entry.getEntryId(), 0)).getReason());
    }
}
