package Implementation.Catalog;

import Implementation.Domain.*;
import Implementation.Domain.Utils.Coordinates;
import Implementation.database.DatabaseConnection;

import java.sql.*;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.*;

public class AppointmentCatalog {
    private final ReferralCatalog referralCatalog;
    private final ResourceCatalog resources = new ResourceCatalog();

    public AppointmentCatalog(ReferralCatalog referralCatalog) {
        this.referralCatalog = Objects.requireNonNull(referralCatalog);
    }
    public void addAppointment(Appointment appointment, UUID professionalID) {
        if (appointment == null || professionalID == null) {
            throw new IllegalArgumentException("Appointment and professional ID cannot be null.");
        }

        try {
            DatabaseConnection.writeTransaction(connection -> addAppointment(connection, appointment, professionalID));
            System.out.println("The appointment was added successfully!");
        } catch (SQLException e) {
            throw new RuntimeException("Error adding appointment: " + e.getMessage(), e);
        }
    }

    void addAppointment(Connection connection, Appointment appointment, UUID professionalID) throws SQLException {
        TimeSlot slot = appointment.getTimeSlot();
        int timeSlotID = findTimeSlotID(connection, slot, professionalID);
        Set<ClinicResource> required = MedicalService.resourcesFor(appointment.getMedicalService());
        resources.requireAvailable(connection, slot, required, null);

        String insertSQL = """
            INSERT INTO Appointment (
                appointmentID, patientID, timeSlotID, medicalService,
                status, arrivalTime, referralID, additionalNotes, finalized
            )
            VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)
            """;

        try (PreparedStatement statement = connection.prepareStatement(insertSQL)) {
            statement.setString(1, appointment.getAppointmentID().toString());
            statement.setString(2, appointment.getPatient().getPatientID().toString());
            statement.setInt(3, timeSlotID);
            statement.setString(4, appointment.getMedicalService());
            statement.setString(5, appointment.getStatus().name());
            LocalTime arrivalTime = appointment.getArrivalTime();
            statement.setString(6, arrivalTime == null ? null : arrivalTime.toString());
            bindReferral(statement, 7, appointment.getReferral());
            statement.setString(8, appointment.getAdditionalNotes());
            statement.setBoolean(9, appointment.isFinalized());
            statement.executeUpdate();
        }
        resources.saveReservations(connection, appointment.getAppointmentID(), required);
    }

    public Appointment findByID(UUID appointmentID) {
        String sql = """
            SELECT
                a.appointmentID,
                a.patientID,
                a.medicalService,
                a.referralID,
                a.status,
                a.arrivalTime,
                a.additionalNotes,
                a.finalized,
                t.clinicID,
                t.startDateTime,
                t.endDateTime
            FROM Appointment a
            JOIN TimeSlot t ON a.timeSlotID = t.timeSlotID
            WHERE a.appointmentID = ?
            """;

        try (Connection connection = DatabaseConnection.connect()) {
            if (connection == null) {
                throw new SQLException("Could not connect to database.");
            }
            try (PreparedStatement statement = connection.prepareStatement(sql)) {
                statement.setString(1, appointmentID.toString());
                try (ResultSet result = statement.executeQuery()) {

                    if (!result.next()) {
                        throw new IllegalArgumentException("Appointment not found: " + appointmentID);
                    }

                    UUID id = UUID.fromString(result.getString("appointmentID"));
                    UUID patientID = UUID.fromString(result.getString("patientID"));
                    String medicalService = result.getString("medicalService");

                    String referralID = result.getString("referralID");
                    Referral referral = null;

                    if (referralID != null) {
                        referral = referralCatalog.findByID(UUID.fromString(referralID));
                    }

                    AppointmentStatus status = AppointmentStatus.valueOf(result.getString("status"));
                    String arrivalValue = result.getString("arrivalTime");
                    LocalTime arrivalTime = arrivalValue == null ? null : LocalTime.parse(arrivalValue);
                    UUID clinicID = UUID.fromString(result.getString("clinicID"));
                    LocalDateTime startDateTime = LocalDateTime.parse(result.getString("startDateTime"));
                    LocalDateTime endDateTime = LocalDateTime.parse(result.getString("endDateTime"));

                    Patient patient = findPatient(connection, patientID);
                    Clinic clinic = findClinic(connection, clinicID);
                    TimeSlot timeSlot = new TimeSlot(startDateTime, endDateTime, clinic);

                    Appointment appointment = new Appointment(medicalService, id, status, arrivalTime,
                            timeSlot, patient, referral, result.getString("additionalNotes"), result.getBoolean("finalized"));

                    timeSlot.addAppointment(appointment);
                    patient.addAppointment(appointment);
                    return appointment;
                }
            }

        } catch (SQLException e) {
            throw new RuntimeException("Error finding appointment: " + e.getMessage(), e);
        }
    }

    private Patient findPatient(Connection connection, UUID patientID) throws SQLException {

        String sql = """
            SELECT firstName, lastName, insuranceNumber, dateOfBirth, phoneNumber FROM Patient WHERE patientID = ?
            """;

        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setString(1, patientID.toString());
            try (ResultSet result = statement.executeQuery()) {

                if (!result.next()) {
                    throw new IllegalArgumentException("Patient not found: " + patientID);
                }
                String birthValue = result.getString("dateOfBirth");
                LocalDate dateOfBirth = birthValue == null ? null : LocalDate.parse(birthValue);
                return new Patient(result.getString("firstName"), result.getString("lastName"),
                        result.getString("insuranceNumber"), dateOfBirth, patientID, result.getString("phoneNumber"));
            }
        }
    }

    private Clinic findClinic(Connection connection, UUID clinicID) throws SQLException {

        String sql = """
            SELECT name, latitude, longitude FROM Clinic WHERE clinicID = ?
            """;

        try (PreparedStatement statement = connection.prepareStatement(sql)) {

            statement.setString(1, clinicID.toString());
            try (ResultSet result = statement.executeQuery()) {

                if (!result.next()) {
                    throw new IllegalArgumentException("Clinic not found: " + clinicID);
                }

                Coordinates location = new Coordinates(result.getDouble("latitude"), result.getDouble("longitude"));

                return new Clinic(clinicID, result.getString("name"), location, new ArrayList<>(), new ArrayList<>(), new ArrayList<>());
            }
        }
    }

    public void remove(UUID appointmentID) {

        String sql = "DELETE FROM Appointment WHERE appointmentID = ?";

        try (Connection connection = DatabaseConnection.connect()) {
            if (connection == null) {
                throw new SQLException("Could not connect to database.");
            }

            try (PreparedStatement statement = connection.prepareStatement(sql)) {
                statement.setString(1, appointmentID.toString());
                int rowsDeleted = statement.executeUpdate();
                if (rowsDeleted == 0) {
                    throw new IllegalArgumentException("Appointment not found: " + appointmentID);
                }
                System.out.println("The appointment removal was successful!");
            }

        } catch (SQLException e) {
            throw new RuntimeException("Error removing appointment: " + e.getMessage(), e);
        }
    }

    public List<Appointment> getAll() {
        //return List.copyOf(appointments);
        List<UUID> appointmentIDs = new ArrayList<>();

        String sql = "SELECT appointmentID FROM Appointment";
        try (Connection connection = DatabaseConnection.connect()) {
            if (connection == null) {
                throw new SQLException("Could not connect to database.");
            }
            try (PreparedStatement statement = connection.prepareStatement(sql);
                 ResultSet result = statement.executeQuery()) {

                while (result.next()) {
                    appointmentIDs.add(UUID.fromString(result.getString("appointmentID")));
                }
            }

        } catch (SQLException e) {
            throw new RuntimeException("Error retrieving appointments: " + e.getMessage(), e);
        }

        List<Appointment> appointments = new ArrayList<>();

        for (UUID id : appointmentIDs) {
            appointments.add(findByID(id));
        }
        return List.copyOf(appointments);
    }

    public void updateReferral(UUID appointmentID, Referral referral) {
        String sql = """
            UPDATE Appointment
            SET referralID = ?
            WHERE appointmentID = ?
            """;

        try (Connection connection = DatabaseConnection.connect();
             PreparedStatement statement = connection.prepareStatement(sql)) {

            bindReferral(statement, 1, referral);
            statement.setString(2, appointmentID.toString());

            if (statement.executeUpdate() == 0) {
                throw new IllegalArgumentException(
                        "Appointment not found: " + appointmentID);
            }
        } catch (SQLException e) {
            throw new IllegalStateException("Could not update appointment referral.", e);
        }
    }

    public void saveArrival(Appointment appointment) {
        String sql = """
            UPDATE Appointment
            SET arrivalTime = ?
            WHERE appointmentID = ? AND status IN ('REQUESTED', 'CONFIRMED')
              AND finalized = 0 AND arrivalTime IS NULL
              AND timeSlotID IN (
                  SELECT timeSlotID FROM TimeSlot
                  WHERE clinicID = ? AND startDateTime = ? AND endDateTime = ?
              )
            """;
        try (Connection connection = DatabaseConnection.connect();
             PreparedStatement statement = connection.prepareStatement(sql)) {
            TimeSlot slot = appointment.getTimeSlot();
            statement.setString(1, appointment.getArrivalTime().toString());
            statement.setString(2, appointment.getAppointmentID().toString());
            statement.setString(3, slot.getClinicID().toString());
            statement.setString(4, slot.getStartDateTime().toString());
            statement.setString(5, slot.getEndDateTime().toString());
            if (statement.executeUpdate() == 0) {
                throw new IllegalStateException("The appointment changed before arrival could be registered.");
            }
        } catch (SQLException e) {
            throw new IllegalStateException("Could not register arrival.", e);
        }
    }

    public void saveFinalization(Appointment appointment) {
        String sql = """
            UPDATE Appointment
            SET finalized = 1, additionalNotes = ?
            WHERE appointmentID = ? AND status IN ('REQUESTED', 'CONFIRMED')
              AND finalized = 0 AND arrivalTime IS NOT NULL
              AND timeSlotID IN (
                  SELECT timeSlotID FROM TimeSlot
                  WHERE clinicID = ? AND startDateTime = ? AND endDateTime = ?
              )
            """;
        try (Connection connection = DatabaseConnection.connect();
             PreparedStatement statement = connection.prepareStatement(sql)) {
            TimeSlot slot = appointment.getTimeSlot();
            statement.setString(1, appointment.getAdditionalNotes());
            statement.setString(2, appointment.getAppointmentID().toString());
            statement.setString(3, slot.getClinicID().toString());
            statement.setString(4, slot.getStartDateTime().toString());
            statement.setString(5, slot.getEndDateTime().toString());
            if (statement.executeUpdate() == 0) {
                throw new IllegalStateException("The appointment changed before it could be finalized.");
            }
        } catch (SQLException e) {
            throw new IllegalStateException("Could not finalize the appointment.", e);
        }
    }

    public void updateStatus(Appointment appointment) {
        Objects.requireNonNull(appointment, "Appointment cannot be null.");

        String sql = """
            UPDATE Appointment
            SET status = ?
            WHERE appointmentID = ? AND status IN ('REQUESTED', 'CONFIRMED') AND finalized = 0
            """;

        try (Connection connection = DatabaseConnection.connect();
             PreparedStatement statement = connection.prepareStatement(sql)) {

            statement.setString(1, appointment.getStatus().name());
            statement.setString(2, appointment.getAppointmentID().toString());

            int rowsUpdated = statement.executeUpdate();

            if (rowsUpdated == 0) {
                throw new IllegalStateException("The appointment is no longer active.");
            }

        } catch (SQLException e) {
            throw new IllegalStateException("Could not update appointment status.", e);
        }
    }

    public void updateTimeSlot(Appointment appointment, UUID professionalID) {
        String sql = """
            UPDATE Appointment
            SET timeSlotID = ?, status = ?, arrivalTime = NULL
            WHERE appointmentID = ? AND status IN ('REQUESTED', 'CONFIRMED') AND finalized = 0
            """;

        try {
            DatabaseConnection.writeTransaction(connection -> {
                UUID appointmentID = appointment.getAppointmentID();
                TimeSlot slot = appointment.getTimeSlot();
                int timeSlotID = findTimeSlotID(connection, slot, professionalID);
                Set<ClinicResource> required = resources.readReservations(connection, appointmentID);
                if (required.isEmpty()) {
                    required = MedicalService.resourcesFor(appointment.getMedicalService());
                }
                resources.requireAvailable(connection, slot, required, appointmentID);

                try (PreparedStatement statement = connection.prepareStatement(sql)) {
                    statement.setInt(1, timeSlotID);
                    statement.setString(2, appointment.getStatus().name());
                    statement.setString(3, appointmentID.toString());
                    if (statement.executeUpdate() == 0) {
                        throw new IllegalStateException("The appointment is no longer active.");
                    }
                }
                resources.saveReservations(connection, appointmentID, required);
            });
        } catch (SQLException e) {
            throw new IllegalStateException("Could not save rescheduled appointment.", e);
        }
    }

    private int findTimeSlotID(Connection connection, TimeSlot slot, UUID professionalID) throws SQLException {
        String findSlotSQL = """
            SELECT timeSlotID
            FROM TimeSlot
            WHERE professionalID = ?
              AND clinicID = ?
              AND startDateTime = ?
              AND endDateTime = ?
            """;

        try (PreparedStatement statement = connection.prepareStatement(findSlotSQL)) {
            statement.setString(1, professionalID.toString());
            statement.setString(2, slot.getClinicID().toString());
            statement.setString(3, slot.getStartDateTime().toString());
            statement.setString(4, slot.getEndDateTime().toString());
            try (ResultSet result = statement.executeQuery()) {
                if (!result.next()) {
                    throw new IllegalArgumentException("Time slot not found.");
                }
                int id = result.getInt("timeSlotID");
                if (result.next()) {
                    throw new IllegalStateException("Duplicate time slots exist in the database.");
                }
                return id;
            }
        }
    }

    private void bindReferral(PreparedStatement statement, int index, Referral referral)
            throws SQLException {
        if (referral == null) {
            statement.setNull(index, Types.VARCHAR);
        } else {
            statement.setString(index, referral.getReferralID().toString());
        }
    }
}
