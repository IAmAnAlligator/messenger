package com.jeannimi.messenger.adapter.out.persistence.mapper;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

import com.jeannimi.messenger.adapter.out.persistence.entity.NotificationEventJpaEntity;
import com.jeannimi.messenger.domain.common.EventId;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class NotificationEventPersistenceMapperTest {

  private static final UUID EVENT_UUID = UUID.fromString("60000000-0000-0000-0000-000000000001");

  private final NotificationEventPersistenceMapper mapper =
      new NotificationEventPersistenceMapper();

  @Test
  void toDomainShouldReturnNullWhenEntityIsNull() {
    assertNull(mapper.toDomain(null));
  }

  @Test
  void toDomainShouldMapEventId() {
    NotificationEventJpaEntity entity = new NotificationEventJpaEntity(EVENT_UUID, null);

    EventId result = mapper.toDomain(entity);

    assertEquals(new EventId(EVENT_UUID), result);
  }

  @Test
  void toEntityShouldMapEventIdAndSetCreatedAt() {
    EventId eventId = new EventId(EVENT_UUID);

    NotificationEventJpaEntity result = mapper.toEntity(eventId);

    assertEquals(EVENT_UUID, result.getEventId());
    assertNotNull(result.getProcessedAt());
  }

  @Test
  void toEntityShouldThrowWhenEventIdIsNull() {
    NullPointerException exception =
        assertThrows(NullPointerException.class, () -> mapper.toEntity(null));

    assertEquals("eventId", exception.getMessage());
  }
}
