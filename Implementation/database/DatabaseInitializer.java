package Implementation.database;

import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.Statement;
import java.sql.SQLException;

public class DatabaseInitializer {

    public static void initialize(){
        try(Connection connection = DatabaseConnection.connect();
            Statement statement = connection.createStatement()){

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
                    referralID TEXT,
        
                    FOREIGN KEY (patientID) REFERENCES Patient(patientID),
                    FOREIGN KEY (timeSlotID) REFERENCES TimeSlot(timeSlotID),
                    FOREIGN KEY (patientID, referralID)
                        REFERENCES Referral(patientID, referralID)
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

            String createReferralTable = """
                CREATE TABLE IF NOT EXISTS Referral (
                    referralID TEXT PRIMARY KEY NOT NULL,
                    patientID TEXT NOT NULL REFERENCES Patient(patientID),
                    referringProfessionalID TEXT NOT NULL
                        REFERENCES HealthcareProfessional(professionalID),
                    requestedSpecialty TEXT,
                    requestedProfessionalID TEXT
                        REFERENCES HealthcareProfessional(professionalID),
                
                    CHECK (requestedSpecialty IS NOT NULL OR requestedProfessionalID IS NOT NULL),
                    UNIQUE (patientID, referralID)
                )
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

            statement.execute("PRAGMA foreign_keys = ON");

            statement.execute(createClinicTable);
            statement.execute(createHealthcareProfessionalTable);
            statement.execute(createPatientTable);
            statement.execute(createAdminStaffTable);
            statement.execute(createTimeSlotTable);
            statement.execute(createReferralTable);
            statement.execute(createAppointmentTable);
            statement.execute(createClinicProfessionalTable);
            statement.execute(createClinicPatientTable);
            statement.execute(createClinicAdministrativeStaffTable);
            

        } catch (SQLException e) {
            throw new IllegalStateException("Could not initialize database", e);
        }
    }
}
