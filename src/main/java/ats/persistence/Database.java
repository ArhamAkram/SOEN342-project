package ats.persistence;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.Objects;

/** SQLite data source: owns the database location, connections, and initial schema. */
public final class Database {
    private final Path file;
    private final String jdbcUrl;

    public Database(Path file) {
        this.file = Objects.requireNonNull(file).toAbsolutePath().normalize();
        this.jdbcUrl = "jdbc:sqlite:" + this.file;
        Path parent = this.file.getParent();
        try {
            if (parent != null) {
                Files.createDirectories(parent);
            }
        } catch (IOException e) {
            throw new PersistenceException("Cannot create database directory for " + this.file, e);
        }
    }

    public Connection openConnection() {
        try {
            return DriverManager.getConnection(jdbcUrl);
        } catch (SQLException e) {
            throw new PersistenceException("Cannot connect to SQLite database " + file, e);
        }
    }

    /** Creates the patient table if this is the first application run. */
    public void initializeSchema() {
        try (Connection connection = openConnection();
             Statement statement = connection.createStatement()) {
            statement.executeUpdate("""
                    CREATE TABLE IF NOT EXISTS patients (
                        patient_id TEXT PRIMARY KEY,
                        first_name TEXT NOT NULL,
                        last_name TEXT NOT NULL,
                        telephone TEXT NOT NULL,
                        ramq_number TEXT UNIQUE
                    )
                    """);
        } catch (SQLException e) {
            throw new PersistenceException("Cannot initialize SQLite schema in " + file, e);
        }
    }
}
