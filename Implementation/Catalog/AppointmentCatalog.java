package Implementation.Catalog;

import Implementation.Domain.*;
import Implementation.Domain.Utils.Coordinates;
import database.DatabaseConnection;

import java.sql.*;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.*;

public class AppointmentCatalog {
    private final List<Appointment> appointments = new ArrayList<>();

    public void addAppointment(Appointment appointment, UUID professionalID) {
        // Objects.requireNonNull(appointment, "Appointment cannot be null");

        // boolean exists = appointments.stream()
        //         .anyMatch(a -> a.getAppointmentID().equals(appointment.getAppointmentID()));

        // if (exists) {
        //     throw new IllegalArgumentException("Appointment already exists.");
        // }

        // appointments.add(appointment);
        if (appointment == null || professionalID == null) {
            throw new IllegalArgumentException("Appointment and professional ID cannot be null.");
        }
        String findSlotSQL = """
            SELECT timeSlotID FROM TimeSlot WHERE professionalID = ? AND clinicID = ? AND startDateTime = ? AND endDateTime = ?
            """;
        String insertSQL = """
            INSERT INTO Appointment (appointmentID, patientID, timeSlotID, medicalService, status, arrivalTime) VALUES (?, ?, ?, ?, ?, ?)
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
                statement.executeUpdate();
                System.out.println("The appointment was added successfully!");
            }

        } catch (SQLException e) {
            throw new RuntimeException("Error adding appointment: " + e.getMessage(), e);
        }
    }

    public Appointment findByID(UUID appointmentID) {
        // return appointments.stream()
        //         .filter(p -> p.getAppointmentID().equals(appointmentID))
        //         .findFirst()
        //         .orElseThrow(() -> new IllegalArgumentException("Appointment not found: " + appointmentID));
        String sql = """
            SELECT
                a.appointmentID,
                a.patientID,
                a.medicalService,
                a.status,
                a.arrivalTime,
                t.professionalID,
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
                    AppointmentStatus status = AppointmentStatus.valueOf(result.getString("status"));
                    String arrivalValue = result.getString("arrivalTime");
                    LocalTime arrivalTime = arrivalValue == null ? null : LocalTime.parse(arrivalValue);
                    UUID clinicID = UUID.fromString(result.getString("clinicID"));
                    LocalDateTime startDateTime = LocalDateTime.parse(result.getString("startDateTime"));
                    LocalDateTime endDateTime = LocalDateTime.parse(result.getString("endDateTime"));

                    Patient patient = findPatient(connection, patientID);
                    Clinic clinic = findClinic(connection, clinicID);
                    TimeSlot timeSlot = new TimeSlot(startDateTime, endDateTime, clinic);

                    Appointment appointment = new Appointment(medicalService, id, status, arrivalTime, timeSlot, patient);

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
                return new Patient(result.getString("firstName"), result.getString("lastName"), result.getString("insuranceNumber"), LocalDate.parse(result.getString("dateOfBirth")), patientID, result.getString("phoneNumber"));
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
}