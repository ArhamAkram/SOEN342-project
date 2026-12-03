package ats.domain;

import java.time.LocalDateTime;
import java.util.Objects;

/** A phone call offering a freed slot to a waitlisted patient, and its outcome (B3). */
public class SlotOffer {
    private final String offerId;
    private final WaitingListEntry entry;
    private final TimeSlot slot;
    private final LocalDateTime offeredAt;
    private final OfferOutcome outcome;
    private Appointment appointment; // set when an accepted offer leads to a confirmed appointment

    public SlotOffer(String offerId, WaitingListEntry entry, TimeSlot slot, LocalDateTime offeredAt, OfferOutcome outcome) {
        this.offerId = Objects.requireNonNull(offerId);
        this.entry = Objects.requireNonNull(entry);
        this.slot = Objects.requireNonNull(slot);
        this.offeredAt = Objects.requireNonNull(offeredAt);
        this.outcome = Objects.requireNonNull(outcome);
    }

    public String getOfferId() { return offerId; }
    public WaitingListEntry getEntry() { return entry; }
    public TimeSlot getSlot() { return slot; }
    public LocalDateTime getOfferedAt() { return offeredAt; }
    public OfferOutcome getOutcome() { return outcome; }
    public Appointment getAppointment() { return appointment; }

    public void leadsTo(Appointment appointment) {
        if (outcome != OfferOutcome.ACCEPTED) {
            throw new IllegalStateException("Only an accepted offer leads to an appointment");
        }
        this.appointment = Objects.requireNonNull(appointment);
    }

    @Override
    public String toString() {
        return offerId + " " + outcome + " " + entry.getPatient().getFullName() + " for " + slot.getSlotId();
    }
}
