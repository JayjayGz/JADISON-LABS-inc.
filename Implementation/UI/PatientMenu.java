package Implementation.UI;

import Implementation.Application.AppointmentController;
import Implementation.Application.PatientController;
import Implementation.Application.ProfessionalController;
import Implementation.Domain.*;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.*;

public class PatientMenu {
    private final Scanner sc;
    private final PatientController controller;
    private final ProfessionalController professionalController;
    private final AppointmentController appointmentController;
    private final AppointmentMenu appointmentMenu;
    private final WaitlistMenu waitlistMenu;
    private final SelectionHelper selection;

    private static final DateTimeFormatter DATE =
            DateTimeFormatter.ofPattern("MMMM d, uuuu", Locale.ENGLISH);

    public PatientMenu(
            Scanner sc,
            PatientController controller,
            ProfessionalController professionalController,
            AppointmentController appointmentController,
            AppointmentMenu appointmentMenu,
            WaitlistMenu waitlistMenu
    ) {
        this.sc = sc;
        this.controller = controller;
        this.professionalController = professionalController;
        this.appointmentController = appointmentController;
        this.selection = new SelectionHelper(sc);
        this.appointmentMenu = appointmentMenu;
        this.waitlistMenu = waitlistMenu;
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
                    5. Make a referral
                    6. View Referrals
                    7. Join waitlist
                    0. Back
                    """);

            switch (selection.readChoice(7)) {
                case 1 -> viewDetails(patient);
                case 2 -> appointmentMenu.selectAppointment(appointmentController.getPatientAppointments(patientID));
                case 3 -> scheduleAppointment(patient);
                case 4 -> appointmentMenu.exportPatientCalendar(patientID);
                case 5 -> makeReferral(patient);
                case 6 -> viewReferrals(patient);
                case 7 -> waitlistMenu.requestPlacement(patient, null, null, null, null);
                case 0 -> {
                    return;
                }
            }
        }
    }

    private void makeReferral(Patient patient) {
        List<HealthcareProfessional> professionals =
                professionalController.getAllProfessionals();

        if (professionals.isEmpty()) {
            System.out.println("No professionals are available to make a referral.");
            return;
        }

        System.out.println("Select the referring professional.");
        HealthcareProfessional referrer = selection.selectProfessional(professionals);
        if (referrer == null) {
            return;
        }

        String target = selection.select(
                "What does the referral request?",
                List.of("Specialty", "Specific professional", "Both"),
                option -> option
        );

        Specialties specialty = null;
        HealthcareProfessional requested = null;

        if (target.equals("Specialty") || target.equals("Both")) {
            specialty = selection.select(
                    "Select the requested specialty:",
                    List.of(Specialties.values()),
                    Specialties::name
            );
            if (specialty == null) {
                return;
            }
        }

        if (target.equals("Specific professional") || target.equals("Both")) {
            List<HealthcareProfessional> candidates = professionals;

            if (specialty != null) {
                Specialties selectedSpecialty = specialty;
                candidates = professionals.stream()
                        .filter(p -> p.getSpecialty() == selectedSpecialty)
                        .toList();
            }

            if (candidates.isEmpty()) {
                System.out.println("No professionals have the selected specialty.");
                return;
            }

            System.out.println("Select the requested professional.");
            requested = selection.selectProfessional(candidates);
            if (requested == null) {
                return;
            }
        }

        appointmentController.makeReferral(patient, referrer, specialty, requested);
        System.out.println("Referral saved.");
    }

    private void viewReferrals(Patient patient) {
        List<Referral> referrals =
                appointmentController.getPatientReferrals(patient.getPatientID());

        if (referrals.isEmpty()) {
            System.out.println("This patient has no referrals.");
            return;
        }

        System.out.println("Referrals for " + patient.getFirstName()
                + " " + patient.getLastName() + ":");

        for (Referral referral : referrals) {
            System.out.println(describeReferral(referral));
        }
    }

    private String describeReferral(Referral referral) {
        HealthcareProfessional referrer = referral.getReferringProfessional();
        List<String> targets = new ArrayList<>();

        if (referral.getRequestedSpecialty() != null) {
            targets.add(referral.getRequestedSpecialty().name());
        }

        HealthcareProfessional requested = referral.getRequestedProfessional();
        if (requested != null) {
            targets.add(requested.getFirstName() + " " + requested.getLastName());
        }

        return "From " + referrer.getFirstName() + " " + referrer.getLastName()
                + " — Requested: " + String.join(", ", targets)
                + " — ID: " + referral.getReferralID();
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
        try {
            String bookingMode = selection.select(
                    "How would you like to book?",
                    List.of("Without a referral", "From a referral"),
                    option -> option
            );
            if (bookingMode == null) {
                return;
            }

            Referral referral = null;

            if (bookingMode.equals("From a referral")) {
                List<Referral> referrals = appointmentController.getPatientReferrals(patient.getPatientID());

                if (referrals.isEmpty()) {
                    System.out.println("This patient has no referrals.");
                    return;
                }

                referral = selection.select(
                        "Select a referral:",
                        referrals,
                        this::describeReferral
                );

                if (referral == null) {
                    return;
                }
            }

            List<HealthcareProfessional> professionals = professionalController.getAllProfessionals();

            if (referral != null) {
                professionals = professionals.stream()
                        .filter(referral::matchesProfessional)
                        .toList();
            }

            if (professionals.isEmpty()) {
                System.out.println("No professionals match this booking.");
                offerWaitlist(patient, null, null, null, referral);
                return;
            }

            HealthcareProfessional professional =
                    selection.selectProfessional(professionals);

            if (professional == null) {
                return;
            }

            UUID professionalID = professional.getProfessionalID();
            String medicalService = selection.selectMedicalService();
            if (medicalService == null) {
                return;
            }

            System.out.print("Search from date (yyyy-MM-dd, Enter for today): ");
            LocalDate startDate = selection.readOptionalDate();
            if (startDate == null) {
                startDate = LocalDate.now();
            }

            List<Clinic> clinics =
                    appointmentController.requestAvailableClinics(professionalID, startDate, medicalService, null);

            if (clinics.isEmpty()) {
                System.out.println("This professional has no availability for " + medicalService + " from " + startDate + ".");
                offerWaitlist(patient, professional, null, startDate, referral);
                return;
            }

            Clinic clinic = selection.selectClinic(clinics);
            if (clinic == null) {
                return;
            }

            UUID clinicID = clinic.getClinicID();

            List<TimeSlot> slots = appointmentController
                    .requestAvailability(professionalID, clinicID, startDate, medicalService, null);

            if (slots.isEmpty()) {
                System.out.println("No available time slots at this clinic from " + startDate + ".");
                offerWaitlist(patient, professional, clinic, startDate, referral);
                return;
            }

            DateTimeFormatter formatter = DateTimeFormatter.ofPattern(
                    "EEEE, MMMM d, uuuu 'from' HH:mm", Locale.ENGLISH);

            TimeSlot chosenSlot = selection.select(
                    "Select an appointment time:",
                    slots,
                    slot -> slot.getStartDateTime().format(formatter)
                            + " to " + slot.getEndDateTime().toLocalTime()
            );

            if (chosenSlot == null) {
                return;
            }

            System.out.println("Book " + medicalService
                    + " with " + professional.getFirstName() + " " + professional.getLastName()
                    + " at " + clinic.getName()
                    + " on " + chosenSlot.getStartDateTime().format(formatter)
                    + " to " + chosenSlot.getEndDateTime().toLocalTime() + "? (yes/no)");

            if (!sc.hasNextLine() || !sc.nextLine().trim().equalsIgnoreCase("yes")) {
                System.out.println("Booking cancelled.");
                return;
            }

            Appointment appointment = appointmentController.scheduleAppointment(
                    patient,
                    professionalID,
                    clinicID,
                    chosenSlot.getStartDateTime(),
                    medicalService,
                    referral
            );

            System.out.println("Appointment requested successfully.");
            System.out.println("Appointment ID: " + appointment.getAppointmentID());

        } catch (RuntimeException e) {
            System.out.println("Could not book appointment: " + e.getMessage());
        }
    }

    private void offerWaitlist(Patient patient, HealthcareProfessional professional, Clinic clinic,
                               LocalDate startDate, Referral referral) {
        System.out.print("Join the waitlist? (yes/no): ");
        if (sc.hasNextLine() && sc.nextLine().trim().equalsIgnoreCase("yes")) {
            waitlistMenu.requestPlacement(patient, professional, clinic, startDate, referral);
        }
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
