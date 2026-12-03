package ats.controller;

import ats.Clinic;
import ats.TestClinics;
import ats.domain.Appointment;
import ats.domain.BookingChannel;
import ats.domain.HealthcareProfessional;
import ats.domain.Patient;
import ats.domain.TimeSlot;

import java.time.LocalDate;
import java.time.LocalTime;

/** A small clinic shared by the Iteration III tests. "Now" is Sunday 2026-11-01 08:00. */
final class Iteration3Fixture {
    static final LocalDate DAY = LocalDate.of(2026, 11, 23);

    final Clinic clinic = TestClinics.beforeSampleData();
    final HealthcareProfessional familyDoctor =
            clinic.availability().registerProfessional("Amélie", "Tremblay", "Dr.", "Family Medicine");
    final HealthcareProfessional secondFamilyDoctor =
            clinic.availability().registerProfessional("Luc", "Gagnon", "Dr.", "Family Medicine");
    final HealthcareProfessional cardiologist =
            clinic.availability().registerProfessional("Marc", "Bouchard", "Dr.", "Cardiology");
    final Patient emilie = clinic.booking().registerPatient("Émilie", "Lavoie", "514-555-0101", "LAVE99010101");
    final Patient olivier = clinic.booking().registerPatient("Olivier", "Côté", "514-555-0102", "COTO85061502");
    final Patient nadia = clinic.booking().registerPatient("Nadia", "Roy", "514-555-0103", null);

    TimeSlot slot(HealthcareProfessional professional, LocalDate date, int startHour) {
        return clinic.getAvailability().addSlot(professional, date, LocalTime.of(startHour, 0), LocalTime.of(startHour, 30));
    }

    /** Requests and confirms a booking for the default service. */
    Appointment book(Patient patient, TimeSlot slot) {
        return book(patient, slot, "CONSULT");
    }

    Appointment book(Patient patient, TimeSlot slot, String serviceCode) {
        Appointment a = clinic.booking().requestAppointment(patient.getPatientId(), slot.getSlotId(),
                BookingChannel.PHONE, serviceCode);
        return clinic.booking().confirmAppointment(a.getAppointmentId());
    }
}
