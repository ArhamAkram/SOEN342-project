# Iteration III — Integration, Deployment and OCL

| Deliverable (Iteration III brief) | File |
|---|---|
| Updated use-case diagram | `01-use-case-diagram.png` |
| Updated UML class diagram (with the calendar gateway and the persistence layer) | `02-design-class-diagram.png` |
| System data model in UML | `03-system-data-model.png` |
| Sequence diagram for the sample export | `04-export-sequence-diagram.png` |
| The OCL constraints | `05-ocl-constraints.md` |
| Final project code and README | `src/` and the repository `README.md` |

Kept up to date with the changes of this iteration:

| Artifact | File |
|---|---|
| Domain model | `06-domain-model.png` |
| Operation contracts (new and changed operations) | `07-operation-contracts.md` |
| SSDs (new and changed) | `ssd/` |
| Interaction diagrams (new and changed) | `interaction-diagrams/` |

The Iteration II SSDs and interaction diagrams that did not change are still
in `docs/iteration-2/`.

## What changed in this iteration

1. **Payments and prescriptions are out of scope.** UC-12 Generate Invoice and
   UC-13 Register Payment are removed from the use-case diagram, and nothing is
   sent to RAMQ or pharmacies. Instead, `completeAppointment` takes free-text
   *additional notes* (`Appointment.additionalNotes`).
2. **Calendar export (UC-23).** Staff export the booked appointments of a
   professional, a patient or a type of referral to an iCalendar (`.ics`) file.
3. **Waiting lists and resources are implemented.** They were modelled in
   Iteration II and left for this iteration (assumptions B1 to B6).
4. **Persistence covers the whole model**, in SQLite, with one data mapper per
   aggregate.

## Assumptions added in Iteration III (C1–C7)

- **C1. Which appointments are exported.** "Booked" means confirmed and not
  cancelled or missed: `Confirmed`, `CheckedIn`, `InConsultation`, `Completed`.
  `Requested` appointments are not booked yet, so they are not exported.
- **C2. Type of referral.** The brief does not define it. A referral's type is
  taken to be the specialty it refers to (e.g. *Cardiology*). Selecting it
  exports the appointments that were booked under a referral of that type.
- **C3. Confidentiality.** An exported event holds the date and time, the
  service, the professional's name, the appointment number and the location.
  It never holds a RAMQ number, insurance detail, referral reason or
  additional notes. Only a patient's own export shows who the appointment is
  with from the patient's side; the professional and referral-type exports
  never show a patient's name.
- **C4. Start date.** The export starts from the current date unless a start
  date is given; there is no end date.
- **C5. Calendar format.** The file follows iCalendar (RFC 5545) at a basic
  level: one `VCALENDAR` with one `VEVENT` per appointment, times in UTC. It
  is written by `ICalFileGateway`, the only class that knows the format,
  behind the `CalendarGateway` interface (Gateway pattern). The writer is
  hand-written; because of the gateway, replacing it with one built on iCal4j
  changes that one class only.
- **C6. Services and resources.** The predefined list (B6) is: *General
  consultation* (no shared resource), *Electrocardiogram* (1 ECG machine),
  *Ultrasound examination* (1 ultrasound machine) and *Minor procedure*
  (1 procedure room and 1 assisting nurse). There are 2 procedure rooms,
  1 ECG machine, 1 ultrasound machine and an assisting-nurse capacity of 2.
- **C7. A referral may name a professional.** As well as a specialty, a
  referral may name one requested professional; it is then valid only for
  that professional.

## Persistence design

- **Data Mapper**: one mapper per aggregate (`PatientMapper`,
  `AppointmentMapper`, `WaitingListMapper`, …) moves objects to and from
  SQLite rows. Domain classes know nothing about the database.
- **Identity Map**: each registry loads its objects once at start-up and
  hands out the same instance for the same identifier, so associations are
  real object references.
- **Identity Field**: every table has the object's identifier as its primary
  key (`P0001`, `A00001`, `W0001`, …).
- **Foreign Key Mapping**: single-valued associations are foreign keys
  (`appointments.slot_id`, `slot_offers.entry_id`, …).
- **Association Table Mapping**: `resource_requirements` holds the
  service-type / resource-type association with its quantity.
- **Embedded Value**: a slot's date and times are columns of
  `availability_slots`.
- A database created by the Iteration II version is upgraded in place: the
  missing columns are added when the application starts.
