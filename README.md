SOEN 342

## Team Information

| Name | Student ID | GitHub Username | Role |
|------|------------|-----------------|------|
| [Arham Akram] | [40224890] | [@ArhamAkram] | Team Leader |
| [Rohit Sengupta] | [40247353] | [@reshinigami] | Member |
| [Bushr] | [ID] | [@username] | Member |

## Repository Structure
- `docs/` – Requirements, UML diagrams, OCL specifications
  - `docs/iteration-1/` – Iteration I requirements
  - `docs/iteration-2/` – Iteration II models and design (start with its `README.md`)
  - `docs/iteration-3/` – Iteration III diagrams, system data model and OCL constraints (start with its `README.md`)
- `reference-drafts/iteration-1/` – Iteration I use cases, SSDs and contracts
- `src/main/java/ats/` – Source code (Java)
- `src/test/java/ats/` – Unit tests (JUnit 5)
- `data/` – Sample CSV files from the Iteration II brief

## Running the application

Requires Java 17 or newer and Maven.

```bash
mvn test                      # build and run the unit tests
mvn package -DskipTests       # build target/appointment-tracking-system-0.3.0.jar
mvn -q compile exec:java -Dexec.mainClass=ats.Main   # run the console application
```

The application needs the SQLite JDBC driver (`org.xerial:sqlite-jdbc`), which Maven
downloads and puts on the class path when the application is started as shown.

All clinic data (patients, professionals, availability, referrals, appointments,
waiting list, resource allocations and the activity log) is saved in the SQLite
database `data/clinic.sqlite`; pass another path as the first argument to use a
different file. A database created by the Iteration II version is upgraded
automatically. On a fresh database, use menu option **1** with
`data/availability.csv`, then option **2** with `data/appointments.csv`, to load
the sample data.

| Menu option | Feature |
|---|---|
| 1, 2 | Import from CSV (availability; booked appointments) |
| 3 | Export to CSV (the whole availability database) |
| 4 | Making availability (date range + weekly / monthly pattern + start and end time) |
| 5 | Searching for availability |
| 6 | Booking an appointment, for a patient at the clinic or on the phone |
| 7 | Cancel an appointment; eligible waitlisted patients are then offered the freed slot |
| 8–12 | List appointments, register patient, record referral, list professionals, activity log |
| 13–15 | Register a patient's arrival, start the consultation, complete the appointment with free-text additional notes |
| 16 | Export booked appointments to an iCalendar (`.ics`) file, for a professional, a patient or a type of referral |
| 17–20 | Waiting list: add a patient, show the list, change a priority, remove a patient |
| 21 | List services, resources and current resource allocations |

### Calendar export

Option **16** writes a `.ics` file that can be imported into Google Calendar,
Apple Calendar or Outlook. Appointments are taken from today unless a start
date is given. Cancelled appointments are excluded, and so are RAMQ numbers,
insurance details, referral reasons and additional notes. A professional's
calendar never shows patient names. The export goes through the
`CalendarGateway` interface (`ats.calendar`); `ICalFileGateway` is the only
class that knows the iCalendar format.

### Payments and prescriptions

Fees, invoices, prescriptions and electronic transfers to RAMQ or pharmacies
are not part of the system. Use the *additional notes* asked for when an
appointment is completed (option **15**) to record such details.

## Iterations
- [x] Iteration 0 – Team setup and GitHub environment
- [x] Iteration I – System Modelling and Requirements Specification
- [x] Iteration II – Design and Deployment
- [x] Iteration III – Integration, Deployment and OCL
