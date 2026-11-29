package Implementation.UI;

import Implementation.Application.AppointmentController;
import Implementation.Application.ProfessionalController;
import Implementation.Domain.*;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.*;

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

                    case 4 -> rescheduleAppointment(appointmentID);

                    case 0 -> {
                        return;
                    }
                }
            } catch (RuntimeException e) {
                System.out.println("Operation failed: " + e.getMessage());
            }
        }
    }


    private void rescheduleAppointment(UUID appointmentID) {
        HealthcareProfessional professional = selection.selectProfessional(professionalController.getAllProfessionals());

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
        System.out.println("Status: " + appointment.getStatus());

        System.out.println("Start: " + appointment.getTimeSlot().getStartDateTime().format(DATE_TIME));
        System.out.println("End: " + appointment.getTimeSlot().getEndDateTime().format(DATE_TIME));

        System.out.println("Clinic ID: " + appointment.getTimeSlot().getClinicID());
    }
}