package ats.persistence;

import ats.domain.Patient;
import ats.registry.PatientRegistry;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import static org.junit.jupiter.api.Assertions.assertEquals;

class PatientPersistenceTest {
    @TempDir
    Path temporaryDirectory;

    @Test
    void mapsPatientToSqliteAndBack() {
        Database database = new Database(temporaryDirectory.resolve("clinic.sqlite"));
        database.initializeSchema();
        PatientMapper mapper = new PatientMapper(database);
        Patient patient = new Patient("P0001", "Alex", "Patient", "514-555-0101", "abc123");

        mapper.insert(patient);

        Patient loaded = mapper.findAll().get(0);
        assertEquals(patient.getPatientId(), loaded.getPatientId());
        assertEquals(patient.getFullName(), loaded.getFullName());
        assertEquals(patient.getTelephone(), loaded.getTelephone());
        assertEquals(patient.getRamqNumber(), loaded.getRamqNumber());
    }

    @Test
    void registryLoadsSavedPatientsAndContinuesIds() {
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
