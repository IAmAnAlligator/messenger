package com.jeannimi.messenger.adapter.out.persistence.adapter;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.jeannimi.messenger.adapter.out.persistence.entity.UserJpaEntity;
import com.jeannimi.messenger.adapter.out.persistence.mapper.EmailPersistenceMapper;
import com.jeannimi.messenger.adapter.out.persistence.mapper.HandlePersistenceMapper;
import com.jeannimi.messenger.adapter.out.persistence.mapper.UserPersistenceMapper;
import com.jeannimi.messenger.adapter.out.persistence.mapper.UsernamePersistenceMapper;
import com.jeannimi.messenger.adapter.out.persistence.repository.UserJpaRepository;
import com.jeannimi.messenger.domain.user.Email;
import com.jeannimi.messenger.domain.user.Handle;
import com.jeannimi.messenger.domain.user.PasswordHash;
import com.jeannimi.messenger.domain.user.Role;
import com.jeannimi.messenger.domain.user.User;
import com.jeannimi.messenger.domain.user.UserId;
import com.jeannimi.messenger.domain.user.Username;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class UserPersistenceAdapterTest {

  private static final UUID USER_ID = UUID.fromString("019a0000-0000-7000-8000-000000000001");

  private static final UUID SECOND_USER_ID =
      UUID.fromString("019a0000-0000-7000-8000-000000000002");

  private static final UUID THIRD_USER_ID = UUID.fromString("019a0000-0000-7000-8000-000000000003");

  private static final Instant CREATED_AT = Instant.parse("2026-12-01T10:00:00Z");

  private static final String HANDLE = "abc1234";
  private static final String USERNAME = "Alex";
  private static final String EMAIL = "alex@example.com";
  private static final String PASSWORD_HASH = "encoded-password-hash";

  @Mock private UserJpaRepository userJpaRepository;

  private UserPersistenceAdapter adapter;

  @BeforeEach
  void setUp() {
    UserPersistenceMapper mapper =
        new UserPersistenceMapper(
            new HandlePersistenceMapper(),
            new UsernamePersistenceMapper(),
            new EmailPersistenceMapper());

    adapter = new UserPersistenceAdapter(userJpaRepository, mapper);
  }

  @Test
  void shouldFindUserByEmail() {
    UserJpaEntity entity = createEntity(USER_ID);

    when(userJpaRepository.findByEmail_Value(EMAIL)).thenReturn(Optional.of(entity));

    Optional<User> result = adapter.findByEmail(EMAIL);

    assertTrue(result.isPresent());

    User user = result.orElseThrow();

    assertEquals(new UserId(USER_ID), user.getId());
    assertEquals(HANDLE, user.getHandle().getValue());
    assertEquals(USERNAME, user.getUsername().getValue());
    assertEquals(EMAIL, user.getEmail().getValue());
    assertEquals(PASSWORD_HASH, user.getPasswordHash().getValue());
    assertEquals(Role.USER, user.getRole());
    assertEquals(CREATED_AT, user.getCreatedAt());

    verify(userJpaRepository).findByEmail_Value(EMAIL);
  }

  @Test
  void shouldReturnEmptyWhenUserDoesNotExistByEmail() {
    when(userJpaRepository.findByEmail_Value(EMAIL)).thenReturn(Optional.empty());

    Optional<User> result = adapter.findByEmail(EMAIL);

    assertTrue(result.isEmpty());

    verify(userJpaRepository).findByEmail_Value(EMAIL);
  }

  @Test
  void shouldReturnTrueWhenUserExistsByEmail() {
    when(userJpaRepository.existsByEmail_Value(EMAIL)).thenReturn(true);

    boolean result = adapter.existsByEmail(EMAIL);

    assertTrue(result);

    verify(userJpaRepository).existsByEmail_Value(EMAIL);
  }

  @Test
  void shouldReturnFalseWhenUserDoesNotExistByEmail() {
    when(userJpaRepository.existsByEmail_Value(EMAIL)).thenReturn(false);

    boolean result = adapter.existsByEmail(EMAIL);

    assertFalse(result);

    verify(userJpaRepository).existsByEmail_Value(EMAIL);
  }

  @Test
  void shouldSearchUsersByUsername() {
    String query = "Alex";
    UserId currentUserId = new UserId(USER_ID);

    UserJpaEntity firstEntity = createEntity(SECOND_USER_ID);
    UserJpaEntity secondEntity = createEntity(THIRD_USER_ID);

    when(userJpaRepository.searchByUsername(query, USER_ID))
        .thenReturn(List.of(firstEntity, secondEntity));

    List<User> result = adapter.searchByUsername(query, currentUserId);

    assertEquals(2, result.size());

    assertEquals(new UserId(SECOND_USER_ID), result.get(0).getId());
    assertEquals(new UserId(THIRD_USER_ID), result.get(1).getId());

    verify(userJpaRepository).searchByUsername(query, USER_ID);
  }

  @Test
  void shouldEscapeBackslashWhenSearchingByUsername() {
    String query = "Alex\\Dev";
    UserId currentUserId = new UserId(USER_ID);

    when(userJpaRepository.searchByUsername("Alex\\\\Dev", USER_ID)).thenReturn(List.of());

    List<User> result = adapter.searchByUsername(query, currentUserId);

    assertTrue(result.isEmpty());

    verify(userJpaRepository).searchByUsername("Alex\\\\Dev", USER_ID);
  }

  @Test
  void shouldEscapePercentWhenSearchingByUsername() {
    String query = "Alex%";
    UserId currentUserId = new UserId(USER_ID);

    when(userJpaRepository.searchByUsername("Alex\\%", USER_ID)).thenReturn(List.of());

    List<User> result = adapter.searchByUsername(query, currentUserId);

    assertTrue(result.isEmpty());

    verify(userJpaRepository).searchByUsername("Alex\\%", USER_ID);
  }

  @Test
  void shouldEscapeUnderscoreWhenSearchingByUsername() {
    String query = "Alex_Dev";
    UserId currentUserId = new UserId(USER_ID);

    when(userJpaRepository.searchByUsername("Alex\\_Dev", USER_ID)).thenReturn(List.of());

    List<User> result = adapter.searchByUsername(query, currentUserId);

    assertTrue(result.isEmpty());

    verify(userJpaRepository).searchByUsername("Alex\\_Dev", USER_ID);
  }

  @Test
  void shouldEscapeAllSpecialCharactersWhenSearchingByUsername() {
    String query = "Alex\\Dev%_";
    UserId currentUserId = new UserId(USER_ID);

    String escapedQuery = "Alex\\\\Dev\\%\\_";

    when(userJpaRepository.searchByUsername(escapedQuery, USER_ID)).thenReturn(List.of());

    List<User> result = adapter.searchByUsername(query, currentUserId);

    assertTrue(result.isEmpty());

    verify(userJpaRepository).searchByUsername(escapedQuery, USER_ID);
  }

  @Test
  void shouldReturnEmptyListWhenUsernameSearchHasNoResults() {
    String query = "Unknown";
    UserId currentUserId = new UserId(USER_ID);

    when(userJpaRepository.searchByUsername(query, USER_ID)).thenReturn(List.of());

    List<User> result = adapter.searchByUsername(query, currentUserId);

    assertTrue(result.isEmpty());

    verify(userJpaRepository).searchByUsername(query, USER_ID);
  }

  @Test
  void shouldSearchUsersByHandle() {
    String handle = HANDLE;
    UserId currentUserId = new UserId(USER_ID);

    UserJpaEntity firstEntity = createEntity(SECOND_USER_ID);
    UserJpaEntity secondEntity = createEntity(THIRD_USER_ID);

    when(userJpaRepository.searchByHandle(handle, USER_ID))
        .thenReturn(List.of(firstEntity, secondEntity));

    List<User> result = adapter.searchByHandle(handle, currentUserId);

    assertEquals(2, result.size());

    assertEquals(new UserId(SECOND_USER_ID), result.get(0).getId());
    assertEquals(new UserId(THIRD_USER_ID), result.get(1).getId());

    verify(userJpaRepository).searchByHandle(handle, USER_ID);
  }

  @Test
  void shouldReturnEmptyListWhenHandleSearchHasNoResults() {
    UserId currentUserId = new UserId(USER_ID);

    when(userJpaRepository.searchByHandle(HANDLE, USER_ID)).thenReturn(List.of());

    List<User> result = adapter.searchByHandle(HANDLE, currentUserId);

    assertTrue(result.isEmpty());

    verify(userJpaRepository).searchByHandle(HANDLE, USER_ID);
  }

  @Test
  void shouldSaveUser() {
    User user = createUser(USER_ID);

    when(userJpaRepository.save(org.mockito.ArgumentMatchers.any(UserJpaEntity.class)))
        .thenAnswer(invocation -> invocation.getArgument(0));

    User result = adapter.save(user);

    assertEquals(user.getId(), result.getId());
    assertEquals(user.getHandle(), result.getHandle());
    assertEquals(user.getUsername(), result.getUsername());
    assertEquals(user.getEmail(), result.getEmail());
    assertEquals(user.getPasswordHash(), result.getPasswordHash());
    assertEquals(user.getRole(), result.getRole());
    assertEquals(user.getCreatedAt(), result.getCreatedAt());

    ArgumentCaptor<UserJpaEntity> captor = ArgumentCaptor.forClass(UserJpaEntity.class);

    verify(userJpaRepository).save(captor.capture());

    UserJpaEntity entity = captor.getValue();

    assertEquals(USER_ID, entity.getId());
    assertEquals(HANDLE, entity.getHandle().getValue());
    assertEquals(USERNAME, entity.getUsername().getValue());
    assertEquals(EMAIL, entity.getEmail().getValue());
    assertEquals(PASSWORD_HASH, entity.getPassword().getValue());
    assertEquals(Role.USER, entity.getRole());
    assertEquals(CREATED_AT, entity.getCreatedAt());
  }

  @Test
  void shouldFindUserById() {
    UserJpaEntity entity = createEntity(USER_ID);

    when(userJpaRepository.findById(USER_ID)).thenReturn(Optional.of(entity));

    Optional<User> result = adapter.findById(new UserId(USER_ID));

    assertTrue(result.isPresent());

    User user = result.orElseThrow();

    assertEquals(new UserId(USER_ID), user.getId());
    assertEquals(HANDLE, user.getHandle().getValue());
    assertEquals(USERNAME, user.getUsername().getValue());
    assertEquals(EMAIL, user.getEmail().getValue());

    verify(userJpaRepository).findById(USER_ID);
  }

  @Test
  void shouldReturnEmptyWhenUserDoesNotExistById() {
    when(userJpaRepository.findById(USER_ID)).thenReturn(Optional.empty());

    Optional<User> result = adapter.findById(new UserId(USER_ID));

    assertTrue(result.isEmpty());

    verify(userJpaRepository).findById(USER_ID);
  }

  @Test
  void shouldFindAllUsersByIds() {
    Set<UserId> ids = Set.of(new UserId(USER_ID), new UserId(SECOND_USER_ID));

    UserJpaEntity firstEntity = createEntity(USER_ID);
    UserJpaEntity secondEntity = createEntity(SECOND_USER_ID);

    when(userJpaRepository.findAllById(Set.of(USER_ID, SECOND_USER_ID)))
        .thenReturn(List.of(firstEntity, secondEntity));

    List<User> result = adapter.findAllById(ids);

    assertEquals(2, result.size());

    assertEquals(new UserId(USER_ID), result.get(0).getId());
    assertEquals(new UserId(SECOND_USER_ID), result.get(1).getId());

    verify(userJpaRepository).findAllById(Set.of(USER_ID, SECOND_USER_ID));
  }

  @Test
  void shouldReturnEmptyListWhenNoUsersExistByIds() {
    Set<UserId> ids = Set.of(new UserId(USER_ID), new UserId(SECOND_USER_ID));

    when(userJpaRepository.findAllById(Set.of(USER_ID, SECOND_USER_ID))).thenReturn(List.of());

    List<User> result = adapter.findAllById(ids);

    assertTrue(result.isEmpty());

    verify(userJpaRepository).findAllById(Set.of(USER_ID, SECOND_USER_ID));
  }

  @Test
  void shouldReturnEmptyListWhenIdsAreEmpty() {
    when(userJpaRepository.findAllById(Set.of())).thenReturn(List.of());

    List<User> result = adapter.findAllById(Set.of());

    assertTrue(result.isEmpty());

    verify(userJpaRepository).findAllById(Set.of());
  }

  private User createUser(UUID userId) {
    return User.reconstitute(
        new UserId(userId),
        new Handle(HANDLE),
        new Username(USERNAME),
        new Email(EMAIL),
        new PasswordHash(PASSWORD_HASH),
        Role.USER,
        CREATED_AT);
  }

  private UserJpaEntity createEntity(UUID userId) {
    return new UserJpaEntity(
        userId,
        new com.jeannimi.messenger.adapter.out.persistence.entity.HandleJpaEntity(HANDLE),
        new com.jeannimi.messenger.adapter.out.persistence.entity.UsernameJpaEntity(USERNAME),
        new com.jeannimi.messenger.adapter.out.persistence.entity.EmailJpaEntity(EMAIL),
        new com.jeannimi.messenger.adapter.out.persistence.entity.PasswordJpaEntity(PASSWORD_HASH),
        Role.USER,
        CREATED_AT);
  }
}
