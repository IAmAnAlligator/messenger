import { useCallback, useEffect, useRef, useState } from "react";

import { api } from "../api/client";

import type { UserDto } from "../types/user";

import { useChatsContext } from "../contexts/ChatsContext";

export type LastMessageAttachmentDto = {
  contentType: string;
};

export type LastMessageStatus = "NONE" | "SENT" | "READ";

export type ChatMemberDto = {
  user: UserDto;

  chatRole: "ADMIN" | "MEMBER";

  joinedAt: string;
};

export type ChatDto = {
  id: string;
  name: string;
  type: "PRIVATE" | "GROUP";
  members: ChatMemberDto[];
  createdAt: string;
  lastMessageAt: string | null;
  lastMessage: LastMessageDto | null;
  unreadCount: number;
  lastMessageStatus: LastMessageStatus;
};

export type LastMessageDto = {
  id: string;
  sender: UserDto;
  content: string | null;
  createdAt: string;
  attachment: LastMessageAttachmentDto | null;
};

type ChatCursor = {
  cursorTime: string;
  cursorId: string;
};

type ChatPageResponse = {
  content: ChatDto[];
  nextCursor: ChatCursor | null;
  hasNext: boolean;
};

const PAGE_SIZE = 15;

function mergeChats(oldChats: ChatDto[], newChats: ChatDto[]): ChatDto[] {
  const ids = new Set(oldChats.map((chat) => chat.id));

  return [...oldChats, ...newChats.filter((chat) => !ids.has(chat.id))];
}

export function useChats() {
  const { chatEventsVersion } = useChatsContext();

  const [chats, setChats] = useState<ChatDto[]>([]);

  const [loading, setLoading] = useState(true);

  const [loadingMore, setLoadingMore] = useState(false);

  const [hasNext, setHasNext] = useState(false);

  const [cursor, setCursor] = useState<ChatCursor | null>(null);

  const loadingMoreRef = useRef(false);

  const loadChats = useCallback(async () => {
    try {
      setLoading(true);

      const response = await api.get<ChatPageResponse>("/chats", {
        params: {
          limit: PAGE_SIZE,
        },
      });

      console.log(
        "[CHATS] API response",
        response.status,
        response.data.content,
      );

      setChats(response.data.content);

      setCursor(response.data.nextCursor);

      setHasNext(response.data.hasNext);
    } catch (error) {
      console.error("[CHATS] Failed to reload chat list", error);

      setChats([]);

      setCursor(null);

      setHasNext(false);
    } finally {
      setLoading(false);
    }
  }, []);

  const loadMore = useCallback(async () => {
    if (!hasNext || !cursor || loadingMoreRef.current) {
      return;
    }

    loadingMoreRef.current = true;

    setLoadingMore(true);

    try {
      const response = await api.get<ChatPageResponse>("/chats", {
        params: {
          cursorTime: cursor.cursorTime,
          cursorId: cursor.cursorId,
          limit: PAGE_SIZE,
        },
      });

      setChats((previous) => mergeChats(previous, response.data.content));

      setCursor(response.data.nextCursor);

      setHasNext(response.data.hasNext);
    } catch (error) {
      console.error("Failed to load more chats:", error);
    } finally {
      loadingMoreRef.current = false;

      setLoadingMore(false);
    }
  }, [cursor, hasNext]);

  useEffect(() => {
    console.log("[CHATS] Reloading chat list", chatEventsVersion);

    void loadChats();
  }, [loadChats, chatEventsVersion]);

  return {
    chats,
    loading,
    loadingMore,
    hasNext,
    loadMore,
  };
}