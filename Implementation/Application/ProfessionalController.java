package Implementation.Application;

import Implementation.Catalog.HealthcareProfessionalCatalog;
import Implementation.Domain.HealthcareProfessional;
import Implementation.Domain.Specialties;

import java.util.List;
import java.util.Locale;
import java.util.UUID;

public class ProfessionalController {
    private final HealthcareProfessionalCatalog professionalCatalog;

    public ProfessionalController(HealthcareProfessionalCatalog professionalCatalog) {
        this.professionalCatalog = professionalCatalog;
    }

    public HealthcareProfessional addProfessional(String firstName, String lastName, Specialties specialty) {
        if (firstName == null || firstName.isBlank() || lastName == null || lastName.isBlank()) {
            throw new IllegalArgumentException("Names cannot be empty.");
        }

        if (specialty == null) {
            throw new IllegalArgumentException("Select a specialty.");
        }

        HealthcareProfessional professional = new HealthcareProfessional(firstName.trim(), lastName.trim(), specialty);

        professionalCatalog.add(professional);
        return professional;
    }

    public List<HealthcareProfessional> getAllProfessionals() {
        return professionalCatalog.getAll();
    }

    public List<HealthcareProfessional> searchProfessionals(String name) {
        if (name == null || name.isBlank()) {
            throw new IllegalArgumentException("Enter a name.");
        }

        String query = name.trim().toLowerCase(Locale.ROOT);

        return professionalCatalog.getAll().stream()
                .filter(p -> (p.getFirstName() + " " + p.getLastName())
                        .toLowerCase(Locale.ROOT)
                        .contains(query))
                .toList();
    }

    public HealthcareProfessional findProfessionalByID(UUID id) {
        return professionalCatalog.findByID(id);
    }
}