package Implementation.UI;

import Implementation.Application.AppointmentController;
import Implementation.Application.ClinicController;
import Implementation.Application.ProfessionalController;
import Implementation.Domain.*;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.*;
import java.util.stream.Collectors;

public class ProfessionalMenu {
    private final Scanner sc;
    private final ProfessionalController controller;
    private final ClinicController clinicController;
    private final AppointmentController appointmentController;
    private final AppointmentMenu appointmentMenu;
    private final SelectionHelper selection;

    private static final DateTimeFormatter DATE =
            DateTimeFormatter.ofPattern("EEEE, MMMM d, uuuu", Locale.ENGLISH);

    private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("H:mm");

    public ProfessionalMenu(
            Scanner sc,
            ProfessionalController controller,
            ClinicController clinicController,
            AppointmentController appointmentController,
            AppointmentMenu appointmentMenu
    ) {
        this.sc = sc;
        this.controller = controller;
        this.clinicController = clinicController;
        this.appointmentController = appointmentController;
        this.selection = new SelectionHelper(sc);
        this.appointmentMenu = appointmentMenu;
    }

    public void run() {
        while (true) {
            System.out.println("""
                    
                    Professional management
                    1. Add a professional
                    2. Search for a professional
                    3. List all professionals
                    0. Back
                    """);

            System.out.print("Choose an option: ");

            if (!sc.hasNextLine()) {
                return;
            }

            try {
                switch (sc.nextLine().trim()) {
                    case "1" -> addProfessional();
                    case "2" -> searchProfessional();
                    case "3" -> displaySelectableProfessionals(controller.getAllProfessionals());
                    case "0" -> {
                        return;
                    }
                    default -> System.out.println("Invalid choice.");
                }
            } catch (RuntimeException e) {
                System.out.println("Operation failed: " + e.getMessage());
            }
        }
    }

    private void addProfessional() {
        System.out.println("\nAdd a professional");

        System.out.print("First name: ");
        String firstName = sc.nextLine().trim();

        System.out.print("Last name: ");
        String lastName = sc.nextLine().trim();

        Specialties[] specialties = Specialties.values();

        for (int i = 0; i < specialties.length; i++) {
            System.out.println((i + 1) + ". " + specialties[i]);
        }

        System.out.println("0. Cancel");

        int choice = selection.readChoice(specialties.length);

        if (choice == 0) {
            return;
        }

        HealthcareProfessional professional = controller.addProfessional(firstName, lastName, specialties[choice - 1]);

        System.out.println("Professional added successfully.");
        System.out.println("ID: " + professional.getProfessionalID());
    }

    private void searchProfessional() {
        System.out.print("Professional name: ");
        String name = sc.nextLine().trim();

        displaySelectableProfessionals(controller.searchProfessionals(name));
    }

    private void runSelectedProfessionalMenu(UUID professionalID) {
        while (true) {
            HealthcareProfessional professional = controller.findProfessionalByID(professionalID);

            System.out.println("\nSelected professional: " + professional.getFirstName() + " " + professional.getLastName());

            System.out.println("""
                    1. View details
                    2. View schedule
                    3. Add availability
                    4. View appointments
                    5. Export calendar
                    0. Back
                    """);

            switch (selection.readChoice(5)) {
                case 1 -> {
                    System.out.println("ID: " + professional.getProfessionalID());
                    System.out.println("Name: " + professional.getFirstName() + " " + professional.getLastName());
                    System.out.println("Specialty: " + professional.getSpecialty());
                }
                case 2 -> viewSchedule(professional);
                case 3 -> addAvailability(professionalID);
                case 4 -> appointmentMenu.selectAppointment(appointmentController.getProfessionalAppointments(professionalID));
                case 5 -> appointmentMenu.exportProfessionalCalendar(professionalID);
                case 0 -> {
                    return;
                }
            }
        }
    }

    private void viewSchedule(HealthcareProfessional professional) {
        System.out.println("""
            
            View schedule
            1. Available slots only
            2. Booked slots only
            3. All slots
            0. Back
            """);

        int choice = selection.readChoice(3);

        if (choice == 0) {
            return;
        }

        List<TimeSlot> slots = professional.getSchedule()
                .getTimeSlots()
                .stream()
                .filter(slot -> switch (choice) {
                    case 1 -> slot.isAvailable();
                    case 2 -> !slot.isAvailable();
                    default -> true;
                })
                .sorted(Comparator.comparing(TimeSlot::getStartDateTime))
                .toList();

        if (slots.isEmpty()) {
            System.out.println("No matching time slots found.");
            return;
        }

        Map<UUID, List<TimeSlot>> slotsByClinic = slots.stream()
                .collect(Collectors.groupingBy(
                        TimeSlot::getClinicID,
                        LinkedHashMap::new,
                        Collectors.toList()
                ));

        for (Map.Entry<UUID, List<TimeSlot>> entry : slotsByClinic.entrySet()) {

            Clinic clinic = clinicController.findClinicByID(entry.getKey());

            System.out.println("\nClinic: " + clinic.getName() + " — " + clinic.getClinicID());

            for (TimeSlot slot : entry.getValue()) {
                String status = slot.isAvailable() ? "Available" : "Booked";

                System.out.println(
                        "  " + slot.getStartDateTime().format(DATE)
                                + " from " + slot.getStartDateTime().format(TIME)
                                + " to " + slot.getEndDateTime().format(TIME)
                                + " [" + status + "]"
                );
            }
        }
    }

    private void addAvailability(UUID professionalID) {
        Clinic clinic = selection.selectClinic(clinicController.getAllClinics());

        if (clinic == null) {
            return;
        }

        addAvailability(sc, appointmentController, professionalID, clinic.getClinicID());
    }

    private void addAvailability(Scanner sc, AppointmentController controller, UUID professionalID, UUID clinicID) {
        System.out.print("Starting date (yyyy-MM-dd, 'today', or Enter for today): ");
        LocalDate startDate = selection.readDate();

        System.out.print("End date (yyyy-MM-dd, 'today', or Enter for today): ");
        LocalDate endDate = selection.readDate();

        System.out.print("Start time (HH:mm): ");
        LocalTime startTime = selection.readTime();

        System.out.print("End time (HH:mm): ");
        LocalTime endTime = selection.readTime();

        if (endDate.isBefore(startDate)) {
            throw new IllegalArgumentException("End date must not be before start date");
        }

        if (!endTime.isAfter(startTime)) {
            throw new IllegalArgumentException("End time must be after start time");
        }

        System.out.print("Pattern (DAILY, WEEKLY, BI_WEEKLY, MONTHLY): ");
        Pattern pattern = Pattern.valueOf(sc.nextLine().trim().toUpperCase(Locale.ROOT));

        Set<DayOfWeek> weekDays = new HashSet<>();
        Set<Integer> monthDays = new HashSet<>();

        switch (pattern) {
            case WEEKLY, BI_WEEKLY -> {
                System.out.print("Weekdays separated by commas " + "(e.g. MONDAY,WEDNESDAY): ");

                for (String value : sc.nextLine().split(",", -1)) {
                    weekDays.add(DayOfWeek.valueOf(value.trim().toUpperCase(Locale.ROOT)));
                }
            }

            case MONTHLY -> {
                System.out.print("Days of month separated by commas (e.g. 1,15,28): ");

                for (String value : sc.nextLine().split(",", -1)) {
                    int day = Integer.parseInt(value.trim());

                    if (day < 1 || day > 31) {
                        throw new IllegalArgumentException("Days of month must be between 1 and 31");
                    }

                    monthDays.add(day);
                }
            }

            case DAILY -> {}
        }

        Recurrence recurrence = new Recurrence(weekDays, monthDays, pattern);

        controller.createAvailability(
                professionalID,
                clinicID,
                startDate,
                endDate,
                startTime,
                endTime,
                recurrence
        );

        System.out.println("Finished processing availability.");
    }

    private void displaySelectableProfessionals(List<HealthcareProfessional> professionals) {
        HealthcareProfessional selected = selection.selectProfessional(professionals);

        if (selected != null) {
            runSelectedProfessionalMenu(selected.getProfessionalID());
        }
    }
}
