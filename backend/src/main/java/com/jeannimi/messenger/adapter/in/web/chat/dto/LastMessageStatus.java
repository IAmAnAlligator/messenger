package com.jeannimi.messenger.adapter.in.web.chat.dto;

import io.swagger.v3.oas.annotations.media.Schema;

@Schema(description = "Delivery status of the latest message.")
public enum LastMessageStatus {
  NONE,
  SENT,
  READ
}
