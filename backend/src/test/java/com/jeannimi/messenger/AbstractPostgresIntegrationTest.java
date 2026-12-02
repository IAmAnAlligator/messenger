package com.jeannimi.messenger;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.testcontainers.containers.PostgreSQLContainer;

public abstract class AbstractPostgresIntegrationTest {

  @Autowired protected JdbcTemplate jdbcTemplate;

  protected void cleanDatabase() {
    jdbcTemplate.execute(
        """
        DO $$
        DECLARE
            tables_to_truncate TEXT;
        BEGIN
            SELECT string_agg(
                format('%I.%I', schemaname, tablename),
                ', ' ORDER BY schemaname, tablename
            )
            INTO tables_to_truncate
            FROM pg_tables
            WHERE schemaname = current_schema()
              AND tablename <> 'flyway_schema_history';

            IF tables_to_truncate IS NOT NULL THEN
                EXECUTE 'TRUNCATE TABLE '
                    || tables_to_truncate
                    || ' RESTART IDENTITY CASCADE';
            END IF;
        END $$;
        """);
  }

  protected static final PostgreSQLContainer<?> POSTGRES =
      new PostgreSQLContainer<>("postgres:16-alpine")
          .withDatabaseName("messenger_test")
          .withUsername("test")
          .withPassword("test");

  static {
    POSTGRES.start();
  }

  protected static void registerDatabase(DynamicPropertyRegistry registry, String databaseName) {

    registry.add(
        "spring.datasource.url",
        () -> {
          createDatabaseIfAbsent(databaseName);

          return POSTGRES.getJdbcUrl().replace("/messenger_test", "/" + databaseName);
        });

    registry.add("spring.datasource.username", POSTGRES::getUsername);
    registry.add("spring.datasource.password", POSTGRES::getPassword);
  }

  private static synchronized void createDatabaseIfAbsent(String databaseName) {

    if (!databaseName.matches("[a-z0-9_]+")) {
      throw new IllegalArgumentException("Invalid database name: " + databaseName);
    }

    try (Connection connection =
            DriverManager.getConnection(
                POSTGRES.getJdbcUrl(), POSTGRES.getUsername(), POSTGRES.getPassword());
        Statement statement = connection.createStatement()) {

      try (ResultSet result =
          statement.executeQuery(
              "SELECT 1 FROM pg_database WHERE datname = '" + databaseName + "'")) {

        if (result.next()) {
          return;
        }
      }

      statement.execute("CREATE DATABASE \"" + databaseName + "\"");

    } catch (SQLException e) {
      throw new IllegalStateException("Failed to create test database: " + databaseName, e);
    }
  }
}
