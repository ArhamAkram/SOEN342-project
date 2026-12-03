package ats.controller;

import ats.domain.Appointment;
import ats.domain.TimeSlot;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** UC-23 Export Appointments to Calendar (Iteration III). */
class CalendarExportControllerTest {
    private Iteration3Fixture f;
    private CalendarExportController export;
    private Appointment emilieWithFamilyDoctor;
    private Appointment olivierWithFamilyDoctor;
    private Appointment emilieWithCardiologist;

    @BeforeEach
    void setUp() {
        f = new Iteration3Fixture();
        export = f.clinic.calendarExport();
        LocalDate day = Iteration3Fixture.DAY;
        emilieWithFamilyDoctor = f.book(f.emilie, f.slot(f.familyDoctor, day, 9));
        olivierWithFamilyDoctor = f.book(f.olivier, f.slot(f.familyDoctor, day, 10));
        f.clinic.booking().recordReferral(f.emilie.getPatientId(), "Cardiology", "Dr. Referrer", "Chest pain on effort");
        emilieWithCardiologist = f.book(f.emilie, f.slot(f.cardiologist, day.plusDays(1), 14));
    }

    @Test
    void aPatientCalendarHoldsThatPatientsAppointmentsAndNamesTheProfessional(@TempDir Path dir) throws Exception {
        Path file = dir.resolve("emilie.ics");

        int count = export.exportAppointments(ExportSelection.PATIENT, f.emilie.getPatientId(), null, file);

        String ics = Files.readString(file, StandardCharsets.UTF_8);
        assertEquals(2, count);
        assertEquals(2, occurrences(ics, "BEGIN:VEVENT"));
        assertTrue(ics.contains("UID:" + emilieWithFamilyDoctor.getAppointmentId() + "@ats.clinic"));
        assertTrue(ics.contains("UID:" + emilieWithCardiologist.getAppointmentId() + "@ats.clinic"));
        assertFalse(ics.contains(olivierWithFamilyDoctor.getAppointmentId() + "@"));
        assertTrue(ics.contains("Marc Bouchard"));
    }

    @Test
    void aProfessionalCalendarNeverShowsPatientNames(@TempDir Path dir) throws Exception {
        Path file = dir.resolve("doctor.ics");

        int count = export.exportAppointments(ExportSelection.PROFESSIONAL, f.familyDoctor.getProfessionalId(), null, file);

        String ics = Files.readString(file, StandardCharsets.UTF_8);
        assertEquals(2, count);
        for (String name : new String[] {"Émilie", "Lavoie", "Olivier", "Côté"}) {
            assertFalse(ics.contains(name), "patient name leaked: " + name);
        }
    }

    @Test
    void sensitiveDataIsNeverExported(@TempDir Path dir) throws Exception {
        String id = emilieWithFamilyDoctor.getAppointmentId();
        f.clinic.visits().registerArrival(id);
        f.clinic.visits().startConsultation(id);
        f.clinic.visits().completeAppointment(id, "Diagnosis: hypertension");

        for (ExportSelection selection : ExportSelection.values()) {
            String value = switch (selection) {
                case PATIENT -> f.emilie.getPatientId();
                case PROFESSIONAL -> f.cardiologist.getProfessionalId();
                case REFERRAL_TYPE -> "Cardiology";
            };
            Path file = dir.resolve(selection + ".ics");
            export.exportAppointments(selection, value, null, file);
            String ics = Files.readString(file, StandardCharsets.UTF_8);
            assertFalse(ics.contains("LAVE99010101"), "RAMQ number leaked in " + selection);
            assertFalse(ics.contains("hypertension"), "completion notes leaked in " + selection);
            assertFalse(ics.contains("Chest pain"), "referral reason leaked in " + selection);
        }
    }

    @Test
    void cancelledAndUnconfirmedAppointmentsAreExcluded(@TempDir Path dir) throws Exception {
        f.clinic.booking().cancelAppointment(olivierWithFamilyDoctor.getAppointmentId());
        TimeSlot later = f.slot(f.familyDoctor, Iteration3Fixture.DAY, 11);
        f.clinic.booking().requestAppointment(f.nadia.getPatientId(), later.getSlotId(), ats.domain.BookingChannel.PHONE);
        Path file = dir.resolve("doctor.ics");

        int count = export.exportAppointments(ExportSelection.PROFESSIONAL, f.familyDoctor.getProfessionalId(), null, file);

        assertEquals(1, count);
        assertFalse(Files.readString(file).contains(olivierWithFamilyDoctor.getAppointmentId() + "@"));
    }

    @Test
    void appointmentsBeforeTheStartDateAreLeftOut(@TempDir Path dir) throws Exception {
        Path file = dir.resolve("emilie.ics");

        int count = export.exportAppointments(ExportSelection.PATIENT, f.emilie.getPatientId(),
                Iteration3Fixture.DAY.plusDays(1), file);

        assertEquals(1, count);
        assertTrue(Files.readString(file).contains(emilieWithCardiologist.getAppointmentId() + "@"));
    }

    @Test
    void aReferralTypeSelectsOnlyAppointmentsMadeUnderThatKindOfReferral(@TempDir Path dir) throws Exception {
        Path file = dir.resolve("cardiology.ics");

        int count = export.exportAppointments(ExportSelection.REFERRAL_TYPE, "cardiology", null, file);

        String ics = Files.readString(file, StandardCharsets.UTF_8);
        assertEquals(1, count);
        assertTrue(ics.contains(emilieWithCardiologist.getAppointmentId() + "@"));
        assertFalse(ics.contains("Lavoie"));
    }

    @Test
    void theFileFollowsTheICalendarStructure(@TempDir Path dir) throws Exception {
        Path file = dir.resolve("emilie.ics");
        export.exportAppointments(ExportSelection.PATIENT, f.emilie.getPatientId(), null, file);

        String ics = Files.readString(file, StandardCharsets.UTF_8);
        assertTrue(ics.startsWith("BEGIN:VCALENDAR\r\nVERSION:2.0\r\nPRODID:"));
        assertTrue(ics.endsWith("END:VEVENT\r\nEND:VCALENDAR\r\n"));
        // 2026-11-23 09:00 in Toronto (EST, UTC-5) is 14:00 UTC.
        assertTrue(ics.contains("DTSTART:20261123T140000Z\r\nDTEND:20261123T143000Z"));
        for (String line : ics.split("\r\n")) {
            assertTrue(line.getBytes(StandardCharsets.UTF_8).length <= 75, "line longer than 75 octets: " + line);
        }
    }

    @Test
    void anUnknownSelectionOrAWrongFileTypeIsRefused(@TempDir Path dir) {
        BookingException e = assertThrows(BookingException.class,
                () -> export.exportAppointments(ExportSelection.PATIENT, "P9999", null, dir.resolve("x.ics")));
        assertEquals(FailureReason.PATIENT_NOT_FOUND, e.getReason());

        assertThrows(IllegalArgumentException.class, () -> export.exportAppointments(
                ExportSelection.PATIENT, f.emilie.getPatientId(), null, dir.resolve("calendar.txt")));
    }

    private static int occurrences(String text, String part) {
        return text.split(java.util.regex.Pattern.quote(part), -1).length - 1;
    }
}
