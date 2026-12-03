package ats.controller;

/** Failure reasons; the first four are the ones named in the Iteration I contracts. */
public enum FailureReason {
    PROFESSIONAL_UNAVAILABLE("ProfessionalUnavailable"),
    SCHEDULING_CONSTRAINT_VIOLATION("SchedulingConstraintViolation"),
    REFERRAL_REQUIRED("ReferralRequired"),
    REFERRAL_NOT_VALID("ReferralNotValid"),
    PATIENT_NOT_FOUND("PatientNotFound"),
    SLOT_NOT_FOUND("SlotNotFound"),
    APPOINTMENT_NOT_FOUND("AppointmentNotFound"),
    INVALID_STATUS("InvalidStatus"),
    // Iteration II/III: resources and waiting lists
    RESOURCE_UNAVAILABLE("ResourceUnavailable"),
    SERVICE_NOT_FOUND("ServiceNotFound"),
    PROFESSIONAL_NOT_FOUND("ProfessionalNotFound"),
    SLOT_AVAILABLE("SlotAvailable"),
    INVALID_TARGET("InvalidTarget"),
    ALREADY_WAITING("AlreadyWaiting"),
    ENTRY_NOT_FOUND("EntryNotFound"),
    // Iteration III: calendar export
    INVALID_SELECTION("InvalidSelection");

    private final String contractName;

    FailureReason(String contractName) {
        this.contractName = contractName;
    }

    /** The reason as it is written in the operation contracts. */
    public String contractName() {
        return contractName;
    }
}
