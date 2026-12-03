package com.jeannimi.messenger.adapter.out.persistence.mapper;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import com.jeannimi.messenger.adapter.out.persistence.entity.EmailJpaEntity;
import com.jeannimi.messenger.adapter.out.persistence.entity.HandleJpaEntity;
import com.jeannimi.messenger.adapter.out.persistence.entity.PasswordJpaEntity;
import com.jeannimi.messenger.adapter.out.persistence.entity.UserJpaEntity;
import com.jeannimi.messenger.adapter.out.persistence.entity.UsernameJpaEntity;
import com.jeannimi.messenger.domain.user.Email;
import com.jeannimi.messenger.domain.user.Handle;
import com.jeannimi.messenger.domain.user.PasswordHash;
import com.jeannimi.messenger.domain.user.Role;
import com.jeannimi.messenger.domain.user.User;
import com.jeannimi.messenger.domain.user.UserId;
import com.jeannimi.messenger.domain.user.Username;
import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class UserPersistenceMapperTest {

  private static final UUID USER_UUID = UUID.fromString("10000000-0000-0000-0000-000000000001");

  private static final String HANDLE = "abc1234";
  private static final String USERNAME = "Alex";
  private static final String EMAIL = "alex@example.com";
  private static final String PASSWORD_HASH = "encoded-password-hash";

  private static final Instant CREATED_AT = Instant.parse("2026-12-03T10:00:00Z");

  private UserPersistenceMapper mapper;

  @BeforeEach
  void setUp() {
    mapper =
        new UserPersistenceMapper(
            new HandlePersistenceMapper(),
            new UsernamePersistenceMapper(),
            new EmailPersistenceMapper());
  }

  @Test
  void toDomainShouldReturnNullWhenEntityIsNull() {
    assertNull(mapper.toDomain(null));
  }

  @Test
  void toDomainShouldMapAllFields() {
    UserJpaEntity entity =
        new UserJpaEntity(
            USER_UUID,
            new HandleJpaEntity(HANDLE),
            new UsernameJpaEntity(USERNAME),
            new EmailJpaEntity(EMAIL),
            new PasswordJpaEntity(PASSWORD_HASH),
            Role.USER,
            CREATED_AT);

    User user = mapper.toDomain(entity);

    assertEquals(USER_UUID, user.getId().value());
    assertEquals(HANDLE, user.getHandle().getValue());
    assertEquals(USERNAME, user.getUsername().getValue());
    assertEquals(EMAIL, user.getEmail().getValue());
    assertEquals(PASSWORD_HASH, user.getPasswordHash().getValue());
    assertEquals(Role.USER, user.getRole());
    assertEquals(CREATED_AT, user.getCreatedAt());
  }

  @Test
  void toEntityShouldReturnNullWhenUserIsNull() {
    assertNull(mapper.toEntity(null));
  }

  @Test
  void toEntityShouldMapAllFields() {
    User user =
        User.reconstitute(
            new UserId(USER_UUID),
            new Handle(HANDLE),
            new Username(USERNAME),
            new Email(EMAIL),
            new PasswordHash(PASSWORD_HASH),
            Role.USER,
            CREATED_AT);

    UserJpaEntity entity = mapper.toEntity(user);

    assertEquals(USER_UUID, entity.getId());
    assertEquals(HANDLE, entity.getHandle().getValue());
    assertEquals(USERNAME, entity.getUsername().getValue());
    assertEquals(EMAIL, entity.getEmail().getValue());
    assertEquals(PASSWORD_HASH, entity.getPassword().getValue());
    assertEquals(Role.USER, entity.getRole());
    assertEquals(CREATED_AT, entity.getCreatedAt());
  }
}
