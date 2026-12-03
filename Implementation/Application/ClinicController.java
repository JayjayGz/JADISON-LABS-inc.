package Implementation.Application;

import Implementation.Catalog.ClinicCatalog;
import Implementation.Catalog.ResourceCatalog;
import Implementation.Domain.Clinic;
import Implementation.Domain.ClinicResource;
import Implementation.Domain.Utils.Coordinates;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.time.Clock;
import java.time.LocalDateTime;

public class ClinicController {
    private final ClinicCatalog clinicCatalog;
    private final AvailabilityFileManager fileManager;
    private final ResourceCatalog resources = new ResourceCatalog();
    private final Clock clinicClock;

    public ClinicController(
            ClinicCatalog clinicCatalog,
            AvailabilityFileManager fileManager
    ) {
        this(clinicCatalog, fileManager, Clock.systemDefaultZone());
    }

    public ClinicController(ClinicCatalog clinicCatalog, AvailabilityFileManager fileManager, Clock clinicClock) {
        this.clinicCatalog = clinicCatalog;
        this.fileManager = fileManager;
        this.clinicClock = clinicClock;
    }

    public Map<ClinicResource, Integer> getResourceCapacities(UUID clinicID) {
        return resources.getCapacities(clinicID);
    }

    public void setResourceCapacity(UUID clinicID, ClinicResource resource, int capacity) {
        resources.setCapacity(clinicID, resource, capacity, LocalDateTime.now(clinicClock));
    }

    public void importAvailability(String filePath) {
        fileManager.importAvailability(filePath);
    }

    public void exportAvailability(String filePath) {
        fileManager.exportAvailability(filePath);
    }

    public Clinic addClinic(String name, double latitude, double longitude) {
        if (name == null || name.isBlank()) {
            throw new IllegalArgumentException("Clinic name cannot be empty.");
        }

        if (!Double.isFinite(latitude) || latitude < -90 || latitude > 90) {
            throw new IllegalArgumentException("Latitude must be between -90 and 90.");
        }

        if (!Double.isFinite(longitude) || longitude < -180 || longitude > 180) {
            throw new IllegalArgumentException("Longitude must be between -180 and 180.");
        }

        Clinic clinic = new Clinic(
                UUID.randomUUID(),
                name.trim(),
                new Coordinates(latitude, longitude),
                new ArrayList<>(),
                new ArrayList<>(),
                new ArrayList<>()
        );

        clinicCatalog.add(clinic);
        return clinic;
    }

    public void removeClinic(UUID clinicID) {
        if (clinicID == null) {
            throw new IllegalArgumentException("Clinic ID cannot be null.");
        }

        clinicCatalog.remove(clinicID);
    }

    public List<Clinic> getAllClinics() {
        return clinicCatalog.getAll();
    }

    public List<Clinic> searchClinics(String name) {
        if (name == null || name.isBlank()) {
            throw new IllegalArgumentException("Enter a clinic name.");
        }

        String query = name.trim().toLowerCase(java.util.Locale.ROOT);

        return clinicCatalog.getAll().stream()
                .filter(c -> c.getName()
                        .toLowerCase(java.util.Locale.ROOT)
                        .contains(query))
                .toList();
    }

    public Clinic findClinicByID(UUID clinicID) {
        return clinicCatalog.findByID(clinicID);
    }
}
