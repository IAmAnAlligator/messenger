package com.jeannimi.messenger.adapter.out.persistence.adapter;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.when;

import com.jeannimi.messenger.adapter.out.persistence.repository.NotificationEventJpaRepository;
import com.jeannimi.messenger.domain.common.EventId;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class NotificationEventPersistenceAdapterTest {

  private static final UUID EVENT_UUID = UUID.fromString("00000000-0000-0000-0000-000000000001");

  @Mock private NotificationEventJpaRepository repository;

  private NotificationEventPersistenceAdapter adapter;

  private EventId eventId;

  @BeforeEach
  void setUp() {
    adapter = new NotificationEventPersistenceAdapter(repository);
    eventId = new EventId(EVENT_UUID);
  }

  @Test
  void shouldRegisterEventWhenItDoesNotExist() {
    when(repository.insertIfAbsent(EVENT_UUID)).thenReturn(1);

    boolean result = adapter.tryRegister(eventId);

    assertThat(result).isTrue();

    verify(repository).insertIfAbsent(EVENT_UUID);
    verifyNoMoreInteractions(repository);
  }

  @Test
  void shouldNotRegisterEventWhenItAlreadyExists() {
    when(repository.insertIfAbsent(EVENT_UUID)).thenReturn(0);

    boolean result = adapter.tryRegister(eventId);

    assertThat(result).isFalse();

    verify(repository).insertIfAbsent(EVENT_UUID);
    verifyNoMoreInteractions(repository);
  }

  @Test
  void shouldThrowExceptionWhenEventIdIsNull() {
    assertThatThrownBy(() -> adapter.tryRegister(null))
        .isInstanceOf(NullPointerException.class)
        .hasMessage("eventId");

    verifyNoInteractions(repository);
  }
}
