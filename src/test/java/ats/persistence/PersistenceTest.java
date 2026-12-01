package ats.persistence;

import ats.domain.HealthcareProfessional;
import ats.domain.Patient;
import ats.domain.TimeSlot;
import ats.registry.PatientRegistry;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;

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
}
