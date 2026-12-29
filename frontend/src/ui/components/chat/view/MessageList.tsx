
import {
  useCallback,
  useEffect,
  useLayoutEffect,
  useRef,
  useState,
} from "react";

import MessageItem from "./MessageItem";

import type { MessageDto } from "../../../../types/message";

import "../../../styles/chatPage.css";

type Props = {
  loading: boolean;
  loadingMore: boolean;
  hasMore: boolean;
  messages: MessageDto[];
  currentUserId: string;
  currentUserLastReadMessageId: string | null;
  isMessageReadByOtherUser(messageId: string): boolean;
  onDelete(id: string): void;
  onUserProfile(userId: string): void;
  onLoadMore(): void | Promise<void>;
  onReadUpTo(messageId: string): void;
};

type ScrollAnchor = {
  messageId: string;
  offset: number;
};

const BOTTOM_THRESHOLD = 100;
const TOP_THRESHOLD = 20;

export default function MessageList({
  loading,
  loadingMore,
  hasMore,
  messages,
  currentUserId,
  currentUserLastReadMessageId,
  isMessageReadByOtherUser,
  onDelete,
  onUserProfile,
  onLoadMore,
  onReadUpTo,
}: Props) {
  const containerRef = useRef<HTMLDivElement>(null);

  const initialized = useRef(false);

  const previousLastMessageId = useRef<string | null>(null);

  const previousMessagesLength = useRef(0);

  const isNearBottomRef = useRef(true);

  // Сохраняет намерение оставаться внизу во время изменения размеров сообщений.
  const shouldStickToBottomRef = useRef(true);

  // Отличаем пользовательскую прокрутку от программных изменений scrollTop.
  const userScrollIntentRef = useRef(false);

  // Активный кадр анимации прокрутки к последнему сообщению.
  const smoothScrollFrameRef = useRef<number | null>(null);

  const loadingMoreRef = useRef(false);

  const scrollAnchorRef = useRef<ScrollAnchor | null>(null);

  const observedMessagesRef = useRef(new Set<Element>());

  const lastSentReadMessageId = useRef<string | null>(
    currentUserLastReadMessageId,
  );

  const [newMessagesCount, setNewMessagesCount] = useState(0);

  // --------------------------------------------------
  // Scroll anchor
  // --------------------------------------------------

  const captureScrollAnchor = useCallback((): ScrollAnchor | null => {
    const container = containerRef.current;

    if (!container) return null;

    const containerRect = container.getBoundingClientRect();

    const elements =
      container.querySelectorAll<HTMLElement>("[data-message-id]");

    for (const element of elements) {
      const rect = element.getBoundingClientRect();

      if (
        rect.bottom > containerRect.top &&
        rect.top < containerRect.bottom
      ) {
        const messageId = element.dataset.messageId;

        if (!messageId) continue;

        return {
          messageId,
          offset: rect.top - containerRect.top,
        };
      }
    }

    return null;
  }, []);

  const restoreScrollAnchor = useCallback((anchor: ScrollAnchor): void => {
    const container = containerRef.current;

    if (!container) return;

    const elements =
      container.querySelectorAll<HTMLElement>("[data-message-id]");

    const target = Array.from(elements).find(
      (element) => element.dataset.messageId === anchor.messageId,
    );

    if (!target) return;

    const containerRect = container.getBoundingClientRect();
    const targetRect = target.getBoundingClientRect();

    const currentOffset = targetRect.top - containerRect.top;

    container.scrollTop += currentOffset - anchor.offset;
  }, []);

  // --------------------------------------------------
  // Scroll helpers
  // --------------------------------------------------

  const updateNearBottom = useCallback(() => {
    const container = containerRef.current;

    if (!container) return;

    const distanceFromBottom =
      container.scrollHeight - container.clientHeight - container.scrollTop;

    isNearBottomRef.current = distanceFromBottom <= BOTTOM_THRESHOLD;

    if (isNearBottomRef.current) {
      setNewMessagesCount(0);
    }
  }, []);

  const cancelSmoothScroll = useCallback(() => {
    if (smoothScrollFrameRef.current !== null) {
      cancelAnimationFrame(smoothScrollFrameRef.current);
      smoothScrollFrameRef.current = null;
    }
  }, []);

  const scrollToBottom = useCallback(
    (behavior: ScrollBehavior = "smooth") => {
      const container = containerRef.current;

      if (!container) return;

      cancelSmoothScroll();

      isNearBottomRef.current = true;
      shouldStickToBottomRef.current = true;
      setNewMessagesCount(0);

      if (behavior === "auto" || behavior === "instant") {
        container.scrollTop = container.scrollHeight;
        scrollAnchorRef.current = captureScrollAnchor();
        return;
      }

      const startTop = container.scrollTop;
      const startTime = performance.now();
      const duration = 600;

      const animate = (now: number) => {
        const currentContainer = containerRef.current;

        if (!currentContainer) {
          smoothScrollFrameRef.current = null;
          return;
        }

        const progress = Math.min((now - startTime) / duration, 1);
        const easedProgress = 1 - Math.pow(1 - progress, 3);
        const targetTop = Math.max(
          0,
          currentContainer.scrollHeight - currentContainer.clientHeight,
        );

        // Цель пересчитывается на каждом кадре: высота сообщения
        // может измениться во время анимации (например, при загрузке медиа).
        currentContainer.scrollTop =
          startTop + (targetTop - startTop) * easedProgress;

        if (progress < 1) {
          smoothScrollFrameRef.current = requestAnimationFrame(animate);
        } else {
          currentContainer.scrollTop = Math.max(
            0,
            currentContainer.scrollHeight - currentContainer.clientHeight,
          );
          smoothScrollFrameRef.current = null;
          updateNearBottom();
          scrollAnchorRef.current = captureScrollAnchor();
        }
      };

      smoothScrollFrameRef.current = requestAnimationFrame(animate);
    },
    [cancelSmoothScroll, captureScrollAnchor, updateNearBottom],
  );

  // --------------------------------------------------
  // Read messages
  // --------------------------------------------------

  const markVisibleMessagesAsRead = useCallback(() => {
    const container = containerRef.current;

    if (!container || messages.length === 0) return;

    const containerRect = container.getBoundingClientRect();

    const elements =
      container.querySelectorAll<HTMLElement>("[data-message-id]");

    const messageIndexes = new Map<string, number>();

    messages.forEach((message, index) => {
      messageIndexes.set(message.id, index);
    });

    let lastVisibleIncomingIndex = -1;

    elements.forEach((element) => {
      const rect = element.getBoundingClientRect();

      const isVisible =
        rect.bottom > containerRect.top &&
        rect.top < containerRect.bottom;

      if (!isVisible) return;

      const id = element.dataset.messageId;

      if (!id) return;

      const messageIndex = messageIndexes.get(id);

      if (messageIndex === undefined) return;

      const message = messages[messageIndex];

      if (message.sender.id === currentUserId) return;

      if (messageIndex > lastVisibleIncomingIndex) {
        lastVisibleIncomingIndex = messageIndex;
      }
    });

    if (lastVisibleIncomingIndex === -1) return;

    const lastVisibleIncomingId = messages[lastVisibleIncomingIndex].id;

    const lastSentIndex =
      lastSentReadMessageId.current === null
        ? -1
        : (messageIndexes.get(lastSentReadMessageId.current) ?? -1);

    if (
      lastSentIndex !== -1 &&
      lastVisibleIncomingIndex <= lastSentIndex
    ) {
      return;
    }

    lastSentReadMessageId.current = lastVisibleIncomingId;

    onReadUpTo(lastVisibleIncomingId);
  }, [messages, currentUserId, onReadUpTo]);

  // --------------------------------------------------
  // Reset state when loading another chat
  // --------------------------------------------------

  useLayoutEffect(() => {
    if (!loading) return;

    initialized.current = false;

    previousLastMessageId.current = null;

    previousMessagesLength.current = 0;

    isNearBottomRef.current = true;
    shouldStickToBottomRef.current = true;
    userScrollIntentRef.current = false;

    loadingMoreRef.current = false;

    scrollAnchorRef.current = null;

    lastSentReadMessageId.current = currentUserLastReadMessageId;

    setNewMessagesCount(0);
  }, [loading, currentUserLastReadMessageId]);

  // --------------------------------------------------
  // ResizeObserver + MutationObserver
  // --------------------------------------------------

  useLayoutEffect(() => {
    if (loading) return;

    const container = containerRef.current;

    if (!container) return;

    const resizeObserver = new ResizeObserver(() => {
      if (!initialized.current) return;

      if (shouldStickToBottomRef.current) {
        // Во время плавной прокрутки позицию обновляет сама анимация.
        // Вне анимации удерживаем нижнюю границу при изменении размеров.
        if (smoothScrollFrameRef.current === null) {
          container.scrollTop = container.scrollHeight;
        }
      } else {
        // Если пользователь читает историю — сохраняем видимый якорь.
        const anchor = scrollAnchorRef.current;
        if (anchor) restoreScrollAnchor(anchor);
      }

      scrollAnchorRef.current = captureScrollAnchor();
    });

    // Отслеживаем изменение размеров области прокрутки.
    resizeObserver.observe(container);

    const observeMessages = () => {
      const elements =
        container.querySelectorAll<HTMLElement>("[data-message-id]");

      elements.forEach((element) => {
        if (observedMessagesRef.current.has(element)) return;

        observedMessagesRef.current.add(element);
        resizeObserver.observe(element);
      });
    };

    observeMessages();

    const mutationObserver = new MutationObserver(() => {
      observeMessages();
    });

    mutationObserver.observe(container, {
      childList: true,
    });

    return () => {
      mutationObserver.disconnect();
      resizeObserver.disconnect();
      observedMessagesRef.current.clear();
    };
  }, [loading, captureScrollAnchor, restoreScrollAnchor]);

  // --------------------------------------------------
  // Initial positioning and message updates
  // --------------------------------------------------

  useLayoutEffect(() => {
    if (loading) return;

    const container = containerRef.current;

    if (!container) return;

    const lastMessage =
      messages.length > 0 ? messages[messages.length - 1] : null;

    // Initial positioning: wait for the first messages.
    if (!initialized.current) {

      if (messages.length === 0) {
        container.scrollTop = 0;
        return;
      }

      shouldStickToBottomRef.current = true;
      container.scrollTop = container.scrollHeight;

      updateNearBottom();

      scrollAnchorRef.current = captureScrollAnchor();

      initialized.current = true;

      previousMessagesLength.current = messages.length;

      previousLastMessageId.current = lastMessage?.id ?? null;

      requestAnimationFrame(() => {
        const currentContainer = containerRef.current;

        if (!currentContainer) return;

        currentContainer.scrollTop = currentContainer.scrollHeight;

        updateNearBottom();

        scrollAnchorRef.current = captureScrollAnchor();

        markVisibleMessagesAsRead();
      });

      return;
    }

    // Preserve position when older messages are loaded.
    if (
      loadingMoreRef.current &&
      messages.length > previousMessagesLength.current
    ) {
      const anchor = scrollAnchorRef.current;

      if (anchor) {
        restoreScrollAnchor(anchor);
      }

      loadingMoreRef.current = false;

      previousMessagesLength.current = messages.length;

      previousLastMessageId.current = lastMessage?.id ?? null;

      requestAnimationFrame(() => {
        updateNearBottom();

        scrollAnchorRef.current = captureScrollAnchor();

        markVisibleMessagesAsRead();
      });

      return;
    }

    if (!lastMessage) {
      previousLastMessageId.current = null;
      previousMessagesLength.current = 0;
      return;
    }

    const previousLastIndex =
      previousLastMessageId.current === null
        ? -1
        : messages.findIndex(
            (message) => message.id === previousLastMessageId.current,
          );

    const hasNewMessages =
      previousLastMessageId.current !== null &&
      previousLastIndex !== -1 &&
      previousLastIndex < messages.length - 1;

    if (hasNewMessages) {
      const appendedMessages = messages.slice(previousLastIndex + 1);

      const hasOwnMessages = appendedMessages.some(
        (message) => message.sender.id === currentUserId,
      );

      const incomingMessagesCount = appendedMessages.filter(
        (message) => message.sender.id !== currentUserId,
      ).length;

      if (hasOwnMessages || shouldStickToBottomRef.current) {
        // Собственное сообщение всегда приводит к прокрутке вниз.
        // Входящее сообщение — если включено удержание нижней границы.
        scrollToBottom();
      } else if (incomingMessagesCount > 0) {
        // Пользователь читает историю: сохраняем позицию и показываем счётчик.
        setNewMessagesCount((count) => count + incomingMessagesCount);
      }
    }

    previousLastMessageId.current = lastMessage.id;

    previousMessagesLength.current = messages.length;

    requestAnimationFrame(() => {
      markVisibleMessagesAsRead();
    });
  }, [
    loading,
    messages,
    currentUserId,
    scrollToBottom,
    updateNearBottom,
    captureScrollAnchor,
    restoreScrollAnchor,
    markVisibleMessagesAsRead,
  ]);

  // --------------------------------------------------
  // Loading older messages
  // --------------------------------------------------

  useEffect(() => {
    if (
      !loadingMore &&
      loadingMoreRef.current &&
      messages.length <= previousMessagesLength.current
    ) {
      loadingMoreRef.current = false;
    }
  }, [loadingMore, messages.length]);

  // --------------------------------------------------
  // Scroll event
  // --------------------------------------------------

  useEffect(() => {
    if (loading) return;

    const container = containerRef.current;

    if (!container) return;

    const handleScroll = () => {
      updateNearBottom();

      // Изменяем режим удержания только после пользовательского действия.
      // ResizeObserver и программная прокрутка не должны сбрасывать этот режим.
      if (userScrollIntentRef.current) {
        shouldStickToBottomRef.current = isNearBottomRef.current;
        userScrollIntentRef.current = false;
      }

      scrollAnchorRef.current = captureScrollAnchor();

      if (
        container.scrollTop <= TOP_THRESHOLD &&
        hasMore &&
        !loadingMore &&
        !loadingMoreRef.current &&
        messages.length > 0
      ) {
        previousMessagesLength.current = messages.length;

        loadingMoreRef.current = true;

        void onLoadMore();
      }

      markVisibleMessagesAsRead();
    };

    const handleWheel = (event: WheelEvent) => {
      cancelSmoothScroll();
      userScrollIntentRef.current = true;

      // Движение вверх означает, что пользователь покинул нижнюю границу.
      if (event.deltaY < 0) {
        shouldStickToBottomRef.current = false;
      }

      // Если прокрутки не произошло (например, достигнута граница),
      // не оставляем признак пользовательского действия для будущих событий.
      requestAnimationFrame(() => {
        userScrollIntentRef.current = false;
      });
    };

    container.addEventListener("scroll", handleScroll, {
      passive: true,
    });
    container.addEventListener("wheel", handleWheel, {
      passive: true,
    });

    return () => {
      container.removeEventListener("scroll", handleScroll);
      container.removeEventListener("wheel", handleWheel);
    };
  }, [
    loading,
    hasMore,
    loadingMore,
    messages.length,
    onLoadMore,
    updateNearBottom,
    captureScrollAnchor,
    markVisibleMessagesAsRead,
    cancelSmoothScroll,
  ]);

  useEffect(() => {
    return () => {
      cancelSmoothScroll();
    };
  }, [cancelSmoothScroll]);

  // --------------------------------------------------
  // Render
  // --------------------------------------------------

  if (loading) {
    return <div className="messages">Loading...</div>;
  }

  return (
    <div className="messages" ref={containerRef}>
      {loadingMore && hasMore && (
        <div className="messages-loader">Loading...</div>
      )}

      {messages.map((message) => {
        const isOwnMessage = message.sender.id === currentUserId;

        const isRead =
          isOwnMessage && isMessageReadByOtherUser(message.id);

        return (
          <div
            key={message.id}
            data-message-id={message.id}
            className="message-container"
          >
            <MessageItem
              message={message}
              onDelete={onDelete}
              onUserProfile={onUserProfile}
              isRead={isRead}
            />
          </div>
        );
      })}

      {newMessagesCount > 0 && (
        <button
          type="button"
          className="new-messages-button"
          onClick={() => scrollToBottom()}
        >
          {newMessagesCount} new{" "}
          {newMessagesCount === 1 ? "message" : "messages"} ↓
        </button>
      )}
    </div>
  );
}