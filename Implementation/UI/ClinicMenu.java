package Implementation.UI;

import Implementation.Application.ClinicController;
import Implementation.Domain.Clinic;
import Implementation.Domain.ClinicResource;

import java.util.List;
import java.util.Map;
import java.util.Scanner;

public class ClinicMenu {

    private final Scanner sc;
    private final ClinicController controller;
    private final SelectionHelper selection;

    public ClinicMenu(Scanner sc, ClinicController controller) {
        this.sc = sc;
        this.controller = controller;
        this.selection = new SelectionHelper(sc);
    }

    public void run() {
        while (true) {
            System.out.println("""
                    
                    Clinic management
                    1. Add a clinic
                    2. Search for a clinic
                    3. List all clinics
                    4. Import availability from CSV
                    5. Export availability from CSV
                    6. Resources
                    0. Back
                    """);

            System.out.print("Choose an option: ");

            switch (sc.nextLine().trim()) {
                case "1" -> addClinic();
                case "2" -> searchClinic();
                case "3" -> listClinics();
                case "4" -> importAvailability();
                case "5" -> exportAvailability();
                case "6" -> manageResources();
                case "0" -> {
                    return;
                }
                default -> System.out.println("Invalid choice.");
            }
        }
    }

    private void manageResources() {
        Clinic clinic = selection.selectClinic(controller.getAllClinics());
        if (clinic == null) {
            return;
        }
        while (true) {
            try {
                Map<ClinicResource, Integer> capacities = controller.getResourceCapacities(clinic.getClinicID());
                ClinicResource resource = selection.select("Resources at " + clinic.getName() + ":",
                        List.of(ClinicResource.values()),
                        item -> item.label() + " (capacity " + capacities.getOrDefault(item, 0) + ")");
                if (resource == null) {
                    return;
                }
                String range = resource.maximumCapacity() == 1 ? "0 or 1" : "a non-negative whole number";
                System.out.print("Capacity for " + resource.label() + " (" + range + ", Enter to skip): ");
                if (!sc.hasNextLine()) {
                    return;
                }
                String input = sc.nextLine().trim();
                if (!input.isEmpty()) {
                    controller.setResourceCapacity(clinic.getClinicID(), resource, Integer.parseInt(input));
                    System.out.println("Capacity updated.");
                }
            } catch (NumberFormatException e) {
                System.out.println("Enter a whole number for capacity.");
            } catch (IllegalArgumentException | IllegalStateException e) {
                System.out.println("Could not update resources: " + e.getMessage());
            }
        }
    }

    private void runSelectedClinicMenu(Clinic clinic) {
        while (true) {
            System.out.println("\nSelected clinic: " + clinic.getName());
            System.out.println("1. View details");
            System.out.println("2. Delete clinic");
            System.out.println("0. Back");
            System.out.print("Choose an option: ");

            switch (sc.nextLine().trim()) {
                case "1" -> {
                    System.out.println("ID: " + clinic.getClinicID());
                    System.out.println("Name: " + clinic.getName());
                    System.out.println("Location: " + clinic.getLocation());
                }
                case "2" -> {
                    if (deleteClinic(clinic)) {
                        return;
                    }
                }
                case "0" -> {
                    return;
                }
                default -> System.out.println("Invalid choice.");
            }
        }
    }

    private void addClinic() {
        System.out.println("\nAdd a clinic");

        System.out.print("Clinic name: ");
        String name = sc.nextLine().trim();

        double latitude = readCoordinate("Latitude", -90, 90);
        double longitude = readCoordinate("Longitude", -180, 180);

        try {
            Clinic clinic = controller.addClinic(name, latitude, longitude);

            System.out.println("Clinic added successfully.");
            System.out.println("Clinic ID: " + clinic.getClinicID());

        } catch (IllegalArgumentException | IllegalStateException e) {
            System.out.println("Could not add clinic: " + e.getMessage());
        }
    }

    private void searchClinic() {
        System.out.print("Clinic name: ");
        String name = sc.nextLine().trim();

        try {
            List<Clinic> matches = controller.searchClinics(name);

            displaySelectableClinics(matches);

        } catch (IllegalArgumentException | IllegalStateException e) {
            System.out.println("Could not search clinics: " + e.getMessage());
        }
    }

    private boolean deleteClinic(Clinic clinic) {
        System.out.print("Delete " + clinic.getName() + "? (yes/no): ");

        if (!sc.nextLine().trim().equalsIgnoreCase("yes")) {
            System.out.println("Deletion cancelled.");
            return false;
        }

        try {
            controller.removeClinic(clinic.getClinicID());
            System.out.println("Clinic deleted successfully.");
            return true;

        } catch (IllegalArgumentException | IllegalStateException e) {
            System.out.println("Could not delete clinic: " + e.getMessage());
            return false;
        }
    }

    private void listClinics() {
        List<Clinic> clinics = controller.getAllClinics();

        displaySelectableClinics(clinics);
    }

    private void displaySelectableClinics(List<Clinic> clinics) {
        Clinic selected = selection.selectClinic(clinics);

        if (selected != null) {
            runSelectedClinicMenu(selected);
        }
    }

    private void importAvailability() {
        System.out.print("CSV file path or write the name of the file for the current directory (Enter to cancel): ");
        String filePath = sc.nextLine().trim();

        if (filePath.isEmpty()) {
            return;
        }

        try {
            controller.importAvailability(filePath);
            System.out.println("Import processing finished. Check any skipped-line messages.");
        } catch (RuntimeException e) {
            System.out.println("Import failed: " + e.getMessage());
        }
    }

    private void exportAvailability() {
        System.out.print("Destination CSV path or write the name of the file for the current directory (Enter to cancel): ");
        String filePath = sc.nextLine().trim();

        if (filePath.isEmpty()) {
            return;
        }

        try {
            if (java.nio.file.Files.exists(java.nio.file.Path.of(filePath))) {

                System.out.print("File already exists. Overwrite? (yes/no): ");

                if (!sc.nextLine().trim().equalsIgnoreCase("yes")) {
                    System.out.println("Export cancelled.");
                    return;
                }
            }

            controller.exportAvailability(filePath);

            System.out.println("Availability for all clinics exported to: " + filePath);

        } catch (RuntimeException e) {
            System.out.println("Export failed: " + e.getMessage());
        }
    }

    private double readCoordinate(String label, double min, double max) {
        while (true) {
            System.out.print(label + " (" + min + " to " + max + "): ");

            try {
                double value = Double.parseDouble(sc.nextLine().trim());

                if (Double.isFinite(value) && value >= min && value <= max) {
                    return value;
                }

                System.out.println("Enter a number between " + min + " and " + max + ".");

            } catch (NumberFormatException e) {
                System.out.println("Invalid number. Example: 45.5019");
            }
        }
    }
}
