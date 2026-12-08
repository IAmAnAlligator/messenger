package com.jeannimi.messenger.integration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.timeout;
import static org.mockito.Mockito.verify;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.jeannimi.messenger.AbstractPostgresIntegrationTest;
import com.jeannimi.messenger.adapter.kafka.envelope.KafkaEventEnvelope;
import com.jeannimi.messenger.adapter.out.kafka.KafkaTopics;
import com.jeannimi.messenger.application.event.EventType;
import com.jeannimi.messenger.application.event.MessageReadEvent;
import com.jeannimi.messenger.application.port.out.messaging.RealtimeEventPublisherPort;
import com.jeannimi.messenger.support.TestStorage;
import java.io.IOException;
import java.nio.file.Path;
import java.time.Duration;
import java.time.Instant;
import java.util.Properties;
import java.util.UUID;
import java.util.concurrent.TimeUnit;
import org.apache.kafka.clients.consumer.Consumer;
import org.apache.kafka.clients.consumer.ConsumerConfig;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.apache.kafka.clients.consumer.KafkaConsumer;
import org.apache.kafka.common.serialization.StringDeserializer;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.kafka.KafkaContainer;
import org.testcontainers.utility.DockerImageName;

@SpringBootTest(
    properties = {
      "app.kafka.enabled=true",
      "app.outbox.publisher.enabled=false",
      "file-storage.cleanup.enabled=false",
      "spring.kafka.listener.auto-startup=true",
      "spring.datasource.hikari.maximum-pool-size=2",
      "spring.datasource.hikari.minimum-idle=0"
    })
@Testcontainers
class KafkaConsumerErrorHandlingIT extends AbstractPostgresIntegrationTest {

  private static final Path STORAGE_DIRECTORY =
      TestStorage.createFor(KafkaConsumerErrorHandlingIT.class);

  private static final String CHAT_READ_DLT = KafkaTopics.CHAT_READ + "-dlt";

  private static final UUID EVENT_ID = UUID.fromString("10000000-0000-0000-0000-000000000001");

  private static final UUID CHAT_ID = UUID.fromString("20000000-0000-0000-0000-000000000001");

  private static final UUID MESSAGE_ID = UUID.fromString("30000000-0000-0000-0000-000000000001");

  private static final UUID READER_ID = UUID.fromString("40000000-0000-0000-0000-000000000001");

  private static final UUID SENDER_ID = UUID.fromString("50000000-0000-0000-0000-000000000001");

  private static final int EXPECTED_ATTEMPTS = 6;

  @Container
  private static final KafkaContainer KAFKA =
      new KafkaContainer(DockerImageName.parse("apache/kafka-native:3.8.0"));

  @Autowired private KafkaTemplate<String, String> kafkaTemplate;

  @Autowired private ObjectMapper objectMapper;

  @MockitoBean private RealtimeEventPublisherPort realtimeEventPublisher;

  @DynamicPropertySource
  static void configureProperties(DynamicPropertyRegistry registry) {
    registerDatabase(registry, "messenger_consumer_error_handling_it");
    registry.add("file.storage.location", () -> STORAGE_DIRECTORY.toString());
    registry.add("spring.kafka.bootstrap-servers", KAFKA::getBootstrapServers);
  }

  @BeforeEach
  void setUp() {
    cleanDatabase();
  }

  @AfterAll
  static void cleanUpStorage() throws IOException {
    TestStorage.deleteFor(MessageOutboxIntegrationIT.class);
  }

  @Test
  void shouldSendInvalidMessageToDltWithoutRetrying() throws Exception {
    String invalidMessage = "{invalid-json";

    sendMessage(KafkaTopics.CHAT_READ, invalidMessage);

    ConsumerRecord<String, String> dltRecord = consumeDltRecord(CHAT_READ_DLT, invalidMessage);

    assertThat(dltRecord.value()).isEqualTo(invalidMessage);

    verify(realtimeEventPublisher, never())
        .publish(eq(EventType.MESSAGE_READ), any(MessageReadEvent.class));
  }

  @Test
  void shouldRetryMessageAndSendItToDltAfterMaxAttempts() throws Exception {
    doThrow(new IllegalStateException("Temporary processing failure"))
        .when(realtimeEventPublisher)
        .publish(eq(EventType.MESSAGE_READ), any(MessageReadEvent.class));

    String message = createMessageReadEnvelope();

    sendMessage(KafkaTopics.CHAT_READ, message);

    verify(realtimeEventPublisher, timeout(20_000).times(EXPECTED_ATTEMPTS))
        .publish(eq(EventType.MESSAGE_READ), any(MessageReadEvent.class));

    ConsumerRecord<String, String> dltRecord = consumeDltRecord(CHAT_READ_DLT, message);

    assertThat(dltRecord.value()).isEqualTo(message);
  }

  private String createMessageReadEnvelope() throws Exception {
    MessageReadEvent event =
        new MessageReadEvent(
            new com.jeannimi.messenger.domain.message.MessageId(MESSAGE_ID),
            new com.jeannimi.messenger.domain.chat.ChatId(CHAT_ID),
            new com.jeannimi.messenger.domain.user.UserId(READER_ID),
            new com.jeannimi.messenger.domain.user.UserId(SENDER_ID),
            Instant.parse("2026-01-01T10:00:00Z"),
            new com.jeannimi.messenger.domain.message.MessageId(MESSAGE_ID));

    KafkaEventEnvelope envelope =
        new KafkaEventEnvelope(
            EVENT_ID, EventType.MESSAGE_READ.name(), CHAT_ID, objectMapper.valueToTree(event));

    return objectMapper.writeValueAsString(envelope);
  }

  private void sendMessage(String topic, String message) throws Exception {
    kafkaTemplate.send(topic, CHAT_ID.toString(), message).get(10, TimeUnit.SECONDS);
  }

  private ConsumerRecord<String, String> consumeDltRecord(String topic, String expectedValue) {

    Properties properties = new Properties();
    properties.put(ConsumerConfig.BOOTSTRAP_SERVERS_CONFIG, KAFKA.getBootstrapServers());
    properties.put(ConsumerConfig.GROUP_ID_CONFIG, "error-handling-test-" + UUID.randomUUID());
    properties.put(ConsumerConfig.AUTO_OFFSET_RESET_CONFIG, "earliest");
    properties.put(ConsumerConfig.ENABLE_AUTO_COMMIT_CONFIG, false);
    properties.put(
        ConsumerConfig.KEY_DESERIALIZER_CLASS_CONFIG, StringDeserializer.class.getName());
    properties.put(
        ConsumerConfig.VALUE_DESERIALIZER_CLASS_CONFIG, StringDeserializer.class.getName());

    try (Consumer<String, String> consumer = new KafkaConsumer<>(properties)) {
      consumer.subscribe(java.util.List.of(topic));

      long deadline = System.nanoTime() + Duration.ofSeconds(30).toNanos();

      while (System.nanoTime() < deadline) {
        var records = consumer.poll(Duration.ofMillis(500));

        for (ConsumerRecord<String, String> record : records) {
          if (expectedValue.equals(record.value())) {
            return record;
          }
        }
      }
    }

    throw new AssertionError("Expected message was not found in DLT topic: " + topic);
  }
}
