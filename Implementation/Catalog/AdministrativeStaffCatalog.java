package Implementation.Catalog;

import Implementation.Domain.AdministrativeStaff;
import database.DatabaseConnection;

import java.sql.*;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

public class AdministrativeStaffCatalog {

    public void add(AdministrativeStaff staff) {

        if (staff == null) {
            throw new IllegalArgumentException("Staff cannot be null.");
        }

        String sql = """
            INSERT INTO AdministrativeStaff (adminStaffID, firstName, lastName, password) VALUES (?, ?, ?, ?)
            """;

        try (Connection connection = DatabaseConnection.connect()) {
            if (connection == null) {
                throw new SQLException("Could not connect to database.");
            }
            try (PreparedStatement statement = connection.prepareStatement(sql)) {

                statement.setString(1, staff.getAdminStaffID().toString());
                statement.setString(2, staff.getFirstName());
                statement.setString(3, staff.getLastName());
                statement.setString(4, staff.getPassword());
                statement.executeUpdate();
                System.out.println("The administrative staff was added successfully!");
            }

        } catch (SQLException e) {
            throw new RuntimeException("Error adding administrative staff: " + e.getMessage(), e);
        }
    }

    public AdministrativeStaff findByID(UUID adminStaffID) {
        String sql = """
            SELECT firstName, lastName, password FROM AdministrativeStaff WHERE adminStaffID = ?
            """;

        try (Connection connection = DatabaseConnection.connect()) {

            if (connection == null) {
                throw new SQLException("Could not connect to database.");
            }
            try (PreparedStatement statement = connection.prepareStatement(sql)) {
                statement.setString(1, adminStaffID.toString());
                try (ResultSet result = statement.executeQuery()) {

                    if (result.next()) {
                        return new AdministrativeStaff(result.getString("firstName"), result.getString("lastName"), adminStaffID, result.getString("password"));
                    }
                    throw new IllegalArgumentException( "Administrative staff not found: " + adminStaffID);
                }
            }

        } catch (SQLException e) {
            throw new RuntimeException("Error finding administrative staff: " + e.getMessage(), e);
        }
    }

    public void remove(UUID adminStaffID) {
        try (Connection connection = DatabaseConnection.connect()) {
            if (connection == null) {
                throw new SQLException("Could not connect to database.");
            }
            connection.setAutoCommit(false);

            try {
                String associationSQL = """
                    DELETE FROM ClinicAdministrativeStaff WHERE adminStaffID = ?
                    """;

                try (PreparedStatement statement = connection.prepareStatement(associationSQL)) {
                    statement.setString(1, adminStaffID.toString());
                    statement.executeUpdate();
                }

                String staffSQL = """
                    DELETE FROM AdministrativeStaff WHERE adminStaffID = ?
                    """;

                try (PreparedStatement statement = connection.prepareStatement(staffSQL)) {

                    statement.setString(1, adminStaffID.toString());
                    int rowsDeleted = statement.executeUpdate();
                    if (rowsDeleted == 0) {
                        throw new IllegalArgumentException("Administrative staff not found: " + adminStaffID);
                    }
                }
                connection.commit();
                System.out.println("Administrative staff removal was successful!");

            } catch (SQLException | RuntimeException e) {
                connection.rollback();
                throw e;
            }

        } catch (SQLException e) {
            throw new RuntimeException("Error removing administrative staff: " + e.getMessage(), e);
        }
    }

    public List<AdministrativeStaff> getAll() {
        List<UUID> staffIDs = new ArrayList<>();
        String sql = "SELECT adminStaffID FROM AdministrativeStaff";

        try (Connection connection = DatabaseConnection.connect()) {
            if (connection == null) {
                throw new SQLException("Could not connect to database.");
            }
            try (Statement statement = connection.createStatement();
                 ResultSet result = statement.executeQuery(sql)) {
                while (result.next()) {
                    staffIDs.add(UUID.fromString(result.getString("adminStaffID")));
                }
            }
        } catch (SQLException e) {
            throw new RuntimeException("Error retrieving administrative staff: " + e.getMessage(), e);
        }
        List<AdministrativeStaff> staffList = new ArrayList<>();
        for (UUID id : staffIDs) {
            staffList.add(findByID(id));
        }
        return List.copyOf(staffList);
    }
}
