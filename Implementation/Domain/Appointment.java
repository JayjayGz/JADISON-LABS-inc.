package Implementation.Domain;

import java.time.LocalTime;
import java.util.Objects;
import java.util.UUID;

public class Appointment {
    
    //attributes
    private String medicalService;
    private final UUID appointmentID;
    private AppointmentStatus status;
    private LocalTime arrivalTime;
    private TimeSlot timeSlot;
    private final Patient patient;
    private Referral referral;

    // Load an existing appointment from the database.
    public Appointment(String medicalService, UUID appointmentID, AppointmentStatus appointmentStatus, LocalTime arrivalTime, TimeSlot timeSlot, Patient patient, Referral referral) {
        this.medicalService = medicalService;
        this.appointmentID = appointmentID;
        this.status = appointmentStatus;
        this.arrivalTime = arrivalTime;
        this.timeSlot = timeSlot;
        this.patient = patient;
        this.referral = referral;
    }

    // Book an appointment with an optional referral.
    public Appointment(String medicalService, TimeSlot timeSlot, Patient patient, Referral referral) {
        this(medicalService, UUID.randomUUID(), AppointmentStatus.REQUESTED, null, Objects.requireNonNull(timeSlot), patient, referral);
    }

    //getters
    public String getMedicalService(){
        return this.medicalService;
    }

    public Specialties getReferralType() {
        return referral == null ? null : referral.getRequestedSpecialty();
    }

    public AppointmentStatus getStatus(){
        return this.status;
    }

    public LocalTime getArrivalTime(){
        return this.arrivalTime;
    }

    public TimeSlot getTimeSlot() {
        return timeSlot;
    }

    public UUID getAppointmentID() {
        return appointmentID;
    }

    public Patient getPatient() {
        return this.patient;
    }

    public Referral getReferral() {
        return referral;
    }

    //setters
    public void setMedicalService(String medicalService) {
        this.medicalService = medicalService;
    }

    public void setArrivalTime(LocalTime arrivalTime) {
        this.arrivalTime = arrivalTime;
    }

    public void setReferral(Referral referral) {
        this.referral = referral;
    }

    public void confirmAppointment() {
        if (status == AppointmentStatus.CANCELLED) {
            throw new IllegalStateException("Cannot confirm a cancelled appointment");
        } else if (status == AppointmentStatus.CONFIRMED) {
            throw new IllegalStateException("Appointment is already confirmed");
        } else  if (status == AppointmentStatus.REQUESTED) {
            this.status = AppointmentStatus.CONFIRMED;
        }
    }

    public void cancelAppointment() {
        if (status == AppointmentStatus.CANCELLED) {
            throw new IllegalStateException("Appointment is already cancelled");
        } else {
            this.status = AppointmentStatus.CANCELLED;
        }
    }

    public void rescheduleAppointment(TimeSlot newTimeSlot) {
        if (newTimeSlot == null) {
            throw new IllegalArgumentException("Must provide a valid time slot to reschedule an appointment");
        }
        if (status == AppointmentStatus.CANCELLED) {
            throw new IllegalStateException("Cannot reschedule a cancelled appointment");
        }
        if (newTimeSlot == this.timeSlot) {
            throw new IllegalArgumentException("Cannot reschedule an already rescheduled time");
        }
        if (!newTimeSlot.isAvailable()) {
            throw new IllegalStateException("Cannot reschedule an appointment to an unavailable time slot");
        }

        TimeSlot oldTimeSlot = this.timeSlot;
        AppointmentStatus oldStatus = this.status;

        this.timeSlot = newTimeSlot;
        this.status = AppointmentStatus.REQUESTED;

        // Try adding the appointment to the new time slot, revert the changes if it fails
        try {
            newTimeSlot.addAppointment(this);
        } catch (RuntimeException e) {
            this.status = oldStatus;
            this.timeSlot = oldTimeSlot;
            throw e;
        }

        // Remove the appointment from this time slot
        oldTimeSlot.removeAppointment(this);
    }
}
