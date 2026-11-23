package com.jeannimi.messenger.application.outbox.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.AssertionsForClassTypes.assertThatThrownBy;
import static org.mockito.Mockito.*;

import com.jeannimi.messenger.application.port.out.repository.OutboxRepositoryPort;
import com.jeannimi.messenger.domain.outbox.OutboxEventId;
import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class OutboxStatusServiceTest {

  @Mock private OutboxRepositoryPort outboxRepository;

  @InjectMocks private OutboxStatusService outboxStatusService;

  private static final OutboxEventId EVENT_ID =
      new OutboxEventId(UUID.fromString("00000000-0000-0000-0000-000000000001"));

  @Test
  void markSent_shouldMarkEventAsSent() {

    // Act
    outboxStatusService.markSent(EVENT_ID);

    // Assert
    verify(outboxRepository).markSent(EVENT_ID);
    verifyNoMoreInteractions(outboxRepository);
  }

  @ParameterizedTest
  @CsvSource({"0, 5", "1, 10", "2, 20", "3, 40", "4, 60", "5, 60", "6, 60", "7, 60", "8, 60"})
  void handleFailure_shouldScheduleRetryWithCorrectDelay(
      int currentAttemptCount, int expectedDelaySeconds) {

    // Arrange
    Instant before = Instant.now();

    // Act
    outboxStatusService.handleFailure(EVENT_ID, currentAttemptCount);

    Instant after = Instant.now();

    // Assert
    ArgumentCaptor<Instant> captor = ArgumentCaptor.forClass(Instant.class);

    verify(outboxRepository).scheduleRetry(eq(EVENT_ID), captor.capture());

    Instant actualNextAttemptAt = captor.getValue();

    Instant earliestExpected = before.plusSeconds(expectedDelaySeconds);

    Instant latestExpected = after.plusSeconds(expectedDelaySeconds);

    assertThat(actualNextAttemptAt).isBetween(earliestExpected, latestExpected);

    verify(outboxRepository, never()).registerFinalFailure(any());
  }

  @Test
  void handleFailure_shouldRegisterFinalFailure_whenMaxAttemptsReached() {

    // Arrange
    int currentAttemptCount = 9;

    // Act
    outboxStatusService.handleFailure(EVENT_ID, currentAttemptCount);

    // Assert
    verify(outboxRepository).registerFinalFailure(EVENT_ID);

    verify(outboxRepository, never()).scheduleRetry(any(), any());
  }

  @Test
  void handleFailure_shouldRegisterFinalFailure_whenAttemptsExceeded() {

    // Arrange
    int currentAttemptCount = 10;

    // Act
    outboxStatusService.handleFailure(EVENT_ID, currentAttemptCount);

    // Assert
    verify(outboxRepository).registerFinalFailure(EVENT_ID);

    verify(outboxRepository, never()).scheduleRetry(any(), any());
  }

  @Test
  void handleFailure_shouldThrowException_whenAttemptCountIsNegative() {

    // Act & Assert
    assertThatThrownBy(() -> outboxStatusService.handleFailure(EVENT_ID, -1))
        .isInstanceOf(IllegalArgumentException.class)
        .hasMessage("Attempt count cannot be negative");

    verifyNoInteractions(outboxRepository);
  }
}
