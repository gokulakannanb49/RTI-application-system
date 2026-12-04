package util;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;

/**
 * Utility class to manage JDBC connections to MySQL.
 */
public class DBConnection {

    // Update these credentials to match your local MySQL setup
    private static final String URL =
            "jdbc:mysql://localhost:3306/rti_tracking_db?useSSL=false&allowPublicKeyRetrieval=true&serverTimezone=UTC";
    private static final String USER = "root";
    private static final String PASSWORD = "";

    private DBConnection() {
        // Prevent instantiation
    }

    /**
     * Opens and returns a new JDBC Connection to rti_tracking_db.
     */
    public static Connection getConnection() throws SQLException {
        try {
            // Load MySQL Connector/J driver explicitly for clear error reporting
            Class.forName("com.mysql.cj.jdbc.Driver");
        } catch (ClassNotFoundException e) {
            throw new SQLException(
                    "MySQL JDBC Driver not found. Add mysql-connector-j JAR to your classpath.", e);
        }

        String url = getConfig("RTI_DB_URL", URL);
        String user = getConfig("RTI_DB_USER", USER);
        String password = getConfig("RTI_DB_PASSWORD", PASSWORD);
        return DriverManager.getConnection(url, user, password);
    }

    private static String getConfig(String envKey, String defaultValue) {
        String envValue = System.getenv(envKey);
        return (envValue != null && !envValue.trim().isEmpty()) ? envValue.trim() : defaultValue;
    }
}
