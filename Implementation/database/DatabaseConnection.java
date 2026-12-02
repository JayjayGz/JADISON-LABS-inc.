package Implementation.database;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.sql.Statement;

public class DatabaseConnection {

    public static Connection connect() throws SQLException {
        String url = "jdbc:sqlite:Implementation/database/SOEN342ProjectDB.db";
        Connection connection = DriverManager.getConnection(url);
        try{
            try (Statement statement = connection.createStatement()) {
                statement.execute("PRAGMA foreign_keys = ON;");
            }

            return connection;

        } catch (SQLException e) {
            try {
                connection.close();
            }  catch (SQLException ex) {
                e.addSuppressed(ex);
            }

            throw e;
        }
    }
}
