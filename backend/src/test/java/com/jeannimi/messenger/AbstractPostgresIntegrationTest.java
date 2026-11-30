package com.jeannimi.messenger;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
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
                ', '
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

  @DynamicPropertySource
  static void configureDataSource(DynamicPropertyRegistry registry) {
    registry.add("spring.datasource.url", POSTGRES::getJdbcUrl);
    registry.add("spring.datasource.username", POSTGRES::getUsername);
    registry.add("spring.datasource.password", POSTGRES::getPassword);
  }
}
