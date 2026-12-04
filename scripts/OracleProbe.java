import java.sql.DriverManager;
import java.sql.SQLException;

/** JDK source launcher probe. Reads environment only and never prints connection values. */
class OracleProbe {
    public static void main(String[] args) {
        try (var connection = DriverManager.getConnection(System.getenv("DB_URL"),
                System.getenv("DB_USERNAME"), System.getenv("DB_PASSWORD"))) {
            connection.setAutoCommit(false);
            try (var statement = connection.createStatement()) {
                statement.setQueryTimeout(10);
                statement.execute("SET TRANSACTION READ ONLY");
                try (var result = statement.executeQuery("SELECT 1 FROM DUAL")) {
                    if (!result.next() || result.getInt(1) != 1) throw new SQLException();
                }
            } finally { connection.rollback(); }
            System.out.println("PASS Oracle authenticated read-only SELECT 1");
        } catch (SQLException exception) {
            System.out.println("FAIL Oracle connection; SQL error code " + exception.getErrorCode());
            System.exit(1);
        }
    }
}
