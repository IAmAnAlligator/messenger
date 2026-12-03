package com.jeannimi.messenger.adapter.out.persistence.adapter;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.jeannimi.messenger.adapter.out.persistence.entity.ProcessedEventJpaEntity;
import com.jeannimi.messenger.adapter.out.persistence.mapper.ProcessedEventPersistenceMapper;
import com.jeannimi.messenger.adapter.out.persistence.repository.ProcessedEventJpaRepository;
import com.jeannimi.messenger.domain.common.EventId;
import com.jeannimi.messenger.domain.event.ProcessedEvent;
import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class ProcessedEventPersistenceAdapterTest {

  private static final UUID EVENT_ID_VALUE =
      UUID.fromString("019a0000-0000-7000-8000-000000000001");

  private static final Instant PROCESSED_AT = Instant.parse("2026-12-03T10:00:00Z");

  @Mock private ProcessedEventJpaRepository processedEventJpaRepository;

  private ProcessedEventPersistenceAdapter adapter;

  @BeforeEach
  void setUp() {
    ProcessedEventPersistenceMapper mapper = new ProcessedEventPersistenceMapper();

    adapter = new ProcessedEventPersistenceAdapter(processedEventJpaRepository, mapper);
  }

  @Test
  void shouldReturnTrueWhenEventExists() {
    EventId eventId = new EventId(EVENT_ID_VALUE);

    when(processedEventJpaRepository.existsByEventId(EVENT_ID_VALUE)).thenReturn(true);

    boolean result = adapter.existsByEventId(eventId);

    assertEquals(true, result);

    verify(processedEventJpaRepository).existsByEventId(EVENT_ID_VALUE);
  }

  @Test
  void shouldReturnFalseWhenEventDoesNotExist() {
    EventId eventId = new EventId(EVENT_ID_VALUE);

    when(processedEventJpaRepository.existsByEventId(EVENT_ID_VALUE)).thenReturn(false);

    boolean result = adapter.existsByEventId(eventId);

    assertEquals(false, result);

    verify(processedEventJpaRepository).existsByEventId(EVENT_ID_VALUE);
  }

  @Test
  void shouldThrowExceptionWhenEventIdIsNull() {
    assertThrows(NullPointerException.class, () -> adapter.existsByEventId(null));

    verifyNoInteractions(processedEventJpaRepository);
  }

  @Test
  void shouldSaveProcessedEvent() {
    ProcessedEvent processedEvent =
        ProcessedEvent.reconstitute(new EventId(EVENT_ID_VALUE), PROCESSED_AT);

    when(processedEventJpaRepository.save(any(ProcessedEventJpaEntity.class)))
        .thenAnswer(invocation -> invocation.getArgument(0));

    ProcessedEvent result = adapter.save(processedEvent);

    assertNotNull(result);
    assertEquals(processedEvent.getId(), result.getId());
    assertEquals(processedEvent.getProcessedAt(), result.getProcessedAt());

    verify(processedEventJpaRepository).save(any(ProcessedEventJpaEntity.class));
  }

  @Test
  void shouldThrowExceptionWhenProcessedEventIsNull() {
    assertThrows(NullPointerException.class, () -> adapter.save(null));

    verify(processedEventJpaRepository, never()).save(any(ProcessedEventJpaEntity.class));
  }
}
