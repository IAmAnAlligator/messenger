package com.jeannimi.messenger.adapter.out.persistence.mapper;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import com.jeannimi.messenger.adapter.out.persistence.entity.WebPushSubscriptionJpaEntity;
import com.jeannimi.messenger.domain.notification.WebPushSubscription;
import com.jeannimi.messenger.domain.notification.WebPushSubscriptionId;
import com.jeannimi.messenger.domain.user.UserId;
import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class WebPushSubscriptionPersistenceMapperTest {

  private static final UUID SUBSCRIPTION_UUID =
      UUID.fromString("10000000-0000-0000-0000-000000000001");

  private static final UUID USER_UUID = UUID.fromString("20000000-0000-0000-0000-000000000002");

  private static final String ENDPOINT = "https://example.com/push/endpoint";
  private static final String P256DH = "public-key";
  private static final String AUTH = "auth-secret";

  private static final Instant CREATED_AT = Instant.parse("2026-12-03T10:00:00Z");

  private static final Instant LAST_USED_AT = Instant.parse("2026-12-03T11:00:00Z");

  private WebPushSubscriptionPersistenceMapper mapper;

  @BeforeEach
  void setUp() {
    mapper = new WebPushSubscriptionPersistenceMapper();
  }

  @Test
  void toDomainShouldReturnNullWhenEntityIsNull() {
    assertNull(mapper.toDomain(null));
  }

  @Test
  void toDomainShouldMapAllFields() {
    WebPushSubscriptionJpaEntity entity =
        new WebPushSubscriptionJpaEntity(
            SUBSCRIPTION_UUID, USER_UUID, ENDPOINT, P256DH, AUTH, CREATED_AT, LAST_USED_AT);

    WebPushSubscription subscription = mapper.toDomain(entity);

    assertEquals(SUBSCRIPTION_UUID, subscription.getId().value());
    assertEquals(USER_UUID, subscription.getUserId().value());
    assertEquals(ENDPOINT, subscription.getEndpoint());
    assertEquals(P256DH, subscription.getP256dh());
    assertEquals(AUTH, subscription.getAuth());
    assertEquals(CREATED_AT, subscription.getCreatedAt());
    assertEquals(LAST_USED_AT, subscription.getLastUsedAt());
  }

  @Test
  void toDomainShouldMapNullLastUsedAt() {
    WebPushSubscriptionJpaEntity entity =
        new WebPushSubscriptionJpaEntity(
            SUBSCRIPTION_UUID, USER_UUID, ENDPOINT, P256DH, AUTH, CREATED_AT, null);

    WebPushSubscription subscription = mapper.toDomain(entity);

    assertNull(subscription.getLastUsedAt());
  }

  @Test
  void toEntityShouldReturnNullWhenSubscriptionIsNull() {
    assertNull(mapper.toEntity(null));
  }

  @Test
  void toEntityShouldMapAllFields() {
    WebPushSubscription subscription =
        WebPushSubscription.reconstitute(
            new WebPushSubscriptionId(SUBSCRIPTION_UUID),
            new UserId(USER_UUID),
            ENDPOINT,
            P256DH,
            AUTH,
            CREATED_AT,
            LAST_USED_AT);

    WebPushSubscriptionJpaEntity entity = mapper.toEntity(subscription);

    assertEquals(SUBSCRIPTION_UUID, entity.getId());
    assertEquals(USER_UUID, entity.getUserId());
    assertEquals(ENDPOINT, entity.getEndpoint());
    assertEquals(P256DH, entity.getP256dh());
    assertEquals(AUTH, entity.getAuth());
    assertEquals(CREATED_AT, entity.getCreatedAt());
    assertEquals(LAST_USED_AT, entity.getLastUsedAt());
  }

  @Test
  void toEntityShouldMapNullLastUsedAt() {
    WebPushSubscription subscription =
        WebPushSubscription.reconstitute(
            new WebPushSubscriptionId(SUBSCRIPTION_UUID),
            new UserId(USER_UUID),
            ENDPOINT,
            P256DH,
            AUTH,
            CREATED_AT,
            null);

    WebPushSubscriptionJpaEntity entity = mapper.toEntity(subscription);

    assertNull(entity.getLastUsedAt());
  }
}
