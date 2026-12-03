package Implementation.database;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.Properties;

public class DatabaseConnection {

    public static Connection connect() throws SQLException {
        return connect(new Properties());
    }

    public static void writeTransaction(WriteOperation operation) throws SQLException {
        Properties options = new Properties();
        // Acquire SQLite's writer lock before reading resource availability.
        options.setProperty("transaction_mode", "IMMEDIATE");
        try (Connection connection = connect(options)) {
            connection.setAutoCommit(false);
            try {
                operation.run(connection);
            } catch (SQLException | RuntimeException failure) {
                try {
                    connection.rollback();
                } catch (SQLException rollbackFailure) {
                    failure.addSuppressed(rollbackFailure);
                }
                throw failure;
            }
            connection.setAutoCommit(true);
        }
    }

    @FunctionalInterface
    public interface WriteOperation {
        void run(Connection connection) throws SQLException;
    }

    private static Connection connect(Properties options) throws SQLException {
        String url = "jdbc:sqlite:Implementation/database/SOEN342ProjectDB.db";
        Connection connection = DriverManager.getConnection(url, options);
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
