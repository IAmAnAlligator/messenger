package com.jeannimi.messenger.adapter.in.websocket.presence;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;

import com.jeannimi.messenger.adapter.in.websocket.dto.PresenceStatus;
import com.jeannimi.messenger.domain.user.UserId;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.messaging.simp.SimpMessagingTemplate;

@ExtendWith(MockitoExtension.class)
class PresenceBroadcasterTest {

  @Mock private SimpMessagingTemplate messagingTemplate;

  private PresenceBroadcaster broadcaster;

  private UserId userId;

  @BeforeEach
  void setUp() {
    broadcaster = new PresenceBroadcaster(messagingTemplate);
    userId = new UserId(UUID.fromString("123e4567-e89b-42d3-a456-426614174000"));
  }

  @Test
  void shouldPublishOnlinePresenceStatus() {
    broadcaster.publish(userId, true);

    ArgumentCaptor<PresenceStatus> statusCaptor = ArgumentCaptor.forClass(PresenceStatus.class);

    verify(messagingTemplate)
        .convertAndSend(eq("/topic/presence/user/" + userId.value()), statusCaptor.capture());

    PresenceStatus status = statusCaptor.getValue();

    assertEquals(userId.value().toString(), status.userId());
    assertTrue(status.online());
  }

  @Test
  void shouldPublishOfflinePresenceStatus() {
    broadcaster.publish(userId, false);

    ArgumentCaptor<PresenceStatus> statusCaptor = ArgumentCaptor.forClass(PresenceStatus.class);

    verify(messagingTemplate)
        .convertAndSend(eq("/topic/presence/user/" + userId.value()), statusCaptor.capture());

    PresenceStatus status = statusCaptor.getValue();

    assertEquals(userId.value().toString(), status.userId());
    assertFalse(status.online());
  }
}
