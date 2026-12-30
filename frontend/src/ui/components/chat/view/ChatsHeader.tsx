type Props = {
  onProfile(): void;
  onLogout(): void;
  onNotificationSettings(): void;
  onNewGroup(): void;
  onNewPrivate(): void;
};

export default function ChatsHeader({
  onProfile,
  onLogout,
  onNotificationSettings,
  onNewGroup,
  onNewPrivate,
}: Props) {
  return (
    <header className="chats-header">
      <div className="chats-header-actions">
        <button
          type="button"
          className="chats-header-icon"
          onClick={onNewPrivate}
          aria-label="New chat"
          title="New chat"
        >
          <svg viewBox="0 0 24 24" aria-hidden="true">
            <path d="M20 11.5a7.5 7.5 0 0 1-7.5 7.5H5l1.8-3.2A7.5 7.5 0 1 1 20 11.5Z" />
            <path d="M9 11h6M12 8v6" />
          </svg>
        </button>

        <button
          type="button"
          className="chats-header-icon"
          onClick={onNewGroup}
          aria-label="New group"
          title="New group"
        >
          <svg viewBox="0 0 24 24" aria-hidden="true">
            {/* Головы */}
            <circle cx="12" cy="6.5" r="2.5" />
            <circle cx="5" cy="9" r="2" />
            <circle cx="19" cy="9" r="2" />

            {/* Центральный силуэт */}
            <path d="M7.5 19v-1.5a4.5 4.5 0 0 1 9 0V19h-9Z" />

            {/* Левый силуэт */}
            <path d="M2 19v-1.5a3 3 0 0 1 4.5-2.6" />

            {/* Правый силуэт */}
            <path d="M22 19v-1.5a3 3 0 0 0-4.5-2.6" />
          </svg>
        </button>
      </div>

      <div className="chats-header-actions">

        <button
          type="button"
          className="chats-header-icon"
          onClick={onNotificationSettings}
          aria-label="Settings"
          title="Settings"
        >
          <svg viewBox="0 0 24 24" aria-hidden="true">
            <path
              d="
    M9.8 2.5
    H14.2
    L15.1 6.1
    L17.2 7.3
    L20.6 5.9
    L22.8 9.8
    L20.1 12
    L22.8 14.2
    L20.6 18.1
    L17.2 16.7
    L15.1 17.9
    L14.2 21.5
    H9.8
    L8.9 17.9
    L6.8 16.7
    L3.4 18.1
    L1.2 14.2
    L3.9 12
    L1.2 9.8
    L3.4 5.9
    L6.8 7.3
    L8.9 6.1
    Z
  "
            />
            <circle cx="12" cy="12" r="3.5" />
          </svg>
        </button>

        <button
          type="button"
          className="chats-header-icon"
          onClick={onProfile}
          aria-label="Profile"
          title="Profile"
        >
          <svg viewBox="0 0 24 24" aria-hidden="true">
            <circle cx="12" cy="8" r="4" />
            <path d="M4 21a8 8 0 0 1 16 0" />
          </svg>
        </button>

        <button
          type="button"
          className="chats-header-icon"
          onClick={onLogout}
          aria-label="Logout"
          title="Logout"
        >
          <svg viewBox="0 0 24 24" aria-hidden="true">
            <path d="M10 17l5-5-5-5" />
            <path d="M15 12H3" />
            <path d="M12 3h6a2 2 0 0 1 2 2v14a2 2 0 0 1-2 2h-6" />
          </svg>
        </button>
      </div>
    </header>
  );
}
