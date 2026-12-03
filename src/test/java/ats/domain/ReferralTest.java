package ats.domain;

import org.junit.jupiter.api.Test;

import java.time.LocalDate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The referral invariants written in OCL in docs/iteration-3/05-ocl-constraints.md. */
class ReferralTest {
    private static final LocalDate ISSUED = LocalDate.of(2026, 11, 1);
    private final Patient patient = new Patient("P0001", "Émilie", "Lavoie", "514-555-0101", null);
    private final HealthcareProfessional cardiologist =
            new HealthcareProfessional("H001", "Marc", "Bouchard", "Dr.", "Cardiology");
    private final HealthcareProfessional otherCardiologist =
            new HealthcareProfessional("H002", "Anne", "Girard", "Dr.", "Cardiology");

    @Test
    void aReferralMustIdentifyAReferringProfessional() {
        assertThrows(IllegalArgumentException.class,
                () -> new Referral("R0001", patient, "Cardiology", null, "  ", "Chest pain", ISSUED));
        assertThrows(IllegalArgumentException.class,
                () -> new Referral("R0001", patient, "Cardiology", null, null, "Chest pain", ISSUED));
    }

    @Test
    void aReferralMustIdentifyARequestedSpecialtyOrProfessional() {
        assertThrows(IllegalArgumentException.class,
                () -> new Referral("R0001", patient, " ", null, "Dr. Referrer", "Chest pain", ISSUED));
    }

    @Test
    void aReferralToAProfessionalTakesThatProfessionalsSpecialtyAndIsValidOnlyForThem() {
        Referral referral = new Referral("R0001", patient, null, cardiologist, "Dr. Referrer", "Chest pain", ISSUED);

        assertEquals("Cardiology", referral.getRequestedSpecialty());
        assertTrue(referral.isValidFor(patient, cardiologist, ISSUED.plusDays(10)));
        assertFalse(referral.isValidFor(patient, otherCardiologist, ISSUED.plusDays(10)));
    }

    @Test
    void aReferralToASpecialtyIsValidForAnyProfessionalOfThatSpecialty() {
        Referral referral = new Referral("R0001", patient, "Cardiology", "Dr. Referrer", "Chest pain", ISSUED);

        assertTrue(referral.isValidFor(patient, cardiologist, ISSUED.plusDays(10)));
        assertTrue(referral.isValidFor(patient, otherCardiologist, ISSUED.plusDays(10)));
    }

    @Test
    void theRequestedSpecialtyAndProfessionalMustAgree() {
        assertThrows(IllegalArgumentException.class,
                () -> new Referral("R0001", patient, "Dermatology", cardiologist, "Dr. Referrer", "Rash", ISSUED));
    }
}
