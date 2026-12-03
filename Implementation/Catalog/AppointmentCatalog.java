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

    public AppointmentCatalog(ReferralCatalog referralCatalog) {
        this.referralCatalog = Objects.requireNonNull(referralCatalog);
    }
    public void addAppointment(Appointment appointment, UUID professionalID) {
        if (appointment == null || professionalID == null) {
            throw new IllegalArgumentException("Appointment and professional ID cannot be null.");
        }
        String findSlotSQL = """
            SELECT timeSlotID FROM TimeSlot WHERE professionalID = ? AND clinicID = ? AND startDateTime = ? AND endDateTime = ?
            """;
        String insertSQL = """
            INSERT INTO Appointment (
                appointmentID, patientID, timeSlotID, medicalService,
                status, arrivalTime, referralID
            )
            VALUES (?, ?, ?, ?, ?, ?, ?)
            """;

        try (Connection connection = DatabaseConnection.connect()) {
            if (connection == null) {
                throw new SQLException("Could not connect to database.");
            }
            int timeSlotID;
            try (PreparedStatement statement = connection.prepareStatement(findSlotSQL)) {
                statement.setString(1, professionalID.toString());
                statement.setString(2, appointment.getTimeSlot().getClinicID().toString());
                statement.setString(3, appointment.getTimeSlot().getStartDateTime().toString());
                statement.setString(4, appointment.getTimeSlot().getEndDateTime().toString());

                try (ResultSet result = statement.executeQuery()) {
                    if (!result.next()) {
                        throw new SQLException("Time slot was not found in the database.");
                    }
                    timeSlotID = result.getInt("timeSlotID");
                }
            }

            try (PreparedStatement statement = connection.prepareStatement(insertSQL)) {
                statement.setString(1, appointment.getAppointmentID().toString());
                statement.setString(2, appointment.getPatient().getPatientID().toString());
                statement.setInt(3, timeSlotID);
                statement.setString(4, appointment.getMedicalService());
                statement.setString(5, appointment.getStatus().name());

                if (appointment.getArrivalTime() == null) {
                    statement.setNull(6, Types.VARCHAR);
                } else {
                    statement.setString(6, appointment.getArrivalTime().toString());
                }

                bindReferral(statement, 7, appointment.getReferral());
                statement.executeUpdate();
                System.out.println("The appointment was added successfully!");
            }

        } catch (SQLException e) {
            throw new RuntimeException("Error adding appointment: " + e.getMessage(), e);
        }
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

                    Appointment appointment = new Appointment(medicalService, id, status, arrivalTime, timeSlot, patient, referral);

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

    public void updateStatus(Appointment appointment) {
        Objects.requireNonNull(appointment, "Appointment cannot be null.");

        String sql = """
            UPDATE Appointment
            SET status = ?
            WHERE appointmentID = ?
            """;

        try (Connection connection = DatabaseConnection.connect();
             PreparedStatement statement = connection.prepareStatement(sql)) {

            statement.setString(1, appointment.getStatus().name());
            statement.setString(2, appointment.getAppointmentID().toString());

            int rowsUpdated = statement.executeUpdate();

            if (rowsUpdated == 0) {
                throw new IllegalArgumentException("Appointment not found: " + appointment.getAppointmentID());
            }

        } catch (SQLException e) {
            throw new IllegalStateException("Could not update appointment status.", e);
        }
    }

    public void updateTimeSlot(
            Appointment appointment,
            UUID professionalID
    ) {
        String findSlotSQL = """
            SELECT timeSlotID
            FROM TimeSlot
            WHERE professionalID = ?
              AND clinicID = ?
              AND startDateTime = ?
              AND endDateTime = ?
            """;

        String updateSQL = """
            UPDATE Appointment
            SET timeSlotID = ?, status = ?
            WHERE appointmentID = ?
            """;

        try (Connection connection = DatabaseConnection.connect()) {
            connection.setAutoCommit(false);

            try {
                int timeSlotID;
                TimeSlot slot = appointment.getTimeSlot();

                try (PreparedStatement statement =
                             connection.prepareStatement(findSlotSQL)) {

                    statement.setString(1, professionalID.toString());
                    statement.setString(2, slot.getClinicID().toString());
                    statement.setString(3, slot.getStartDateTime().toString());
                    statement.setString(4, slot.getEndDateTime().toString());

                    try (ResultSet result = statement.executeQuery()) {
                        if (!result.next()) {
                            throw new IllegalArgumentException("New time slot was not found.");
                        }

                        timeSlotID = result.getInt("timeSlotID");

                        if (result.next()) {
                            throw new IllegalStateException("Duplicate time slots exist in the database.");
                        }
                    }
                }

                try (PreparedStatement statement = connection.prepareStatement(updateSQL)) {

                    statement.setInt(1, timeSlotID);
                    statement.setString(2, appointment.getStatus().name());
                    statement.setString(
                            3, appointment.getAppointmentID().toString()
                    );

                    if (statement.executeUpdate() == 0) {
                        throw new IllegalArgumentException("Appointment not found.");
                    }
                }

                connection.commit();

            } catch (SQLException | RuntimeException e) {
                try {
                    connection.rollback();
                } catch (SQLException rollbackException) {
                    e.addSuppressed(rollbackException);
                }
                throw e;
            }

        } catch (SQLException e) {
            throw new IllegalStateException("Could not save rescheduled appointment.", e);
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
