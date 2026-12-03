package com.jeannimi.messenger.adapter.out.persistence.adapter;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.jeannimi.messenger.adapter.out.persistence.entity.RefreshTokenEntity;
import com.jeannimi.messenger.adapter.out.persistence.mapper.RefreshTokenMapper;
import com.jeannimi.messenger.adapter.out.persistence.repository.RefreshTokenJpaRepository;
import com.jeannimi.messenger.application.auth.dto.RotationResult;
import com.jeannimi.messenger.domain.auth.RefreshToken;
import com.jeannimi.messenger.domain.auth.RefreshTokenId;
import com.jeannimi.messenger.domain.auth.SessionId;
import com.jeannimi.messenger.domain.user.UserId;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class RefreshTokenPersistenceAdapterTest {

  private static final UUID TOKEN_ID = UUID.fromString("019a0000-0000-7000-8000-000000000001");

  private static final UUID REPLACEMENT_TOKEN_ID =
      UUID.fromString("019a0000-0000-7000-8000-000000000002");

  private static final UUID SESSION_ID = UUID.fromString("019a0000-0000-7000-8000-000000000003");

  private static final UUID OTHER_SESSION_ID =
      UUID.fromString("019a0000-0000-7000-8000-000000000004");

  private static final UUID USER_ID = UUID.fromString("019a0000-0000-7000-8000-000000000005");

  private static final UUID OTHER_USER_ID = UUID.fromString("019a0000-0000-7000-8000-000000000006");

  private static final Instant CREATED_AT = Instant.parse("2026-12-01T10:00:00Z");

  private static final Instant EXPIRES_AT = Instant.parse("2026-12-31T10:00:00Z");

  private static final Instant NOW = Instant.parse("2026-12-03T10:00:00Z");

  private static final Instant REVOKED_AT = Instant.parse("2026-12-02T10:00:00Z");

  private static final String TOKEN_HASH = "current-token-hash";

  private static final String REPLACEMENT_TOKEN_HASH = "replacement-token-hash";

  @Mock private RefreshTokenJpaRepository refreshTokenJpaRepository;

  private RefreshTokenMapper refreshTokenMapper;

  private RefreshTokenPersistenceAdapter adapter;

  @BeforeEach
  void setUp() {
    refreshTokenMapper = new RefreshTokenMapper();

    adapter = new RefreshTokenPersistenceAdapter(refreshTokenJpaRepository, refreshTokenMapper);
  }

  @Test
  void shouldSaveRefreshToken() {
    RefreshToken token = createToken();

    adapter.save(token);

    ArgumentCaptor<RefreshTokenEntity> captor = ArgumentCaptor.forClass(RefreshTokenEntity.class);

    verify(refreshTokenJpaRepository).save(captor.capture());

    RefreshTokenEntity entity = captor.getValue();

    assertEquals(TOKEN_ID, entity.getId());
    assertEquals(SESSION_ID, entity.getSessionId());
    assertEquals(USER_ID, entity.getUserId());
    assertEquals(TOKEN_HASH, entity.getTokenHash());
    assertEquals(CREATED_AT, entity.getCreatedAt());
    assertEquals(EXPIRES_AT, entity.getExpiresAt());
    assertNull(entity.getRevokedAt());
    assertNull(entity.getReplacedByTokenId());
  }

  @Test
  void shouldFindRefreshTokenByTokenHash() {
    RefreshTokenEntity entity = createEntity();

    when(refreshTokenJpaRepository.findByTokenHash(TOKEN_HASH)).thenReturn(Optional.of(entity));

    Optional<RefreshToken> result = adapter.findByTokenHash(TOKEN_HASH);

    assertNotNull(result);
    assertEquals(true, result.isPresent());

    RefreshToken token = result.orElseThrow();

    assertEquals(new RefreshTokenId(TOKEN_ID), token.getId());
    assertEquals(new SessionId(SESSION_ID), token.getSessionId());
    assertEquals(new UserId(USER_ID), token.getUserId());
    assertEquals(TOKEN_HASH, token.getTokenHash());
    assertEquals(CREATED_AT, token.getCreatedAt());
    assertEquals(EXPIRES_AT, token.getExpiresAt());

    verify(refreshTokenJpaRepository).findByTokenHash(TOKEN_HASH);
  }

  @Test
  void shouldReturnEmptyWhenRefreshTokenDoesNotExistByTokenHash() {
    when(refreshTokenJpaRepository.findByTokenHash(TOKEN_HASH)).thenReturn(Optional.empty());

    Optional<RefreshToken> result = adapter.findByTokenHash(TOKEN_HASH);

    assertEquals(Optional.empty(), result);

    verify(refreshTokenJpaRepository).findByTokenHash(TOKEN_HASH);
  }

  @Test
  void shouldReturnNotFoundWhenCurrentTokenDoesNotExist() {
    RefreshToken replacement = createReplacementToken();

    when(refreshTokenJpaRepository.findByTokenHashForUpdate(TOKEN_HASH))
        .thenReturn(Optional.empty());

    RotationResult result = adapter.rotate(TOKEN_HASH, replacement, NOW);

    assertEquals(RotationResult.NOT_FOUND, result);

    verify(refreshTokenJpaRepository).findByTokenHashForUpdate(TOKEN_HASH);
    verify(refreshTokenJpaRepository, never()).save(any());
  }

  @Test
  void shouldReturnReuseDetectedWhenCurrentTokenIsRevoked() {
    RefreshTokenEntity entity = createEntity(REVOKED_AT, REPLACEMENT_TOKEN_ID);

    RefreshToken replacement = createReplacementToken();

    when(refreshTokenJpaRepository.findByTokenHashForUpdate(TOKEN_HASH))
        .thenReturn(Optional.of(entity));

    RotationResult result = adapter.rotate(TOKEN_HASH, replacement, NOW);

    assertEquals(RotationResult.REUSE_DETECTED, result);

    verify(refreshTokenJpaRepository).findByTokenHashForUpdate(TOKEN_HASH);
    verify(refreshTokenJpaRepository, never()).save(any());
  }

  @Test
  void shouldReturnExpiredWhenCurrentTokenIsExpired() {
    Instant expiredAt = NOW.minusSeconds(1);

    RefreshTokenEntity entity =
        new RefreshTokenEntity(
            TOKEN_ID, SESSION_ID, USER_ID, TOKEN_HASH, CREATED_AT, expiredAt, null, null);

    RefreshToken replacement = createReplacementToken();

    when(refreshTokenJpaRepository.findByTokenHashForUpdate(TOKEN_HASH))
        .thenReturn(Optional.of(entity));

    RotationResult result = adapter.rotate(TOKEN_HASH, replacement, NOW);

    assertEquals(RotationResult.EXPIRED, result);

    verify(refreshTokenJpaRepository).findByTokenHashForUpdate(TOKEN_HASH);
    verify(refreshTokenJpaRepository, never()).save(any());
  }

  @Test
  void shouldThrowExceptionWhenReplacementBelongsToAnotherSession() {
    RefreshTokenEntity entity = createEntity();

    RefreshToken replacement =
        createToken(REPLACEMENT_TOKEN_ID, OTHER_SESSION_ID, USER_ID, REPLACEMENT_TOKEN_HASH);

    when(refreshTokenJpaRepository.findByTokenHashForUpdate(TOKEN_HASH))
        .thenReturn(Optional.of(entity));

    assertThrows(
        IllegalArgumentException.class, () -> adapter.rotate(TOKEN_HASH, replacement, NOW));

    verify(refreshTokenJpaRepository).findByTokenHashForUpdate(TOKEN_HASH);
    verify(refreshTokenJpaRepository, never()).save(any());
  }

  @Test
  void shouldThrowExceptionWhenReplacementBelongsToAnotherUser() {
    RefreshTokenEntity entity = createEntity();

    RefreshToken replacement =
        createToken(REPLACEMENT_TOKEN_ID, SESSION_ID, OTHER_USER_ID, REPLACEMENT_TOKEN_HASH);

    when(refreshTokenJpaRepository.findByTokenHashForUpdate(TOKEN_HASH))
        .thenReturn(Optional.of(entity));

    assertThrows(
        IllegalArgumentException.class, () -> adapter.rotate(TOKEN_HASH, replacement, NOW));

    verify(refreshTokenJpaRepository).findByTokenHashForUpdate(TOKEN_HASH);
    verify(refreshTokenJpaRepository, never()).save(any());
  }

  @Test
  void shouldRotateRefreshToken() {
    RefreshTokenEntity entity = createEntity();

    RefreshToken replacement = createReplacementToken();

    when(refreshTokenJpaRepository.findByTokenHashForUpdate(TOKEN_HASH))
        .thenReturn(Optional.of(entity));

    RotationResult result = adapter.rotate(TOKEN_HASH, replacement, NOW);

    assertEquals(RotationResult.ROTATED, result);

    ArgumentCaptor<RefreshTokenEntity> captor = ArgumentCaptor.forClass(RefreshTokenEntity.class);

    verify(refreshTokenJpaRepository, org.mockito.Mockito.times(2)).save(captor.capture());

    RefreshTokenEntity updatedCurrent = captor.getAllValues().get(0);
    RefreshTokenEntity savedReplacement = captor.getAllValues().get(1);

    assertEquals(TOKEN_ID, updatedCurrent.getId());
    assertEquals(NOW, updatedCurrent.getRevokedAt());
    assertEquals(REPLACEMENT_TOKEN_ID, updatedCurrent.getReplacedByTokenId());

    assertEquals(REPLACEMENT_TOKEN_ID, savedReplacement.getId());
    assertEquals(SESSION_ID, savedReplacement.getSessionId());
    assertEquals(USER_ID, savedReplacement.getUserId());
    assertEquals(REPLACEMENT_TOKEN_HASH, savedReplacement.getTokenHash());
  }

  @Test
  void shouldRevokeSession() {
    int expectedCount = 2;

    when(refreshTokenJpaRepository.revokeActiveBySessionId(SESSION_ID, NOW))
        .thenReturn(expectedCount);

    int result = adapter.revokeSession(new SessionId(SESSION_ID), NOW);

    assertEquals(expectedCount, result);

    verify(refreshTokenJpaRepository).revokeActiveBySessionId(SESSION_ID, NOW);
  }

  @Test
  void shouldRevokeAllActiveTokensByUserId() {
    int expectedCount = 3;

    when(refreshTokenJpaRepository.revokeActiveByUserId(USER_ID, NOW)).thenReturn(expectedCount);

    int result = adapter.revokeAllActiveByUserId(new UserId(USER_ID), NOW);

    assertEquals(expectedCount, result);

    verify(refreshTokenJpaRepository).revokeActiveByUserId(USER_ID, NOW);
  }

  @Test
  void shouldFindRefreshTokenById() {
    RefreshTokenEntity entity = createEntity();

    when(refreshTokenJpaRepository.findById(TOKEN_ID)).thenReturn(Optional.of(entity));

    Optional<RefreshToken> result = adapter.findById(new RefreshTokenId(TOKEN_ID));

    assertEquals(true, result.isPresent());

    RefreshToken token = result.orElseThrow();

    assertEquals(new RefreshTokenId(TOKEN_ID), token.getId());
    assertEquals(new SessionId(SESSION_ID), token.getSessionId());
    assertEquals(new UserId(USER_ID), token.getUserId());
    assertEquals(TOKEN_HASH, token.getTokenHash());

    verify(refreshTokenJpaRepository).findById(TOKEN_ID);
  }

  @Test
  void shouldReturnEmptyWhenRefreshTokenDoesNotExistById() {
    when(refreshTokenJpaRepository.findById(TOKEN_ID)).thenReturn(Optional.empty());

    Optional<RefreshToken> result = adapter.findById(new RefreshTokenId(TOKEN_ID));

    assertEquals(Optional.empty(), result);

    verify(refreshTokenJpaRepository).findById(TOKEN_ID);
  }

  private RefreshToken createToken() {
    return createToken(TOKEN_ID, SESSION_ID, USER_ID, TOKEN_HASH);
  }

  private RefreshToken createReplacementToken() {
    return createToken(REPLACEMENT_TOKEN_ID, SESSION_ID, USER_ID, REPLACEMENT_TOKEN_HASH);
  }

  private RefreshToken createToken(UUID tokenId, UUID sessionId, UUID userId, String tokenHash) {

    return RefreshToken.create(
        new RefreshTokenId(tokenId),
        new SessionId(sessionId),
        new UserId(userId),
        tokenHash,
        CREATED_AT,
        EXPIRES_AT);
  }

  private RefreshTokenEntity createEntity() {
    return createEntity(null, null);
  }

  private RefreshTokenEntity createEntity(Instant revokedAt, UUID replacedByTokenId) {

    return new RefreshTokenEntity(
        TOKEN_ID,
        SESSION_ID,
        USER_ID,
        TOKEN_HASH,
        CREATED_AT,
        EXPIRES_AT,
        revokedAt,
        replacedByTokenId);
  }
}
