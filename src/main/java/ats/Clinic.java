package ats;

import ats.controller.AvailabilityController;
import ats.controller.BookingController;
import ats.controller.CsvController;
import ats.persistence.ActivityLogMapper;
import ats.persistence.AppointmentMapper;
import ats.persistence.HealthcareProfessionalMapper;
import ats.persistence.PatientMapper;
import ats.persistence.ReferralMapper;
import ats.persistence.TimeSlotMapper;
import ats.registry.ActivityLog;
import ats.registry.AppointmentBook;
import ats.registry.AvailabilityCatalog;
import ats.registry.PatientRegistry;
import ats.registry.ProfessionalRegistry;
import ats.registry.ReferralRegistry;

import java.time.Clock;

/**
 * The root object of the system. It owns the registries and creates the use-case
 * controllers that the user interface talks to (GRASP Creator / Controller).
 * Persistence is supplied through optional mapper-backed registries.
 */
public class Clinic {
    private final Clock clock;
    private final PatientRegistry patients;
    private final ProfessionalRegistry professionals;
    private final AvailabilityCatalog availability;
    private final AppointmentBook appointments;
    private final ReferralRegistry referrals;
    private final ActivityLog activityLog;

    private final BookingController bookingController;
    private final AvailabilityController availabilityController;
    private final CsvController csvController;

    public Clinic(Clock clock) {
        this(clock, null, null, null, null, null, null);
    }

    public Clinic(Clock clock, PatientMapper patientMapper) {
        this(clock, patientMapper, null, null, null, null, null);
    }

    public Clinic(Clock clock, PatientMapper patientMapper,
                  HealthcareProfessionalMapper professionalMapper, TimeSlotMapper timeSlotMapper) {
        this(clock, patientMapper, professionalMapper, timeSlotMapper, null, null, null);
    }

    public Clinic(Clock clock, PatientMapper patientMapper,
                  HealthcareProfessionalMapper professionalMapper, TimeSlotMapper timeSlotMapper,
                  ReferralMapper referralMapper, AppointmentMapper appointmentMapper,
                  ActivityLogMapper activityLogMapper) {
        this.clock = clock;
        this.patients = patientMapper == null ? new PatientRegistry() : new PatientRegistry(patientMapper);
        this.professionals = professionalMapper == null
                ? new ProfessionalRegistry()
                : new ProfessionalRegistry(professionalMapper);
        this.availability = timeSlotMapper == null
                ? new AvailabilityCatalog()
                : new AvailabilityCatalog(timeSlotMapper, this.professionals);
        this.referrals = referralMapper == null
                ? new ReferralRegistry()
                : new ReferralRegistry(referralMapper, this.patients);
        this.appointments = appointmentMapper == null
                ? new AppointmentBook()
                : new AppointmentBook(appointmentMapper, this.patients, this.availability, this.referrals);
        this.activityLog = activityLogMapper == null
                ? new ActivityLog(clock)
                : new ActivityLog(clock, activityLogMapper);
        this.bookingController = new BookingController(patients, availability, appointments, referrals, activityLog, clock);
        this.availabilityController = new AvailabilityController(professionals, availability, activityLog);
        this.csvController = new CsvController(patients, professionals, availability, appointments, activityLog);
    }

    public Clinic() {
        this(Clock.systemDefaultZone());
    }

    public Clock getClock() { return clock; }
    public PatientRegistry getPatients() { return patients; }
    public ProfessionalRegistry getProfessionals() { return professionals; }
    public AvailabilityCatalog getAvailability() { return availability; }
    public AppointmentBook getAppointments() { return appointments; }
    public ReferralRegistry getReferrals() { return referrals; }
    public ActivityLog getActivityLog() { return activityLog; }

    public BookingController booking() { return bookingController; }
    public AvailabilityController availability() { return availabilityController; }
    public CsvController csv() { return csvController; }
}
