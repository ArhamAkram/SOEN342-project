package ats.persistence;

import ats.domain.Patient;
import ats.domain.Referral;
import ats.domain.ReferralStatus;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/** Maps referrals to and from SQLite rows. */
public final class ReferralMapper {
    private final Database database;

    public ReferralMapper(Database database) {
        this.database = Objects.requireNonNull(database);
    }

    public List<Referral> findAll(Map<String, Patient> patientsById) {
        Objects.requireNonNull(patientsById);
        String sql = """
                SELECT referral_id, patient_id, specialty, referring_professional_name,
                       clinical_reason, issued_date, status
                FROM referrals
                ORDER BY referral_id
                """;
        try (Connection connection = database.openConnection();
             PreparedStatement statement = connection.prepareStatement(sql);
             ResultSet rows = statement.executeQuery()) {
            List<Referral> referrals = new ArrayList<>();
            while (rows.next()) {
                String patientId = rows.getString("patient_id");
                Patient patient = patientsById.get(patientId);
                if (patient == null) {
                    throw new PersistenceException(
                            "No patient " + patientId + " for persisted referral "
                                    + rows.getString("referral_id"),
                            new IllegalStateException("Patient not found in loaded patients"));
                }
                Referral referral = new Referral(
                        rows.getString("referral_id"),
                        patient,
                        rows.getString("specialty"),
                        rows.getString("referring_professional_name"),
                        rows.getString("clinical_reason"),
                        LocalDate.parse(rows.getString("issued_date")));
                referral.setStatus(ReferralStatus.valueOf(rows.getString("status")));
                referrals.add(referral);
            }
            return referrals;
        } catch (SQLException e) {
            throw new PersistenceException("Cannot load referrals from SQLite", e);
        }
    }

    public void insert(Referral referral) {
        String sql = """
                INSERT INTO referrals(referral_id, patient_id, specialty, referring_professional_name,
                                      clinical_reason, issued_date, status)
                VALUES(?, ?, ?, ?, ?, ?, ?)
                """;
        try (Connection connection = database.openConnection();
             PreparedStatement statement = connection.prepareStatement(sql)) {
            bind(statement, referral);
            statement.executeUpdate();
        } catch (SQLException e) {
            throw new PersistenceException("Cannot save referral " + referral.getReferralId() + " to SQLite", e);
        }
    }

    public void update(Referral referral) {
        String sql = "UPDATE referrals SET status = ? WHERE referral_id = ?";
        try (Connection connection = database.openConnection();
             PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setString(1, referral.getStatus().name());
            statement.setString(2, referral.getReferralId());
            if (statement.executeUpdate() != 1) {
                throw new PersistenceException(
                        "Cannot update referral " + referral.getReferralId() + ": record was not found",
                        new IllegalStateException("Referral row missing"));
            }
        } catch (SQLException e) {
            throw new PersistenceException("Cannot update referral " + referral.getReferralId() + " in SQLite", e);
        }
    }

    private static void bind(PreparedStatement statement, Referral referral) throws SQLException {
        statement.setString(1, referral.getReferralId());
        statement.setString(2, referral.getPatient().getPatientId());
        statement.setString(3, referral.getRequestedSpecialty());
        statement.setString(4, referral.getReferringProfessionalName());
        statement.setString(5, referral.getClinicalReason());
        statement.setString(6, referral.getIssuedDate().toString());
        statement.setString(7, referral.getStatus().name());
    }
}
