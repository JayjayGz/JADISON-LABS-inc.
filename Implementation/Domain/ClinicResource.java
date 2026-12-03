package Implementation.Domain;

public enum ClinicResource {
    EXAM_ROOM_A("Exam Room A", 1),
    ULTRASOUND_MACHINE("Ultrasound Machine", 1),
    ASSISTING_NURSE("Assisting Nurse", Integer.MAX_VALUE);

    private final String label;
    private final int maximumCapacity;

    ClinicResource(String label, int maximumCapacity) {
        this.label = label;
        this.maximumCapacity = maximumCapacity;
    }

    public String label() {
        return label;
    }

    public int maximumCapacity() {
        return maximumCapacity;
    }
}
