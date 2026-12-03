# Iteration III — OCL Constraints

The constraints are written against the design class diagram
(`02-design-class-diagram.png`). They use these parts of it:

- `Appointment` — `status : AppointmentStatus`, `requestedSlot : TimeSlot [1]`,
  `patient : Patient [1]`, `referral : Referral [0..1]`.
- `TimeSlot` — `date`, `start`, `end`, `professional : HealthcareProfessional [1]`,
  `bookedBy : Appointment [0..1]`. A time slot is one interval of a
  professional's availability; the set of a professional's time slots is that
  professional's schedule.
- `Referral` — `referringProfessionalName : String`,
  `requestedSpecialty : String [0..1]`,
  `requestedProfessional : HealthcareProfessional [0..1]`.
- `ResourceAllocation` — `appointment : Appointment [1]`,
  `resourceType : ResourceType [1]`, `resource : Resource [0..1]`,
  `quantity : Integer`.
- `ResourceType` — `kind : ResourceKind`, `capacity : Integer`.

An appointment has no start and end time of its own: it takes them from its
time slot. The helper definitions below give them names so that the
constraints read like the requirements.

```ocl
context TimeSlot
def: startDateTime : DateTime = self.date.atTime(self.start)
def: endDateTime   : DateTime = self.date.atTime(self.end)

context Appointment
def: professional : HealthcareProfessional = self.requestedSlot.professional
def: startDateTime : DateTime = self.requestedSlot.startDateTime
def: endDateTime   : DateTime = self.requestedSlot.endDateTime

-- An appointment is booked once it is confirmed, and stays booked when it is completed.
-- A Requested appointment holds nothing; Cancelled and NoShow are not booked.
def: isBooked : Boolean =
  Set{AppointmentStatus::CONFIRMED, AppointmentStatus::CHECKED_IN,
      AppointmentStatus::IN_CONSULTATION, AppointmentStatus::COMPLETED}->includes(self.status)

-- Two appointments overlap when each starts before the other ends.
-- 9:00-9:30 and 9:30-10:00 do not overlap, because 9:30 < 9:30 is false.
def: overlaps(other : Appointment) : Boolean =
  self.startDateTime < other.endDateTime and other.startDateTime < self.endDateTime
```

## 1. Every appointment must have a start time earlier than its end time

```ocl
context Appointment
inv StartBeforeEnd:
  self.startDateTime < self.endDateTime

-- The same rule on the class that stores the two times.
context TimeSlot
inv SlotStartBeforeEnd:
  self.start < self.end
```

## 2. Every referral must identify a referring professional

```ocl
context Referral
inv ReferringProfessionalIdentified:
  not self.referringProfessionalName.oclIsUndefined()
  and self.referringProfessionalName.size() > 0
```

## 3. Every referral must identify a requested specialty or professional

```ocl
context Referral
inv RequestedSpecialtyOrProfessional:
  self.requestedSpecialty->notEmpty() or self.requestedProfessional->notEmpty()
```

When both are given they must agree:

```ocl
context Referral
inv RequestedTargetsAgree:
  (self.requestedSpecialty->notEmpty() and self.requestedProfessional->notEmpty())
    implies self.requestedProfessional.specialty = self.requestedSpecialty
```

## 4. A booked appointment must be within the availability period of the professional's schedule

```ocl
context Appointment
inv BookedWithinAvailability:
  self.isBooked implies
    TimeSlot.allInstances()->exists(s |
      s.professional = self.professional
      and s.startDateTime <= self.startDateTime
      and self.endDateTime <= s.endDateTime)
```

In this design an appointment is always booked on exactly one whole time slot,
so the rule can also be stated more strictly: the slot the appointment
occupies is the one it requested, and that slot records the appointment.

```ocl
context Appointment
inv BookedSlotIsItsOwn:
  self.isBooked implies self.requestedSlot.bookedBy = self

context TimeSlot
inv BookedByABookedAppointment:
  self.bookedBy->notEmpty() implies
    (self.bookedBy.requestedSlot = self and self.bookedBy.isBooked)
```

## 5. A professional may not be double booked

```ocl
context HealthcareProfessional
inv NotDoubleBooked:
  let booked : Set(Appointment) =
    Appointment.allInstances()->select(a | a.professional = self and a.isBooked)
  in booked->forAll(a1, a2 | a1 <> a2 implies not a1.overlaps(a2))
```

The schedule itself cannot offer the same professional twice for the same
time, which is what makes rule 5 hold for any booking:

```ocl
context HealthcareProfessional
inv AvailabilityDoesNotOverlap:
  let slots : Set(TimeSlot) = TimeSlot.allInstances()->select(s | s.professional = self)
  in slots->forAll(s1, s2 | s1 <> s2 implies
       (s1.endDateTime <= s2.startDateTime or s2.endDateTime <= s1.startDateTime))
```

## 6. No resources may be double booked

A room or a piece of equipment is one `Resource`: it may not be held by two
allocations whose appointments overlap.

```ocl
context Resource
inv NotDoubleBooked:
  let held : Set(ResourceAllocation) =
    ResourceAllocation.allInstances()->select(al | al.resource = self)
  in held->forAll(al1, al2 | al1 <> al2 implies
       not al1.appointment.overlaps(al2.appointment))
```

A role (for example an assisting nurse) is not tied to a person, so it has no
`Resource` instances. For a role, "not double booked" means that at any time
no more of it is in use than its capacity.

```ocl
context ResourceType
inv RoleWithinCapacity:
  self.kind = ResourceKind::ROLE implies
    let held : Set(ResourceAllocation) =
      ResourceAllocation.allInstances()->select(al | al.resourceType = self)
    in held->forAll(al |
         held->select(other | other = al or other.appointment.overlaps(al.appointment))
             ->collect(quantity)->sum() <= self.capacity)
```

Two well-formedness rules keep the two cases apart:

```ocl
context ResourceAllocation
inv ResourceMatchesKind:
  (self.resourceType.kind = ResourceKind::ROLE) = self.resource->isEmpty()

inv ResourceIsOfItsType:
  self.resource->notEmpty() implies self.resource.type = self.resourceType
```

## Where the code keeps each invariant

| Invariant | Enforced by | Checked by test |
|---|---|---|
| 1 `StartBeforeEnd` | `TimeSlot` constructor rejects `end <= start`; `CalendarEvent` does the same for exported events | `AvailabilityControllerTest` |
| 2 `ReferringProfessionalIdentified` | `Referral` constructor rejects a blank referring professional | `ReferralTest` |
| 3 `RequestedSpecialtyOrProfessional` | `Referral` constructor rejects a referral with neither; a referral that names only a professional takes that professional's specialty | `ReferralTest` |
| 4 `BookedWithinAvailability` | An appointment can only be created on an existing `TimeSlot`; `Appointment.confirm()` is the only caller of `TimeSlot.book()` | `BookingControllerTest` |
| 5 `NotDoubleBooked` (professional) | `TimeSlot.book()` refuses a slot that is already booked; `AvailabilityCatalog.addSlot()` refuses overlapping slots for one professional | `BookingControllerTest`, `AvailabilityControllerTest` |
| 6 `NotDoubleBooked` (resource), `RoleWithinCapacity` | `ResourceSchedule.allocate()` only takes free resources and free role capacity; `BookingController.verifyBookable()` fails with `ResourceUnavailable` otherwise | `ResourceBookingTest` |
