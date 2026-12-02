package com.jeannimi.messenger.application.auth.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.*;

import com.jeannimi.messenger.application.port.out.repository.RefreshTokenRepositoryPort;
import com.jeannimi.messenger.domain.auth.SessionId;
import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@ExtendWith(MockitoExtension.class)
class RefreshTokenRevocationServiceTest {

  @Mock private RefreshTokenRepositoryPort refreshTokenRepository;

  @InjectMocks private RefreshTokenRevocationService service;

  private SessionId sessionId;
  private Instant now;

  @BeforeEach
  void setUp() {
    sessionId = new SessionId(UUID.randomUUID());
    now = Instant.parse("2026-12-01T10:00:00Z");
  }

  @Test
  void shouldRevokeSession() {

    service.revokeSession(sessionId, now);

    verify(refreshTokenRepository).revokeSession(sessionId, now);
    verifyNoMoreInteractions(refreshTokenRepository);
  }

  @Test
  void shouldPropagateExceptionWhenRepositoryFails() {

    doThrow(new RuntimeException("Database error"))
        .when(refreshTokenRepository)
        .revokeSession(sessionId, now);

    assertThatThrownBy(() -> service.revokeSession(sessionId, now))
        .isInstanceOf(RuntimeException.class)
        .hasMessage("Database error");

    verify(refreshTokenRepository).revokeSession(sessionId, now);
  }

  @Test
  void shouldUseRequiresNewTransactionPropagation() {

    try {
      Transactional transactional =
          RefreshTokenRevocationService.class
              .getMethod("revokeSession", SessionId.class, Instant.class)
              .getAnnotation(Transactional.class);

      assertThat(transactional).isNotNull();
      assertThat(transactional.propagation()).isEqualTo(Propagation.REQUIRES_NEW);

    } catch (NoSuchMethodException e) {
      throw new AssertionError(e);
    }
  }
}
