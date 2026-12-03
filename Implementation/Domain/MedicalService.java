package Implementation.Domain;

import java.util.Set;

public enum MedicalService {
    STANDARD_VISIT("Standard Visit", Set.of()),
    ULTRASOUND("Ultrasound", Set.of(
            ClinicResource.EXAM_ROOM_A, ClinicResource.ULTRASOUND_MACHINE, ClinicResource.ASSISTING_NURSE));

    private final String label;
    private final Set<ClinicResource> resources;

    MedicalService(String label, Set<ClinicResource> resources) {
        this.label = label;
        this.resources = resources;
    }

    public String label() {
        return label;
    }

    public static Set<ClinicResource> resourcesFor(String service) {
        if (service != null) {
            for (MedicalService predefined : values()) {
                if (predefined.label.equalsIgnoreCase(service.strip())) {
                    return predefined.resources;
                }
            }
        }
        return Set.of();
    }
}
