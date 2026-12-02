package Implementation.UI;

import Implementation.Application.AppointmentController;
import Implementation.Application.ClinicController;
import Implementation.Application.PatientController;
import Implementation.Application.ProfessionalController;
import Implementation.Domain.*;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.*;

public class PatientMenu {
    private final Scanner sc;
    private final PatientController controller;
    private final ProfessionalController professionalController;
    private final AppointmentController appointmentController;
    private final AppointmentMenu appointmentMenu;
    private final SelectionHelper selection;

    private static final DateTimeFormatter DATE =
            DateTimeFormatter.ofPattern("MMMM d, uuuu", Locale.ENGLISH);

    public PatientMenu(
            Scanner sc,
            PatientController controller,
            ProfessionalController professionalController,
            AppointmentController appointmentController,
            AppointmentMenu appointmentMenu
    ) {
        this.sc = sc;
        this.controller = controller;
        this.professionalController = professionalController;
        this.appointmentController = appointmentController;
        this.selection = new SelectionHelper(sc);
        this.appointmentMenu = appointmentMenu;
    }

    public void run() {
        while (true) {
            System.out.println("""
                    
                    Patient management
                    1. Add a patient
                    2. Search for a patient
                    3. List all patients
                    0. Back
                    """);

            System.out.print("Choose an option: ");

            if (!sc.hasNextLine()) {
                return;
            }

            try {
                switch (sc.nextLine().trim()) {
                    case "1" -> addPatient();
                    case "2" -> searchPatient();
                    case "3" -> displaySelectablePatients(
                            controller.getAllPatients()
                    );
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

    private void addPatient() {
        System.out.println("\nAdd a patient");

        String firstName = readRequiredText("First name: ");
        String lastName = readRequiredText("Last name: ");

        System.out.print("Insurance number (Enter to skip): ");
        String insuranceNumber = sc.nextLine().trim();

        LocalDate dateOfBirth = readDateOfBirth();

        System.out.print("Phone number (Enter to skip): ");
        String phoneNumber = sc.nextLine().trim();

        Patient patient = controller.addPatient(
                firstName,
                lastName,
                insuranceNumber,
                dateOfBirth,
                phoneNumber
        );

        System.out.println("Patient added successfully.");
        System.out.println("ID: " + patient.getPatientID());
    }

    private void searchPatient() {
        System.out.print("Patient name: ");
        String name = sc.nextLine().trim();

        displaySelectablePatients(controller.searchPatients(name));
    }

    private void displaySelectablePatients(List<Patient> patients) {
        Patient selected = selection.selectPatient(patients);

        if (selected != null) {
            runSelectedPatientMenu(selected.getPatientID());
        }
    }

    private void runSelectedPatientMenu(UUID patientID) {
        while (true) {
            Patient patient = controller.findPatientByID(patientID);

            System.out.println(
                    "\nSelected patient: "
                            + patient.getFirstName() + " "
                            + patient.getLastName()
            );

            System.out.println("""
                    1. View details
                    2. View appointments
                    3. Schedule an appointment
                    4. Export calendar
                    0. Back
                    """);

            switch (selection.readChoice(4)) {
                case 1 -> viewDetails(patient);
                case 2 -> appointmentMenu.selectAppointment(appointmentController.getPatientAppointments(patientID));
                case 3 -> scheduleAppointment(patient);
                case 4 -> appointmentMenu.exportPatientCalendar(patientID);
                case 0 -> {
                    return;
                }
            }
        }
    }

    private void viewDetails(Patient patient) {
        System.out.println("ID: " + patient.getPatientID());
        System.out.println(
                "Name: " + patient.getFirstName()
                        + " " + patient.getLastName()
        );
        System.out.println(
                "Insurance number: "
                        + displayOptional(patient.getInsuranceNumber())
        );
        System.out.println(
                "Date of birth: "
                        + (patient.getDateOfBirth() == null
                        ? "Not provided"
                        : patient.getDateOfBirth().format(DATE))
        );
        System.out.println(
                "Phone number: "
                        + displayOptional(patient.getPhoneNumber())
        );
    }

    private void scheduleAppointment(Patient patient) {
        HealthcareProfessional professional = selection.selectProfessional(professionalController.getAllProfessionals());

        if (professional == null) {
            return;
        }

        LocalDate startDate = selection.readAvailabilityStartDate();

        List<Clinic> clinics = appointmentController.requestAvailableClinics(professional.getProfessionalID(), startDate);

        if (clinics.isEmpty()) {
            System.out.println("This professional has no future availability " + "on or after the selected date.");
            return;
        }

        Clinic clinic = selection.selectClinic(clinics);

        if (clinic == null) {
            return;
        }

        LocalDateTime now = LocalDateTime.now();

        List<TimeSlot> slots = appointmentController.requestAvailability(professional.getProfessionalID(), clinic.getClinicID(), startDate)
                .stream()
                .filter(slot -> slot.getStartDateTime().isAfter(now))
                .sorted(Comparator.comparing(TimeSlot::getStartDateTime))
                .toList();

        if (slots.isEmpty()) {
            System.out.println("No availability remains at this clinic.");
            return;
        }

        DateTimeFormatter date = DateTimeFormatter.ofPattern(
                "EEEE, MMMM d, uuuu", Locale.ENGLISH
        );
        DateTimeFormatter time = DateTimeFormatter.ofPattern("H:mm");

        TimeSlot selectedSlot = selection.select(
                "Available dates and times at " + clinic.getName() + ":",
                slots,
                slot -> slot.getStartDateTime().format(date)
                        + " from " + slot.getStartDateTime().format(time)
                        + " to " + slot.getEndDateTime().format(time)
        );

        if (selectedSlot == null) {
            return;
        }


        String medicalService;

        do {
            System.out.print("Medical service: ");
            medicalService = sc.nextLine().trim();

            if (medicalService.isBlank()) {
                System.out.println("Medical service cannot be empty.");
            }
        } while (medicalService.isBlank());

        Specialties referralType = appointmentMenu.selectReferralType(
                "Select the specialty requested by the referral (0 to skip):"
        );

        System.out.print("Book this appointment? (yes/no): ");

        if (!sc.nextLine().trim().equalsIgnoreCase("yes")) {
            System.out.println("Booking cancelled.");
            return;
        }

        appointmentController.scheduleAppointment(
                patient,
                professional.getProfessionalID(),
                clinic.getClinicID(),
                selectedSlot.getStartDateTime(),
                medicalService,
                referralType
        );

        System.out.println("Appointment booked successfully.");
    }

    private String readRequiredText(String prompt) {
        while (true) {
            System.out.print(prompt);
            String value = sc.nextLine().trim();

            if (!value.isBlank()) {
                return value;
            }

            System.out.println("This field cannot be empty.");
        }
    }

    private LocalDate readDateOfBirth() {
        while (true) {
            System.out.print(
                    "Date of birth (yyyy-MM-dd, Enter to skip): "
            );
            String input = sc.nextLine().trim();

            if (input.isEmpty()) {
                return null;
            }

            try {
                LocalDate date = LocalDate.parse(input);

                if (date.isAfter(LocalDate.now())) {
                    System.out.println("Date of birth cannot be in the future.");
                    continue;
                }

                return date;

            } catch (DateTimeParseException e) {
                System.out.println("Invalid date. Example: 2000-05-23");
            }
        }
    }

    private String displayOptional(String value) {
        return value == null || value.isBlank() ? "Not provided" : value;
    }
}
