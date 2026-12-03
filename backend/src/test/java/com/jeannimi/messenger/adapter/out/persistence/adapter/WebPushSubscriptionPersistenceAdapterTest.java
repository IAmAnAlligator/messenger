package com.jeannimi.messenger.adapter.out.persistence.adapter;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.when;

import com.jeannimi.messenger.adapter.out.persistence.entity.WebPushSubscriptionJpaEntity;
import com.jeannimi.messenger.adapter.out.persistence.mapper.WebPushSubscriptionPersistenceMapper;
import com.jeannimi.messenger.adapter.out.persistence.repository.WebPushSubscriptionJpaRepository;
import com.jeannimi.messenger.domain.notification.WebPushSubscription;
import com.jeannimi.messenger.domain.notification.WebPushSubscriptionId;
import com.jeannimi.messenger.domain.user.UserId;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

class WebPushSubscriptionPersistenceAdapterTest {

  private static final UUID SUBSCRIPTION_ID =
      UUID.fromString("10000000-0000-0000-0000-000000000001");
  private static final UUID ANOTHER_SUBSCRIPTION_ID =
      UUID.fromString("10000000-0000-0000-0000-000000000002");
  private static final UUID USER_ID = UUID.fromString("20000000-0000-0000-0000-000000000001");

  private static final Instant CREATED_AT = Instant.parse("2026-01-01T10:00:00Z");
  private static final Instant LAST_USED_AT = Instant.parse("2026-01-02T10:00:00Z");

  private static final String ENDPOINT = "https://push.example.com/subscription/123";
  private static final String ANOTHER_ENDPOINT = "https://push.example.com/subscription/456";

  private static final String P256DH = "p256dh-key";
  private static final String AUTH = "auth-key";

  private WebPushSubscriptionJpaRepository repository;
  private WebPushSubscriptionPersistenceMapper mapper;
  private WebPushSubscriptionPersistenceAdapter adapter;

  @BeforeEach
  void setUp() {
    repository = org.mockito.Mockito.mock(WebPushSubscriptionJpaRepository.class);
    mapper = new WebPushSubscriptionPersistenceMapper();
    adapter = new WebPushSubscriptionPersistenceAdapter(repository, mapper);
  }

  @Test
  void findByEndpointShouldReturnSubscriptionWhenFound() {
    WebPushSubscriptionJpaEntity entity = createEntity();

    when(repository.findByEndpoint(ENDPOINT)).thenReturn(Optional.of(entity));

    Optional<WebPushSubscription> result = adapter.findByEndpoint(ENDPOINT);

    assertEquals(Optional.of(createSubscription()), result);

    verify(repository).findByEndpoint(ENDPOINT);
    verifyNoMoreInteractions(repository);
  }

  @Test
  void findByEndpointShouldReturnEmptyWhenNotFound() {
    when(repository.findByEndpoint(ENDPOINT)).thenReturn(Optional.empty());

    Optional<WebPushSubscription> result = adapter.findByEndpoint(ENDPOINT);

    assertEquals(Optional.empty(), result);

    verify(repository).findByEndpoint(ENDPOINT);
    verifyNoMoreInteractions(repository);
  }

  @Test
  void findByEndpointShouldThrowWhenEndpointIsNull() {
    assertThrows(NullPointerException.class, () -> adapter.findByEndpoint(null));

    verifyNoMoreInteractions(repository);
  }

  @Test
  void saveShouldMapAndReturnSavedSubscription() {
    WebPushSubscription subscription = createSubscription();
    WebPushSubscriptionJpaEntity savedEntity = createEntity();

    when(repository.save(any(WebPushSubscriptionJpaEntity.class))).thenReturn(savedEntity);

    WebPushSubscription result = adapter.save(subscription);

    assertEquals(subscription, result);

    ArgumentCaptor<WebPushSubscriptionJpaEntity> captor =
        ArgumentCaptor.forClass(WebPushSubscriptionJpaEntity.class);

    verify(repository).save(captor.capture());

    WebPushSubscriptionJpaEntity entityToSave = captor.getValue();

    assertNotNull(entityToSave);
    assertEquals(SUBSCRIPTION_ID, entityToSave.getId());
    assertEquals(USER_ID, entityToSave.getUserId());
    assertEquals(ENDPOINT, entityToSave.getEndpoint());
    assertEquals(P256DH, entityToSave.getP256dh());
    assertEquals(AUTH, entityToSave.getAuth());
    assertEquals(CREATED_AT, entityToSave.getCreatedAt());
    assertEquals(LAST_USED_AT, entityToSave.getLastUsedAt());

    verifyNoMoreInteractions(repository);
  }

  @Test
  void saveShouldThrowWhenSubscriptionIsNull() {
    assertThrows(NullPointerException.class, () -> adapter.save(null));

    verify(repository, never()).save(any());
    verifyNoMoreInteractions(repository);
  }

  @Test
  void findAllByUserIdShouldReturnSubscriptions() {
    WebPushSubscriptionJpaEntity firstEntity = createEntity();
    WebPushSubscriptionJpaEntity secondEntity =
        createEntity(ANOTHER_SUBSCRIPTION_ID, ANOTHER_ENDPOINT);

    when(repository.findAllByUserId(USER_ID)).thenReturn(List.of(firstEntity, secondEntity));

    List<WebPushSubscription> result = adapter.findAllByUserId(new UserId(USER_ID));

    assertEquals(
        List.of(
            createSubscription(), createSubscription(ANOTHER_SUBSCRIPTION_ID, ANOTHER_ENDPOINT)),
        result);

    verify(repository).findAllByUserId(USER_ID);
    verifyNoMoreInteractions(repository);
  }

  @Test
  void findAllByUserIdShouldReturnEmptyListWhenNoSubscriptionsFound() {
    when(repository.findAllByUserId(USER_ID)).thenReturn(List.of());

    List<WebPushSubscription> result = adapter.findAllByUserId(new UserId(USER_ID));

    assertEquals(List.of(), result);

    verify(repository).findAllByUserId(USER_ID);
    verifyNoMoreInteractions(repository);
  }

  @Test
  void findAllByUserIdShouldThrowWhenUserIdIsNull() {
    assertThrows(NullPointerException.class, () -> adapter.findAllByUserId(null));

    verifyNoMoreInteractions(repository);
  }

  @Test
  void deleteByUserIdAndEndpointShouldDelegateToRepository() {
    UserId userId = new UserId(USER_ID);

    adapter.deleteByUserIdAndEndpoint(userId, ENDPOINT);

    verify(repository).deleteByUserIdAndEndpoint(USER_ID, ENDPOINT);
    verifyNoMoreInteractions(repository);
  }

  @Test
  void deleteByUserIdAndEndpointShouldThrowWhenUserIdIsNull() {
    assertThrows(
        NullPointerException.class, () -> adapter.deleteByUserIdAndEndpoint(null, ENDPOINT));

    verifyNoMoreInteractions(repository);
  }

  @Test
  void deleteByUserIdAndEndpointShouldThrowWhenEndpointIsNull() {
    assertThrows(
        NullPointerException.class,
        () -> adapter.deleteByUserIdAndEndpoint(new UserId(USER_ID), null));

    verifyNoMoreInteractions(repository);
  }

  private WebPushSubscription createSubscription() {
    return createSubscription(SUBSCRIPTION_ID, ENDPOINT);
  }

  private WebPushSubscription createSubscription(UUID subscriptionId, String endpoint) {

    return WebPushSubscription.reconstitute(
        new WebPushSubscriptionId(subscriptionId),
        new UserId(USER_ID),
        endpoint,
        P256DH,
        AUTH,
        CREATED_AT,
        LAST_USED_AT);
  }

  private WebPushSubscriptionJpaEntity createEntity() {
    return createEntity(SUBSCRIPTION_ID, ENDPOINT);
  }

  private WebPushSubscriptionJpaEntity createEntity(UUID subscriptionId, String endpoint) {

    return new WebPushSubscriptionJpaEntity(
        subscriptionId, USER_ID, endpoint, P256DH, AUTH, CREATED_AT, LAST_USED_AT);
  }
}
