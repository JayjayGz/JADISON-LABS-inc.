package Implementation.database;

import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.Statement;
import java.sql.SQLException;

public class DatabaseInitializer {

    public static void initialize() {
        try (Connection connection = DatabaseConnection.connect();
             Statement statement = connection.createStatement()) {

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
                    additionalNotes TEXT,
                    finalized INTEGER NOT NULL DEFAULT 0 CHECK (finalized IN (0, 1)),
        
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

            String createWaitlistEntryTable = """
                CREATE TABLE IF NOT EXISTS WaitlistEntry (
                    waitlistID INTEGER PRIMARY KEY AUTOINCREMENT,
                    patientID TEXT NOT NULL REFERENCES Patient(patientID) ON DELETE CASCADE,
                    professionalID TEXT REFERENCES HealthcareProfessional(professionalID) ON DELETE CASCADE,
                    specialty TEXT,
                    clinicID TEXT REFERENCES Clinic(clinicID) ON DELETE CASCADE,
                    startDate TEXT,
                    endDate TEXT,
                    referralID TEXT,
                    priority INTEGER NOT NULL DEFAULT 0 CHECK (priority BETWEEN 0 AND 9),
                    CHECK (professionalID IS NOT NULL OR specialty IS NOT NULL
                        OR startDate IS NOT NULL OR endDate IS NOT NULL),
                    CHECK (startDate IS NULL OR endDate IS NULL OR startDate <= endDate),
                    FOREIGN KEY (patientID, referralID) REFERENCES Referral(patientID, referralID) ON DELETE CASCADE
                );
                """;

            String createWaitlistDeclineTable = """
                CREATE TABLE IF NOT EXISTS WaitlistDecline (
                    patientID TEXT NOT NULL REFERENCES Patient(patientID) ON DELETE CASCADE,
                    timeSlotID INTEGER NOT NULL REFERENCES TimeSlot(timeSlotID) ON DELETE CASCADE,
                    PRIMARY KEY (patientID, timeSlotID)
                );
                """;

            String createClinicResourceTable = """
                CREATE TABLE IF NOT EXISTS ClinicResource (
                    clinicID TEXT NOT NULL REFERENCES Clinic(clinicID) ON DELETE CASCADE,
                    resourceCode TEXT NOT NULL,
                    capacity INTEGER NOT NULL CHECK (capacity >= 0),
                    PRIMARY KEY (clinicID, resourceCode)
                );
                """;

            String createAppointmentResourceTable = """
                CREATE TABLE IF NOT EXISTS AppointmentResource (
                    appointmentID TEXT NOT NULL REFERENCES Appointment(appointmentID) ON DELETE CASCADE,
                    resourceCode TEXT NOT NULL,
                    PRIMARY KEY (appointmentID, resourceCode)
                );
                """;

            statement.execute("BEGIN IMMEDIATE");
            statement.execute(createClinicTable);
            statement.execute(createHealthcareProfessionalTable);
            statement.execute(createPatientTable);
            statement.execute(createAdminStaffTable);
            statement.execute(createTimeSlotTable);
            statement.execute(createReferralTable);
            statement.execute(createAppointmentTable);
            addAppointmentColumnIfMissing(statement, "additionalNotes", "TEXT");
            addAppointmentColumnIfMissing(statement, "finalized",
                    "INTEGER NOT NULL DEFAULT 0 CHECK (finalized IN (0, 1))");
            statement.execute(createClinicProfessionalTable);
            statement.execute(createClinicPatientTable);
            statement.execute(createClinicAdministrativeStaffTable);
            statement.execute(createWaitlistEntryTable);
            statement.execute(createWaitlistDeclineTable);
            statement.execute(createClinicResourceTable);
            statement.execute(createAppointmentResourceTable);
            statement.execute("""
                CREATE UNIQUE INDEX IF NOT EXISTS one_active_appointment_per_slot
                ON Appointment(timeSlotID) WHERE status <> 'CANCELLED';
                """);
            statement.execute("""
                CREATE UNIQUE INDEX IF NOT EXISTS unique_waitlist_request
                ON WaitlistEntry(patientID, coalesce(professionalID, ''), coalesce(specialty, ''),
                    coalesce(clinicID, ''), coalesce(startDate, ''), coalesce(endDate, ''), coalesce(referralID, ''));
                """);
            statement.execute("COMMIT");
        } catch (SQLException e) {
            throw new IllegalStateException("Could not initialize database", e);
        }
    }

    private static void addAppointmentColumnIfMissing(Statement statement, String name, String definition)
            throws SQLException {
        try (ResultSet columns = statement.executeQuery("PRAGMA table_info(Appointment)")) {
            while (columns.next()) {
                if (name.equalsIgnoreCase(columns.getString("name"))) {
                    return;
                }
            }
        }
        statement.execute("ALTER TABLE Appointment ADD COLUMN " + name + " " + definition);
    }
}
