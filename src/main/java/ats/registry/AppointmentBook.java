package ats.registry;

import ats.domain.Appointment;
import ats.domain.BookingChannel;
import ats.domain.Patient;
import ats.domain.Referral;
import ats.domain.ServiceType;
import ats.domain.TimeSlot;
import ats.persistence.AppointmentMapper;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;

/** In-memory store of appointments; creator of Appointment and expert on patient double-booking. */
public class AppointmentBook {
    private final List<Appointment> appointments = new ArrayList<>();
    private final AppointmentMapper mapper;
    private int nextId = 1;

    public AppointmentBook() {
        mapper = null;
    }

    public AppointmentBook(AppointmentMapper mapper, PatientRegistry patients,
                           AvailabilityCatalog availability, ReferralRegistry referrals) {
        this(mapper, patients, availability, referrals, new ResourceCatalog());
    }

    public AppointmentBook(AppointmentMapper mapper, PatientRegistry patients,
                           AvailabilityCatalog availability, ReferralRegistry referrals, ResourceCatalog catalog) {
        this.mapper = Objects.requireNonNull(mapper);
        Map<String, ServiceType> servicesByCode = new HashMap<>();
        for (ServiceType service : catalog.serviceTypes()) {
            servicesByCode.put(service.getCode(), service);
        }
        Map<String, Patient> patientsById = new HashMap<>();
        for (Patient patient : patients.all()) {
            patientsById.put(patient.getPatientId(), patient);
        }
        Map<String, TimeSlot> slotsById = new HashMap<>();
        for (TimeSlot slot : availability.all()) {
            slotsById.put(slot.getSlotId(), slot);
        }
        Map<String, Referral> referralsById = new HashMap<>();
        for (Referral referral : referrals.all()) {
            referralsById.put(referral.getReferralId(), referral);
        }
        for (Appointment appointment : mapper.findAll(patientsById, slotsById, referralsById, servicesByCode)) {
            appointments.add(appointment);
            nextId = Math.max(nextId, numericSuffix(appointment.getAppointmentId()) + 1);
        }
    }

    /** Creates a REQUESTED appointment. It holds no slot until it is confirmed. */
    public Appointment create(Patient patient, TimeSlot slot, BookingChannel channel, Referral referral) {
        return create(patient, slot, channel, referral, ServiceType.GENERAL_CONSULTATION);
    }

    /** Creates a REQUESTED appointment for the given kind of service. */
    public Appointment create(Patient patient, TimeSlot slot, BookingChannel channel, Referral referral,
                              ServiceType serviceType) {
        Appointment appointment = new Appointment(String.format("A%05d", nextId), patient, slot, channel, referral,
                serviceType);
        if (mapper != null) {
            mapper.insert(appointment);
        }
        appointments.add(appointment);
        nextId++;
        return appointment;
    }

    public void update(Appointment appointment) {
        if (mapper != null) {
            mapper.update(appointment);
        }
    }

    public Optional<Appointment> findById(String appointmentId) {
        return appointments.stream().filter(a -> a.getAppointmentId().equalsIgnoreCase(appointmentId.trim())).findFirst();
    }

    /** A2 rule 3: does the patient already have a slot-occupying appointment overlapping this slot? */
    public boolean patientHasOverlap(Patient patient, TimeSlot slot) {
        return appointments.stream().anyMatch(a -> a.getPatient() == patient
                && a.getStatus().occupiesSlot()
                && a.getRequestedSlot() != slot
                && a.getRequestedSlot().overlaps(slot));
    }

    /**
     * Booked appointments on or after a date: every status except REQUESTED (not booked yet),
     * CANCELLED and NO_SHOW. Used by the calendar export (Iteration III).
     */
    public List<Appointment> bookedFrom(java.time.LocalDate from) {
        return appointments.stream()
                .filter(a -> a.getStatus().isBooked())
                .filter(a -> !a.getRequestedSlot().getDate().isBefore(from))
                .sorted(java.util.Comparator.comparing((Appointment a) -> a.getRequestedSlot().getStartDateTime())
                        .thenComparing(Appointment::getAppointmentId))
                .toList();
    }

    public List<Appointment> forPatient(Patient patient) {
        return appointments.stream().filter(a -> a.getPatient() == patient).toList();
    }

    public List<Appointment> all() {
        return Collections.unmodifiableList(appointments);
    }

    private static int numericSuffix(String id) {
        return Integer.parseInt(id.substring(1));
    }
}
