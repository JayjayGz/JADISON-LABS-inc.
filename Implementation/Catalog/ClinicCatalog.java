package Implementation.Catalog;

import Implementation.Domain.Clinic;
import Implementation.Domain.Utils.Coordinates;
import Implementation.database.DatabaseConnection;

import java.sql.*;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

public class ClinicCatalog {
    public void add(Clinic clinic) {
        
        if (clinic == null) {
                    throw new IllegalArgumentException("Clinic cannot be null.");
                }
                String sql = """
                    INSERT INTO Clinic (clinicID, name, latitude, longitude) VALUES (?, ?, ?, ?)
                    """;

                try (Connection connection = DatabaseConnection.connect()) {

                    if (connection == null) {
                        throw new SQLException("Could not connect to the database.");
                    }

                    connection.setAutoCommit(false);
                    try {
                        try (PreparedStatement statement =
                                connection.prepareStatement(sql)) {

                            Coordinates location = clinic.getLocation();

                            statement.setString(1, clinic.getClinicID().toString());
                            statement.setString(2, clinic.getName());
                            statement.setDouble(3, location.latitude());
                            statement.setDouble(4, location.longitude());
                            statement.executeUpdate();
                        }
                        addRelationships(connection, "ClinicHealthcareProfessional", "professionalID", clinic.getClinicID(), clinic.getHealthcareProfessionals());
                        addRelationships(connection, "ClinicPatient", "patientID", clinic.getClinicID(), clinic.getClients());
                        addRelationships(connection, "ClinicAdministrativeStaff", "adminStaffID", clinic.getClinicID(), clinic.getAdministrativeStaff());

                        connection.commit();
                    } catch (SQLException e) {
                        connection.rollback();
                        throw e;
                    }
                } catch (SQLException e) {
                    throw new IllegalStateException(
                        "Could not add clinic: " + e.getMessage(), e
                    );
                }
    }

    //create a helper method to add the relationships
    private void addRelationships(Connection connection, String tableName, String relatedIDColumn, UUID clinicID, List<UUID> relatedIDs) throws SQLException {
        String sql = "INSERT INTO " + tableName + " (clinicID, " + relatedIDColumn + ") VALUES (?, ?);"; //MIGHT BE A PROBLEM HERE

        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            for (UUID relatedID : relatedIDs) {
                statement.setString(1, clinicID.toString());
                statement.setString(2, relatedID.toString());
                statement.addBatch();
            }
            statement.executeBatch();
        }
    }

    public Clinic findByID(UUID clinicID) {

        String sql = """
            SELECT clinicID, name, latitude, longitude FROM Clinic WHERE clinicID = ?
            """;

        try (Connection connection = DatabaseConnection.connect()) {

            try (PreparedStatement statement = connection.prepareStatement(sql)) {
                statement.setString(1, clinicID.toString());

                try (ResultSet result = statement.executeQuery()) {
                    if (!result.next()) {
                        throw new IllegalArgumentException(
                            "Clinic not found: " + clinicID
                        );
                    }

                    Coordinates location = new Coordinates(result.getDouble("latitude"), result.getDouble("longitude"));

                    List<UUID> professionals = getRelatedIDs(connection, "ClinicHealthcareProfessional", "professionalID", clinicID);
                    List<UUID> patients = getRelatedIDs(connection, "ClinicPatient", "patientID", clinicID);
                    List<UUID> staff = getRelatedIDs(connection, "ClinicAdministrativeStaff", "adminStaffID", clinicID);

                    return new Clinic(clinicID, result.getString("name"), location, professionals, patients, staff);
                }
            }
        } catch (SQLException e) {
            throw new IllegalStateException("Could not find clinic: " + e.getMessage(), e);
        }
    }

    private List<UUID> getRelatedIDs(Connection connection, String tableName, String relatedIDColumn, UUID clinicID) 
        throws SQLException {

        String sql = "SELECT " + relatedIDColumn + " FROM " + tableName + " WHERE clinicID = ?";

        List<UUID> ids = new ArrayList<>();
        try (PreparedStatement statement = connection.prepareStatement(sql)) {

            statement.setString(1, clinicID.toString());

            try (ResultSet result = statement.executeQuery()) {
                while (result.next()) {
                    ids.add(UUID.fromString(result.getString(relatedIDColumn)));
                }
            }
        }
        return ids;
    }

    public void remove(UUID clinicID) {
        if (clinicID == null) {
            throw new IllegalArgumentException("Clinic ID cannot be null.");
        }

        String[] relationshipTables = {"ClinicHealthcareProfessional", "ClinicPatient", "ClinicAdministrativeStaff"};

        try (Connection connection = DatabaseConnection.connect()) {
            connection.setAutoCommit(false);

            try {
                String checkSQL = """
                    SELECT 1 FROM TimeSlot
                    WHERE clinicID = ?
                    LIMIT 1
                    """;

                try (PreparedStatement statement = connection.prepareStatement(checkSQL)) {
                    statement.setString(1, clinicID.toString());
                    try (ResultSet result = statement.executeQuery()) {
                        if (result.next()) {
                            throw new IllegalArgumentException("Cannot delete this clinic because it has time slots.");
                        }
                    }
                }

                // we need to go through the relationships tables and delete the records with the given clinicID
                for (String table : relationshipTables) {

                    String sql = "DELETE FROM " + table + " WHERE clinicID = ?";

                    try (PreparedStatement statement = connection.prepareStatement(sql)) {
                        statement.setString(1, clinicID.toString());
                        statement.executeUpdate();
                    }
                }

                // now we remove the clinic itself
                String sql = "DELETE FROM Clinic WHERE clinicID = ?";

                try (PreparedStatement statement = connection.prepareStatement(sql)) {

                    statement.setString(1, clinicID.toString());

                    int rowsDeleted = statement.executeUpdate();
                    if (rowsDeleted == 0) {
                        throw new IllegalArgumentException("Clinic not found: " + clinicID);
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
            throw new IllegalStateException("Could not remove clinic: " + e.getMessage(), e);
        }
    }

    public List<Clinic> getAll() {

        String sql = "SELECT clinicID FROM Clinic";

        List<Clinic> clinics = new ArrayList<>();

        try (Connection connection = DatabaseConnection.connect()) {

            try (Statement statement = connection.createStatement();
                 ResultSet result = statement.executeQuery(sql)) {

                List<UUID> clinicIDs = new ArrayList<>();

                while (result.next()) {
                    clinicIDs.add(UUID.fromString(result.getString("clinicID")));
                }

                for (UUID id : clinicIDs) {
                    clinics.add(findByID(id));
                }
            }

        } catch (SQLException e) {
            throw new IllegalStateException("Could not retrieve clinics: " + e.getMessage(), e);
        }
        return List.copyOf(clinics);
    
    }
}
