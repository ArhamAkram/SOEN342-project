package ats.persistence;

import ats.domain.Patient;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/** Maps Patient objects to and from rows in the SQLite patients table. */
public final class PatientMapper {
    private final Database database;

    public PatientMapper(Database database) {
        this.database = Objects.requireNonNull(database);
    }

    public List<Patient> findAll() {
        String sql = "SELECT patient_id, first_name, last_name, telephone, ramq_number "
                + "FROM patients ORDER BY patient_id";
        try (Connection connection = database.openConnection();
             PreparedStatement statement = connection.prepareStatement(sql);
             ResultSet rows = statement.executeQuery()) {
            List<Patient> patients = new ArrayList<>();
            while (rows.next()) {
                patients.add(new Patient(
                        rows.getString("patient_id"),
                        rows.getString("first_name"),
                        rows.getString("last_name"),
                        rows.getString("telephone"),
                        rows.getString("ramq_number")));
            }
            return patients;
        } catch (SQLException e) {
            throw new PersistenceException("Cannot load patients from SQLite", e);
        }
    }

    public void insert(Patient patient) {
        String sql = "INSERT INTO patients(patient_id, first_name, last_name, telephone, ramq_number) "
                + "VALUES(?, ?, ?, ?, ?)";
        try (Connection connection = database.openConnection();
             PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setString(1, patient.getPatientId());
            statement.setString(2, patient.getFirstName());
            statement.setString(3, patient.getLastName());
            statement.setString(4, patient.getTelephone());
            statement.setString(5, patient.getRamqNumber());
            statement.executeUpdate();
        } catch (SQLException e) {
            throw new PersistenceException("Cannot save patient " + patient.getPatientId() + " to SQLite", e);
        }
    }
}
