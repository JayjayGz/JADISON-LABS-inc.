package Implementation.Catalog;

import Implementation.Domain.*;
import Implementation.Domain.Utils.Coordinates;
import Implementation.database.DatabaseConnection;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;

import java.time.LocalDate;
import java.time.LocalDateTime;

import java.time.LocalTime;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

public class HealthcareProfessionalCatalog {

    public void add(HealthcareProfessional professional){

        if (professional == null) {
            throw new IllegalArgumentException("Professional cannot be null.");
        }

        String professionalSQL = """
                INSERT INTO HealthcareProfessional (professionalID, firstName, lastName, specialty) VALUES (?, ?, ?, ?)
                """;
        String timeSlotSQL = """
                INSERT INTO TimeSlot (professionalID, clinicID, startDateTime, endDateTime) VALUES (?, ?, ?, ?)
                """;
        String relationshipSQL = """
                INSERT OR IGNORE INTO ClinicHealthcareProfessional (clinicID, professionalID) VALUES (?, ?)
                """;

        try (Connection connection = DatabaseConnection.connect()) {

            if (connection == null) {
                throw new IllegalStateException("Could not connect to database.");
            }
            connection.setAutoCommit(false);
            try {
                try (PreparedStatement statement = connection.prepareStatement(professionalSQL)) {
                    statement.setString(1, professional.getProfessionalID().toString());
                    statement.setString(2, professional.getFirstName());
                    statement.setString(3, professional.getLastName());
                    statement.setString(4, professional.getSpecialty().name());

                    statement.executeUpdate();
                }
                try (PreparedStatement slotStatement = connection.prepareStatement(timeSlotSQL);
                     PreparedStatement relationshipStatement = connection.prepareStatement(relationshipSQL)) {

                    for (TimeSlot slot : professional.getSchedule().getTimeSlots()) {
                        slotStatement.setString(1, professional.getProfessionalID().toString());
                        slotStatement.setString(2, slot.getClinicID().toString());
                        slotStatement.setString(3, slot.getStartDateTime().toString());
                        slotStatement.setString(4, slot.getEndDateTime().toString());

                        slotStatement.executeUpdate();

                        relationshipStatement.setString(1, slot.getClinicID().toString());
                        relationshipStatement.setString(2, professional.getProfessionalID().toString());

                        relationshipStatement.executeUpdate();
                    }
                }

                connection.commit();
                System.out.println("Healthcare professional was added successfully!");

            } catch (SQLException | RuntimeException e) {
                connection.rollback();
                throw e;
            }

        } catch (SQLException e) {
            throw new RuntimeException("Error adding healthcare professional: " + e.getMessage(), e);
        }
    } 

    public HealthcareProfessional findByID(UUID professionalID){

        if (professionalID == null) {
            throw new IllegalArgumentException("Professional ID cannot be null.");
        }

        String professionalSQL = """
                SELECT firstName, lastName, specialty FROM HealthcareProfessional WHERE professionalID = ?
                """;

        String timeSlotSQL = """
                SELECT timeSlotID, clinicID, startDateTime, endDateTime FROM TimeSlot WHERE professionalID = ? ORDER BY startDateTime
                """;

        try (Connection connection = DatabaseConnection.connect()) {

            if (connection == null) {
                throw new IllegalStateException("Could not connect to database.");
            }

            String firstName;
            String lastName;
            Specialties specialty;

            try (PreparedStatement statement = connection.prepareStatement(professionalSQL)) {

                statement.setString(1, professionalID.toString());
                try (ResultSet result = statement.executeQuery()) {

                    if (!result.next()) {
                        throw new IllegalArgumentException("Professional not found: " + professionalID);
                    }

                    firstName = result.getString("firstName");
                    lastName = result.getString("lastName");
                    specialty = Specialties.valueOf(result.getString("specialty"));
                }
            }
            //im rebuilding the helthcare professional object from the database
            Schedule schedule = new Schedule(professionalID);

            try (PreparedStatement statement = connection.prepareStatement(timeSlotSQL)) {

                statement.setString(1, professionalID.toString());

                try (ResultSet result = statement.executeQuery()) {

                    while (result.next()) {

                        UUID clinicID = UUID.fromString(result.getString("clinicID"));
                        LocalDateTime start = LocalDateTime.parse(result.getString("startDateTime"));
                        LocalDateTime end = LocalDateTime.parse(result.getString("endDateTime"));

                        int timeSlotID = result.getInt("timeSlotID");

                        Clinic clinic = findClinicByID(connection, clinicID);
                        TimeSlot slot = new TimeSlot(start, end, clinic);

                        loadAppointments(connection, timeSlotID, slot);

                        schedule.addTimeSlot(slot);
                    }
                }
            }
            return new HealthcareProfessional(firstName, lastName, professionalID, specialty, schedule);

        } catch (SQLException e) {
            throw new RuntimeException("Error finding healthcare professional: " + e.getMessage(), e);
        }
    }

    private Clinic findClinicByID(Connection connection, UUID clinicID) throws SQLException {

        String clinicSQL = """
                SELECT clinicID, name, latitude, longitude FROM Clinic WHERE clinicID = ?
                """;
        try (PreparedStatement statement = connection.prepareStatement(clinicSQL)) {

            statement.setString(1, clinicID.toString());
            try (ResultSet result = statement.executeQuery()) {

                if (!result.next()) {
                    throw new IllegalArgumentException("Clinic not found: " + clinicID);
                }

                UUID id = UUID.fromString(result.getString("clinicID"));
                String name = result.getString("name");
                Coordinates coordinates = new Coordinates(result.getDouble("latitude"), result.getDouble("longitude"));

                return new Clinic(id, name, coordinates, new ArrayList<>(), new ArrayList<>(), new ArrayList<>());
            }
        }
    }

    public void remove(UUID professionalID){

        if (professionalID == null) {
            throw new IllegalArgumentException("Professional ID cannot be null.");
        }
        try (Connection connection = DatabaseConnection.connect()) {

            if (connection == null) {
                throw new IllegalStateException("Could not connect to database.");
            }
            connection.setAutoCommit(false);

            try {
                String deleteAppointmentsSQL = """
                    DELETE FROM Appointment WHERE timeSlotID IN (SELECT timeSlotID FROM TimeSlot WHERE professionalID = ?)
                    """;

                try (PreparedStatement statement =connection.prepareStatement(deleteAppointmentsSQL)) {
                    statement.setString(1, professionalID.toString());
                    statement.executeUpdate();
                }

                // Remove the professional's time slots
                String deleteSlotsSQL = """
                    DELETE FROM TimeSlot WHERE professionalID = ?
                    """;

                try (PreparedStatement statement = connection.prepareStatement(deleteSlotsSQL)) {
                    statement.setString(1, professionalID.toString());
                    statement.executeUpdate();
                }

                String deleteRelationshipsSQL = """
                    DELETE FROM ClinicHealthcareProfessional WHERE professionalID = ?
                    """;

                try (PreparedStatement statement = connection.prepareStatement(deleteRelationshipsSQL)) {
                    statement.setString(1, professionalID.toString());
                    statement.executeUpdate();
                }
                String deleteProfessionalSQL = """
                    DELETE FROM HealthcareProfessional WHERE professionalID = ?
                    """;

                try (PreparedStatement statement = connection.prepareStatement(deleteProfessionalSQL)) {
                    statement.setString(1, professionalID.toString());
                    int rowsDeleted = statement.executeUpdate();
                    if (rowsDeleted == 0) {
                        throw new IllegalArgumentException("Professional not found: " + professionalID);
                    }
                }
                connection.commit();
                System.out.println("The healthcare professional removal was successful!");

            } catch (SQLException | RuntimeException e) {
                connection.rollback();
                throw e;
            }

        } catch (SQLException e) {
            throw new RuntimeException("Error removing healthcare professional: " + e.getMessage(), e);
        }
    }

    public List<HealthcareProfessional> getAll() {
        //return List.copyOf(professionals);
        List<UUID> professionalIDs = new ArrayList<>();

        String sql = """
            SELECT professionalID FROM HealthcareProfessional
            """;

        try (Connection connection = DatabaseConnection.connect()) {

            if (connection == null) {
                throw new IllegalStateException("Could not connect to database.");
            }

            try (Statement statement = connection.createStatement();
                 ResultSet result = statement.executeQuery(sql)) {

                while (result.next()) {
                    professionalIDs.add(UUID.fromString(result.getString("professionalID")));
                }
            }
        } catch (SQLException e) {
            throw new RuntimeException("Error retrieving professionals: " + e.getMessage(), e);
        }
        List<HealthcareProfessional> professionals = new ArrayList<>();
        for (UUID id : professionalIDs) {
            professionals.add(findByID(id));
        }
        return List.copyOf(professionals);
    }

    private void loadAppointments(Connection connection, int timeSlotID, TimeSlot slot) throws SQLException {
        String sql = """
            SELECT
                a.appointmentID,
                a.medicalService,
                a.referralID,
                a.status,
                a.arrivalTime,
                a.additionalNotes,
                a.finalized,
                p.patientID,
                p.firstName,
                p.lastName,
                p.insuranceNumber,
                p.dateOfBirth,
                p.phoneNumber
            FROM Appointment a
            JOIN Patient p ON p.patientID = a.patientID
            WHERE a.timeSlotID = ?
            """;

        ReferralCatalog referralCatalog = new ReferralCatalog(this);

        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setInt(1, timeSlotID);

            try (ResultSet result = statement.executeQuery()) {
                while (result.next()) {
                    String birthValue = result.getString("dateOfBirth");
                    LocalDate dateOfBirth = birthValue == null
                            ? null
                            : LocalDate.parse(birthValue);

                    Patient patient = new Patient(
                            result.getString("firstName"),
                            result.getString("lastName"),
                            result.getString("insuranceNumber"),
                            dateOfBirth,
                            UUID.fromString(result.getString("patientID")),
                            result.getString("phoneNumber")
                    );

                    String arrivalValue = result.getString("arrivalTime");
                    LocalTime arrivalTime = arrivalValue == null
                            ? null
                            : LocalTime.parse(arrivalValue);

                    String referralID = result.getString("referralID");
                    Referral referral = referralID == null
                            ? null
                            : referralCatalog.findByID(connection, UUID.fromString(referralID));

                    Appointment appointment = new Appointment(
                            result.getString("medicalService"),
                            UUID.fromString(result.getString("appointmentID")),
                            AppointmentStatus.valueOf(result.getString("status")),
                            arrivalTime,
                            slot,
                            patient,
                            referral,
                            result.getString("additionalNotes"),
                            result.getBoolean("finalized")
                    );

                    slot.addAppointment(appointment);
                    patient.addAppointment(appointment);
                }
            }
        }
    }

    HealthcareProfessional findReferralProfessional(Connection connection, UUID professionalID)
            throws SQLException {

        String sql = """
            SELECT firstName, lastName, specialty
            FROM HealthcareProfessional
            WHERE professionalID = ?
            """;

        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setString(1, professionalID.toString());

            try (ResultSet result = statement.executeQuery()) {
                if (!result.next()) {
                    throw new IllegalArgumentException(
                            "Professional not found: " + professionalID);
                }

                return new HealthcareProfessional(
                        result.getString("firstName"),
                        result.getString("lastName"),
                        professionalID,
                        Specialties.valueOf(result.getString("specialty")),
                        new Schedule(professionalID)
                );
            }
        }
    }

    //adding time slots for healthcare professionals that are already in the database
    public void addTimeSlots(UUID professionalID, List<TimeSlot> timeSlots) {

        if (professionalID == null || timeSlots == null) {
            throw new IllegalArgumentException("Professional ID and time slots cannot be null.");
        }

        String timeSlotSQL = """
            INSERT INTO TimeSlot (professionalID, clinicID, startDateTime, endDateTime) VALUES (?, ?, ?, ?)
            """;
        String relationshipSQL = """
            INSERT OR IGNORE INTO ClinicHealthcareProfessional (clinicID, professionalID) VALUES (?, ?)
            """;

        try (Connection connection = DatabaseConnection.connect()) {
            if (connection == null) {
                throw new IllegalStateException("Could not connect to database.");
            }

            connection.setAutoCommit(false);
            try (PreparedStatement slotStatement = connection.prepareStatement(timeSlotSQL);
                PreparedStatement relationshipStatement = connection.prepareStatement(relationshipSQL)) {

                for (TimeSlot slot : timeSlots) {
                    slotStatement.setString(1, professionalID.toString());
                    slotStatement.setString(2, slot.getClinicID().toString());
                    slotStatement.setString(3, slot.getStartDateTime().toString());
                    slotStatement.setString(4, slot.getEndDateTime().toString());
                    slotStatement.executeUpdate();
                    relationshipStatement.setString(1, slot.getClinicID().toString());
                    relationshipStatement.setString(2, professionalID.toString());
                    relationshipStatement.executeUpdate();
                }
                connection.commit();

            } catch (SQLException | RuntimeException e) {
                connection.rollback();
                throw e;
            }
        } catch (SQLException e) {
            throw new RuntimeException("Error adding time slots: " + e.getMessage(), e);
        }
    }
}
