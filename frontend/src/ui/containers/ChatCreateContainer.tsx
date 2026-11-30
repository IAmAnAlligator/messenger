import { useNavigate } from "react-router-dom";

import { useChatCreate } from "../../hooks/useChatCreate";

import ChatTypeSelector from "../components/chat/create/ChatTypeSelector";
import ChatNameInput from "../components/chat/create/ChatNameInput";
import UserSearch from "../components/chat/create/UserSearch";
import SelectedUsers from "../components/chat/create/SelectedUsers";

export default function ChatCreateContainer() {
  const navigate = useNavigate();

  const chat = useChatCreate();

  const canCreateGroup =
    chat.type === "GROUP" &&
    chat.selectedUsers.length >= 2 &&
    chat.name.trim().length > 0;

  console.log("Chat type:", chat.type);
  console.log("Selected users count:", chat.selectedUsers.length);
  console.log("Selected users:", chat.selectedUsers);
  console.log("Group name:", chat.name);
  console.log("Can create group:", canCreateGroup);

  async function submit() {
    console.log("Create group clicked");
    console.log("Selected users:", chat.selectedUsers);

    await chat.createChat();

    navigate("/chats");
  }

  return (
    <div>
      <button onClick={() => navigate("/chats")}>
        Back
      </button>

      <h2>Create chat</h2>

      <ChatTypeSelector
        value={chat.type}
        onChange={chat.setType}
      />

      {chat.type === "GROUP" && (
        <ChatNameInput
          value={chat.name}
          onChange={chat.setName}
        />
      )}

      <UserSearch
        value={chat.search}
        users={chat.users}
        loading={chat.searchLoading}
        onChange={chat.setSearch}
        onSelect={chat.addUser}
      />

      <SelectedUsers
        users={chat.selectedUsers}
        onRemove={chat.removeUser}
      />

      <p>
        Selected members: {chat.selectedUsers.length}
      </p>

      <button
        type="button"
        disabled={!canCreateGroup}
        onClick={submit}
      >
        Create group
      </button>
    </div>
  );
}