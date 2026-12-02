package ats.persistence;

import ats.Clinic;
import ats.domain.AppointmentStatus;
import ats.domain.BookingChannel;
import ats.domain.HealthcareProfessional;
import ats.domain.Patient;
import ats.domain.ReferralStatus;
import ats.domain.TimeSlot;
import ats.registry.PatientRegistry;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.ZoneOffset;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PersistenceTest {
    @TempDir
    Path temporaryDirectory;

    @Test
    void persistsPatientsProfessionalsAndSlotsWithTheirRelationship() {
        Database database = new Database(temporaryDirectory.resolve("clinic.sqlite"));
        database.initializeSchema();

        PatientMapper patientMapper = new PatientMapper(database);
        HealthcareProfessionalMapper professionalMapper = new HealthcareProfessionalMapper(database);
        TimeSlotMapper timeSlotMapper = new TimeSlotMapper(database);

        Patient patient = new Patient("P0001", "Alex", "Patient", "514-555-0101", "abc123");
        HealthcareProfessional professional = new HealthcareProfessional(
                "H001", "Sam", "Doctor", "Dr.", "Family Medicine");
        TimeSlot slot = new TimeSlot("S00001", professional,
                LocalDate.of(2026, 12, 1), LocalTime.of(9, 0), LocalTime.of(9, 30));

        patientMapper.insert(patient);
        professionalMapper.insert(professional);
        timeSlotMapper.insert(slot);

        Patient loadedPatient = patientMapper.findAll().get(0);
        HealthcareProfessional loadedProfessional = professionalMapper.findAll().get(0);
        Map<String, HealthcareProfessional> professionalsById = professionalMapper.findAll().stream()
                .collect(Collectors.toMap(HealthcareProfessional::getProfessionalId, Function.identity()));
        TimeSlot loadedSlot = timeSlotMapper.findAll(professionalsById).get(0);

        assertEquals(patient.getPatientId(), loadedPatient.getPatientId());
        assertEquals(patient.getFirstName(), loadedPatient.getFirstName());
        assertEquals(patient.getLastName(), loadedPatient.getLastName());
        assertEquals(patient.getTelephone(), loadedPatient.getTelephone());
        assertEquals(patient.getRamqNumber(), loadedPatient.getRamqNumber());

        assertEquals(professional.getProfessionalId(), loadedProfessional.getProfessionalId());
        assertEquals(professional.getFirstName(), loadedProfessional.getFirstName());
        assertEquals(professional.getLastName(), loadedProfessional.getLastName());
        assertEquals(professional.getTitle(), loadedProfessional.getTitle());
        assertEquals(professional.getSpecialty(), loadedProfessional.getSpecialty());

        assertEquals(slot.getSlotId(), loadedSlot.getSlotId());
        assertEquals(slot.getDate(), loadedSlot.getDate());
        assertEquals(slot.getStart(), loadedSlot.getStart());
        assertEquals(slot.getEnd(), loadedSlot.getEnd());
        assertSame(professionalsById.get(professional.getProfessionalId()), loadedSlot.getProfessional());
    }

    @Test
    void patientRegistryLoadsPatientsAndContinuesIds() {
        Database database = new Database(temporaryDirectory.resolve("registry.sqlite"));
        database.initializeSchema();
        PatientMapper mapper = new PatientMapper(database);

        PatientRegistry firstRun = new PatientRegistry(mapper);
        Patient saved = firstRun.register("Alex", "Patient", "514-555-0101", null);

        PatientRegistry secondRun = new PatientRegistry(mapper);
        assertEquals(saved.getPatientId(), secondRun.searchByName("Alex").get(0).getPatientId());
        assertEquals("P0002", secondRun.register("Jamie", "Patient", "514-555-0102", null).getPatientId());
    }

    @Test
    void persistsReferralsAppointmentsAndActivityLogAcrossClinicRestart() {
        Database database = new Database(temporaryDirectory.resolve("clinic-use-cases.sqlite"));
        database.initializeSchema();
        Clock clock = Clock.fixed(
                LocalDateTime.of(2026, 12, 1, 8, 0).toInstant(ZoneOffset.UTC),
                ZoneOffset.UTC);

        Clinic firstRun = persistentClinic(database, clock);
        Patient patient = firstRun.booking().registerPatient("Alex", "Patient", "514-555-0101", null);
        HealthcareProfessional professional = firstRun.availability()
                .registerProfessional("Sam", "Doctor", "Dr.", "Cardiology");
        TimeSlot slot = firstRun.getAvailability().addSlot(professional,
                LocalDate.of(2026, 12, 2), LocalTime.of(9, 0), LocalTime.of(9, 30));
        var referral = firstRun.booking().recordReferral(
                patient.getPatientId(), "Cardiology", "Dr. Referrer", "Consultation needed");
        referral.setStatus(ReferralStatus.ACCEPTED);
        firstRun.getReferrals().update(referral);
        var appointment = firstRun.booking().requestAppointment(
                patient.getPatientId(), slot.getSlotId(), BookingChannel.PHONE);
        firstRun.booking().confirmAppointment(appointment.getAppointmentId());

        Clinic secondRun = persistentClinic(database, clock);
        var loadedReferral = secondRun.getReferrals().all().get(0);
        var loadedAppointment = secondRun.getAppointments()
                .findById(appointment.getAppointmentId()).orElseThrow();
        var loadedSlot = secondRun.getAvailability().findById(slot.getSlotId()).orElseThrow();

        assertEquals(ReferralStatus.ACCEPTED, loadedReferral.getStatus());
        assertEquals(patient.getPatientId(), loadedReferral.getPatient().getPatientId());
        assertEquals(AppointmentStatus.CONFIRMED, loadedAppointment.getStatus());
        assertSame(loadedReferral, loadedAppointment.getReferral());
        assertTrue(loadedSlot.isBooked());
        assertTrue(secondRun.getActivityLog().entries().stream()
                .anyMatch(entry -> entry.operation().equals("confirmAppointment")));

        secondRun.booking().cancelAppointment(appointment.getAppointmentId());
        Clinic thirdRun = persistentClinic(database, clock);
        assertEquals(AppointmentStatus.CANCELLED, thirdRun.getAppointments()
                .findById(appointment.getAppointmentId()).orElseThrow().getStatus());
        assertFalse(thirdRun.getAvailability().findById(slot.getSlotId()).orElseThrow().isBooked());
        assertTrue(thirdRun.getActivityLog().entries().stream()
                .anyMatch(entry -> entry.operation().equals("cancelAppointment")));
    }

    private static Clinic persistentClinic(Database database, Clock clock) {
        return new Clinic(clock,
                new PatientMapper(database),
                new HealthcareProfessionalMapper(database),
                new TimeSlotMapper(database),
                new ReferralMapper(database),
                new AppointmentMapper(database),
                new ActivityLogMapper(database));
    }
}
