package Implementation.Domain;

import java.util.Objects;
import java.util.UUID;

public class Referral {
    private final UUID referralID;
    private final UUID patientID;
    private final HealthcareProfessional referringProfessional;
    private final Specialties requestedSpecialty;
    private final HealthcareProfessional requestedProfessional;

    // Create a new referral from the patient menu.
    public Referral(UUID patientID, HealthcareProfessional referringProfessional, Specialties requestedSpecialty, HealthcareProfessional requestedProfessional) {
        this(UUID.randomUUID(), patientID, referringProfessional, requestedSpecialty, requestedProfessional);
    }

    // Reconstruct an existing referral from the database.
    public Referral(UUID referralID, UUID patientID, HealthcareProfessional referringProfessional, Specialties requestedSpecialty, HealthcareProfessional requestedProfessional) {
        this.referralID = Objects.requireNonNull(referralID, "Referral ID is required.");
        this.patientID = Objects.requireNonNull(patientID, "Patient ID is required.");

        if (referringProfessional == null) {
            throw new IllegalArgumentException("Select a referring professional.");
        }
        if (requestedSpecialty == null && requestedProfessional == null) {
            throw new IllegalArgumentException("Select a specialty or a professional.");
        }
        if (requestedSpecialty != null && requestedProfessional != null
                && requestedProfessional.getSpecialty() != requestedSpecialty) {
            throw new IllegalArgumentException(
                    "The requested professional must have the requested specialty.");
        }

        this.referringProfessional = referringProfessional;
        this.requestedSpecialty = requestedSpecialty;
        this.requestedProfessional = requestedProfessional;
    }

    public boolean matchesProfessional(HealthcareProfessional candidate) {
        if (candidate == null) {
            return false;
        }
        if (requestedProfessional != null && !requestedProfessional.getProfessionalID().equals(candidate.getProfessionalID())) {
            return false;
        }
        return requestedSpecialty == null || candidate.getSpecialty() == requestedSpecialty;
    }

    public UUID getReferralID() { return referralID; }
    public UUID getPatientID() { return patientID; }
    public HealthcareProfessional getReferringProfessional() { return referringProfessional; }
    public Specialties getRequestedSpecialty() { return requestedSpecialty; }
    public HealthcareProfessional getRequestedProfessional() { return requestedProfessional; }
}