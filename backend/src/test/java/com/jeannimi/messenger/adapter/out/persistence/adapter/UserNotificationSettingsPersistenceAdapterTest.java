package com.jeannimi.messenger.adapter.out.persistence.adapter;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.jeannimi.messenger.adapter.out.persistence.entity.UserNotificationSettingsJpaEntity;
import com.jeannimi.messenger.adapter.out.persistence.mapper.UserNotificationSettingsPersistenceMapper;
import com.jeannimi.messenger.adapter.out.persistence.repository.UserNotificationSettingsJpaRepository;
import com.jeannimi.messenger.domain.notification.UserNotificationSettings;
import com.jeannimi.messenger.domain.user.UserId;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class UserNotificationSettingsPersistenceAdapterTest {

  private static final UUID USER_ID = UUID.fromString("019a0000-0000-7000-8000-000000000001");

  private static final UUID SECOND_USER_ID =
      UUID.fromString("019a0000-0000-7000-8000-000000000002");

  private static final UUID THIRD_USER_ID = UUID.fromString("019a0000-0000-7000-8000-000000000003");

  private static final Instant CREATED_AT = Instant.parse("2026-12-01T10:00:00Z");

  private static final Instant UPDATED_AT = Instant.parse("2026-12-02T10:00:00Z");

  @Mock private UserNotificationSettingsJpaRepository repository;

  private UserNotificationSettingsPersistenceAdapter adapter;

  @BeforeEach
  void setUp() {
    UserNotificationSettingsPersistenceMapper mapper =
        new UserNotificationSettingsPersistenceMapper();

    adapter = new UserNotificationSettingsPersistenceAdapter(repository, mapper);
  }

  @Test
  void shouldFindSettingsByUserId() {
    UserNotificationSettingsJpaEntity entity = createEntity(USER_ID, true, false, true, false);

    when(repository.findByUserId(USER_ID)).thenReturn(Optional.of(entity));

    Optional<UserNotificationSettings> result = adapter.findByUserId(new UserId(USER_ID));

    assertTrue(result.isPresent());

    UserNotificationSettings settings = result.orElseThrow();

    assertEquals(new UserId(USER_ID), settings.getUserId());
    assertTrue(settings.isWebPushPrivateChatsEnabled());
    assertFalse(settings.isWebPushGroupChatsEnabled());
    assertTrue(settings.isEmailPrivateChatsEnabled());
    assertFalse(settings.isEmailGroupChatsEnabled());
    assertEquals(CREATED_AT, settings.getCreatedAt());
    assertEquals(UPDATED_AT, settings.getUpdatedAt());

    verify(repository).findByUserId(USER_ID);
  }

  @Test
  void shouldReturnEmptyWhenSettingsDoNotExist() {
    when(repository.findByUserId(USER_ID)).thenReturn(Optional.empty());

    Optional<UserNotificationSettings> result = adapter.findByUserId(new UserId(USER_ID));

    assertTrue(result.isEmpty());

    verify(repository).findByUserId(USER_ID);
  }

  @Test
  void shouldThrowExceptionWhenUserIdIsNull() {
    assertThrows(NullPointerException.class, () -> adapter.findByUserId(null));

    verifyNoInteractions(repository);
  }

  @Test
  void shouldSaveSettings() {
    UserNotificationSettings settings = createSettings(USER_ID, true, false, true, false);

    when(repository.save(org.mockito.ArgumentMatchers.any(UserNotificationSettingsJpaEntity.class)))
        .thenAnswer(invocation -> invocation.getArgument(0));

    UserNotificationSettings result = adapter.save(settings);

    assertEquals(settings.getUserId(), result.getUserId());
    assertEquals(settings.isWebPushPrivateChatsEnabled(), result.isWebPushPrivateChatsEnabled());
    assertEquals(settings.isWebPushGroupChatsEnabled(), result.isWebPushGroupChatsEnabled());
    assertEquals(settings.isEmailPrivateChatsEnabled(), result.isEmailPrivateChatsEnabled());
    assertEquals(settings.isEmailGroupChatsEnabled(), result.isEmailGroupChatsEnabled());
    assertEquals(settings.getCreatedAt(), result.getCreatedAt());
    assertEquals(settings.getUpdatedAt(), result.getUpdatedAt());

    ArgumentCaptor<UserNotificationSettingsJpaEntity> captor =
        ArgumentCaptor.forClass(UserNotificationSettingsJpaEntity.class);

    verify(repository).save(captor.capture());

    UserNotificationSettingsJpaEntity entity = captor.getValue();

    assertEquals(USER_ID, entity.getUserId());
    assertTrue(entity.isWebPushPrivateChatsEnabled());
    assertFalse(entity.isWebPushGroupChatsEnabled());
    assertTrue(entity.isEmailPrivateChatsEnabled());
    assertFalse(entity.isEmailGroupChatsEnabled());
    assertEquals(CREATED_AT, entity.getCreatedAt());
    assertEquals(UPDATED_AT, entity.getUpdatedAt());
  }

  @Test
  void shouldThrowExceptionWhenSettingsAreNull() {
    assertThrows(NullPointerException.class, () -> adapter.save(null));

    verifyNoInteractions(repository);
  }

  @Test
  void shouldFindAllSettingsByUserIds() {
    List<UserId> userIds = List.of(new UserId(USER_ID), new UserId(SECOND_USER_ID));

    UserNotificationSettingsJpaEntity firstEntity = createEntity(USER_ID, true, false, true, false);

    UserNotificationSettingsJpaEntity secondEntity =
        createEntity(SECOND_USER_ID, false, true, false, true);

    when(repository.findAllByUserIdIn(List.of(USER_ID, SECOND_USER_ID)))
        .thenReturn(List.of(firstEntity, secondEntity));

    List<UserNotificationSettings> result = adapter.findAllByUserIds(userIds);

    assertEquals(2, result.size());

    UserNotificationSettings first = result.get(0);

    assertEquals(new UserId(USER_ID), first.getUserId());
    assertTrue(first.isWebPushPrivateChatsEnabled());
    assertFalse(first.isWebPushGroupChatsEnabled());
    assertTrue(first.isEmailPrivateChatsEnabled());
    assertFalse(first.isEmailGroupChatsEnabled());

    UserNotificationSettings second = result.get(1);

    assertEquals(new UserId(SECOND_USER_ID), second.getUserId());
    assertFalse(second.isWebPushPrivateChatsEnabled());
    assertTrue(second.isWebPushGroupChatsEnabled());
    assertFalse(second.isEmailPrivateChatsEnabled());
    assertTrue(second.isEmailGroupChatsEnabled());

    verify(repository).findAllByUserIdIn(List.of(USER_ID, SECOND_USER_ID));
  }

  @Test
  void shouldReturnEmptyListWhenUserIdsAreEmpty() {
    List<UserNotificationSettings> result = adapter.findAllByUserIds(List.of());

    assertTrue(result.isEmpty());

    verifyNoInteractions(repository);
  }

  @Test
  void shouldThrowExceptionWhenUserIdsAreNull() {
    assertThrows(NullPointerException.class, () -> adapter.findAllByUserIds(null));

    verifyNoInteractions(repository);
  }

  @Test
  void shouldThrowExceptionWhenUserIdInListIsNull() {
    List<UserId> userIds =
        java.util.Arrays.asList(new UserId(USER_ID), null, new UserId(SECOND_USER_ID));

    assertThrows(NullPointerException.class, () -> adapter.findAllByUserIds(userIds));

    verify(repository, never()).findAllByUserIdIn(anyList());
  }

  @Test
  void shouldRemoveDuplicateUserIdsBeforeQuery() {
    List<UserId> userIds =
        List.of(
            new UserId(USER_ID),
            new UserId(SECOND_USER_ID),
            new UserId(USER_ID),
            new UserId(THIRD_USER_ID),
            new UserId(SECOND_USER_ID));

    when(repository.findAllByUserIdIn(List.of(USER_ID, SECOND_USER_ID, THIRD_USER_ID)))
        .thenReturn(List.of());

    List<UserNotificationSettings> result = adapter.findAllByUserIds(userIds);

    assertTrue(result.isEmpty());

    verify(repository).findAllByUserIdIn(List.of(USER_ID, SECOND_USER_ID, THIRD_USER_ID));
  }

  @Test
  void shouldReturnEmptyListWhenNoSettingsExistForUserIds() {
    List<UserId> userIds = List.of(new UserId(USER_ID), new UserId(SECOND_USER_ID));

    when(repository.findAllByUserIdIn(List.of(USER_ID, SECOND_USER_ID))).thenReturn(List.of());

    List<UserNotificationSettings> result = adapter.findAllByUserIds(userIds);

    assertTrue(result.isEmpty());

    verify(repository).findAllByUserIdIn(List.of(USER_ID, SECOND_USER_ID));
  }

  private UserNotificationSettingsJpaEntity createEntity(
      UUID userId,
      boolean webPushPrivate,
      boolean webPushGroup,
      boolean emailPrivate,
      boolean emailGroup) {

    return new UserNotificationSettingsJpaEntity(
        userId, webPushPrivate, webPushGroup, emailPrivate, emailGroup, CREATED_AT, UPDATED_AT);
  }

  private UserNotificationSettings createSettings(
      UUID userId,
      boolean webPushPrivate,
      boolean webPushGroup,
      boolean emailPrivate,
      boolean emailGroup) {

    return UserNotificationSettings.reconstitute(
        new UserId(userId),
        webPushPrivate,
        webPushGroup,
        emailPrivate,
        emailGroup,
        CREATED_AT,
        UPDATED_AT);
  }
}
