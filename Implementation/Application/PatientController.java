package Implementation.Application;

import Implementation.Catalog.PatientCatalog;
import Implementation.Domain.Patient;

import java.time.LocalDate;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

public class PatientController {
    private final PatientCatalog patientCatalog;

    public PatientController(PatientCatalog patientCatalog) {
        this.patientCatalog = patientCatalog;
    }

    public Patient addPatient(
            String firstName,
            String lastName,
            String insuranceNumber,
            LocalDate dateOfBirth,
            String phoneNumber
    ) {
        if (firstName == null || firstName.isBlank() || lastName == null || lastName.isBlank()) {
            throw new IllegalArgumentException("Names cannot be empty.");
        }

        if (dateOfBirth != null && dateOfBirth.isAfter(LocalDate.now())) {
            throw new IllegalArgumentException("Date of birth cannot be in the future.");
        }

        Patient patient = new Patient(
                firstName.trim(),
                lastName.trim(),
                optionalText(insuranceNumber),
                dateOfBirth,
                UUID.randomUUID(),
                optionalText(phoneNumber)
        );

        patientCatalog.add(patient);
        return patient;
    }

    public List<Patient> getAllPatients() {
        return patientCatalog.getAll();
    }

    public List<Patient> searchPatients(String name) {
        if (name == null || name.isBlank()) {
            throw new IllegalArgumentException("Enter a patient name.");
        }

        String query = name.trim().toLowerCase(Locale.ROOT);

        return patientCatalog.getAll().stream()
                .filter(p -> (p.getFirstName() + " " + p.getLastName())
                        .toLowerCase(Locale.ROOT)
                        .contains(query))
                .toList();
    }

    public Patient findPatientByID(UUID patientID) {
        if (patientID == null) {
            throw new IllegalArgumentException("Patient ID cannot be null.");
        }

        return patientCatalog.findByID(patientID);
    }

    private String optionalText(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }
}