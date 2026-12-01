package Implementation.Application;

import Implementation.Catalog.AppointmentCatalog;
import Implementation.Catalog.ClinicCatalog;
import Implementation.Domain.*;
import Implementation.Catalog.HealthcareProfessionalCatalog;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;
import java.util.Objects;

public class AppointmentController {
    private final HealthcareProfessionalCatalog professionalCatalog;
    private final AppointmentCatalog appointmentCatalog;
    private final ClinicCatalog clinicCatalog;

    public AppointmentController(HealthcareProfessionalCatalog professionalCatalog, ClinicCatalog clinicCatalog, AppointmentCatalog appointmentCatalog) {
        this.professionalCatalog = professionalCatalog;
        this.clinicCatalog = clinicCatalog;
        this.appointmentCatalog = appointmentCatalog;
    }

    public List<TimeSlot> requestAvailability(UUID professionalID, UUID clinicID, LocalDate startDate){
        HealthcareProfessional professional = professionalCatalog.findByID(professionalID);

        return professional.getSchedule().getAvailableSlots(clinicID, startDate);
    }

    public Appointment scheduleAppointment(Patient patient, UUID professionalID, UUID clinicID, LocalDateTime startDateTime, String medicalService){
        Objects.requireNonNull(patient, "Patient cannot be null");
        Objects.requireNonNull(professionalID, "Professional ID cannot be null");
        Objects.requireNonNull(clinicID, "Clinic ID cannot be null");
        Objects.requireNonNull(startDateTime, "Start date and time cannot be null");

        if(medicalService == null || medicalService.isBlank()){
            throw new IllegalArgumentException("Medical service cannot be blank");
        }

        if(!startDateTime.isAfter(LocalDateTime.now())){
            throw new IllegalArgumentException("Appointment must start in the future");
        }

        HealthcareProfessional professional = professionalCatalog.findByID(professionalID);
        TimeSlot timeSlot = professional.getSchedule().findTimeSlot(clinicID, startDateTime);

        if(!timeSlot.isAvailable()){
            throw new IllegalStateException("Time slot is already booked");
        }

        Appointment appointment = new Appointment(medicalService.trim(), timeSlot, patient);

        timeSlot.addAppointment(appointment);

        try {
            appointmentCatalog.addAppointment(appointment, professionalID);
        } catch (RuntimeException e) {
            timeSlot.removeAppointment(appointment);
            throw e;
        }

        patient.addAppointment(appointment);

        return appointment;
    }

    public List<Clinic> requestAvailableClinics(UUID professionalID, LocalDate startDate) {
        HealthcareProfessional professional =
                professionalCatalog.findByID(professionalID);

        LocalDateTime now = LocalDateTime.now();

        return professional.getSchedule().getTimeSlots().stream()
                .filter(TimeSlot::isAvailable)
                .filter(slot -> slot.getStartDateTime().isAfter(now))
                .filter(slot -> !slot.getStartDateTime()
                        .toLocalDate().isBefore(startDate))
                .map(TimeSlot::getClinicID)
                .distinct()
                .map(clinicCatalog::findByID)
                .sorted(Comparator.comparing(Clinic::getName))
                .toList();
    }

    public void createAvailability(UUID professionalID, UUID clinicID, LocalDate startDate, LocalDate endDate, LocalTime startTime, LocalTime endTime, Recurrence recurrence) {
        Clinic clinic = clinicCatalog.findByID(clinicID);
        Schedule schedule = professionalCatalog.findByID(professionalID).getSchedule();

        int previousSlotCount = schedule.getTimeSlots().size();

        schedule.createAvailability(clinic, startDate, endDate, startTime, endTime, recurrence);

        //I only want to add the new time slots to the database
        List <TimeSlot> newSlots = schedule.getTimeSlots().subList(previousSlotCount, schedule.getTimeSlots().size());
        professionalCatalog.addTimeSlots(professionalID, newSlots);
    }

    public List<Appointment> getPatientAppointments(UUID patientID) {
        return appointmentCatalog.getAll().stream()
                .filter(a -> a.getPatient().getPatientID().equals(patientID))
                .sorted(Comparator.comparing(a -> a.getTimeSlot().getStartDateTime()))
                .toList();
    }

    public List<Appointment> getProfessionalAppointments(UUID professionalID) {
        HealthcareProfessional professional =
                professionalCatalog.findByID(professionalID);

        return professional.getSchedule().getTimeSlots().stream()
                .flatMap(slot -> slot.getAppointments().stream())
                .sorted(Comparator.comparing(a -> a.getTimeSlot().getStartDateTime()))
                .toList();
    }

    public Appointment findAppointmentByID(UUID appointmentID) {
        return appointmentCatalog.findByID(appointmentID);
    }

    public void cancelAppointment(UUID appointmentID) {
        Appointment appointment = appointmentCatalog.findByID(appointmentID);

        appointment.cancelAppointment();
        appointmentCatalog.updateStatus(appointment);
    }

    public void confirmAppointment(UUID appointmentID) {
        Appointment appointment = appointmentCatalog.findByID(appointmentID);

        appointment.confirmAppointment();
        appointmentCatalog.updateStatus(appointment);
    }

    public void rescheduleAppointment(UUID appointmentID, UUID professionalID, UUID clinicID, LocalDateTime startDateTime) {
        Objects.requireNonNull(appointmentID, "Appointment ID cannot be null.");
        Objects.requireNonNull(professionalID, "Professional ID cannot be null.");
        Objects.requireNonNull(clinicID, "Clinic ID cannot be null.");
        Objects.requireNonNull(startDateTime, "Start time cannot be null.");

        if (!startDateTime.isAfter(LocalDateTime.now())) {
            throw new IllegalArgumentException("The new appointment must start in the future.");
        }

        Appointment appointment = appointmentCatalog.findByID(appointmentID);

        if (appointment.getStatus() == AppointmentStatus.CANCELLED) {
            throw new IllegalStateException("Cancelled appointments cannot be rescheduled.");
        }

        HealthcareProfessional professional = professionalCatalog.findByID(professionalID);

        TimeSlot newSlot = professional.getSchedule().findTimeSlot(clinicID, startDateTime);

        if (newSlot == null) {
            throw new IllegalArgumentException("Time slot not found.");
        }

        appointment.rescheduleAppointment(newSlot);

        appointmentCatalog.updateTimeSlot(appointment, professionalID);
    }
}
