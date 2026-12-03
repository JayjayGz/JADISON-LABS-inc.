package Implementation.Application;

import Implementation.Catalog.AppointmentCatalog;
import Implementation.Catalog.ClinicCatalog;
import Implementation.Catalog.ReferralCatalog;
import Implementation.Domain.*;
import Implementation.Catalog.HealthcareProfessionalCatalog;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.ZoneId;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.Objects;

public class AppointmentController {
    private final HealthcareProfessionalCatalog professionalCatalog;
    private final AppointmentCatalog appointmentCatalog;
    private final ReferralCatalog referralCatalog;
    private final ClinicCatalog clinicCatalog;
    private final CalendarExportGateway calendarGateway;
    private final Clock clinicClock;

    public AppointmentController(HealthcareProfessionalCatalog professionalCatalog,
                                 ClinicCatalog clinicCatalog,
                                 AppointmentCatalog appointmentCatalog,
                                 CalendarExportGateway calendarGateway,
                                 Clock clinicClock,
                                 ReferralCatalog referralCatalog) {
        this.professionalCatalog = professionalCatalog;
        this.clinicCatalog = clinicCatalog;
        this.appointmentCatalog = appointmentCatalog;
        this.calendarGateway = calendarGateway;
        this.clinicClock = clinicClock;
        this.referralCatalog = Objects.requireNonNull(referralCatalog);
    }

    public List<TimeSlot> requestAvailability(UUID professionalID, UUID clinicID, LocalDate startDate){
        HealthcareProfessional professional = professionalCatalog.findByID(professionalID);

        return professional.getSchedule().getAvailableSlots(clinicID, startDate);
    }

    public Appointment scheduleAppointment(Patient patient, UUID professionalID, UUID clinicID,
                                           LocalDateTime startDateTime, String medicalService, Referral referral) {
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

        if (referral != null) {
            if (!referral.getPatientID().equals(patient.getPatientID())) {
                throw new IllegalArgumentException("This referral belongs to another patient.");
            }

            if (!referral.matchesProfessional(professional)) {
                throw new IllegalArgumentException(
                        "The selected professional does not match this referral.");
            }
        }

        TimeSlot timeSlot = professional.getSchedule().findTimeSlot(clinicID, startDateTime);

        if (timeSlot == null) {
            throw new IllegalArgumentException("Time slot not found.");
        }

        if (!timeSlot.isAvailable()) {
            throw new IllegalStateException("Time slot is already booked.");
        }

        if(!timeSlot.isAvailable()){
            throw new IllegalStateException("Time slot is already booked");
        }

        Appointment appointment = new Appointment(medicalService.trim(), timeSlot, patient, referral);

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
                .filter(appointment -> appointment.getPatient().getPatientID().equals(patientID))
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

    public List<Referral> getPatientReferrals(UUID patientID) {
        Objects.requireNonNull(patientID, "Patient ID is required.");
        return referralCatalog.findByPatientID(patientID);
    }

    public Referral makeReferral(Patient patient, HealthcareProfessional referrer, Specialties specialty, HealthcareProfessional requestedProfessional) {
        Objects.requireNonNull(patient, "Patient is required.");

        Referral referral = new Referral(patient.getPatientID(), referrer, specialty, requestedProfessional
        );

        referralCatalog.add(referral);
        return referral;
    }

    public Optional<String> exportProfessional(UUID professionalID, LocalDate startDate) {
        return exportCalendar(getProfessionalAppointments(professionalID), startDate);
    }

    public Optional<String> exportPatient(UUID patientID, LocalDate startDate) {
        return exportCalendar(getPatientAppointments(patientID), startDate);
    }

    public Optional<String> exportReferralType(Specialties referralType, LocalDate startDate) {
        Objects.requireNonNull(referralType, "Referral type cannot be null.");
        List<Appointment> appointments = appointmentCatalog.getAll().stream()
                .filter(appointment -> appointment.getReferralType() == referralType)
                .toList();
        return exportCalendar(appointments, startDate);
    }

    public void updateReferral(UUID appointmentID, Referral referral) {
        Objects.requireNonNull(appointmentID, "Appointment ID cannot be null.");
        appointmentCatalog.updateReferral(appointmentID, referral);
    }

    private Optional<String> exportCalendar(List<Appointment> appointments, LocalDate startDate) {
        Instant exportedAt = clinicClock.instant();
        ZoneId clinicZone = clinicClock.getZone();
        LocalDate cutoff = startDate == null ? LocalDate.ofInstant(exportedAt, clinicZone) : startDate;
        List<CalendarEvent> events = appointments.stream()
                .filter(appointment -> appointment.getStatus() != AppointmentStatus.CANCELLED)
                .filter(appointment -> !appointment.getTimeSlot().getStartDateTime().toLocalDate().isBefore(cutoff))
                .map(appointment -> toCalendarEvent(appointment, clinicZone))
                .sorted(Comparator.comparing(CalendarEvent::start).thenComparing(CalendarEvent::uid))
                .toList();

        if (events.isEmpty()) {
            return Optional.empty();
        }
        return Optional.of(calendarGateway.generateCalendar(events, exportedAt));
    }

    private CalendarEvent toCalendarEvent(Appointment appointment, ZoneId clinicZone) {
        TimeSlot slot = appointment.getTimeSlot();
        LocalDateTime localStart = slot.getStartDateTime();
        LocalDateTime localEnd = slot.getEndDateTime();
        Instant start = localStart.atZone(clinicZone).toInstant();
        Instant end = localEnd.atZone(clinicZone).toInstant();
        if (!end.isAfter(start)) {
            // A start during the spring clock change can be shifted forward past the end.
            end = start.plus(Duration.between(localStart, localEnd));
        }
        return new CalendarEvent(appointment.getAppointmentID(), start, end, appointment.getStatus());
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
