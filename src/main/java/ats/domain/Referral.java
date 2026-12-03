package ats.domain;

import java.time.LocalDate;
import java.util.Objects;

/**
 * A referral (consultation request) for a patient to a specialty (FR-21, FR-22).
 * The PoC keeps only what the booking check needs (Iteration I, assumption A4).
 */
public class Referral {
    private final String referralId;
    private final Patient patient;
    private final String requestedSpecialty;                    // at least one of specialty / professional is set
    private final HealthcareProfessional requestedProfessional; // optional: a referral to one named professional
    private final String referringProfessionalName;
    private final String clinicalReason;
    private final LocalDate issuedDate;
    private final LocalDate expiryDate;
    private ReferralStatus status;

    public Referral(String referralId, Patient patient, String requestedSpecialty, String referringProfessionalName,
                    String clinicalReason, LocalDate issuedDate) {
        this(referralId, patient, requestedSpecialty, null, referringProfessionalName, clinicalReason, issuedDate);
    }

    /**
     * @param requestedSpecialty    the specialty referred to, or null when a professional is named
     * @param requestedProfessional the professional referred to, or null when only a specialty is named
     */
    public Referral(String referralId, Patient patient, String requestedSpecialty,
                    HealthcareProfessional requestedProfessional, String referringProfessionalName,
                    String clinicalReason, LocalDate issuedDate) {
        if (clinicalReason == null || clinicalReason.isBlank()) {
            throw new IllegalArgumentException("A referral needs a clinical reason");
        }
        if (referringProfessionalName == null || referringProfessionalName.isBlank()) {
            throw new IllegalArgumentException("A referral must identify the referring professional");
        }
        boolean hasSpecialty = requestedSpecialty != null && !requestedSpecialty.isBlank();
        if (!hasSpecialty && requestedProfessional == null) {
            throw new IllegalArgumentException("A referral must identify a requested specialty or professional");
        }
        if (hasSpecialty && requestedProfessional != null
                && !requestedProfessional.getSpecialty().equalsIgnoreCase(requestedSpecialty.trim())) {
            throw new IllegalArgumentException("The requested professional does not practise the requested specialty");
        }
        this.referralId = Objects.requireNonNull(referralId);
        this.patient = Objects.requireNonNull(patient);
        this.requestedProfessional = requestedProfessional;
        // A referral to a named professional is also a referral to that professional's specialty.
        this.requestedSpecialty = hasSpecialty ? requestedSpecialty.trim() : requestedProfessional.getSpecialty();
        this.referringProfessionalName = referringProfessionalName.trim();
        this.clinicalReason = clinicalReason.trim();
        this.issuedDate = Objects.requireNonNull(issuedDate);
        this.expiryDate = issuedDate.plusMonths(12);
        this.status = ReferralStatus.SUBMITTED;
    }

    public String getReferralId() { return referralId; }
    public Patient getPatient() { return patient; }
    public String getRequestedSpecialty() { return requestedSpecialty; }
    public HealthcareProfessional getRequestedProfessional() { return requestedProfessional; }
    public String getReferringProfessionalName() { return referringProfessionalName; }
    public String getClinicalReason() { return clinicalReason; }
    public LocalDate getIssuedDate() { return issuedDate; }
    public LocalDate getExpiryDate() { return expiryDate; }
    public ReferralStatus getStatus() { return status; }
    public void setStatus(ReferralStatus status) { this.status = Objects.requireNonNull(status); }

    /** A4 rules 1-4: valid status, not expired, same patient, same specialty. */
    public boolean isValidFor(Patient p, String specialty, LocalDate onDate) {
        boolean usableStatus = status == ReferralStatus.SUBMITTED || status == ReferralStatus.ACCEPTED;
        return usableStatus
                && !onDate.isAfter(expiryDate)
                && patient == p
                && requestedSpecialty.equalsIgnoreCase(specialty);
    }

    /** As above, and a referral that names a professional is valid only for that professional. */
    public boolean isValidFor(Patient p, HealthcareProfessional professional, LocalDate onDate) {
        return isValidFor(p, professional.getSpecialty(), onDate)
                && (requestedProfessional == null || requestedProfessional == professional);
    }

    @Override
    public String toString() {
        return referralId + " " + patient.getFullName() + " -> "
                + (requestedProfessional != null ? requestedProfessional.getFullName() + ", " : "") + requestedSpecialty
                + " (" + status + ", expires " + expiryDate + ")";
    }
}
