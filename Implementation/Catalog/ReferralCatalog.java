package Implementation.Catalog;

import Implementation.Domain.HealthcareProfessional;
import Implementation.Domain.Referral;
import Implementation.Domain.Specialties;
import Implementation.database.DatabaseConnection;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.UUID;

public class ReferralCatalog {
    private final HealthcareProfessionalCatalog professionalCatalog;

    public ReferralCatalog(HealthcareProfessionalCatalog professionalCatalog) {
        this.professionalCatalog = Objects.requireNonNull(professionalCatalog);
    }

    public void add(Referral referral) {
        Objects.requireNonNull(referral, "Referral is required.");

        String sql = """
                INSERT INTO Referral (
                    referralID, patientID, referringProfessionalID,
                    requestedSpecialty, requestedProfessionalID
                )
                VALUES (?, ?, ?, ?, ?)
                """;

        try (Connection connection = connect();
             PreparedStatement statement = connection.prepareStatement(sql)) {

            Specialties specialty = referral.getRequestedSpecialty();
            HealthcareProfessional requested = referral.getRequestedProfessional();

            statement.setString(1, referral.getReferralID().toString());
            statement.setString(2, referral.getPatientID().toString());
            statement.setString(3, referral.getReferringProfessional()
                    .getProfessionalID().toString());
            statement.setString(4, specialty == null ? null : specialty.name());
            statement.setString(5, requested == null ? null
                    : requested.getProfessionalID().toString());

            statement.executeUpdate();

        } catch (SQLException e) {
            throw new IllegalStateException("Could not save referral.", e);
        }
    }

    public Referral findByID(UUID referralID) {
        try (Connection connection = connect()) {
            return findByID(connection, referralID);
        } catch (SQLException e) {
            throw new IllegalStateException("Could not retrieve referral " + referralID, e);
        }
    }

    Referral findByID(Connection connection, UUID referralID) throws SQLException {
        Objects.requireNonNull(referralID, "Referral ID is required.");

        String sql = "SELECT * FROM Referral WHERE referralID = ?";

        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setString(1, referralID.toString());

            try (ResultSet result = statement.executeQuery()) {
                if (!result.next()) {
                    throw new IllegalArgumentException("Referral not found: " + referralID);
                }
                return readReferral(connection, result);
            }
        }
    }

    public List<Referral> findByPatientID(UUID patientID) {
        Objects.requireNonNull(patientID, "Patient ID is required.");

        String sql = """
                SELECT * FROM Referral
                WHERE patientID = ?
                ORDER BY referralID
                """;

        List<Referral> referrals = new ArrayList<>();

        try (Connection connection = connect();
             PreparedStatement statement = connection.prepareStatement(sql)) {

            statement.setString(1, patientID.toString());

            try (ResultSet result = statement.executeQuery()) {
                while (result.next()) {
                    referrals.add(readReferral(connection, result));
                }
            }

            return List.copyOf(referrals);

        } catch (SQLException e) {
            throw new IllegalStateException(
                    "Could not retrieve referrals for patient " + patientID, e);
        }
    }

    private Referral readReferral(Connection connection, ResultSet result)
            throws SQLException {

        UUID referralID = UUID.fromString(result.getString("referralID"));
        UUID patientID = UUID.fromString(result.getString("patientID"));
        UUID referrerID = UUID.fromString(result.getString("referringProfessionalID"));

        HealthcareProfessional referrer =
                professionalCatalog.findReferralProfessional(connection, referrerID);

        String specialtyValue = result.getString("requestedSpecialty");
        Specialties specialty = specialtyValue == null
                ? null : Specialties.valueOf(specialtyValue);

        String requestedID = result.getString("requestedProfessionalID");
        HealthcareProfessional requested = requestedID == null
                ? null
                : professionalCatalog.findReferralProfessional(
                connection, UUID.fromString(requestedID));

        return new Referral(referralID, patientID, referrer, specialty, requested);
    }

    private Connection connect() throws SQLException {
        Connection connection = DatabaseConnection.connect();

        if (connection == null) {
            throw new SQLException("Could not connect to the database.");
        }

        return connection;
    }
}