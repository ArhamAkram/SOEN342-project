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

    /** Adds a column to a table created by an earlier version of the application. */
    private static void addColumnIfMissing(Connection connection, String table, String column, String definition)
            throws SQLException {
        try (Statement statement = connection.createStatement();
             java.sql.ResultSet columns = statement.executeQuery("PRAGMA table_info(" + table + ")")) {
            while (columns.next()) {
                if (column.equalsIgnoreCase(columns.getString("name"))) {
                    return;
                }
            }
        }
        try (Statement statement = connection.createStatement()) {
            statement.executeUpdate("ALTER TABLE " + table + " ADD COLUMN " + column + " " + definition);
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
                        status TEXT NOT NULL,
                        requested_professional_id TEXT
                            REFERENCES healthcare_professionals(professional_id)
                    )
                    """);
            statement.executeUpdate("""
                    CREATE TABLE IF NOT EXISTS appointments (
                        appointment_id TEXT PRIMARY KEY,
                        patient_id TEXT NOT NULL REFERENCES patients(patient_id),
                        slot_id TEXT NOT NULL REFERENCES availability_slots(slot_id),
                        channel TEXT NOT NULL,
                        referral_id TEXT REFERENCES referrals(referral_id),
                        status TEXT NOT NULL,
                        service_code TEXT NOT NULL DEFAULT 'CONSULT',
                        additional_notes TEXT
                    )
                    """);
            // Databases created by the Iteration II version lack the Iteration III columns.
            addColumnIfMissing(connection, "referrals", "requested_professional_id",
                    "TEXT REFERENCES healthcare_professionals(professional_id)");
            addColumnIfMissing(connection, "appointments", "service_code", "TEXT NOT NULL DEFAULT 'CONSULT'");
            addColumnIfMissing(connection, "appointments", "additional_notes", "TEXT");
            statement.executeUpdate("""
                    CREATE TABLE IF NOT EXISTS resource_types (
                        type_code TEXT PRIMARY KEY,
                        name TEXT NOT NULL,
                        kind TEXT NOT NULL CHECK (kind IN ('ROOM', 'EQUIPMENT', 'ROLE')),
                        capacity INTEGER NOT NULL DEFAULT 0
                    )
                    """);
            statement.executeUpdate("""
                    CREATE TABLE IF NOT EXISTS resources (
                        resource_id TEXT PRIMARY KEY,
                        name TEXT NOT NULL,
                        type_code TEXT NOT NULL REFERENCES resource_types(type_code)
                    )
                    """);
            statement.executeUpdate("""
                    CREATE TABLE IF NOT EXISTS service_types (
                        service_code TEXT PRIMARY KEY,
                        name TEXT NOT NULL
                    )
                    """);
            statement.executeUpdate("""
                    CREATE TABLE IF NOT EXISTS resource_requirements (
                        service_code TEXT NOT NULL REFERENCES service_types(service_code),
                        type_code TEXT NOT NULL REFERENCES resource_types(type_code),
                        quantity INTEGER NOT NULL CHECK (quantity >= 1),
                        PRIMARY KEY (service_code, type_code)
                    )
                    """);
            statement.executeUpdate("""
                    CREATE TABLE IF NOT EXISTS resource_allocations (
                        allocation_id INTEGER PRIMARY KEY AUTOINCREMENT,
                        appointment_id TEXT NOT NULL REFERENCES appointments(appointment_id),
                        type_code TEXT NOT NULL REFERENCES resource_types(type_code),
                        resource_id TEXT REFERENCES resources(resource_id),
                        quantity INTEGER NOT NULL CHECK (quantity >= 1)
                    )
                    """);
            statement.executeUpdate("""
                    CREATE TABLE IF NOT EXISTS waiting_list_entries (
                        entry_id TEXT PRIMARY KEY,
                        patient_id TEXT NOT NULL REFERENCES patients(patient_id),
                        professional_id TEXT REFERENCES healthcare_professionals(professional_id),
                        specialty TEXT,
                        earliest_date TEXT,
                        latest_date TEXT,
                        priority INTEGER NOT NULL CHECK (priority >= 1),
                        requested_on TEXT NOT NULL,
                        status TEXT NOT NULL,
                        removal_reason TEXT,
                        CHECK ((professional_id IS NULL) <> (specialty IS NULL))
                    )
                    """);
            statement.executeUpdate("""
                    CREATE TABLE IF NOT EXISTS slot_offers (
                        offer_id TEXT PRIMARY KEY,
                        entry_id TEXT NOT NULL REFERENCES waiting_list_entries(entry_id),
                        slot_id TEXT NOT NULL REFERENCES availability_slots(slot_id),
                        offered_at TEXT NOT NULL,
                        outcome TEXT NOT NULL,
                        appointment_id TEXT REFERENCES appointments(appointment_id)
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
