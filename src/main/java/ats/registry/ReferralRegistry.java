package ats.registry;

import ats.domain.Patient;
import ats.domain.Referral;
import ats.persistence.ReferralMapper;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;

/** In-memory store of referrals; expert on whether a valid referral exists (A4). */
public class ReferralRegistry {
    private final List<Referral> referrals = new ArrayList<>();
    private final ReferralMapper mapper;
    private int nextId = 1;

    public ReferralRegistry() {
        mapper = null;
    }

    public ReferralRegistry(ReferralMapper mapper, PatientRegistry patients) {
        this.mapper = Objects.requireNonNull(mapper);
        Map<String, Patient> patientsById = new HashMap<>();
        for (Patient patient : patients.all()) {
            patientsById.put(patient.getPatientId(), patient);
        }
        for (Referral referral : mapper.findAll(patientsById)) {
            referrals.add(referral);
            nextId = Math.max(nextId, numericSuffix(referral.getReferralId()) + 1);
        }
    }

    public Referral record(Patient patient, String specialty, String referringProfessionalName, String clinicalReason, LocalDate issuedDate) {
        Referral referral = new Referral(String.format("R%04d", nextId), patient, specialty,
                referringProfessionalName, clinicalReason, issuedDate);
        if (mapper != null) {
            mapper.insert(referral);
        }
        referrals.add(referral);
        nextId++;
        return referral;
    }

    public void update(Referral referral) {
        if (mapper != null) {
            mapper.update(referral);
        }
    }

    public Optional<Referral> findValid(Patient patient, String specialty, LocalDate onDate) {
        return referrals.stream().filter(r -> r.isValidFor(patient, specialty, onDate)).findFirst();
    }

    public List<Referral> all() {
        return Collections.unmodifiableList(referrals);
    }

    private static int numericSuffix(String id) {
        return Integer.parseInt(id.substring(1));
    }
}
