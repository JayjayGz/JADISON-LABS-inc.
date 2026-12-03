package Implementation.Application;

import Implementation.Catalog.AppointmentCatalog;
import Implementation.Catalog.ClinicCatalog;
import Implementation.Catalog.ReferralCatalog;
import Implementation.Catalog.ResourceCatalog;
import Implementation.Catalog.WaitlistCatalog;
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
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.Objects;

public class AppointmentController {
    private final HealthcareProfessionalCatalog professionalCatalog;
    private final AppointmentCatalog appointmentCatalog;
    private final ReferralCatalog referralCatalog;
    private final ClinicCatalog clinicCatalog;
    private final CalendarExportGateway calendarGateway;
    private final Clock clinicClock;
    private final WaitlistCatalog waitlist;
    private final ResourceCatalog resources = new ResourceCatalog();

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
        this.waitlist = new WaitlistCatalog(appointmentCatalog);
    }

    public List<TimeSlot> requestAvailability(UUID professionalID, UUID clinicID, LocalDate startDate){
        HealthcareProfessional professional = professionalCatalog.findByID(professionalID);

        return professional.getSchedule().getAvailableSlots(clinicID, startDate);
    }

    public List<TimeSlot> requestAvailability(UUID professionalID, UUID clinicID, LocalDate startDate,
                                             String medicalService, UUID reschedulingID) {
        LocalDateTime now = LocalDateTime.now(clinicClock);
        List<TimeSlot> slots = requestAvailability(professionalID, clinicID, startDate).stream()
                .filter(slot -> slot.getStartDateTime().isAfter(now))
                .toList();
        return resources.filterSlots(slots, requiredResources(medicalService, reschedulingID), reschedulingID);
    }

    public Set<ClinicResource> getReservedResources(UUID appointmentID) {
        return resources.getReservations(appointmentID);
    }

    public Appointment scheduleAppointment(Patient patient, UUID professionalID, UUID clinicID,
                                           LocalDateTime startDateTime, String medicalService, Referral referral) {
        Appointment appointment = prepareAppointment(patient, professionalID, clinicID, startDateTime,
                medicalService, referral);
        appointmentCatalog.addAppointment(appointment, professionalID);
        return linkBookedAppointment(appointment);
    }

    public Appointment acceptWaitlistOffer(WaitlistCatalog.Match match, Patient patient, String medicalService) {
        UUID referralID = match.entry().referralID();
        Referral referral = referralID == null ? null : referralCatalog.findByID(referralID);
        WaitlistCatalog.Opening opening = match.opening();
        Appointment appointment = prepareAppointment(patient, opening.professionalID(), opening.clinicID(),
                opening.start(), medicalService, referral);
        waitlist.accept(match, appointment, LocalDateTime.now(clinicClock));
        return linkBookedAppointment(appointment);
    }

    private Appointment prepareAppointment(Patient patient, UUID professionalID, UUID clinicID,
                                           LocalDateTime startDateTime, String medicalService, Referral referral) {
        Objects.requireNonNull(patient, "Patient cannot be null");
        Objects.requireNonNull(professionalID, "Professional ID cannot be null");
        Objects.requireNonNull(clinicID, "Clinic ID cannot be null");
        Objects.requireNonNull(startDateTime, "Start date and time cannot be null");

        if (medicalService == null || medicalService.isBlank()) {
            throw new IllegalArgumentException("Medical service cannot be blank");
        }

        if (!startDateTime.isAfter(LocalDateTime.now(clinicClock))) {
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

        if (!timeSlot.isAvailable()) {
            throw new IllegalStateException("Time slot is already booked.");
        }

        return new Appointment(medicalService.trim(), timeSlot, patient, referral);
    }

    private Appointment linkBookedAppointment(Appointment appointment) {
        appointment.getTimeSlot().addAppointment(appointment);
        appointment.getPatient().addAppointment(appointment);
        return appointment;
    }

    public void requestWaitlistPlacement(Patient patient, UUID professionalID, Specialties specialty, UUID clinicID,
                                         LocalDate startDate, LocalDate endDate, Referral referral) {
        if (professionalID == null && specialty == null && startDate == null && endDate == null) {
            throw new IllegalArgumentException("Select a professional, a specialty, or at least one date.");
        }
        if (endDate != null && (endDate.isBefore(LocalDate.now(clinicClock))
                || startDate != null && endDate.isBefore(startDate))) {
            throw new IllegalArgumentException("The end date must be today or later and on or after the start date.");
        }
        waitlist.add(patient.getPatientID(), professionalID, specialty, clinicID, startDate, endDate,
                referral == null ? null : referral.getReferralID());
    }

    public List<WaitlistCatalog.Entry> getWaitlistEntries() {
        return waitlist.getEntries();
    }

    public List<WaitlistCatalog.Match> findWaitlistMatches(String medicalService) {
        Set<ClinicResource> required = MedicalService.resourcesFor(medicalService);
        List<WaitlistCatalog.Match> matches = waitlist.findMatches(LocalDateTime.now(clinicClock));
        if (required.isEmpty()) {
            return matches;
        }
        Map<WaitlistCatalog.Opening, Boolean> available = new HashMap<>();
        return matches.stream().filter(match -> available.computeIfAbsent(match.opening(), opening ->
                resources.isAvailable(opening.clinicID(), opening.start(), opening.end(), required))).toList();
    }

    public void changeWaitlistPriority(long entryID, int priority) {
        waitlist.changePriority(entryID, priority);
    }

    public void declineWaitlistOffer(WaitlistCatalog.Match match, boolean remove) {
        waitlist.decline(match, remove);
    }

    public List<Clinic> requestAvailableClinics(UUID professionalID, LocalDate startDate) {
        return requestAvailableClinics(professionalID, startDate, null, null);
    }

    public List<Clinic> requestAvailableClinics(UUID professionalID, LocalDate startDate, String medicalService,
                                               UUID reschedulingID) {
        HealthcareProfessional professional =
                professionalCatalog.findByID(professionalID);

        LocalDateTime now = LocalDateTime.now(clinicClock);

        List<TimeSlot> slots = professional.getSchedule().getTimeSlots().stream()
                .filter(TimeSlot::isAvailable)
                .filter(slot -> slot.getStartDateTime().isAfter(now))
                .filter(slot -> !slot.getStartDateTime()
                        .toLocalDate().isBefore(startDate))
                .toList();

        return resources.filterSlots(slots, requiredResources(medicalService, reschedulingID), reschedulingID).stream()
                .map(TimeSlot::getClinicID)
                .distinct()
                .map(clinicCatalog::findByID)
                .sorted(Comparator.comparing(Clinic::getName))
                .toList();
    }

    private Set<ClinicResource> requiredResources(String medicalService, UUID reschedulingID) {
        Set<ClinicResource> reservations = reschedulingID == null ? Set.of() : resources.getReservations(reschedulingID);
        return reservations.isEmpty() ? MedicalService.resourcesFor(medicalService) : reservations;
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
        AppointmentStatus exportStatus = appointment.isFinalized() ? AppointmentStatus.CONFIRMED : appointment.getStatus();
        return new CalendarEvent(appointment.getAppointmentID(), start, end, exportStatus);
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

    public void registerPatientArrival(UUID appointmentID) {
        Appointment appointment = appointmentCatalog.findByID(appointmentID);
        LocalDateTime now = LocalDateTime.now(clinicClock);
        if (!appointment.getTimeSlot().getStartDateTime().toLocalDate().equals(now.toLocalDate())) {
            throw new IllegalStateException("Arrival can only be registered on the appointment date.");
        }
        appointment.setArrivalTime(now.toLocalTime());
        appointmentCatalog.saveArrival(appointment);
    }

    public void finalizeAppointment(UUID appointmentID, String additionalNotes) {
        Appointment appointment = appointmentCatalog.findByID(appointmentID);
        appointment.finalizeAppointment(additionalNotes);
        appointmentCatalog.saveFinalization(appointment);
    }

    public void rescheduleAppointment(UUID appointmentID, UUID professionalID, UUID clinicID, LocalDateTime startDateTime) {
        Objects.requireNonNull(appointmentID, "Appointment ID cannot be null.");
        Objects.requireNonNull(professionalID, "Professional ID cannot be null.");
        Objects.requireNonNull(clinicID, "Clinic ID cannot be null.");
        Objects.requireNonNull(startDateTime, "Start time cannot be null.");

        if (!startDateTime.isAfter(LocalDateTime.now(clinicClock))) {
            throw new IllegalArgumentException("The new appointment must start in the future.");
        }

        Appointment appointment = appointmentCatalog.findByID(appointmentID);

        if (appointment.getStatus() == AppointmentStatus.CANCELLED) {
            throw new IllegalStateException("Cancelled appointments cannot be rescheduled.");
        }
        if (appointment.isFinalized()) {
            throw new IllegalStateException("Finalized appointments cannot be rescheduled.");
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
