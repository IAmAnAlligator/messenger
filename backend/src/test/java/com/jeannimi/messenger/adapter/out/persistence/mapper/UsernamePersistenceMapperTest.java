package com.jeannimi.messenger.adapter.out.persistence.mapper;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import com.jeannimi.messenger.adapter.out.persistence.entity.UsernameJpaEntity;
import com.jeannimi.messenger.domain.user.Username;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class UsernamePersistenceMapperTest {

  private static final String USERNAME_VALUE = "Alex";

  private UsernamePersistenceMapper mapper;

  @BeforeEach
  void setUp() {
    mapper = new UsernamePersistenceMapper();
  }

  @Test
  void toDomainShouldReturnNullWhenEntityIsNull() {
    assertNull(mapper.toDomain(null));
  }

  @Test
  void toDomainShouldMapValue() {
    UsernameJpaEntity entity = new UsernameJpaEntity(USERNAME_VALUE);

    Username username = mapper.toDomain(entity);

    assertEquals(USERNAME_VALUE, username.getValue());
  }

  @Test
  void toEntityShouldReturnNullWhenUsernameIsNull() {
    assertNull(mapper.toEntity(null));
  }

  @Test
  void toEntityShouldMapValue() {
    Username username = new Username(USERNAME_VALUE);

    UsernameJpaEntity entity = mapper.toEntity(username);

    assertEquals(USERNAME_VALUE, entity.getValue());
  }
}
