package ats.persistence;

import ats.domain.HealthcareProfessional;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/** Maps healthcare professionals to and from SQLite rows. */
public final class HealthcareProfessionalMapper {
    private final Database database;

    public HealthcareProfessionalMapper(Database database) {
        this.database = Objects.requireNonNull(database);
    }

    public List<HealthcareProfessional> findAll() {
        String sql = """
                SELECT professional_id, first_name, last_name, title, specialty
                FROM healthcare_professionals
                ORDER BY professional_id
                """;
        try (Connection connection = database.openConnection();
             PreparedStatement statement = connection.prepareStatement(sql);
             ResultSet rows = statement.executeQuery()) {
            List<HealthcareProfessional> professionals = new ArrayList<>();
            while (rows.next()) {
                professionals.add(new HealthcareProfessional(
                        rows.getString("professional_id"),
                        rows.getString("first_name"),
                        rows.getString("last_name"),
                        rows.getString("title"),
                        rows.getString("specialty")));
            }
            return professionals;
        } catch (SQLException e) {
            throw new PersistenceException("Cannot load healthcare professionals from SQLite", e);
        }
    }

    public void insert(HealthcareProfessional professional) {
        String sql = """
                INSERT INTO healthcare_professionals(
                    professional_id, first_name, last_name, title, specialty
                ) VALUES(?, ?, ?, ?, ?)
                """;
        try (Connection connection = database.openConnection();
             PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setString(1, professional.getProfessionalId());
            statement.setString(2, professional.getFirstName());
            statement.setString(3, professional.getLastName());
            statement.setString(4, professional.getTitle());
            statement.setString(5, professional.getSpecialty());
            statement.executeUpdate();
        } catch (SQLException e) {
            throw new PersistenceException(
                    "Cannot save healthcare professional " + professional.getProfessionalId() + " to SQLite", e);
        }
    }
}
