package ats.persistence;

import ats.domain.Appointment;
import ats.domain.AppointmentStatus;
import ats.domain.BookingChannel;
import ats.domain.Patient;
import ats.domain.Referral;
import ats.domain.ServiceType;
import ats.domain.TimeSlot;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/** Maps appointments to and from SQLite rows. */
public final class AppointmentMapper {
    private final Database database;

    public AppointmentMapper(Database database) {
        this.database = Objects.requireNonNull(database);
    }

    public List<Appointment> findAll(Map<String, Patient> patientsById,
                                     Map<String, TimeSlot> slotsById,
                                     Map<String, Referral> referralsById) {
        return findAll(patientsById, slotsById, referralsById,
                Map.of(ServiceType.GENERAL_CONSULTATION.getCode(), ServiceType.GENERAL_CONSULTATION));
    }

    public List<Appointment> findAll(Map<String, Patient> patientsById,
                                     Map<String, TimeSlot> slotsById,
                                     Map<String, Referral> referralsById,
                                     Map<String, ServiceType> servicesByCode) {
        Objects.requireNonNull(servicesByCode);
        Objects.requireNonNull(patientsById);
        Objects.requireNonNull(slotsById);
        Objects.requireNonNull(referralsById);
        String sql = """
                SELECT appointment_id, patient_id, slot_id, channel, referral_id, status,
                       service_code, additional_notes
                FROM appointments
                ORDER BY appointment_id
                """;
        try (Connection connection = database.openConnection();
             PreparedStatement statement = connection.prepareStatement(sql);
             ResultSet rows = statement.executeQuery()) {
            List<Appointment> appointments = new ArrayList<>();
            while (rows.next()) {
                String appointmentId = rows.getString("appointment_id");
                Patient patient = require(patientsById, rows.getString("patient_id"), "patient", appointmentId);
                TimeSlot slot = require(slotsById, rows.getString("slot_id"), "availability slot", appointmentId);
                String referralId = rows.getString("referral_id");
                Referral referral = referralId == null
                        ? null
                        : require(referralsById, referralId, "referral", appointmentId);
                appointments.add(Appointment.restore(
                        appointmentId,
                        patient,
                        slot,
                        BookingChannel.valueOf(rows.getString("channel")),
                        referral,
                        AppointmentStatus.valueOf(rows.getString("status")),
                        require(servicesByCode, rows.getString("service_code"), "service type", appointmentId),
                        rows.getString("additional_notes")));
            }
            return appointments;
        } catch (SQLException e) {
            throw new PersistenceException("Cannot load appointments from SQLite", e);
        }
    }

    public void insert(Appointment appointment) {
        String sql = """
                INSERT INTO appointments(appointment_id, patient_id, slot_id, channel, referral_id, status,
                                         service_code, additional_notes)
                VALUES(?, ?, ?, ?, ?, ?, ?, ?)
                """;
        try (Connection connection = database.openConnection();
             PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setString(1, appointment.getAppointmentId());
            statement.setString(2, appointment.getPatient().getPatientId());
            statement.setString(3, appointment.getRequestedSlot().getSlotId());
            statement.setString(4, appointment.getChannel().name());
            if (appointment.getReferral() == null) {
                statement.setNull(5, java.sql.Types.VARCHAR);
            } else {
                statement.setString(5, appointment.getReferral().getReferralId());
            }
            statement.setString(6, appointment.getStatus().name());
            statement.setString(7, appointment.getServiceType().getCode());
            statement.setString(8, appointment.getAdditionalNotes());
            statement.executeUpdate();
        } catch (SQLException e) {
            throw new PersistenceException(
                    "Cannot save appointment " + appointment.getAppointmentId() + " to SQLite", e);
        }
    }

    public void update(Appointment appointment) {
        String sql = "UPDATE appointments SET status = ?, additional_notes = ? WHERE appointment_id = ?";
        try (Connection connection = database.openConnection();
             PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setString(1, appointment.getStatus().name());
            statement.setString(2, appointment.getAdditionalNotes());
            statement.setString(3, appointment.getAppointmentId());
            if (statement.executeUpdate() != 1) {
                throw new PersistenceException(
                        "Cannot update appointment " + appointment.getAppointmentId() + ": record was not found",
                        new IllegalStateException("Appointment row missing"));
            }
        } catch (SQLException e) {
            throw new PersistenceException(
                    "Cannot update appointment " + appointment.getAppointmentId() + " in SQLite", e);
        }
    }

    private static <T> T require(Map<String, T> values, String id, String type, String appointmentId) {
        T value = values.get(id);
        if (value == null) {
            throw new PersistenceException(
                    "No " + type + " " + id + " for persisted appointment " + appointmentId,
                    new IllegalStateException(type + " not found in loaded data"));
        }
        return value;
    }
}
