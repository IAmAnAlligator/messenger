package com.jeannimi.messenger.adapter.out.persistence.mapper;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import com.jeannimi.messenger.adapter.out.persistence.entity.UserNotificationSettingsJpaEntity;
import com.jeannimi.messenger.domain.notification.UserNotificationSettings;
import com.jeannimi.messenger.domain.user.UserId;
import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class UserNotificationSettingsPersistenceMapperTest {

  private static final UUID USER_UUID = UUID.fromString("10000000-0000-0000-0000-000000000001");

  private static final Instant CREATED_AT = Instant.parse("2026-12-03T10:00:00Z");

  private static final Instant UPDATED_AT = Instant.parse("2026-12-03T11:00:00Z");

  private UserNotificationSettingsPersistenceMapper mapper;

  @BeforeEach
  void setUp() {
    mapper = new UserNotificationSettingsPersistenceMapper();
  }

  @Test
  void toDomainShouldReturnNullWhenEntityIsNull() {
    assertNull(mapper.toDomain(null));
  }

  @Test
  void toDomainShouldMapAllFields() {
    UserNotificationSettingsJpaEntity entity =
        new UserNotificationSettingsJpaEntity(
            USER_UUID, true, false, true, false, CREATED_AT, UPDATED_AT);

    UserNotificationSettings settings = mapper.toDomain(entity);

    assertEquals(USER_UUID, settings.getUserId().value());
    assertEquals(true, settings.isWebPushPrivateChatsEnabled());
    assertEquals(false, settings.isWebPushGroupChatsEnabled());
    assertEquals(true, settings.isEmailPrivateChatsEnabled());
    assertEquals(false, settings.isEmailGroupChatsEnabled());
    assertEquals(CREATED_AT, settings.getCreatedAt());
    assertEquals(UPDATED_AT, settings.getUpdatedAt());
  }

  @Test
  void toEntityShouldReturnNullWhenSettingsIsNull() {
    assertNull(mapper.toEntity(null));
  }

  @Test
  void toEntityShouldMapAllFields() {
    UserNotificationSettings settings =
        UserNotificationSettings.reconstitute(
            new UserId(USER_UUID), true, false, true, false, CREATED_AT, UPDATED_AT);

    UserNotificationSettingsJpaEntity entity = mapper.toEntity(settings);

    assertEquals(USER_UUID, entity.getUserId());
    assertEquals(true, entity.isWebPushPrivateChatsEnabled());
    assertEquals(false, entity.isWebPushGroupChatsEnabled());
    assertEquals(true, entity.isEmailPrivateChatsEnabled());
    assertEquals(false, entity.isEmailGroupChatsEnabled());
    assertEquals(CREATED_AT, entity.getCreatedAt());
    assertEquals(UPDATED_AT, entity.getUpdatedAt());
  }
}
