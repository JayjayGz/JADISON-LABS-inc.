package Implementation.UI;

import Implementation.Application.AppointmentController;
import Implementation.Application.ProfessionalController;
import Implementation.Domain.*;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.FileAlreadyExistsException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.*;
import java.util.function.Function;

public class AppointmentMenu {
    private final Scanner sc;
    private final AppointmentController controller;
    private final ProfessionalController professionalController;
    private final SelectionHelper selection;

    private static final DateTimeFormatter DATE_TIME = DateTimeFormatter.ofPattern("EEEE, MMMM d, uuuu 'at' H:mm", Locale.ENGLISH);
    private static final DateTimeFormatter ARRIVAL_TIME = DateTimeFormatter.ofPattern("H:mm", Locale.ENGLISH);

    public AppointmentMenu(Scanner sc, AppointmentController controller, ProfessionalController professionalController) {
        this.sc = sc;
        this.controller = controller;
        this.professionalController = professionalController;
        this.selection = new SelectionHelper(sc);
    }

    public void exportProfessionalCalendar(UUID professionalID) {
        exportCalendar(startDate -> controller.exportProfessional(professionalID, startDate));
    }

    public void exportPatientCalendar(UUID patientID) {
        exportCalendar(startDate -> controller.exportPatient(patientID, startDate));
    }

    public void exportReferralCalendar() {
        Specialties referralType = selectReferralType("Select a referral type:");
        if (referralType != null) {
            exportCalendar(startDate -> controller.exportReferralType(referralType, startDate));
        }
    }

    public Specialties selectReferralType(String title) {
        return selection.select(title, List.of(Specialties.values()), Specialties::name);
    }

    private void exportCalendar(Function<LocalDate, Optional<String>> generateCalendar) {
        System.out.print("Starting date (yyyy-MM-dd, Enter for today): ");
        LocalDate startDate = selection.readOptionalDate();
        try {
            Optional<String> content = generateCalendar.apply(startDate);
            if (content.isEmpty()) {
                System.out.println("No matching appointments to export.");
                return;
            }

            System.out.print("Calendar file path (Enter for appointments.ics): ");
            if (!sc.hasNextLine()) {
                return;
            }
            String filename = sc.nextLine().trim();
            if (!filename.toLowerCase(Locale.ROOT).endsWith(".ics")) {
                filename = filename.isEmpty() ? "appointments.ics" : filename + ".ics";
            }
            Path destination = Path.of(filename).toAbsolutePath().normalize();
            saveCalendar(destination, content.get());
            System.out.println("Calendar saved to " + destination);
        } catch (FileAlreadyExistsException e) {
            System.out.println("A calendar file already exists at that path. Choose a different filename.");
        } catch (IOException | RuntimeException e) {
            System.out.println("Could not export calendar: " + e.getMessage());
        }
    }

    private void saveCalendar(Path destination, String content) throws IOException {
        Path temporaryFile = Files.createTempFile(destination.getParent(), ".appointments-", ".tmp");
        try {
            Files.writeString(temporaryFile, content, StandardCharsets.UTF_8);
            Files.move(temporaryFile, destination);
        } finally {
            Files.deleteIfExists(temporaryFile);
        }
    }

    public void selectAppointment(List<Appointment> appointments) {
        Appointment selected = selection.select(
                "Select an appointment:",
                appointments,
                a -> a.getTimeSlot().getStartDateTime().format(DATE_TIME)
                        + " — " + a.getMedicalService()
                        + " — " + displayStatus(a)
                        + " — " + a.getAppointmentID()
        );

        if (selected != null) {
            run(selected.getAppointmentID());
        }
    }

    public void run(UUID appointmentID) {
        while (true) {
            Appointment appointment;

            try {
                appointment = controller.findAppointmentByID(appointmentID);
            } catch (RuntimeException e) {
                System.out.println("Could not load appointment: " + e.getMessage());
                return;
            }

            System.out.println(
                    "\nAppointment: "
                            + appointment.getTimeSlot()
                            .getStartDateTime().format(DATE_TIME)
                            + " — " + displayStatus(appointment)
            );

            boolean open = appointment.isOpen();

            System.out.println("1. View details");

            if (open) {
                System.out.println("2. Confirm appointment");
                System.out.println("3. Cancel appointment");
                System.out.println("4. Reschedule appointment");
                System.out.println(appointment.canRegisterArrival()
                        ? "5. Register arrival"
                        : "5. Finalize appointment");
            }

            System.out.println("0. Back");

            int choice = selection.readChoice(open ? 5 : 1);

            try {
                switch (choice) {
                    case 1 -> viewDetails(appointment);

                    case 2 -> {
                        controller.confirmAppointment(appointmentID);
                        System.out.println("Appointment confirmed.");
                    }

                    case 3 -> {
                        System.out.print("Cancel this appointment? (yes/no): ");

                        if (!sc.hasNextLine()) {
                            return;
                        }

                        if (sc.nextLine().trim().equalsIgnoreCase("yes")) {
                            controller.cancelAppointment(appointmentID);
                            System.out.println("Appointment cancelled.");
                        }
                    }

                    case 4 -> rescheduleAppointment(appointment);

                    case 5 -> registerArrivalOrFinalize(appointment);

                    case 0 -> {
                        return;
                    }
                }
            } catch (RuntimeException e) {
                System.out.println("Operation failed: " + e.getMessage());
            }
        }
    }

    private void registerArrivalOrFinalize(Appointment appointment) {
        UUID appointmentID = appointment.getAppointmentID();
        if (appointment.canRegisterArrival()) {
            controller.registerPatientArrival(appointmentID);
            System.out.println("Arrival registered.");
        } else {
            System.out.print("Additional notes (Enter to finalize without notes): ");
            if (sc.hasNextLine()) {
                controller.finalizeAppointment(appointmentID, sc.nextLine());
                System.out.println("Appointment finalized.");
            }
        }
    }

    private void rescheduleAppointment(Appointment appointment) {
        UUID appointmentID = appointment.getAppointmentID();
        Referral referral = appointment.getReferral();

        List<HealthcareProfessional> professionals = professionalController.getAllProfessionals();

        if (referral != null) {
            professionals = professionals.stream()
                    .filter(referral::matchesProfessional)
                    .toList();
        }

        if (professionals.isEmpty()) {
            System.out.println("No eligible professionals are available for this appointment.");
            return;
        }

        HealthcareProfessional professional = selection.selectProfessional(professionals);

        if (professional == null) {
            return;
        }

        LocalDate startDate = LocalDate.now();
        String medicalService = appointment.getMedicalService();

        List<Clinic> clinics = controller.requestAvailableClinics(
                professional.getProfessionalID(), startDate, medicalService, appointmentID);

        if (clinics.isEmpty()) {
            System.out.println("This professional has no future availability.");
            return;
        }

        Clinic clinic = selection.selectClinic(clinics);

        if (clinic == null) {
            return;
        }

        List<TimeSlot> slots = controller.requestAvailability(
                professional.getProfessionalID(), clinic.getClinicID(), startDate, medicalService, appointmentID);

        TimeSlot selectedSlot = selection.select(
                "Select a new appointment time:",
                slots,
                slot -> slot.getStartDateTime().format(DATE_TIME) + " to " + slot.getEndDateTime().toLocalTime()
        );

        if (selectedSlot == null) {
            return;
        }

        System.out.print("Reschedule to this slot? (yes/no): ");

        if (!sc.hasNextLine() || !sc.nextLine().trim().equalsIgnoreCase("yes")) {
            System.out.println("Rescheduling cancelled.");
            return;
        }

        controller.rescheduleAppointment(appointmentID, professional.getProfessionalID(), clinic.getClinicID(), selectedSlot.getStartDateTime());

        System.out.println("Appointment rescheduled successfully.");
    }

    private void viewDetails(Appointment appointment) {
        System.out.println("ID: " + appointment.getAppointmentID());

        System.out.println("Patient: " + appointment.getPatient().getFirstName() + " " + appointment.getPatient().getLastName());

        System.out.println("Service: " + appointment.getMedicalService());
        Set<ClinicResource> reservations = controller.getReservedResources(appointment.getAppointmentID());
        if (!reservations.isEmpty()) {
            List<String> labels = reservations.stream().map(ClinicResource::label).toList();
            System.out.println("Resources: " + String.join(", ", labels));
        }
        Referral referral = appointment.getReferral();

        if (referral == null) {
            System.out.println("Referral: None");
        } else {
            HealthcareProfessional referrer = referral.getReferringProfessional();
            System.out.println("Referred by: " + referrer.getFirstName() + " " + referrer.getLastName());

            if (referral.getRequestedSpecialty() != null) {
                System.out.println("Requested specialty: " + referral.getRequestedSpecialty());
            }

            HealthcareProfessional requested = referral.getRequestedProfessional();
            if (requested != null) {
                System.out.println("Requested professional: " + requested.getFirstName() + " " + requested.getLastName());
            }
        }

        System.out.println("Status: " + displayStatus(appointment));
        if (appointment.getArrivalTime() != null) {
            System.out.println("Arrival: " + appointment.getArrivalTime().format(ARRIVAL_TIME));
        }
        if (appointment.getAdditionalNotes() != null) {
            System.out.println("Additional notes: " + appointment.getAdditionalNotes());
        }

        System.out.println("Start: " + appointment.getTimeSlot().getStartDateTime().format(DATE_TIME));
        System.out.println("End: " + appointment.getTimeSlot().getEndDateTime().format(DATE_TIME));

        System.out.println("Clinic ID: " + appointment.getTimeSlot().getClinicID());
    }

    private String displayStatus(Appointment appointment) {
        String status = appointment.getStatus().name();
        return appointment.isFinalized() ? status + " (finalized)" : status;
    }
}
