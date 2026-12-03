package com.jeannimi.messenger.adapter.out.persistence.mapper;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import com.jeannimi.messenger.adapter.out.persistence.entity.HandleJpaEntity;
import com.jeannimi.messenger.domain.user.Handle;
import org.junit.jupiter.api.Test;

class HandlePersistenceMapperTest {

  private static final String HANDLE_VALUE = "abc1234";

  private final HandlePersistenceMapper mapper = new HandlePersistenceMapper();

  @Test
  void toDomainShouldReturnNullWhenEntityIsNull() {
    assertNull(mapper.toDomain(null));
  }

  @Test
  void toDomainShouldMapHandle() {
    HandleJpaEntity entity = new HandleJpaEntity(HANDLE_VALUE);

    Handle result = mapper.toDomain(entity);

    assertEquals(HANDLE_VALUE, result.getValue());
  }

  @Test
  void toEntityShouldReturnNullWhenHandleIsNull() {
    assertNull(mapper.toEntity(null));
  }

  @Test
  void toEntityShouldMapHandle() {
    Handle handle = new Handle(HANDLE_VALUE);

    HandleJpaEntity result = mapper.toEntity(handle);

    assertEquals(HANDLE_VALUE, result.getValue());
  }
}
