package ats.persistence;

import ats.domain.Appointment;
import ats.domain.Resource;
import ats.domain.ResourceAllocation;
import ats.domain.ResourceType;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/** Maps resource allocations to and from SQLite rows. */
public final class ResourceAllocationMapper {
    private final Database database;

    public ResourceAllocationMapper(Database database) {
        this.database = Objects.requireNonNull(database);
    }

    public List<ResourceAllocation> findAll(Map<String, Appointment> appointmentsById,
                                            Map<String, ResourceType> typesByCode,
                                            Map<String, Resource> resourcesById) {
        String sql = """
                SELECT appointment_id, type_code, resource_id, quantity
                FROM resource_allocations
                ORDER BY allocation_id
                """;
        try (Connection connection = database.openConnection();
             PreparedStatement statement = connection.prepareStatement(sql);
             ResultSet rows = statement.executeQuery()) {
            List<ResourceAllocation> allocations = new ArrayList<>();
            while (rows.next()) {
                String appointmentId = rows.getString("appointment_id");
                String resourceId = rows.getString("resource_id");
                allocations.add(new ResourceAllocation(
                        require(appointmentsById, appointmentId, "appointment", appointmentId),
                        require(typesByCode, rows.getString("type_code"), "resource type", appointmentId),
                        resourceId == null ? null : require(resourcesById, resourceId, "resource", appointmentId),
                        rows.getInt("quantity")));
            }
            return allocations;
        } catch (SQLException e) {
            throw new PersistenceException("Cannot load resource allocations from SQLite", e);
        }
    }

    public void insert(ResourceAllocation allocation) {
        String sql = "INSERT INTO resource_allocations(appointment_id, type_code, resource_id, quantity) VALUES(?, ?, ?, ?)";
        try (Connection connection = database.openConnection();
             PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setString(1, allocation.getAppointment().getAppointmentId());
            statement.setString(2, allocation.getResourceType().getCode());
            if (allocation.getResource() == null) {
                statement.setNull(3, java.sql.Types.VARCHAR);
            } else {
                statement.setString(3, allocation.getResource().getResourceId());
            }
            statement.setInt(4, allocation.getQuantity());
            statement.executeUpdate();
        } catch (SQLException e) {
            throw new PersistenceException("Cannot save resource allocation for "
                    + allocation.getAppointment().getAppointmentId() + " to SQLite", e);
        }
    }

    public void deleteFor(Appointment appointment) {
        String sql = "DELETE FROM resource_allocations WHERE appointment_id = ?";
        try (Connection connection = database.openConnection();
             PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setString(1, appointment.getAppointmentId());
            statement.executeUpdate();
        } catch (SQLException e) {
            throw new PersistenceException("Cannot release resources of "
                    + appointment.getAppointmentId() + " in SQLite", e);
        }
    }

    private static <T> T require(Map<String, T> values, String id, String type, String appointmentId) {
        T value = values.get(id);
        if (value == null) {
            throw new PersistenceException(
                    "No " + type + " " + id + " for persisted resource allocation of " + appointmentId,
                    new IllegalStateException(type + " not found in loaded data"));
        }
        return value;
    }
}
