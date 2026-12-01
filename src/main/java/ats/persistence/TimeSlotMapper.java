package ats.persistence;

import ats.domain.HealthcareProfessional;
import ats.domain.TimeSlot;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/** Maps availability slots to and from SQLite rows. */
public final class TimeSlotMapper {
    private final Database database;

    public TimeSlotMapper(Database database) {
        this.database = Objects.requireNonNull(database);
    }

    public List<TimeSlot> findAll(Map<String, HealthcareProfessional> professionalsById) {
        Objects.requireNonNull(professionalsById);
        String sql = """
                SELECT slot_id, professional_id, slot_date, start_time, end_time
                FROM availability_slots
                ORDER BY slot_date, start_time, slot_id
                """;
        try (Connection connection = database.openConnection();
             PreparedStatement statement = connection.prepareStatement(sql);
             ResultSet rows = statement.executeQuery()) {
            List<TimeSlot> slots = new ArrayList<>();
            while (rows.next()) {
                String professionalId = rows.getString("professional_id");
                HealthcareProfessional professional = professionalsById.get(professionalId);
                if (professional == null) {
                    throw new PersistenceException(
                            "No healthcare professional " + professionalId + " for persisted slot "
                                    + rows.getString("slot_id"),
                            new IllegalStateException("Professional not found in loaded professionals"));
                }
                slots.add(new TimeSlot(
                        rows.getString("slot_id"),
                        professional,
                        java.time.LocalDate.parse(rows.getString("slot_date")),
                        java.time.LocalTime.parse(rows.getString("start_time")),
                        java.time.LocalTime.parse(rows.getString("end_time"))));
            }
            return slots;
        } catch (SQLException e) {
            throw new PersistenceException("Cannot load availability slots from SQLite", e);
        }
    }

    public void insert(TimeSlot slot) {
        String sql = """
                INSERT INTO availability_slots(slot_id, professional_id, slot_date, start_time, end_time)
                VALUES(?, ?, ?, ?, ?)
                """;
        try (Connection connection = database.openConnection();
             PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setString(1, slot.getSlotId());
            statement.setString(2, slot.getProfessional().getProfessionalId());
            statement.setString(3, slot.getDate().toString());
            statement.setString(4, slot.getStart().toString());
            statement.setString(5, slot.getEnd().toString());
            statement.executeUpdate();
        } catch (SQLException e) {
            throw new PersistenceException("Cannot save availability slot " + slot.getSlotId() + " to SQLite", e);
        }
    }
}
