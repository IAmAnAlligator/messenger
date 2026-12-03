package com.jeannimi.messenger.adapter.out.persistence.mapper;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import com.jeannimi.messenger.adapter.out.persistence.entity.EmailJpaEntity;
import com.jeannimi.messenger.domain.user.Email;
import org.junit.jupiter.api.Test;

class EmailPersistenceMapperTest {

  private final EmailPersistenceMapper mapper = new EmailPersistenceMapper();

  @Test
  void toDomainShouldReturnNullWhenEntityIsNull() {
    assertNull(mapper.toDomain(null));
  }

  @Test
  void toDomainShouldMapEmail() {
    EmailJpaEntity entity = new EmailJpaEntity("alex@example.com");

    Email result = mapper.toDomain(entity);

    assertEquals("alex@example.com", result.getValue());
  }

  @Test
  void toEntityShouldReturnNullWhenEmailIsNull() {
    assertNull(mapper.toEntity(null));
  }

  @Test
  void toEntityShouldMapEmail() {
    Email email = new Email("alex@example.com");

    EmailJpaEntity result = mapper.toEntity(email);

    assertEquals("alex@example.com", result.getValue());
  }
}
