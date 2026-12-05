package com.jeannimi.messenger.adapter.in.scheduler;

import com.jeannimi.messenger.application.notification.service.NotificationOutboxWorker;
import lombok.RequiredArgsConstructor;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
@ConditionalOnProperty(
    prefix = "app.notification.outbox",
    name = "enabled",
    havingValue = "true",
    matchIfMissing = true)
public class NotificationOutboxScheduler {

  private final NotificationOutboxWorker notificationOutboxWorker;

  @Scheduled(fixedDelay = 1000)
  public void processNotificationOutbox() {
    notificationOutboxWorker.processPendingNotifications();
  }
}
