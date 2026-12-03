package Implementation.Catalog;

import Implementation.Domain.Appointment;
import Implementation.Domain.Specialties;
import Implementation.database.DatabaseConnection;

import java.sql.*;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.UUID;

public class WaitlistCatalog {
    public record Entry(long id, UUID patientID, UUID referralID, String patientName, String phone,
                        int priority, String preferredProfessional, String specialty, String preferredClinic,
                        String startDate, String endDate) {}

    public record Opening(int slotID, UUID professionalID, UUID clinicID, LocalDateTime start, LocalDateTime end,
                          String professional, String clinic) {}

    public record Match(Opening opening, Entry entry) {}

    private static final String ENTRY_COLUMNS = """
        w.*, p.firstName || ' ' || p.lastName AS patientName, p.phoneNumber,
        preferred.firstName || ' ' || preferred.lastName AS preferredProfessional,
        preferredClinic.name AS preferredClinic
        """;

    private static final String ENTRIES = """
        FROM WaitlistEntry w
        JOIN Patient p ON p.patientID = w.patientID
        LEFT JOIN HealthcareProfessional preferred ON preferred.professionalID = w.professionalID
        LEFT JOIN Clinic preferredClinic ON preferredClinic.clinicID = w.clinicID
        """;

    // A cancellation exposes an opening as long as the slot is still free.
    private static final String ELIGIBLE = ENTRIES + """
        JOIN TimeSlot t ON (w.professionalID IS NULL OR w.professionalID = t.professionalID)
                       AND (w.clinicID IS NULL OR w.clinicID = t.clinicID)
        JOIN HealthcareProfessional h ON h.professionalID = t.professionalID
        JOIN Clinic c ON c.clinicID = t.clinicID
        WHERE t.startDateTime > ?
          AND (w.specialty IS NULL OR w.specialty = h.specialty)
          AND (w.startDate IS NULL OR w.startDate <= substr(t.startDateTime, 1, 10))
          AND (w.endDate IS NULL OR w.endDate >= substr(t.startDateTime, 1, 10))
          AND EXISTS (SELECT 1 FROM Appointment a WHERE a.timeSlotID = t.timeSlotID AND a.status = 'CANCELLED')
          AND NOT EXISTS (SELECT 1 FROM Appointment a WHERE a.timeSlotID = t.timeSlotID AND a.status <> 'CANCELLED')
          AND NOT EXISTS (SELECT 1 FROM WaitlistDecline d WHERE d.patientID = w.patientID AND d.timeSlotID = t.timeSlotID)
        """;

    private final AppointmentCatalog appointments;

    public WaitlistCatalog(AppointmentCatalog appointments) {
        this.appointments = appointments;
    }

    public void add(UUID patientID, UUID professionalID, Specialties specialty, UUID clinicID,
                    LocalDate startDate, LocalDate endDate, UUID referralID) {
        String sql = """
            INSERT INTO WaitlistEntry (patientID, professionalID, specialty, clinicID, startDate, endDate, referralID)
            VALUES (?, ?, ?, ?, ?, ?, ?) ON CONFLICT DO NOTHING
            """;
        try (Connection connection = DatabaseConnection.connect();
             PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setString(1, patientID.toString());
            statement.setString(2, Objects.toString(professionalID, null));
            statement.setString(3, specialty == null ? null : specialty.name());
            statement.setString(4, Objects.toString(clinicID, null));
            statement.setString(5, Objects.toString(startDate, null));
            statement.setString(6, Objects.toString(endDate, null));
            statement.setString(7, Objects.toString(referralID, null));
            if (statement.executeUpdate() == 0) {
                throw new IllegalStateException("This patient already has the same waitlist request.");
            }
        } catch (SQLException e) {
            throw new IllegalStateException("Could not save the waitlist request.", e);
        }
    }

    public List<Entry> getEntries() {
        String sql = "SELECT " + ENTRY_COLUMNS + ENTRIES + "ORDER BY w.priority DESC, w.waitlistID";
        List<Entry> entries = new ArrayList<>();
        try (Connection connection = DatabaseConnection.connect();
             PreparedStatement statement = connection.prepareStatement(sql);
             ResultSet results = statement.executeQuery()) {
            while (results.next()) {
                entries.add(readEntry(results));
            }
        } catch (SQLException e) {
            throw new IllegalStateException("Could not load the waitlist.", e);
        }
        return entries;
    }

    public List<Match> findMatches(LocalDateTime now) {
        String sql = "SELECT " + ENTRY_COLUMNS + """
            , t.timeSlotID, t.professionalID AS slotProfessionalID, t.clinicID AS slotClinicID,
              t.startDateTime, t.endDateTime, h.firstName || ' ' || h.lastName AS professional, c.name AS clinic
            """ + ELIGIBLE + "ORDER BY t.startDateTime, t.timeSlotID, w.priority DESC, w.waitlistID";
        List<Match> matches = new ArrayList<>();
        try (Connection connection = DatabaseConnection.connect();
             PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setString(1, now.toString());
            try (ResultSet results = statement.executeQuery()) {
                while (results.next()) {
                    Opening opening = new Opening(results.getInt("timeSlotID"),
                            UUID.fromString(results.getString("slotProfessionalID")),
                            UUID.fromString(results.getString("slotClinicID")),
                            LocalDateTime.parse(results.getString("startDateTime")),
                            LocalDateTime.parse(results.getString("endDateTime")),
                            results.getString("professional"), results.getString("clinic"));
                    matches.add(new Match(opening, readEntry(results)));
                }
            }
        } catch (SQLException e) {
            throw new IllegalStateException("Could not find available waitlist appointments.", e);
        }
        return matches;
    }

    public void changePriority(long entryID, int priority) {
        String sql = "UPDATE WaitlistEntry SET priority = ? WHERE waitlistID = ?";
        try (Connection connection = DatabaseConnection.connect();
             PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setInt(1, priority);
            statement.setLong(2, entryID);
            if (statement.executeUpdate() == 0) {
                throw new IllegalStateException("This waitlist request is no longer active.");
            }
        } catch (SQLException e) {
            throw new IllegalStateException("Could not change the waitlist priority.", e);
        }
    }

    public void decline(Match match, boolean remove) {
        String recordDecline = """
            INSERT INTO WaitlistDecline (patientID, timeSlotID)
            SELECT patientID, ? FROM WaitlistEntry WHERE waitlistID = ? ON CONFLICT DO NOTHING
            """;
        try {
            DatabaseConnection.writeTransaction(connection -> {
                try (PreparedStatement statement = connection.prepareStatement(recordDecline)) {
                    statement.setInt(1, match.opening().slotID());
                    statement.setLong(2, match.entry().id());
                    statement.executeUpdate();
                }
                if (remove) {
                    try (PreparedStatement delete = connection.prepareStatement(
                            "DELETE FROM WaitlistEntry WHERE waitlistID = ?")) {
                        delete.setLong(1, match.entry().id());
                        delete.executeUpdate();
                    }
                }
            });
        } catch (SQLException e) {
            throw new IllegalStateException("Could not record the declined appointment.", e);
        }
    }

    public void accept(Match match, Appointment appointment, LocalDateTime now) {
        String sql = "DELETE FROM WaitlistEntry WHERE waitlistID IN (SELECT w.waitlistID " + ELIGIBLE
                + "AND t.timeSlotID = ? AND w.waitlistID = ? AND w.patientID = ?)";
        try {
            DatabaseConnection.writeTransaction(connection -> {
                try (PreparedStatement claim = connection.prepareStatement(sql)) {
                    claim.setString(1, now.toString());
                    claim.setInt(2, match.opening().slotID());
                    claim.setLong(3, match.entry().id());
                    claim.setString(4, appointment.getPatient().getPatientID().toString());
                    if (claim.executeUpdate() == 0) {
                        throw new IllegalStateException("The slot or waitlist request is no longer available.");
                    }
                }
                appointments.addAppointment(connection, appointment, match.opening().professionalID());
            });
        } catch (SQLException e) {
            throw new IllegalStateException("Could not book the waitlist appointment.", e);
        }
    }

    private Entry readEntry(ResultSet row) throws SQLException {
        String referralID = row.getString("referralID");
        return new Entry(row.getLong("waitlistID"), UUID.fromString(row.getString("patientID")),
                referralID == null ? null : UUID.fromString(referralID), row.getString("patientName"),
                row.getString("phoneNumber"), row.getInt("priority"), row.getString("preferredProfessional"),
                row.getString("specialty"), row.getString("preferredClinic"),
                row.getString("startDate"), row.getString("endDate"));
    }
}
