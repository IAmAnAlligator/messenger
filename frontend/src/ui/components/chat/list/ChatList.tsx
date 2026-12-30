import { useEffect, useRef } from "react";

import type { ChatDto } from "../../../../hooks/useChats";

import { useAuth } from "../../../../contexts/AuthContext";

import { getFileIcon } from "../../../../utils/fileUtils";

import ChatsLoading from "./ChatsLoading";

type Props = {
  chats: ChatDto[];

  getName(chat: ChatDto): string;

  isUserOnline(chat: ChatDto): boolean;

  onOpen(chatId: string): void;

  hasNext: boolean;

  loadingMore: boolean;

  loadMore(): void;
};

export default function ChatList({
  chats,
  getName,
  isUserOnline,
  onOpen,
  hasNext,
  loadingMore,
  loadMore,
}: Props) {
  const { user } = useAuth();

  const sentinelRef = useRef<HTMLDivElement>(null);

  const loadingMoreRef = useRef(false);

  useEffect(() => {
    loadingMoreRef.current = loadingMore;
  }, [loadingMore]);

  useEffect(() => {
    const sentinel = sentinelRef.current;

    if (!sentinel || !hasNext) {
      return;
    }

    const scrollContainer = sentinel.closest(".chat-list-container");

    if (!scrollContainer) {
      console.error("[CHATS] Scroll container not found");
      return;
    }

    const observer = new IntersectionObserver(
      (entries) => {
        const entry = entries[0];

        if (
          entry.isIntersecting &&
          !loadingMoreRef.current
        ) {
          loadMore();
        }
      },
      {
        root: scrollContainer,
        rootMargin: "0px 0px 150px 0px",
        threshold: 0,
      },
    );

    observer.observe(sentinel);

    return () => observer.disconnect();
  }, [hasNext, loadMore]);

  function formatLastMessage(chat: ChatDto): string {
    if (!chat.lastMessage) {
      return "";
    }

    const prefix =
      chat.lastMessage.sender.id === user?.id
        ? "you: "
        : `${chat.lastMessage.sender.username}: `;

    if (chat.lastMessage.content === null) {
      const contentType = chat.lastMessage.attachment?.contentType ?? "";

      return `${prefix}${getFileIcon(contentType)}`;
    }

    const preview =
      chat.lastMessage.content.length > 15
        ? `${chat.lastMessage.content.slice(0, 15)}...`
        : chat.lastMessage.content;

    return `${prefix}${preview}`;
  }

  function formatLastMessageDate(chat: ChatDto): string {
    if (!chat.lastMessage) {
      return "";
    }

    return new Date(chat.lastMessage.createdAt).toLocaleString("en-US", {
      weekday: "short",
      month: "short",
      day: "numeric",
      hour: "2-digit",
      minute: "2-digit",
      hour12: false,
    });
  }

  function getLastMessageStatus(chat: ChatDto): string | null {
    if (!chat.lastMessage) {
      return null;
    }

    if (chat.lastMessage.sender.id !== user?.id) {
      return null;
    }

    if (chat.lastMessageStatus === "READ") {
      return "✓✓";
    }

    if (chat.lastMessageStatus === "SENT") {
      return "✓";
    }

    return null;
  }

  return (
    <div className="chat-list">
      {chats.map((chat) => {
        const status = getLastMessageStatus(chat);

        const showOnline = chat.type === "PRIVATE" && isUserOnline(chat);

        return (
          <div
            key={chat.id}
            className="chat-item"
            onClick={() => onOpen(chat.id)}
          >
            <div className="chat-info">
              <div className="chat-name-container">
                <div className="chat-name-info">
                  {showOnline && (
                    <div className="chat-online-status">
                      <span className="chat-online-status-dot" />
                      <span>online</span>
                    </div>
                  )}

                  <span className="chat-name">{getName(chat)}</span>
                </div>

                {chat.unreadCount > 0 && (
                  <span className="chat-unread-badge">
                    {chat.unreadCount}
                  </span>
                )}
              </div>

              {chat.lastMessage && (
                <>
                  <div className="chat-last-message">
                    {formatLastMessage(chat)}
                  </div>

                  <div className="chat-message-date">
                    {formatLastMessageDate(chat)}
                  </div>
                </>
              )}

              {status && (
                <div
                  className={
                    chat.lastMessageStatus === "READ"
                      ? "chat-message-status chat-message-status-read"
                      : "chat-message-status"
                  }
                >
                  {status}
                </div>
              )}
            </div>
          </div>
        );
      })}

      {hasNext && (
        <div
          ref={sentinelRef}
          className="chat-list-sentinel"
          aria-label="Loading more chats"
        >
          {loadingMore && <ChatsLoading />}
        </div>
      )}
    </div>
  );
}