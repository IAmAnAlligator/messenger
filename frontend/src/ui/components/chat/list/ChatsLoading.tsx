export default function ChatsLoading() {
  return (
    <div className="chats-loading" role="status" aria-label="Loading chats">
      <span className="chats-loading-square square-1" />
      <span className="chats-loading-square square-2" />
      <span className="chats-loading-square square-3" />
    </div>
  );
}