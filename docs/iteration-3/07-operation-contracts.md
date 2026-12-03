# Iteration III — Operation Contracts (new and changed system operations)

The Iteration I contracts (`reference-drafts/iteration-1/06-system-operations-and-contracts.md`)
still apply. This file adds the operations introduced or changed in Iteration III.

## CO-23-1 exportAppointments

| | |
|---|---|
| **Operation** | `exportAppointments(selection, value, startDate, targetFile)` |
| **Cross reference** | UC-23 Export Appointments to Calendar |
| **Preconditions** | `selection` is `PROFESSIONAL`, `PATIENT` or `REFERRAL_TYPE`. `value` identifies an existing professional or patient, or names a type of referral. `targetFile` ends in `.ics`. |
| **Postconditions** | No domain object is created, changed or deleted. A calendar file exists at `targetFile` with one event for each appointment that (a) matches the selection, (b) is booked (`Confirmed`, `CheckedIn`, `InConsultation` or `Completed`; so `Cancelled` appointments are excluded) and (c) takes place on or after `startDate`, or on or after the current date when `startDate` is not given. No event contains a RAMQ number, insurance detail, referral reason or additional notes. For a `PROFESSIONAL` or `REFERRAL_TYPE` selection no event contains a patient's name. An `ActivityLog` entry was created with outcome `Success`. |
| **Failure** | `ProfessionalNotFound`, `PatientNotFound` or `InvalidSelection`: no file is written and an `ActivityLog` entry was created with outcome `Failure`. |

## CO-05-1 registerArrival

| | |
|---|---|
| **Operation** | `registerArrival(appointmentId)` |
| **Cross reference** | UC-05 Register Patient Arrival |
| **Preconditions** | The appointment exists and its status is `Confirmed`. |
| **Postconditions** | `appointment.status` became `CheckedIn`. An `ActivityLog` entry was created. |
| **Failure** | `AppointmentNotFound`, `InvalidStatus`: nothing changes. |

## CO-06-1 startConsultation

| | |
|---|---|
| **Operation** | `startConsultation(appointmentId)` |
| **Cross reference** | UC-06 Conduct Consultation |
| **Preconditions** | The appointment exists and its status is `CheckedIn`. |
| **Postconditions** | `appointment.status` became `InConsultation`. An `ActivityLog` entry was created. |
| **Failure** | `AppointmentNotFound`, `InvalidStatus`: nothing changes. |

## CO-06-2 completeAppointment (changed)

| | |
|---|---|
| **Operation** | `completeAppointment(appointmentId, additionalNotes)` |
| **Cross reference** | UC-06 Conduct Consultation |
| **Preconditions** | The appointment exists and its status is `InConsultation`. |
| **Postconditions** | `appointment.status` became `Completed`. `appointment.additionalNotes` became the given text, or stayed empty when no text was given. No invoice, payment or prescription object is created: these are out of scope since Iteration III. An `ActivityLog` entry was created; it does not contain the notes. |
| **Failure** | `AppointmentNotFound`, `InvalidStatus`: nothing changes. |

## CO-02-3 requestAppointment (changed)

| | |
|---|---|
| **Operation** | `requestAppointment(patientId, slotId, channel, serviceCode)` |
| **Change** | The service type is now given. New precondition: every resource the service requires is free for the whole slot. New failures: `ServiceNotFound`, `ResourceUnavailable`. The postconditions are unchanged, with `appointment.serviceType` set; no resource is allocated yet. |

## CO-02-4 confirmAppointment (changed)

| | |
|---|---|
| **Operation** | `confirmAppointment(appointmentId)` |
| **Change** | Additional postconditions on success: one `ResourceAllocation` was created and associated with the appointment for each required room or piece of equipment, and one per required role with its quantity. If the patient had an `Accepted` `SlotOffer` for this slot, that offer was associated with the appointment and its `WaitingListEntry.status` became `Booked`. New failure: `ResourceUnavailable` (the appointment becomes `Cancelled`, as for the other failures). |

## CO-04-1 cancelAppointment (changed)

| | |
|---|---|
| **Operation** | `cancelAppointment(appointmentId)` |
| **Change** | Additional postcondition: every `ResourceAllocation` of the appointment was deleted. |

## Waiting-list operations

`addToWaitingList`, `getEligibleEntries`, `recordOfferOutcome`, `changePriority`
and `removeFromWaitingList` are implemented as specified by the Iteration II
SSDs and assumptions B1 to B5; their signatures did not change.
