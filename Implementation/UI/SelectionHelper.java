package Implementation.UI;

import Implementation.Domain.Clinic;
import Implementation.Domain.HealthcareProfessional;
import Implementation.Domain.MedicalService;
import Implementation.Domain.Patient;

import java.time.LocalDate;
import java.time.LocalTime;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.List;
import java.util.Scanner;
import java.util.function.Function;

public class SelectionHelper {
    private final Scanner sc;

    public SelectionHelper(Scanner sc) {
        this.sc = sc;
    }

    public int readChoice(int maximum) {
        while (true) {
            System.out.print("Choose an option: ");

            if (!sc.hasNextLine()) {
                return 0;
            }

            try {
                int choice = Integer.parseInt(sc.nextLine().trim());

                if (choice >= 0 && choice <= maximum) {
                    return choice;
                }
            } catch (NumberFormatException e) {
                // Display the message below
            }

            System.out.println(
                    "Enter a number from 0 to " + maximum + "."
            );
        }
    }

    public <T> T select(String title, List<T> items, Function<T, String> label) {
        if (items.isEmpty()) {
            System.out.println("No matching records found.");
            return null;
        }

        System.out.println("\n" + title);

        for (int i = 0; i < items.size(); i++) {
            System.out.println((i + 1) + ". " + label.apply(items.get(i)));
        }

        System.out.println("0. Back");

        int choice = readChoice(items.size());

        return choice == 0 ? null : items.get(choice - 1);
    }

    public Clinic selectClinic(List<Clinic> clinics) {
        return select(
                "Select a clinic:",
                clinics,
                c -> c.getName() + " — " + c.getClinicID()
        );
    }

    public HealthcareProfessional selectProfessional(List<HealthcareProfessional> professionals) {
        return select(
                "Select a professional:",
                professionals,
                p -> p.getFirstName() + " " + p.getLastName()
                        + " — " + p.getSpecialty()
                        + " — " + p.getProfessionalID()
        );
    }

    public Patient selectPatient(List<Patient> patients) {
        return select(
                "Select a patient:",
                patients,
                p -> p.getFirstName() + " " + p.getLastName()
                        + " — " + p.getPatientID()
        );
    }

    public String selectMedicalService() {
        String otherService = "Other service";
        List<String> services = new ArrayList<>();
        for (MedicalService service : MedicalService.values()) {
            services.add(service.label());
        }
        services.add(otherService);
        String selected = select("Select a medical service:", services, service -> service);
        if (!otherService.equals(selected)) {
            return selected;
        }

        System.out.print("Medical service name (Enter to cancel): ");
        if (!sc.hasNextLine()) {
            return null;
        }
        String name = sc.nextLine().trim();
        return name.isBlank() ? null : name;
    }

    public LocalDate readDate() {
        LocalDate date = readOptionalDate();
        return date == null ? LocalDate.now() : date;
    }

    public LocalDate readOptionalDate() {
        while (sc.hasNextLine()) {
            String input = sc.nextLine().trim();

            if (input.isEmpty() || input.equalsIgnoreCase("today")) {
                return null;
            }

            try {
                return LocalDate.parse(input);
            } catch (DateTimeParseException e) {
                System.out.println("Invalid date. Please try again, for example: 2026-11-18.");
            }
        }
        return null;
    }

    public LocalDate readAvailabilityStartDate() {
        while (true) {
            System.out.print("Starting date (yyyy-MM-dd, Enter for today): ");

            String input = sc.nextLine().trim();

            if (input.isEmpty() || input.equalsIgnoreCase("today")) {
                return LocalDate.now();
            }

            try {
                return LocalDate.parse(input);
            } catch (DateTimeParseException e) {
                System.out.println("Invalid date. Please try again.");
            }
        }
    }

    public LocalTime readTime() {
        while (true) {
            String input = sc.nextLine().trim();

            if (input.isEmpty()) {
                return LocalTime.now();
            }

            try {
                return LocalTime.parse(input);
            } catch (DateTimeParseException e) {
                System.out.println("Invalid Time. Please try again, for example: 09:30).");
            }
        }
    }
}
