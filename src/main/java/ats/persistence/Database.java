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
        Connection connection = null;
        try {
            connection = DriverManager.getConnection(jdbcUrl);
            try (Statement statement = connection.createStatement()) {
                statement.execute("PRAGMA foreign_keys = ON");
            }
            return connection;
        } catch (SQLException e) {
            if (connection != null) {
                try {
                    connection.close();
                } catch (SQLException closeError) {
                    e.addSuppressed(closeError);
                }
            }
            throw new PersistenceException("Cannot connect to SQLite database " + file, e);
        }
    }

    /** Creates the persistence schema if this is the first application run. */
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
            statement.executeUpdate("""
                    CREATE TABLE IF NOT EXISTS healthcare_professionals (
                        professional_id TEXT PRIMARY KEY,
                        first_name TEXT NOT NULL,
                        last_name TEXT NOT NULL,
                        title TEXT NOT NULL,
                        specialty TEXT NOT NULL
                    )
                    """);
            statement.executeUpdate("""
                    CREATE TABLE IF NOT EXISTS availability_slots (
                        slot_id TEXT PRIMARY KEY,
                        professional_id TEXT NOT NULL
                            REFERENCES healthcare_professionals(professional_id),
                        slot_date TEXT NOT NULL,
                        start_time TEXT NOT NULL,
                        end_time TEXT NOT NULL,
                        UNIQUE (professional_id, slot_date, start_time, end_time)
                    )
                    """);
            statement.executeUpdate("""
                    CREATE TABLE IF NOT EXISTS referrals (
                        referral_id TEXT PRIMARY KEY,
                        patient_id TEXT NOT NULL REFERENCES patients(patient_id),
                        specialty TEXT NOT NULL,
                        referring_professional_name TEXT NOT NULL,
                        clinical_reason TEXT NOT NULL,
                        issued_date TEXT NOT NULL,
                        status TEXT NOT NULL
                    )
                    """);
            statement.executeUpdate("""
                    CREATE TABLE IF NOT EXISTS appointments (
                        appointment_id TEXT PRIMARY KEY,
                        patient_id TEXT NOT NULL REFERENCES patients(patient_id),
                        slot_id TEXT NOT NULL REFERENCES availability_slots(slot_id),
                        channel TEXT NOT NULL,
                        referral_id TEXT REFERENCES referrals(referral_id),
                        status TEXT NOT NULL
                    )
                    """);
            statement.executeUpdate("""
                    CREATE TABLE IF NOT EXISTS activity_log (
                        entry_id INTEGER PRIMARY KEY AUTOINCREMENT,
                        timestamp TEXT NOT NULL,
                        operation TEXT NOT NULL,
                        outcome TEXT NOT NULL,
                        detail TEXT NOT NULL
                    )
                    """);
        } catch (SQLException e) {
            throw new PersistenceException("Cannot initialize SQLite schema in " + file, e);
        }
    }
}
