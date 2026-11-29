package Implementation.Catalog;

import Implementation.Domain.Patient;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import java.sql.Connection;
import database.DatabaseConnection;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.LocalDate;
import java.sql.PreparedStatement;

public class PatientCatalog {
    //private final List<Patient> patients = new ArrayList<>();

    public void add(Patient patient) {
        if (patient == null) {
            throw new IllegalArgumentException("Patient cannot be null.");
        }

        String sql = """
            INSERT INTO Patient (patientID, firstName, lastName, insuranceNumber, dateOfBirth, phoneNumber)
            VALUES (?, ?, ?, ?, ?, ?);
        """;

        try(Connection connection = DatabaseConnection.connect();
            PreparedStatement statement = connection.prepareStatement(sql)){

                statement.setString(1, patient.getPatientID().toString());
                statement.setString(2, patient.getFirstName());
                statement.setString(3, patient.getLastName());
                statement.setString(4, patient.getInsuranceNumber());

                if (patient.getDateOfBirth() != null){
                    statement.setString(5, patient.getDateOfBirth().toString());
                } else {
                    statement.setNull(5, java.sql.Types.VARCHAR);
                }
                statement.setString(6, patient.getPhoneNumber());
                statement.executeUpdate();
            }catch (SQLException e){
                throw new IllegalStateException("Error adding patient to the database: " + e.getMessage(), e);
            }

        // boolean exists = patients.stream()
        //         .anyMatch(p -> p.getPatientID()
        //                 .equals(patient.getPatientID()));

        // if (exists) {
        //     throw new IllegalArgumentException("Patient already exists.");
        // }

        // patients.add(patient);
    }

    public Patient findByID(UUID patientID) {
        // return patients.stream()
        //         .filter(p -> p.getPatientID().equals(patientID))
        //         .findFirst()
        //         .orElseThrow(() -> new IllegalArgumentException("Patient not found: " + patientID));

        String sql = """
            SELECT * FROM Patient WHERE patientID = ?;
        """;

        try(Connection connection = DatabaseConnection.connect();
            PreparedStatement statement = connection.prepareStatement(sql)){

                statement.setString(1, patientID.toString());

                try(ResultSet result = statement.executeQuery()){
                    if (result.next()){
                        return mapPatient(result);
                    }
                }
            }catch (SQLException e){
                throw new IllegalStateException("Error finding patient in the database: " + e.getMessage(), e);
            }
            throw new IllegalArgumentException("Patient not found: " + patientID);
        
    }

    public void remove(UUID patientID) {
        String sql = """
            DELETE FROM Patient WHERE patientID = ?;
        """;

        try(Connection connection = DatabaseConnection.connect();
            PreparedStatement statement = connection.prepareStatement(sql)){

                statement.setString(1, patientID.toString());
                int rowsDeleted = statement.executeUpdate();

                if (rowsDeleted == 0){
                    throw new IllegalArgumentException("Patient not found: " + patientID);
                }
            }catch (SQLException e){
                throw new IllegalStateException("Error removing patient from the database: " + e.getMessage(), e);
            }
        // Patient patient = findByID(patientID);
        // patients.remove(patient);
    }

    public List<Patient> getAll() {
        //return List.copyOf(patients);
        List<Patient> patients = new ArrayList<>();

        String sql = """
            SELECT * FROM Patient;
        """;

        try(Connection connection = DatabaseConnection.connect();
            PreparedStatement statement = connection.prepareStatement(sql);
            ResultSet result = statement.executeQuery()){

            while (result.next()){
                patients.add(mapPatient(result));
            }
        }catch (SQLException e){
            throw new IllegalStateException("Error finding patients in the database: " + e.getMessage(), e);
        }
        return List.copyOf(patients);
    }

    private Patient mapPatient(ResultSet result) throws SQLException {

        String dateValue = result.getString("dateOfBirth");
        LocalDate dateOfBirth = (dateValue == null) ? null : LocalDate.parse(dateValue);

        return new Patient(
            result.getString("firstName"),
            result.getString("lastName"),
            result.getString("insuranceNumber"),
            dateOfBirth,
            UUID.fromString(result.getString("patientID")),
            result.getString("phoneNumber")
        );

        }
}
