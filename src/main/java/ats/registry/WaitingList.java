package ats.registry;

import ats.domain.Appointment;
import ats.domain.HealthcareProfessional;
import ats.domain.OfferOutcome;
import ats.domain.Patient;
import ats.domain.SlotOffer;
import ats.domain.TimeSlot;
import ats.domain.WaitingListEntry;
import ats.persistence.WaitingListMapper;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;

/** Store of waiting-list entries and slot offers; expert on the order of the list (B2, B4). */
public class WaitingList {
    /** Priority order: 1 first, ties broken by who asked first (B2). */
    public static final Comparator<WaitingListEntry> BY_PRIORITY = Comparator
            .comparingInt(WaitingListEntry::getPriority)
            .thenComparing(WaitingListEntry::getRequestedOn)
            .thenComparing(WaitingListEntry::getEntryId);

    private final List<WaitingListEntry> entries = new ArrayList<>();
    private final List<SlotOffer> offers = new ArrayList<>();
    private final WaitingListMapper mapper;
    private int nextEntryId = 1;
    private int nextOfferId = 1;

    public WaitingList() {
        mapper = null;
    }

    public WaitingList(WaitingListMapper mapper, PatientRegistry patients, ProfessionalRegistry professionals,
                       AvailabilityCatalog availability, AppointmentBook appointments) {
        this.mapper = Objects.requireNonNull(mapper);
        Map<String, Patient> patientsById = new HashMap<>();
        patients.all().forEach(p -> patientsById.put(p.getPatientId(), p));
        Map<String, HealthcareProfessional> professionalsById = new HashMap<>();
        professionals.all().forEach(p -> professionalsById.put(p.getProfessionalId(), p));
        Map<String, TimeSlot> slotsById = new HashMap<>();
        availability.all().forEach(s -> slotsById.put(s.getSlotId(), s));
        Map<String, Appointment> appointmentsById = new HashMap<>();
        appointments.all().forEach(a -> appointmentsById.put(a.getAppointmentId(), a));
        Map<String, WaitingListEntry> entriesById = new HashMap<>();
        for (WaitingListEntry entry : mapper.findEntries(patientsById, professionalsById)) {
            entries.add(entry);
            entriesById.put(entry.getEntryId(), entry);
            nextEntryId = Math.max(nextEntryId, numericSuffix(entry.getEntryId()) + 1);
        }
        for (SlotOffer offer : mapper.findOffers(entriesById, slotsById, appointmentsById)) {
            offers.add(offer);
            nextOfferId = Math.max(nextOfferId, numericSuffix(offer.getOfferId()) + 1);
        }
    }

    public WaitingListEntry add(Patient patient, HealthcareProfessional professional, String specialty,
                                LocalDate earliestDate, LocalDate latestDate, int priority, LocalDateTime requestedOn) {
        WaitingListEntry entry = new WaitingListEntry(String.format("W%04d", nextEntryId), patient, professional,
                specialty, earliestDate, latestDate, priority, requestedOn);
        if (mapper != null) {
            mapper.insert(entry);
        }
        entries.add(entry);
        nextEntryId++;
        return entry;
    }

    public void update(WaitingListEntry entry) {
        if (mapper != null) {
            mapper.update(entry);
        }
    }

    public SlotOffer recordOffer(WaitingListEntry entry, TimeSlot slot, LocalDateTime offeredAt, OfferOutcome outcome) {
        SlotOffer offer = new SlotOffer(String.format("O%04d", nextOfferId), entry, slot, offeredAt, outcome);
        if (mapper != null) {
            mapper.insert(offer);
        }
        offers.add(offer);
        nextOfferId++;
        return offer;
    }

    public void update(SlotOffer offer) {
        if (mapper != null) {
            mapper.update(offer);
        }
    }

    public Optional<WaitingListEntry> findById(String entryId) {
        return entries.stream().filter(e -> e.getEntryId().equalsIgnoreCase(entryId.trim())).findFirst();
    }

    /** Is the patient already waiting for this same target? (B1) */
    public boolean isWaitingFor(Patient patient, HealthcareProfessional professional, String specialty) {
        return entries.stream().anyMatch(e -> e.isWaiting() && e.getPatient() == patient
                && e.hasSameTarget(professional, specialty));
    }

    /** Waiting entries whose target and date range match the slot, in priority order (B2 rules 1-3). */
    public List<WaitingListEntry> waitingFor(TimeSlot slot) {
        return entries.stream().filter(e -> e.isWaiting() && e.matches(slot)).sorted(BY_PRIORITY).toList();
    }

    /** The patient's accepted, not yet used offer for this slot, if any (B3). */
    public Optional<SlotOffer> acceptedOffer(Patient patient, TimeSlot slot) {
        return offers.stream()
                .filter(o -> o.getOutcome() == OfferOutcome.ACCEPTED && o.getAppointment() == null
                        && o.getSlot() == slot && o.getEntry().getPatient() == patient && o.getEntry().isWaiting())
                .findFirst();
    }

    /** Waiting entries, optionally for one professional or one specialty, in priority order. */
    public List<WaitingListEntry> waiting(HealthcareProfessional professional, String specialty) {
        boolean everything = professional == null && (specialty == null || specialty.isBlank());
        return entries.stream()
                .filter(WaitingListEntry::isWaiting)
                .filter(e -> everything || e.hasSameTarget(professional, specialty))
                .sorted(BY_PRIORITY)
                .toList();
    }

    public List<WaitingListEntry> entries() { return Collections.unmodifiableList(entries); }
    public List<SlotOffer> offers() { return Collections.unmodifiableList(offers); }

    private static int numericSuffix(String id) {
        return Integer.parseInt(id.substring(1));
    }
}
