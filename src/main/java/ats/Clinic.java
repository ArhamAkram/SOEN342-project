package ats;

import ats.calendar.ical.ICalFileGateway;
import ats.controller.AvailabilityController;
import ats.controller.BookingController;
import ats.controller.CalendarExportController;
import ats.controller.CsvController;
import ats.controller.VisitController;
import ats.controller.WaitingListController;
import ats.persistence.ActivityLogMapper;
import ats.persistence.AppointmentMapper;
import ats.persistence.HealthcareProfessionalMapper;
import ats.persistence.PatientMapper;
import ats.persistence.ReferralMapper;
import ats.persistence.ResourceAllocationMapper;
import ats.persistence.ResourceCatalogMapper;
import ats.persistence.TimeSlotMapper;
import ats.persistence.WaitingListMapper;
import ats.registry.ActivityLog;
import ats.registry.AppointmentBook;
import ats.registry.AvailabilityCatalog;
import ats.registry.PatientRegistry;
import ats.registry.ProfessionalRegistry;
import ats.registry.ReferralRegistry;
import ats.registry.ResourceCatalog;
import ats.registry.ResourceSchedule;
import ats.registry.WaitingList;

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
    private final ResourceCatalog resourceCatalog;
    private final ResourceSchedule resourceSchedule;
    private final WaitingList waitingList;
    private final ActivityLog activityLog;

    private final BookingController bookingController;
    private final AvailabilityController availabilityController;
    private final CsvController csvController;
    private final VisitController visitController;
    private final WaitingListController waitingListController;
    private final CalendarExportController calendarExportController;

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
        this(clock, patientMapper, professionalMapper, timeSlotMapper, referralMapper, appointmentMapper,
                activityLogMapper, null, null, null);
    }

    /** The fully persistent clinic: every registry is backed by its data mapper. */
    public Clinic(Clock clock, PatientMapper patientMapper,
                  HealthcareProfessionalMapper professionalMapper, TimeSlotMapper timeSlotMapper,
                  ReferralMapper referralMapper, AppointmentMapper appointmentMapper,
                  ActivityLogMapper activityLogMapper, ResourceCatalogMapper resourceCatalogMapper,
                  ResourceAllocationMapper resourceAllocationMapper, WaitingListMapper waitingListMapper) {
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
                : new ReferralRegistry(referralMapper, this.patients, this.professionals);
        this.resourceCatalog = resourceCatalogMapper == null
                ? new ResourceCatalog()
                : new ResourceCatalog(resourceCatalogMapper);
        this.appointments = appointmentMapper == null
                ? new AppointmentBook()
                : new AppointmentBook(appointmentMapper, this.patients, this.availability, this.referrals,
                        this.resourceCatalog);
        this.resourceSchedule = resourceAllocationMapper == null
                ? new ResourceSchedule(this.resourceCatalog)
                : new ResourceSchedule(this.resourceCatalog, resourceAllocationMapper, this.appointments);
        this.waitingList = waitingListMapper == null
                ? new WaitingList()
                : new WaitingList(waitingListMapper, this.patients, this.professionals, this.availability,
                        this.appointments);
        this.activityLog = activityLogMapper == null
                ? new ActivityLog(clock)
                : new ActivityLog(clock, activityLogMapper);
        this.bookingController = new BookingController(patients, availability, appointments, referrals,
                professionals, resourceCatalog, resourceSchedule, waitingList, activityLog, clock);
        this.availabilityController = new AvailabilityController(professionals, availability, activityLog);
        this.csvController = new CsvController(patients, professionals, availability, appointments, activityLog);
        this.visitController = new VisitController(appointments, activityLog);
        this.waitingListController = new WaitingListController(patients, professionals, availability, appointments,
                waitingList, activityLog, clock);
        this.calendarExportController = new CalendarExportController(patients, professionals, appointments,
                new ICalFileGateway(clock), activityLog, clock);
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
    public ResourceCatalog getResourceCatalog() { return resourceCatalog; }
    public ResourceSchedule getResourceSchedule() { return resourceSchedule; }
    public WaitingList getWaitingList() { return waitingList; }
    public ActivityLog getActivityLog() { return activityLog; }

    public BookingController booking() { return bookingController; }
    public AvailabilityController availability() { return availabilityController; }
    public CsvController csv() { return csvController; }
    public VisitController visits() { return visitController; }
    public WaitingListController waitingList() { return waitingListController; }
    public CalendarExportController calendarExport() { return calendarExportController; }
}
