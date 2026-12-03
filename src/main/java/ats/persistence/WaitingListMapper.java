package ats.persistence;

import ats.domain.Appointment;
import ats.domain.HealthcareProfessional;
import ats.domain.OfferOutcome;
import ats.domain.Patient;
import ats.domain.RemovalReason;
import ats.domain.SlotOffer;
import ats.domain.TimeSlot;
import ats.domain.WaitingListEntry;
import ats.domain.WaitlistStatus;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/** Maps waiting-list entries and slot offers to and from SQLite rows. */
public final class WaitingListMapper {
    private final Database database;

    public WaitingListMapper(Database database) {
        this.database = Objects.requireNonNull(database);
    }

    public List<WaitingListEntry> findEntries(Map<String, Patient> patientsById,
                                              Map<String, HealthcareProfessional> professionalsById) {
        String sql = """
                SELECT entry_id, patient_id, professional_id, specialty, earliest_date, latest_date,
                       priority, requested_on, status, removal_reason
                FROM waiting_list_entries
                ORDER BY entry_id
                """;
        try (Connection connection = database.openConnection();
             PreparedStatement statement = connection.prepareStatement(sql);
             ResultSet rows = statement.executeQuery()) {
            List<WaitingListEntry> entries = new ArrayList<>();
            while (rows.next()) {
                String entryId = rows.getString("entry_id");
                String professionalId = rows.getString("professional_id");
                String removalReason = rows.getString("removal_reason");
                entries.add(WaitingListEntry.restore(
                        entryId,
                        require(patientsById, rows.getString("patient_id"), "patient", entryId),
                        professionalId == null ? null : require(professionalsById, professionalId, "professional", entryId),
                        rows.getString("specialty"),
                        date(rows.getString("earliest_date")),
                        date(rows.getString("latest_date")),
                        rows.getInt("priority"),
                        LocalDateTime.parse(rows.getString("requested_on")),
                        WaitlistStatus.valueOf(rows.getString("status")),
                        removalReason == null ? null : RemovalReason.valueOf(removalReason)));
            }
            return entries;
        } catch (SQLException e) {
            throw new PersistenceException("Cannot load the waiting list from SQLite", e);
        }
    }

    public List<SlotOffer> findOffers(Map<String, WaitingListEntry> entriesById, Map<String, TimeSlot> slotsById,
                                      Map<String, Appointment> appointmentsById) {
        String sql = """
                SELECT offer_id, entry_id, slot_id, offered_at, outcome, appointment_id
                FROM slot_offers
                ORDER BY offer_id
                """;
        try (Connection connection = database.openConnection();
             PreparedStatement statement = connection.prepareStatement(sql);
             ResultSet rows = statement.executeQuery()) {
            List<SlotOffer> offers = new ArrayList<>();
            while (rows.next()) {
                String offerId = rows.getString("offer_id");
                SlotOffer offer = new SlotOffer(
                        offerId,
                        require(entriesById, rows.getString("entry_id"), "waiting-list entry", offerId),
                        require(slotsById, rows.getString("slot_id"), "availability slot", offerId),
                        LocalDateTime.parse(rows.getString("offered_at")),
                        OfferOutcome.valueOf(rows.getString("outcome")));
                String appointmentId = rows.getString("appointment_id");
                if (appointmentId != null) {
                    offer.leadsTo(require(appointmentsById, appointmentId, "appointment", offerId));
                }
                offers.add(offer);
            }
            return offers;
        } catch (SQLException e) {
            throw new PersistenceException("Cannot load slot offers from SQLite", e);
        }
    }

    public void insert(WaitingListEntry entry) {
        String sql = """
                INSERT INTO waiting_list_entries(entry_id, patient_id, professional_id, specialty, earliest_date,
                                                 latest_date, priority, requested_on, status, removal_reason)
                VALUES(?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                """;
        try (Connection connection = database.openConnection();
             PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setString(1, entry.getEntryId());
            statement.setString(2, entry.getPatient().getPatientId());
            statement.setString(3, entry.getProfessional() == null ? null : entry.getProfessional().getProfessionalId());
            statement.setString(4, entry.getSpecialty());
            statement.setString(5, text(entry.getEarliestDate()));
            statement.setString(6, text(entry.getLatestDate()));
            statement.setInt(7, entry.getPriority());
            statement.setString(8, entry.getRequestedOn().toString());
            statement.setString(9, entry.getStatus().name());
            statement.setString(10, entry.getRemovalReason() == null ? null : entry.getRemovalReason().name());
            statement.executeUpdate();
        } catch (SQLException e) {
            throw new PersistenceException("Cannot save waiting-list entry " + entry.getEntryId() + " to SQLite", e);
        }
    }

    /** Saves what can change after creation: priority, status and removal reason. */
    public void update(WaitingListEntry entry) {
        String sql = "UPDATE waiting_list_entries SET priority = ?, status = ?, removal_reason = ? WHERE entry_id = ?";
        try (Connection connection = database.openConnection();
             PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setInt(1, entry.getPriority());
            statement.setString(2, entry.getStatus().name());
            statement.setString(3, entry.getRemovalReason() == null ? null : entry.getRemovalReason().name());
            statement.setString(4, entry.getEntryId());
            if (statement.executeUpdate() != 1) {
                throw new PersistenceException(
                        "Cannot update waiting-list entry " + entry.getEntryId() + ": record was not found",
                        new IllegalStateException("Waiting-list row missing"));
            }
        } catch (SQLException e) {
            throw new PersistenceException("Cannot update waiting-list entry " + entry.getEntryId() + " in SQLite", e);
        }
    }

    public void insert(SlotOffer offer) {
        String sql = """
                INSERT INTO slot_offers(offer_id, entry_id, slot_id, offered_at, outcome, appointment_id)
                VALUES(?, ?, ?, ?, ?, ?)
                """;
        try (Connection connection = database.openConnection();
             PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setString(1, offer.getOfferId());
            statement.setString(2, offer.getEntry().getEntryId());
            statement.setString(3, offer.getSlot().getSlotId());
            statement.setString(4, offer.getOfferedAt().toString());
            statement.setString(5, offer.getOutcome().name());
            statement.setString(6, offer.getAppointment() == null ? null : offer.getAppointment().getAppointmentId());
            statement.executeUpdate();
        } catch (SQLException e) {
            throw new PersistenceException("Cannot save slot offer " + offer.getOfferId() + " to SQLite", e);
        }
    }

    /** Saves the appointment an accepted offer led to. */
    public void update(SlotOffer offer) {
        String sql = "UPDATE slot_offers SET appointment_id = ? WHERE offer_id = ?";
        try (Connection connection = database.openConnection();
             PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setString(1, offer.getAppointment() == null ? null : offer.getAppointment().getAppointmentId());
            statement.setString(2, offer.getOfferId());
            statement.executeUpdate();
        } catch (SQLException e) {
            throw new PersistenceException("Cannot update slot offer " + offer.getOfferId() + " in SQLite", e);
        }
    }

    private static LocalDate date(String text) {
        return text == null ? null : LocalDate.parse(text);
    }

    private static String text(LocalDate date) {
        return date == null ? null : date.toString();
    }

    private static <T> T require(Map<String, T> values, String id, String type, String ownerId) {
        T value = values.get(id);
        if (value == null) {
            throw new PersistenceException("No " + type + " " + id + " for persisted record " + ownerId,
                    new IllegalStateException(type + " not found in loaded data"));
        }
        return value;
    }
}
