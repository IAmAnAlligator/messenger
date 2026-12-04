package com.jeannimi.messenger.adapter.out.persistence.repository;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Set;
import org.flywaydb.core.Flyway;
import org.flywaydb.core.api.output.MigrateResult;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.MethodOrderer;
import org.junit.jupiter.api.Order;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestMethodOrder;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

@Testcontainers
@TestMethodOrder(MethodOrderer.OrderAnnotation.class)
class FlywayMigrationIT {

  private static final String MIGRATION_LOCATION = "classpath:db/migration";

  private static final Set<String> EXPECTED_TABLES =
      Set.of(
          "users",
          "chats",
          "chat_members",
          "file_attachments",
          "messages",
          "processed_events",
          "outbox_events",
          "refresh_tokens",
          "processed_notification_events",
          "web_push_subscriptions",
          "user_notification_settings",
          "notification_outbox");

  private static final Set<String> EXPECTED_FOREIGN_KEYS =
      Set.of(
          "fk_chat_members_chat",
          "fk_chat_members_user",
          "fk_chat_members_last_read_message",
          "fk_messages_chat",
          "fk_messages_sender",
          "fk_messages_file_attachment",
          "fk_refresh_tokens_user",
          "fk_refresh_tokens_replaced_by",
          "fk_web_push_subscriptions_user",
          "fk_user_notification_settings_user");

  private static final Set<String> EXPECTED_CHECK_CONSTRAINTS =
      Set.of(
          "chk_messages_type",
          "chk_messages_type_content",
          "chk_outbox_events_attempt_count",
          "chk_refresh_tokens_expiration",
          "chk_notification_outbox_status",
          "chk_notification_outbox_attempts",
          "chk_notification_outbox_channel");

  @Container
  private static final PostgreSQLContainer<?> POSTGRES =
      new PostgreSQLContainer<>("postgres:16-alpine")
          .withDatabaseName("messenger_flyway_it")
          .withUsername("test")
          .withPassword("test");

  private static Flyway flyway;
  private static JdbcTemplate jdbcTemplate;

  @BeforeAll
  static void setUp() {
    DriverManagerDataSource dataSource = new DriverManagerDataSource();
    dataSource.setDriverClassName("org.postgresql.Driver");
    dataSource.setUrl(POSTGRES.getJdbcUrl());
    dataSource.setUsername(POSTGRES.getUsername());
    dataSource.setPassword(POSTGRES.getPassword());

    jdbcTemplate = new JdbcTemplate(dataSource);

    flyway =
        Flyway.configure()
            .dataSource(dataSource)
            .locations(MIGRATION_LOCATION)
            .cleanDisabled(false)
            .load();
  }

  @Test
  @Order(1)
  void shouldApplyAllMigrationsToCleanDatabase() {
    flyway.clean();

    MigrateResult result = flyway.migrate();

    assertThat(result.migrationsExecuted).isEqualTo(1);
    assertThat(flyway.info().applied()).hasSize(1);

    Integer successfulMigrations =
        jdbcTemplate.queryForObject(
            """
            SELECT COUNT(*)
            FROM flyway_schema_history
            WHERE success = TRUE
            """,
            Integer.class);

    assertThat(successfulMigrations).isEqualTo(1);
  }

  @Test
  @Order(2)
  void shouldCreateAllExpectedTables() {
    flyway.migrate();

    Set<String> actualTables =
        Set.copyOf(
            jdbcTemplate.queryForList(
                """
                SELECT table_name
                FROM information_schema.tables
                WHERE table_schema = 'public'
                  AND table_type = 'BASE TABLE'
                  AND table_name <> 'flyway_schema_history'
                """,
                String.class));

    assertThat(actualTables).containsExactlyInAnyOrderElementsOf(EXPECTED_TABLES);
  }

  @Test
  @Order(3)
  void shouldCreateExpectedForeignKeys() {
    flyway.migrate();

    Set<String> actualForeignKeys =
        Set.copyOf(
            jdbcTemplate.queryForList(
                """
                SELECT conname
                FROM pg_constraint
                WHERE connamespace = 'public'::regnamespace
                  AND contype = 'f'
                """,
                String.class));

    assertThat(actualForeignKeys).containsExactlyInAnyOrderElementsOf(EXPECTED_FOREIGN_KEYS);
  }

  @Test
  @Order(4)
  void shouldCreateExpectedIndexesAndUniqueConstraints() {
    flyway.migrate();

    Set<String> indexNames =
        Set.copyOf(
            jdbcTemplate.queryForList(
                """
                SELECT indexname
                FROM pg_indexes
                WHERE schemaname = 'public'
                """,
                String.class));

    assertThat(indexNames)
        .contains(
            "idx_users_username",
            "idx_chat_members_chat_id",
            "idx_chat_members_user_id",
            "idx_messages_chat_created_id",
            "idx_messages_file_attachment_id",
            "idx_outbox_status_id",
            "idx_outbox_created_at",
            "idx_outbox_topic",
            "idx_outbox_events_status_next_attempt",
            "idx_refresh_tokens_user_id",
            "idx_refresh_tokens_session_id",
            "idx_refresh_tokens_expires_at",
            "idx_web_push_subscriptions_user_id",
            "idx_notification_outbox_pending",
            "idx_notification_outbox_expired_lock");

    // Explicit unique indexes.
    assertThat(indexNames).contains("uk_users_email_lower", "uk_messages_file_attachment");

    // Verify that the email index is unique and uses LOWER(email).
    String emailIndexDefinition =
        jdbcTemplate.queryForObject(
            """
            SELECT indexdef
            FROM pg_indexes
            WHERE schemaname = 'public'
              AND indexname = 'uk_users_email_lower'
            """,
            String.class);

    assertThat(emailIndexDefinition).containsIgnoringCase("CREATE UNIQUE INDEX");
    assertThat(emailIndexDefinition).containsIgnoringCase("lower(");

    // Verify unique constraints.
    Set<String> uniqueConstraints =
        Set.copyOf(
            jdbcTemplate.queryForList(
                """
                SELECT conname
                FROM pg_constraint
                WHERE connamespace = 'public'::regnamespace
                  AND contype = 'u'
                """,
                String.class));

    assertThat(uniqueConstraints)
        .contains(
            "uk_users_handle",
            "uk_chat_members_chat_user",
            "uq_notification_outbox_event_recipient_channel");
  }

  @Test
  @Order(5)
  void shouldCreateExpectedCheckConstraints() {
    flyway.migrate();

    Set<String> actualCheckConstraints =
        Set.copyOf(
            jdbcTemplate.queryForList(
                """
                SELECT conname
                FROM pg_constraint
                WHERE connamespace = 'public'::regnamespace
                  AND contype = 'c'
                """,
                String.class));

    assertThat(actualCheckConstraints)
        .containsExactlyInAnyOrderElementsOf(EXPECTED_CHECK_CONSTRAINTS);
  }

  @Test
  @Order(6)
  void shouldNotReapplyMigrationsOnSubsequentStartup() {
    flyway.migrate();

    Integer historyCountBefore =
        jdbcTemplate.queryForObject(
            """
            SELECT COUNT(*)
            FROM flyway_schema_history
            WHERE success = TRUE
            """,
            Integer.class);

    MigrateResult result = flyway.migrate();

    Integer historyCountAfter =
        jdbcTemplate.queryForObject(
            """
            SELECT COUNT(*)
            FROM flyway_schema_history
            WHERE success = TRUE
            """,
            Integer.class);

    assertThat(result.migrationsExecuted).isZero();
    assertThat(historyCountAfter).isEqualTo(historyCountBefore);
    assertThat(flyway.info().applied()).hasSize(1);
  }
}
