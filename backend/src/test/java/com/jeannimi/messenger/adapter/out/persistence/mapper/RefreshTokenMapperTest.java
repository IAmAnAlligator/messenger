package com.jeannimi.messenger.adapter.out.persistence.mapper;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import com.jeannimi.messenger.adapter.out.persistence.entity.RefreshTokenEntity;
import com.jeannimi.messenger.domain.auth.RefreshToken;
import com.jeannimi.messenger.domain.auth.RefreshTokenId;
import com.jeannimi.messenger.domain.auth.SessionId;
import com.jeannimi.messenger.domain.user.UserId;
import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class RefreshTokenMapperTest {

  private static final UUID TOKEN_UUID = UUID.fromString("10000000-0000-0000-0000-000000000001");

  private static final UUID SESSION_UUID = UUID.fromString("20000000-0000-0000-0000-000000000002");

  private static final UUID USER_UUID = UUID.fromString("30000000-0000-0000-0000-000000000003");

  private static final UUID REPLACED_TOKEN_UUID =
      UUID.fromString("40000000-0000-0000-0000-000000000004");

  private static final String TOKEN_HASH = "refresh-token-hash";

  private static final Instant CREATED_AT = Instant.parse("2026-12-03T10:00:00Z");

  private static final Instant EXPIRES_AT = Instant.parse("2027-01-02T10:00:00Z");

  private static final Instant REVOKED_AT = Instant.parse("2026-12-03T11:00:00Z");

  private RefreshTokenMapper mapper;

  @BeforeEach
  void setUp() {
    mapper = new RefreshTokenMapper();
  }

  @Test
  void toEntityShouldMapAllFields() {
    RefreshToken token =
        RefreshToken.reconstitute(
            new RefreshTokenId(TOKEN_UUID),
            new SessionId(SESSION_UUID),
            new UserId(USER_UUID),
            TOKEN_HASH,
            CREATED_AT,
            EXPIRES_AT,
            REVOKED_AT,
            new RefreshTokenId(REPLACED_TOKEN_UUID));

    RefreshTokenEntity entity = mapper.toEntity(token);

    assertEquals(TOKEN_UUID, entity.getId());
    assertEquals(SESSION_UUID, entity.getSessionId());
    assertEquals(USER_UUID, entity.getUserId());
    assertEquals(TOKEN_HASH, entity.getTokenHash());
    assertEquals(CREATED_AT, entity.getCreatedAt());
    assertEquals(EXPIRES_AT, entity.getExpiresAt());
    assertEquals(REVOKED_AT, entity.getRevokedAt());
    assertEquals(REPLACED_TOKEN_UUID, entity.getReplacedByTokenId());
  }

  @Test
  void toEntityShouldMapNullRevokedAtAndReplacedByTokenId() {
    RefreshToken token =
        RefreshToken.reconstitute(
            new RefreshTokenId(TOKEN_UUID),
            new SessionId(SESSION_UUID),
            new UserId(USER_UUID),
            TOKEN_HASH,
            CREATED_AT,
            EXPIRES_AT,
            null,
            null);

    RefreshTokenEntity entity = mapper.toEntity(token);

    assertNull(entity.getRevokedAt());
    assertNull(entity.getReplacedByTokenId());
  }

  @Test
  void toDomainShouldMapAllFields() {
    RefreshTokenEntity entity =
        new RefreshTokenEntity(
            TOKEN_UUID,
            SESSION_UUID,
            USER_UUID,
            TOKEN_HASH,
            CREATED_AT,
            EXPIRES_AT,
            REVOKED_AT,
            REPLACED_TOKEN_UUID);

    RefreshToken token = mapper.toDomain(entity);

    assertEquals(TOKEN_UUID, token.getId().value());
    assertEquals(SESSION_UUID, token.getSessionId().value());
    assertEquals(USER_UUID, token.getUserId().value());
    assertEquals(TOKEN_HASH, token.getTokenHash());
    assertEquals(CREATED_AT, token.getCreatedAt());
    assertEquals(EXPIRES_AT, token.getExpiresAt());
    assertEquals(REVOKED_AT, token.getRevokedAt());
    assertEquals(REPLACED_TOKEN_UUID, token.getReplacedByTokenId().value());
  }

  @Test
  void toDomainShouldMapNullRevokedAtAndReplacedByTokenId() {
    RefreshTokenEntity entity =
        new RefreshTokenEntity(
            TOKEN_UUID, SESSION_UUID, USER_UUID, TOKEN_HASH, CREATED_AT, EXPIRES_AT, null, null);

    RefreshToken token = mapper.toDomain(entity);

    assertNull(token.getRevokedAt());
    assertNull(token.getReplacedByTokenId());
  }
}
