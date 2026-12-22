# WebSocket API

## Overview

The messenger backend provides real-time communication using **WebSocket** and **STOMP**.

WebSocket is used for:
- Sending and receiving messages.
- Receiving message read and deletion events.
- Receiving chat creation, deletion, rename, and membership events.
- Tracking user presence.
- Receiving WebSocket validation and authorization errors.

The backend uses Spring WebSocket with an in-memory STOMP simple broker.

## Connection

### Endpoint

```text
/ws
```

The endpoint is configured to accept connections from the frontend origin specified by `app.frontend-url`.

### STOMP configuration

| Setting | Value |
|---|---|
| WebSocket endpoint | `/ws` |
| Application destination prefix | `/app` |
| Broker destination prefixes | `/topic`, `/queue` |
| User destination prefix | `/user` |

## Authentication

WebSocket connections are authenticated using an access JWT.

The client must provide the token in the STOMP `CONNECT` frame using the native `Authorization` header.

```text
CONNECT
Authorization:Bearer <access_token>
accept-version:1.2
heart-beat:10000,10000
```

The backend:

1. Extracts the `Authorization` header.
2. Checks the `Bearer` authentication scheme.
3. Validates the token.
4. Verifies that the token type is `ACCESS`.
5. Extracts the user ID.
6. Creates a `WsUserPrincipal`.
7. Registers the WebSocket session in `UserPresenceService`.

Refresh tokens are not accepted.

If authentication fails, the connection is rejected by the inbound channel interceptor.

After successful authentication, the backend tracks the session for presence management.

## Client commands

Application commands are sent to destinations under `/app`.

### Send message

**Destination**

```text
/app/chat.send
```

**Payload**

```json
{
  "chatId": "550e8400-e29b-41d4-a716-446655440000",
  "content": "Hello!"
}
```

The command contains:

| Field | Type | Required | Description |
|---|---|---|---|
| `chatId` | UUID | Yes | Target chat ID |
| `content` | String | Yes | Message content |

The message content must not be blank.

The backend processes the command and publishes the resulting message event to the chat topic.

### Mark message as read

**Destination**

```text
/app/chat.read
```

**Payload**

```json
{
  "messageId": "550e8400-e29b-41d4-a716-446655440001",
  "chatId": "550e8400-e29b-41d4-a716-446655440000"
}
```

The command contains:

| Field | Type | Required | Description |
|---|---|---|---|
| `messageId` | UUID | Yes | ID of the message being read |
| `chatId` | UUID | Yes | ID of the chat |

The `messageId` field also accepts `id` as an alias.

### Delete message

**Destination**

```text
/app/chat.delete
```

**Payload**

```json
{
  "chatId": "550e8400-e29b-41d4-a716-446655440000",
  "messageId": "550e8400-e29b-41d4-a716-446655440001"
}
```

The command contains:

| Field | Type | Required | Description |
|---|---|---|---|
| `chatId` | UUID | Yes | ID of the chat |
| `messageId` | UUID | Yes | ID of the message |

The `messageId` field also accepts `id` as an alias.

### Update presence visibility

**Destination**

```text
/app/presence
```

**Payload**

```json
{
  "chatId": "550e8400-e29b-41d4-a716-446655440000",
  "visible": true
}
```

The command contains:

| Field | Type | Required | Description |
|---|---|---|---|
| `chatId` | String | Conditional | Chat ID when `visible` is `true` |
| `visible` | Boolean | Yes | Whether the user is currently viewing the chat |

When `visible` is `true`:
- `chatId` must contain a valid UUID.
- The authenticated user must be a participant in the specified chat.

When `visible` is `false`, the chat ID is not required.

The backend associates the visibility state with the current WebSocket session.

This information is used to determine whether a user is actively viewing a particular chat.

## Subscriptions

The backend restricts STOMP subscriptions using `JwtChannelInterceptor`.

A subscription is accepted only when the destination matches an explicitly supported pattern and the authenticated user has the required permissions.

### Chat events

**Destination**

```text
/topic/chat/{chatId}
```

Example:

```text
/topic/chat/550e8400-e29b-41d4-a716-446655440000
```

Only chat participants can subscribe to this destination.

The backend verifies participation using `ChatService.isParticipant()`.

The topic provides real-time events related to the chat:
- New messages.
- Message read status.
- Message deletion.
- Chat deletion.
- Chat member changes.
- Chat renaming.

### User chat list events

**Destination**

```text
/topic/user/{userId}/chats
```

Example:

```text
/topic/user/01912345-6789-7abc-8def-012345678901/chats
```

A user can subscribe only to their own destination.

This topic provides events used to keep the user's chat list synchronized.

It is used for:
- Chat creation.
- Chat deletion.
- New messages affecting the chat list.
- Message read status.
- Chat membership changes.
- Chat renaming.

There are no public `/topic/chat.created` or `/topic/chat.deleted` destinations.

### Presence subscriptions

Presence is available only between users who have an existing private chat.

Two destinations are used.

**Initial presence status**

```text
/app/presence/user/{userId}
```

This destination uses `@SubscribeMapping`.

The backend returns the current presence status directly to the subscribing client.

**Presence updates**

```text
/topic/presence/user/{userId}
```

This destination provides subsequent presence updates.

The backend allows subscriptions only when:
- The target user ID is a valid UUID.
- The target user is not the authenticated user.
- A private chat exists between the authenticated user and the target user.

Example subscription flow:

1. Subscribe to `/topic/presence/user/{userId}` to receive updates.
2. Subscribe to `/app/presence/user/{userId}` to retrieve the current status.

Subscribing to the update topic first helps reduce the chance of missing a presence change between retrieving the initial status and establishing the subscription.

### Error subscription

**Destination**

```text
/user/queue/errors
```

Authenticated users can subscribe to this destination to receive supported WebSocket errors.

The destination is used by `WebSocketExceptionHandler`.

## Server events

Server events published through `WebSocketEventPublisherAdapter` use the following envelope:

```json
{
  "type": "MESSAGE_CREATED",
  "payload": {}
}
```

The `type` field identifies the event, while `payload` contains event-specific data.

### Event types

| Event | Description |
|---|---|
| `CHAT_CREATED` | A new chat was created |
| `CHAT_DELETED` | A chat was deleted |
| `CHAT_RENAMED` | A chat was renamed |
| `CHAT_MEMBER_ADDED` | A member was added to a chat |
| `CHAT_MEMBER_REMOVED` | A member was removed from a chat |
| `CHAT_MEMBER_LEFT` | A member left a chat |
| `MESSAGE_CREATED` | A new message was created |
| `MESSAGE_READ` | A message was marked as read |
| `MESSAGE_DELETED` | A message was deleted |

`FILE_DELETION_REQUESTED` is an application event type, but it is not currently published as a WebSocket event by `WebSocketEventPublisherAdapter`.

### Message created

**Destination**

```text
/topic/chat/{chatId}
```

**Payload**

```json
{
  "type": "MESSAGE_CREATED",
  "payload": {
    "id": "550e8400-e29b-41d4-a716-446655440001",
    "chatId": "550e8400-e29b-41d4-a716-446655440000",
    "sender": {
      "id": "01912345-6789-7abc-8def-012345678901",
      "handle": "user123",
      "username": "John",
      "role": "MEMBER"
    },
    "content": "Hello!",
    "createdAt": "2026-12-21T12:00:00Z",
    "attachment": null
  }
}
```

The event is also published to the chat list topic of the relevant recipients:

```text
/topic/user/{userId}/chats
```

### Message read

**Destination**

```text
/topic/chat/{chatId}
```

**Payload**

```json
{
  "type": "MESSAGE_READ",
  "payload": {
    "messageId": "550e8400-e29b-41d4-a716-446655440001",
    "chatId": "550e8400-e29b-41d4-a716-446655440000",
    "readerId": "01912345-6789-7abc-8def-012345678901",
    "readAt": "2026-12-21T12:05:00Z",
    "lastReadMessageId": "550e8400-e29b-41d4-a716-446655440001"
  }
}
```

The event is also published to the sender's chat list topic.

### Message deleted

**Destination**

```text
/topic/chat/{chatId}
```

**Payload**

```json
{
  "type": "MESSAGE_DELETED",
  "payload": {
    "messageId": "550e8400-e29b-41d4-a716-446655440001",
    "chatId": "550e8400-e29b-41d4-a716-446655440000",
    "deletedBy": "01912345-6789-7abc-8def-012345678901",
    "deletedAt": "2026-12-21T12:10:00Z"
  }
}
```

The event is also published to the chat list topics of the relevant recipients.

### Chat created

**Destination**

```text
/topic/user/{userId}/chats
```

The event is published separately to each chat member's chat list topic.

**Payload**

```json
{
  "type": "CHAT_CREATED",
  "payload": {
    "chatId": "550e8400-e29b-41d4-a716-446655440000",
    "name": "Development Team",
    "type": "GROUP",
    "memberIds": [
      "01912345-6789-7abc-8def-012345678901",
      "01912345-6789-7abc-8def-012345678902"
    ]
  }
}
```

### Chat deleted

**Destinations**

```text
/topic/chat/{chatId}
/topic/user/{userId}/chats
```

The event is published to the chat topic and to the chat list topics of the relevant recipients.

**Payload**

```json
{
  "type": "CHAT_DELETED",
  "payload": {
    "chatId": "550e8400-e29b-41d4-a716-446655440000"
  }
}
```

### Chat renamed

**Destination**

```text
/topic/chat/{chatId}
```

The event is also published to the relevant users' chat list topics.

**Payload**

```json
{
  "type": "CHAT_RENAMED",
  "payload": {
    "chatId": "550e8400-e29b-41d4-a716-446655440000",
    "oldName": "Old name",
    "newName": "New name"
  }
}
```

### Chat member added

**Destination**

```text
/topic/chat/{chatId}
```

The event is also published to the affected user's chat list topic.

**Payload**

```json
{
  "type": "CHAT_MEMBER_ADDED",
  "payload": {
    "chatId": "550e8400-e29b-41d4-a716-446655440000",
    "userId": "01912345-6789-7abc-8def-012345678902",
    "username": "Jane"
  }
}
```

### Chat member removed

**Destination**

```text
/topic/chat/{chatId}
```

The event is also published to the affected user's chat list topic.

**Payload**

```json
{
  "type": "CHAT_MEMBER_REMOVED",
  "payload": {
    "chatId": "550e8400-e29b-41d4-a716-446655440000",
    "userId": "01912345-6789-7abc-8def-012345678902"
  }
}
```

### Chat member left

**Destination**

```text
/topic/chat/{chatId}
```

The event is also published to the affected user's chat list topic.

**Payload**

```json
{
  "type": "CHAT_MEMBER_LEFT",
  "payload": {
    "chatId": "550e8400-e29b-41d4-a716-446655440000",
    "userId": "01912345-6789-7abc-8def-012345678902"
  }
}
```

## Presence events

Presence messages are published directly to:

```text
/topic/presence/user/{userId}
```

Unlike chat events, presence messages are not wrapped in the `WebSocketEvent` envelope.

### User online

```json
{
  "userId": "01912345-6789-7abc-8def-012345678901",
  "online": true
}
```

### User offline

```json
{
  "userId": "01912345-6789-7abc-8def-012345678901",
  "online": false
}
```

The backend publishes `online: true` when a user establishes their first active WebSocket session.

When a user disconnects:
- The disconnected session is removed.
- If other sessions belonging to the same user remain, no offline event is published.
- If the disconnected session was the user's last active session, `online: false` is published.

This prevents a user from appearing offline when they still have another active connection.

## Error handling

The backend sends supported WebSocket errors to:

```text
/user/queue/errors
```

The response format is:

```json
{
  "message": "Error description"
}
```

The current `WebSocketExceptionHandler` handles:

- `MethodArgumentNotValidException` — validation errors.
- `ForbiddenException` — authorization errors.

For validation errors, the handler uses the first field validation error when available. Otherwise, it returns a generic validation message.

### Important limitations

Not every WebSocket failure is converted into a message on `/user/queue/errors`.

- Authentication failures during `CONNECT` are raised by `JwtChannelInterceptor`.
- Unsupported or unauthorized `SUBSCRIBE` destinations are silently rejected by returning `null` from the inbound interceptor.
- Exceptions not explicitly handled by `WebSocketExceptionHandler` are not guaranteed to be delivered to the error queue.

Clients should therefore handle connection failures and rejected subscriptions separately from application-level error messages.

## Authorization rules

The following table summarizes the subscription access rules.

| Destination | Access rule |
|---|---|
| `/topic/chat/{chatId}` | User must participate in the chat |
| `/topic/user/{userId}/chats` | User can subscribe only to their own destination |
| `/topic/presence/user/{userId}` | Another user with an existing private chat |
| `/app/presence/user/{userId}` | Another user with an existing private chat |
| `/user/queue/errors` | Authenticated user |
| Any unsupported destination | Rejected |

The backend does not expose public chat event topics.

## Client integration notes

A typical client connection flow:

1. Create a WebSocket connection to `/ws`.
2. Send a STOMP `CONNECT` frame with the access token.
3. Wait for successful STOMP connection.
4. Subscribe to the user's chat list topic.
5. Subscribe to relevant chat topics.
6. Subscribe to `/user/queue/errors`.
7. Subscribe to presence update topics and request initial presence status when needed.

Example destinations:

```text
/topic/user/{currentUserId}/chats
/topic/chat/{chatId}
/user/queue/errors
/topic/presence/user/{targetUserId}
/app/presence/user/{targetUserId}
```

The client should:
- Reconnect when the connection is lost.
- Authenticate each new STOMP connection with a valid access token.
- Re-establish subscriptions after reconnecting.
- Handle rejected subscriptions and connection errors.
- Use REST endpoints to retrieve authoritative chat and message state when needed.

## Broker limitations

The WebSocket layer currently uses Spring's in-memory STOMP
simple broker.

Consequently:
- Messages are not persisted by the broker.
- Events published while a client is disconnected are not automatically replayed.
- Broker subscriptions are local to the application instance.
- The simple broker does not provide durable subscriptions or cross-instance message distribution.

The REST API and database remain the source of truth for chat and message history.

## Related documentation

- `README.md` — project overview and setup.
- `API.md` — REST API documentation.
- `WEBSOCKET.md` — WebSocket and STOMP API.