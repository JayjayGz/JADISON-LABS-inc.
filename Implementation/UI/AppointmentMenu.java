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
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.*;
import java.util.function.Function;

public class AppointmentMenu {
    private final Scanner sc;
    private final AppointmentController controller;
    private final ProfessionalController professionalController;
    private final SelectionHelper selection;

    private static final DateTimeFormatter DATE_TIME = DateTimeFormatter.ofPattern("EEEE, MMMM d, uuuu 'at' H:mm", Locale.ENGLISH);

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
                        + " — " + a.getStatus()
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
                            + " — " + appointment.getStatus()
            );

            boolean cancelled =
                    appointment.getStatus() == AppointmentStatus.CANCELLED;

            System.out.println("1. View details");

            if (!cancelled) {
                System.out.println("2. Confirm appointment");
                System.out.println("3. Cancel appointment");
                System.out.println("4. Reschedule appointment");
            }

            System.out.println("0. Back");

            int choice = selection.readChoice(cancelled ? 1 : 4);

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

                    case 0 -> {
                        return;
                    }
                }
            } catch (RuntimeException e) {
                System.out.println("Operation failed: " + e.getMessage());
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

        List<Clinic> clinics = controller.requestAvailableClinics(professional.getProfessionalID(), startDate);

        if (clinics.isEmpty()) {
            System.out.println("This professional has no future availability.");
            return;
        }

        Clinic clinic = selection.selectClinic(clinics);

        if (clinic == null) {
            return;
        }

        LocalDateTime now = LocalDateTime.now();

        List<TimeSlot> slots = controller.requestAvailability(professional.getProfessionalID(), clinic.getClinicID(), startDate)
                .stream()
                .filter(slot -> slot.getStartDateTime().isAfter(now))
                .sorted(Comparator.comparing(TimeSlot::getStartDateTime))
                .toList();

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

        System.out.println("Status: " + appointment.getStatus());

        System.out.println("Start: " + appointment.getTimeSlot().getStartDateTime().format(DATE_TIME));
        System.out.println("End: " + appointment.getTimeSlot().getEndDateTime().format(DATE_TIME));

        System.out.println("Clinic ID: " + appointment.getTimeSlot().getClinicID());
    }
}
