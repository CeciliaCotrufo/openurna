package it.poliba.openurna.bulletin;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.testcontainers.postgresql.PostgreSQLContainer;
import org.testcontainers.utility.MountableFile;

import javax.sql.DataSource;

/**
 * Temporary PostgreSQL in Docker for the tests, created with the same script used by Docker Compose.
 * Entries cannot be deleted, so every test gets a new database copied from the empty one.
 */
final class TestDatabase {

    private static final String PASSWORD = "test";

    private static final PostgreSQLContainer POSTGRES = new PostgreSQLContainer("postgres:18")
            .withDatabaseName("bulletin")
            .withUsername("bulletin")
            .withPassword(PASSWORD)
            .withEnv("BULLETIN_APP_PASSWORD", PASSWORD)
            .withCopyFileToContainer(MountableFile.forHostPath("db/01-entry.sh"),
                    "/docker-entrypoint-initdb.d/01-entry.sh");

    private static int boards = 0;

    static {
        POSTGRES.start();
    }

    private TestDatabase() {
    }

    /** An empty bulletin board, opened with the user of the application. */
    static synchronized DataSource newBoard() {
        String name = "board_" + boards++;
        JdbcClient.create(connect("postgres", "bulletin"))
                .sql("CREATE DATABASE " + name + " TEMPLATE bulletin")
                .update();
        return connect(name, "bulletin_app");
    }

    private static DataSource connect(String database, String user) {
        String url = "jdbc:postgresql://" + POSTGRES.getHost() + ":" + POSTGRES.getMappedPort(5432) + "/" + database;
        return new DriverManagerDataSource(url, user, PASSWORD);
    }
}