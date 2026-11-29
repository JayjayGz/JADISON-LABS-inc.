package database;

import java.sql.Connection;
import java.sql.Statement;
import java.sql.SQLException;

public class DatabaseInitializer {

    public static void initialize(){

        Connection connection = DatabaseConnection.connect();

        if (connection == null){
            System.out.println("Cannot initialize database connection.");
            return;
        }
        try(Connection conn = connection;
            Statement statement = connection.createStatement()){

            statement.execute("PRAGMA foreign_keys = ON;");

            String createClinicTable = """
                CREATE TABLE IF NOT EXISTS Clinic (
                    clinicID TEXT PRIMARY KEY,
                    name TEXT NOT NULL,
                    latitude REAL,
                    longitude REAL
                );
                """;

            String createHealthcareProfessionalTable = """
                CREATE TABLE IF NOT EXISTS HealthcareProfessional (
                    professionalID TEXT PRIMARY KEY,
                    firstName TEXT NOT NULL,
                    lastName TEXT NOT NULL,
                    specialty TEXT NOT NULL
                );
                """;

            String createPatientTable = """
                CREATE TABLE IF NOT EXISTS Patient (
                    patientID TEXT PRIMARY KEY,
                    firstName TEXT NOT NULL,
                    lastName TEXT NOT NULL,
                    insuranceNumber TEXT,
                    dateOfBirth TEXT,
                    phoneNumber TEXT
                );
                """;

            String createAdminStaffTable = """
                CREATE TABLE IF NOT EXISTS AdministrativeStaff (
                    adminStaffID TEXT PRIMARY KEY ,
                    firstName TEXT NOT NULL,
                    lastName TEXT NOT NULL,
                    password TEXT NOT NULL
                );
                """;

            String createTimeSlotTable = """
                CREATE TABLE IF NOT EXISTS TimeSlot (
                    timeSlotID INTEGER PRIMARY KEY AUTOINCREMENT,
                    professionalID TEXT NOT NULL,
                    clinicID TEXT NOT NULL,
                    startDateTime TEXT NOT NULL,
                    endDateTime TEXT NOT NULL,

                    FOREIGN KEY (professionalID) REFERENCES HealthcareProfessional(professionalID),
                    FOREIGN KEY (clinicID) REFERENCES Clinic(clinicID)
                );
                """;

            String createAppointmentTable = """
                CREATE TABLE IF NOT EXISTS Appointment (
                    appointmentID TEXT PRIMARY KEY,
                    patientID TEXT NOT NULL,
                    timeSlotID INTEGER NOT NULL,
                    medicalService TEXT NOT NULL,
                    status TEXT NOT NULL,
                    arrivalTime TEXT,

                    FOREIGN KEY (patientID) REFERENCES Patient(patientID),
                    FOREIGN KEY (timeSlotID) REFERENCES TimeSlot(timeSlotID)
                );
                """;

            String createClinicProfessionalTable = """
                CREATE TABLE IF NOT EXISTS ClinicHealthcareProfessional (
                    clinicID TEXT NOT NULL,
                    professionalID TEXT NOT NULL,
                    PRIMARY KEY (clinicID, professionalID),
                    FOREIGN KEY (clinicID) REFERENCES Clinic(clinicID),
                    FOREIGN KEY (professionalID) REFERENCES HealthcareProfessional(professionalID)
                );
                """;

            String createClinicPatientTable = """
                CREATE TABLE IF NOT EXISTS ClinicPatient (
                    clinicID TEXT NOT NULL,
                    patientID TEXT NOT NULL,
                    PRIMARY KEY (clinicID, patientID),
                    FOREIGN KEY (clinicID) REFERENCES Clinic(clinicID),
                    FOREIGN KEY (patientID) REFERENCES Patient(patientID)
                );
                """;

            String createClinicAdministrativeStaffTable = """
                CREATE TABLE IF NOT EXISTS ClinicAdministrativeStaff (
                    clinicID TEXT NOT NULL,
                    adminStaffID TEXT NOT NULL,
                    PRIMARY KEY (clinicID, adminStaffID),
                    FOREIGN KEY (clinicID) REFERENCES Clinic(clinicID),
                    FOREIGN KEY (adminStaffID) REFERENCES AdministrativeStaff(adminStaffID)
                );
                """;
            
            statement.execute(createClinicTable);
            statement.execute(createHealthcareProfessionalTable);
            statement.execute(createPatientTable);
            statement.execute(createAdminStaffTable);
            statement.execute(createTimeSlotTable);
            statement.execute(createAppointmentTable);
            statement.execute(createClinicProfessionalTable);
            statement.execute(createClinicPatientTable);
            statement.execute(createClinicAdministrativeStaffTable);
            

        }catch (SQLException e){
            System.out.println(e.getMessage());
        }finally {
            try {
                connection.close();
            } catch (SQLException e) {
                System.out.println(e.getMessage());
            }
        }
    }
    
}
