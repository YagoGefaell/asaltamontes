import "./Messages.css";
import { useEffect, useRef, useState, useContext, useCallback } from "react";
import { useLocation, useNavigate } from "react-router-dom";
import { useTranslation } from "react-i18next";
import i18n from "../../i18n/index.js";
import { useAuth } from "../../features/auth/hooks/useAuth";
import { useVisualViewport } from "../../hooks/useVisualViewport";
import { formatters } from "../../utils/helpers";
import { formatChatListTime } from "../../features/messages/utils/messageDates";
import ConfirmSheet from "../../shared/ui/ConfirmSheet";
import { deleteMessageRequest, getGroupDetailsRequest } from "../../features/messages/services/messages.service";
import ConversationsPane from "./components/ConversationsPanel";
import ChatPane from "./components/ChatPanel";
import GroupCreatorPanel from "./components/GroupCreatorPanel";
import GroupInfoPanel from "./components/GroupInfoPanel";
import RequestsPane from "./components/RequestsPanel";
import { blockUserRequest } from "../../features/users/services/users.service";

import { ConversationsContext } from "../../features/messages/hooks/conversations.context";
import useBack from "../../shared/hooks/useBack";
import { canGoBackInApp, goBackInApp } from "../../shared/hooks/canGoBackInApp";
import { reportPath } from "../../features/reports/utils/reportPath";

// T37: with "Solo la moderación puede escribir" on, the composer gives way to who still writes
const LOCKED_KEY = { COMMUNITY: "lockedCommunity", EVENT: "lockedEvent" };
const PUSH_LINK_WAIT_MS = 6000;
// T130 (D-083): her request waits for the other one, after her one message (the server's 403 says the same)
// The server sends it in Spanish until it speaks her language (T131c): it is not shown twice in either language
const AWAITING_SERVER_TEXT = "Podrás escribir más cuando acepte tu mensaje.";
const sameId = (a, b) => String(a) === String(b);
const OPEN_TO_ALL = { canWrite: true, lockedText: "" };
const writeAccessOf = (details) => ({
  // An older server sends no canWrite: everybody writes, as before T37
  canWrite: details?.canWrite !== false,
  // T65c: the community chats are archived, read only for everybody
  lockedText: i18n.t(`messages.${details?.archived ? "archived" : LOCKED_KEY[details?.origin?.type] || "lockedGroup"}`),
});

const Messages = () => {
  const { t } = useTranslation();
  const navigate = useNavigate();
  const goBack = useBack("/home");
  const location = useLocation();
  const { currentUser, sendMessage, websocketConnected, websocketStatus } = useAuth();

  const { 
    chats, 
    setChats,
    chatMessages,
    setActiveChatId,
    upsertConversation,
    ensurePrivateConversation,
    createGroupConversation,
    loadConversationMessages,
    loadOlderMessages,
    historyPaging,
    historyError,
    loadingChats, 
    chatsPaging,
    loadMoreChats,
    errorChats,
    chatError,
    clearChatError,
    removedChat,
    clearRemovedChat,
    markMessageDeleted,
    requests = [],
    requestsPaging = {},
    loadMoreRequests,
    requestCount = 0,
    requestFlags = {},
    acceptRequest,
    deleteRequest,
    forgetRequest,
  } = useContext(ConversationsContext);
  // T130: the list of her message requests is open instead of the chat list
  const [showRequests, setShowRequests] = useState(false);
  const [requestBusy, setRequestBusy] = useState(false);
  const [confirmDeleteRequest, setConfirmDeleteRequest] = useState(false);
  const [deleteRequestError, setDeleteRequestError] = useState("");

  const [selectedChat, setSelectedChat] = useState(() => {
    const selectedConversation = location.state?.selectedConversation;

    if (!selectedConversation || selectedConversation.conversationId) {
      return null;
    }

    // T108: a private chat is named by her full name; the username is who the chat is with
    const username = selectedConversation.username
      || selectedConversation.displayName
      || selectedConversation.name
      || i18n.t("messages.user");
    const name = selectedConversation.fullName || selectedConversation.displayName || username;

    return {
      id: null,
      type: "INDIVIDUAL",
      name,
      username,
      avatar: name.trim().charAt(0).toUpperCase() || "?",
      avatarUrl: formatters.avatar(selectedConversation.displayImage || selectedConversation.avatarUrl, name, username),
      unreadCount: 0,
      lastMsg: selectedConversation.lastMessage || i18n.t("messages.startConversation"),
    };
  });
  const [draftMessage, setDraftMessage] = useState("");
  const [sendError, setSendError] = useState(null);
  // Text of the last message sent, to give it back to the input if the server rejects it
  const lastSentRef = useRef(null);
  const [creatingGroup, setCreatingGroup] = useState(false);
  const [isGroupCreatorOpen, setIsGroupCreatorOpen] = useState(false);
  const [isGroupInfoOpen, setIsGroupInfoOpen] = useState(false);

  // Owner or moderator of the community that manages the open chat (T20d): the server says it, with the group details
  const [moderationRole, setModerationRole] = useState(null);
  const [writeAccess, setWriteAccess] = useState(OPEN_TO_ALL);
  const [groupParticipants, setGroupParticipants] = useState(null);
  // T108: the quedada or community the open group belongs to (its subtitle says which quedada)
  const [groupOrigin, setGroupOrigin] = useState(null);
  const [messageToDelete, setMessageToDelete] = useState(null);
  const [deletingMessage, setDeletingMessage] = useState(false);
  const [deleteError, setDeleteError] = useState("");
  const [removedNotice, setRemovedNotice] = useState("");

  const currentMessages = selectedChat ? (chatMessages[selectedChat.id] || []) : [];

  // A chat without id is a new conversation: there is no history to load
  const historyStatus = !selectedChat?.id || historyPaging[selectedChat.id]
    ? "loaded"
    : historyError[selectedChat.id] ? "error" : "loading";

  // Leaving /messages (navbar, logout...) with a chat open: its messages are no longer on screen (BUG-052)
  useEffect(() => () => setActiveChatId(null), [setActiveChatId]);

  // Opened from another screen (community, event, profile): leaving the chat goes back there, not to the chat list.
  // Opened by a link or a notification with no screen of the app before it, there is nowhere to go back to (T71).
  // Coming back from a profile opened in the chat, the entry says where the chat had been opened from.
  const openedFromOutsideRef = useRef(
    Boolean(location.state?.selectedConversation)
      && canGoBackInApp(location)
      && (location.state?.openedFromOutside ?? true)
  );

  // Going to another screen (a profile, the report of a message) from the open chat: the chat is kept in this history
  // entry, so going back reopens it instead of showing the chat list (or leaving to the screen before it)
  const leaveChatTo = useCallback((path) => {
    if (selectedChat) {
      navigate(location.pathname, {
        replace: true,
        state: {
          selectedConversation: selectedChat.id
            ? { conversationId: selectedChat.id, type: selectedChat.type, displayName: selectedChat.name, username: selectedChat.username, displayImage: selectedChat.avatarUrl || null }
            : { displayName: selectedChat.name, username: selectedChat.username, displayImage: selectedChat.avatarUrl || null },
          openedFromOutside: openedFromOutsideRef.current,
        },
      });
    }
    navigate(path);
  }, [navigate, location.pathname, selectedChat]);

  const openProfile = useCallback((username) => {
    if (username) leaveChatTo(`/users/${encodeURIComponent(username)}`);
  }, [leaveChatTo]);

  // T108: the subtitle of a quedada chat opens the quedada; «Volver» comes back to this chat
  const handleOpenChatEvent = useCallback(
    (origin) => leaveChatTo(`/events/${encodeURIComponent(origin.id)}`),
    [leaveChatTo]
  );

  // «Denunciar» of the message menu (T68): the report has its own screen, and «Volver» comes back to this chat
  const handleReportMessage = useCallback((message) => leaveChatTo(reportPath("MESSAGE", message.id)), [leaveChatTo]);

  const handleEnterChat = useCallback(async (chat) => {
    setSelectedChat(chat);
    setActiveChatId(chat.id || null);
    if (chat.id) {
      await loadConversationMessages(chat.id);
    }
  }, [setActiveChatId, loadConversationMessages]);

  const handleOpenUserProfile = useCallback((chat, event = null) => {
    event?.stopPropagation();

    if (!chat || chat.type !== "INDIVIDUAL") return;

    openProfile(chat.username || chat.name);
  }, [openProfile]);

  const handleOpenAuthorProfile = openProfile;

  const selectedChatId = selectedChat?.id;
  const selectedChatIsGroup = selectedChat?.type === "GROUP";
  useEffect(() => {
    setModerationRole(null);
    setWriteAccess(OPEN_TO_ALL);
    setGroupParticipants(null);
    setGroupOrigin(null);
    setMessageToDelete(null);
    if (!selectedChatId || !selectedChatIsGroup) return undefined;

    let cancelled = false;
    getGroupDetailsRequest(selectedChatId, { page: 0, size: 3 })
      .then((details) => {
        if (cancelled) return;
        setModerationRole(details?.canModerateMessages ? (details.moderationRole ?? "MODERATOR") : null);
        setWriteAccess(writeAccessOf(details));
        setGroupOrigin(details?.origin ?? null);
        setGroupParticipants({
          count: details?.participantCount ?? 0,
          names: (details?.participants?.content ?? []).map((p) => (p.fullName || p.username || "").trim().split(" ")[0]),
        });
      })
      .catch(() => {});
    return () => { cancelled = true; };
  }, [selectedChatId, selectedChatIsGroup]);

  // The mode changed while the chat is open (a WRITE_MODE_CHANGED system message arrived): ask again whether she writes
  const lastWriteModeNotice = [...currentMessages].reverse()
    .find((message) => message.systemPayload?.action === "WRITE_MODE_CHANGED")?.id ?? null;
  useEffect(() => {
    if (!lastWriteModeNotice || !selectedChatId || !selectedChatIsGroup) return undefined;
    let cancelled = false;
    getGroupDetailsRequest(selectedChatId, { page: 0, size: 1 })
      .then((details) => { if (!cancelled) setWriteAccess(writeAccessOf(details)); })
      .catch(() => {});
    return () => { cancelled = true; };
  }, [lastWriteModeNotice, selectedChatId, selectedChatIsGroup]);

  const confirmDeleteMessage = useCallback(async () => {
    if (!messageToDelete || !selectedChatId) return;
    setDeletingMessage(true);
    setDeleteError("");
    try {
      await deleteMessageRequest(selectedChatId, messageToDelete.id);
      const reason = messageToDelete.senderUsername === currentUser?.username ? "AUTHOR" : "MODERATION";
      markMessageDeleted?.({ conversationId: selectedChatId, messageId: messageToDelete.id, reason });
      setMessageToDelete(null);
    } catch (error) {
      setDeleteError(error.message);
    } finally {
      setDeletingMessage(false);
    }
  }, [messageToDelete, selectedChatId, markMessageDeleted, currentUser?.username]);


  const handleLeaveChat = useCallback(() => {
    setIsGroupInfoOpen(false);
    if (openedFromOutsideRef.current) {
      // The page unmounts on the way back (and clears the active chat): closing it here would reopen it for a moment
      openedFromOutsideRef.current = false;
      goBackInApp(navigate, location, "/messages");
      return;
    }
    setSelectedChat(null);
    setActiveChatId(null);
    navigate("/messages", { replace: true, state: {} });
  }, [navigate, setActiveChatId, location]);

  useEffect(() => {
    const selectedConversation = location.state?.selectedConversation;

    if (!selectedConversation || selectedChat) return;

    const conversationId = selectedConversation.conversationId;

    if (!conversationId) {
      navigate(location.pathname, { replace: true, state: {} });
      return;
    }

    const existing = chats.find((c) => sameId(c.id, conversationId))
      || requests.find((request) => sameId(request.id, conversationId));
    const targetChat = existing || upsertConversation(selectedConversation);

    if (targetChat) {
      setTimeout(() => {
        handleEnterChat(targetChat);
        navigate(location.pathname, { replace: true, state: {} });
      }, 0);
    }
  }, [
    location.state, 
    chats, 
    requests,
    selectedChat, 
    upsertConversation,
    navigate, 
    location.pathname, 
    handleEnterChat,
  ]);

  // T42c: a push notification opens `/messages?conversation=<id>`. The chat list may not be loaded yet (a window opened
  // by the tap), so it waits for it; the param goes away once used, or after a few seconds if that chat is not in her list
  const conversationParam = new URLSearchParams(location.search).get("conversation");
  useEffect(() => {
    if (!conversationParam) return undefined;
    if (selectedChat && String(selectedChat.id) === conversationParam) {
      navigate(location.pathname, { replace: true, state: {} });
      return undefined;
    }
    // T130: «X quiere hablarte» opens the request the same way
    const target = chats.find((chat) => String(chat.id) === conversationParam)
      || requests.find((request) => String(request.id) === conversationParam);
    if (target) {
      handleEnterChat(target);
      return undefined;
    }
    const giveUp = setTimeout(() => navigate(location.pathname, { replace: true, state: {} }), PUSH_LINK_WAIT_MS);
    return () => clearTimeout(giveUp);
  }, [conversationParam, selectedChat, chats, requests, navigate, location.pathname, handleEnterChat]);

  // T12: the group info changed the name or image, or I left: keep the open chat and the list in step
  const handleGroupChanged = useCallback((details) => {
    const patch = { name: details.name, avatar: details.name.trim().charAt(0).toUpperCase() || "?", avatarUrl: details.imageUrl || null };
    setSelectedChat((prev) => (prev && String(prev.id) === String(details.id) ? { ...prev, ...patch } : prev));
    setChats((prevChats) => prevChats.map((chat) => (String(chat.id) === String(details.id) ? { ...chat, ...patch } : chat)));
  }, [setChats]);

  // T29r: actions of the group info that leave it
  const handleOpenParticipantProfile = openProfile;

  const handleMessageParticipant = useCallback((participant) => {
    const existing = chats.find((chat) => chat.type === "INDIVIDUAL" && (chat.username || chat.name) === participant.username);
    setIsGroupInfoOpen(false);
    if (existing) {
      handleEnterChat(existing);
      return;
    }
    const name = participant.fullName?.trim() || participant.username;
    setSelectedChat({
      id: null,
      type: "INDIVIDUAL",
      name,
      username: participant.username,
      avatar: name.charAt(0).toUpperCase() || "?",
      avatarUrl: formatters.avatar(participant.profilePictureUrl, participant.fullName, participant.username),
      unreadCount: 0,
      lastMsg: i18n.t("messages.startConversation"),
    });
  }, [chats, handleEnterChat]);

  const handleOpenGroupOrigin = useCallback((origin) => {
    navigate(origin.type === "EVENT" ? `/events/${origin.id}` : `/communities/${encodeURIComponent(origin.slug)}`);
  }, [navigate]);

  const handleLeftGroup = useCallback(() => {
    const leftId = selectedChat?.id;
    if (leftId) setChats((prevChats) => prevChats.filter((chat) => String(chat.id) !== String(leftId)));
    handleLeaveChat();
  }, [selectedChat?.id, setChats, handleLeaveChat]);

  // The server removed me from the open chat (expelled, or I left in another session)
  useEffect(() => {
    if (!removedChat) return;
    if (selectedChat?.id && String(selectedChat.id) === String(removedChat.id)) {
      setIsGroupInfoOpen(false);
      setSelectedChat(null);
      navigate("/messages", { replace: true, state: {} });
      setRemovedNotice(removedChat.reason === "REMOVED" ? i18n.t("messages.removedFromGroup") : "");
    }
    clearRemovedChat();
  }, [removedChat, selectedChat?.id, clearRemovedChat, navigate]);

  // Con el teclado abierto la hoja del chat mide lo que se ve, para que el compositor no quede tapado.
  useVisualViewport(Boolean(selectedChat));

  useEffect(() => {
    const className = "chat-open";
    if (selectedChat) document.body.classList.add(className);
    else document.body.classList.remove(className);

    return () => document.body.classList.remove(className);
  }, [selectedChat]);

  useEffect(() => {
    if (!selectedChat || selectedChat.id) return;

    const matchedChat = chats.find(
      (chat) => chat.id && chat.type === "INDIVIDUAL"
        && String(chat.username || chat.name).toLowerCase() === String(selectedChat.username || selectedChat.name).toLowerCase()
    );

    if (!matchedChat) return;

    const syncId = setTimeout(() => {
      const syncedChat = {
        ...matchedChat,
        avatar: matchedChat.avatar || selectedChat.avatar,
        avatarUrl: matchedChat.avatarUrl || selectedChat.avatarUrl || null,
      };

      setSelectedChat(syncedChat);
      setActiveChatId(matchedChat.id);

      setChats((prevChats) => prevChats.map((chat) => (
        String(chat.id) === String(matchedChat.id)
          ? {
              ...chat,
              avatar: chat.avatar || selectedChat.avatar,
              avatarUrl: chat.avatarUrl || selectedChat.avatarUrl || null,
            }
          : chat
      )));

      loadConversationMessages(matchedChat.id);
    }, 0);

    return () => clearTimeout(syncId);
  }, [selectedChat, chats, setActiveChatId, setChats, loadConversationMessages]);

  // The server rejected a message (not a participant, empty, too long…): show why and restore the text
  useEffect(() => {
    if (!chatError) return;
    const failedText = lastSentRef.current;
    lastSentRef.current = null;
    const restoreId = setTimeout(() => {
      setSendError(chatError.detail);
      if (failedText) {
        setDraftMessage((current) => current || failedText);
      }
      clearChatError();
    }, 0);
    return () => clearTimeout(restoreId);
  }, [chatError, clearChatError]);

  const handleDraftChange = (value) => {
    setDraftMessage(value);
    if (sendError) setSendError(null);
  };

  const creatingChatRef = useRef(false);

  const handleSendMessage = async () => {
    const content = draftMessage.trim();

    if (!content || !selectedChat || !websocketConnected || !currentUser?.username) {
      return;
    }

    let activeChat = selectedChat;
    let conversationId = selectedChat.id;

    if (!conversationId) {
      // The draft is only cleared once sent: a second send while the conversation is being created would publish it twice
      if (creatingChatRef.current) return;
      creatingChatRef.current = true;
      try {
        const ensuredChat = await ensurePrivateConversation(selectedChat);
        activeChat = ensuredChat;
        conversationId = ensuredChat.id;

        setSelectedChat(ensuredChat);
        setActiveChatId(ensuredChat.id);
      } catch (error) {
        // E.g. a block or the other user's privacy setting (403 with a neutral message)
        setSendError(error.message || i18n.t("messages.startError"));
        return;
      } finally {
        creatingChatRef.current = false;
      }
    }

    const payload = {
      conversationId,
      content,
    };

    const wasSent = sendMessage("/app/chat.send", payload);
    if (!wasSent) {
      setSendError(i18n.t("messages.noConnection"));
      return;
    }
    lastSentRef.current = content;
    setSendError(null);

    setChats((prevChats) => {
      const isGroupChat = selectedChat?.type === "GROUP";
      const senderLabel = isGroupChat ? (currentUser?.username || i18n.t("messages.user")) : i18n.t("messages.you");
      const myPreview = `${senderLabel}: ${content}`;
      const sentAt = new Date().toISOString();

      const existing = prevChats.find(
        (chat) => String(chat.id) === String(conversationId)
      );

      const updatedChat = {
        ...(existing || activeChat),
        id: conversationId,
        lastMsg: myPreview,
        lastMessageAt: sentAt,
        unreadCount: 0,
      };

      const remainingChats = prevChats.filter(
        (chat) => String(chat.id) !== String(conversationId)
      );

      return [updatedChat, ...remainingChats];
    });

    setDraftMessage("");
  };

  // T130 (D-083): what the open private chat is as a request, for her or for whoever sent it
  const chatFlags = selectedChatId ? requestFlags[selectedChatId] : null;
  const isRequest = Boolean(chatFlags?.request);
  const awaitingAcceptance = chatFlags ? chatFlags.awaitingAcceptance : Boolean(selectedChat?.awaitingAcceptance);
  const sentHerMessage = currentMessages.some((message) => message.type !== "SYSTEM" && message.senderUsername === currentUser?.username);
  const awaitingNotice = !selectedChatIsGroup && awaitingAcceptance && sentHerMessage ? t("messages.awaiting") : "";

  const runRequestAction = useCallback(async (action) => {
    setRequestBusy(true);
    setSendError(null);
    try {
      await action();
    } catch (error) {
      setSendError(error.message);
    } finally {
      setRequestBusy(false);
    }
  }, []);

  const handleAcceptRequest = useCallback(
    () => runRequestAction(() => acceptRequest(selectedChatId)),
    [runRequestAction, acceptRequest, selectedChatId]
  );

  const handleBlockRequest = useCallback(() => runRequestAction(async () => {
    await blockUserRequest(selectedChat.username || selectedChat.name);
    forgetRequest(selectedChatId);
    handleLeaveChat();
  }), [runRequestAction, selectedChat, selectedChatId, forgetRequest, handleLeaveChat]);

  const confirmRequestDeletion = useCallback(async () => {
    setRequestBusy(true);
    setDeleteRequestError("");
    try {
      await deleteRequest(selectedChatId);
      setConfirmDeleteRequest(false);
      handleLeaveChat();
    } catch (error) {
      setDeleteRequestError(error.message);
    } finally {
      setRequestBusy(false);
    }
  }, [deleteRequest, selectedChatId, handleLeaveChat]);

  const requestActions = isRequest ? {
    busy: requestBusy,
    onAccept: handleAcceptRequest,
    onDelete: () => setConfirmDeleteRequest(true),
    onBlock: handleBlockRequest,
    onReport: () => leaveChatTo(reportPath("USER", selectedChat.username || selectedChat.name)),
  } : null;

  const closeGroupCreator = useCallback(() => {
    if (creatingGroup) return;
    setIsGroupCreatorOpen(false);
  }, [creatingGroup]);

  const openGroupCreator = useCallback(() => {
    setIsGroupCreatorOpen(true);
  }, []);

  const handleCreateGroup = useCallback(async ({ groupName, groupMediaId, users }) => {
    if (creatingGroup) return;
    setCreatingGroup(true);

    try {
      const createdChat = await createGroupConversation({
        groupName,
        groupMediaId,
        users,
      });

      if (createdChat?.id) {
        setIsGroupCreatorOpen(false);
        await handleEnterChat(createdChat);
      }
    } finally {
      setCreatingGroup(false);
    }
  }, [
    creatingGroup,
    createGroupConversation,
    handleEnterChat,
  ]);

  return (
    <div className="messages-page">
      {!selectedChat && !isGroupCreatorOpen && removedNotice && (
        <p className="messages-page__notice" role="status">{removedNotice}</p>
      )}

      {!selectedChat && !isGroupCreatorOpen && showRequests && (
        <RequestsPane
          requests={requests}
          onEnterChat={handleEnterChat}
          onBack={() => setShowRequests(false)}
          hasMore={Boolean(requestsPaging.hasMore)}
          loadingMore={Boolean(requestsPaging.loading)}
          onLoadMore={loadMoreRequests}
          onAvatarError={() => {}}
          formatMessageTime={formatChatListTime}
        />
      )}

      {!selectedChat && !isGroupCreatorOpen && !showRequests && (
        <ConversationsPane
          requestCount={requestCount}
          onOpenRequests={() => setShowRequests(true)}
          loadingChats={loadingChats}
          errorChats={errorChats}
          chats={chats}
          onEnterChat={handleEnterChat}
          onCreateGroup={openGroupCreator}
          onBack={goBack}
          creatingGroup={creatingGroup}
          hasMoreChats={chatsPaging.hasMore}
          loadingMoreChats={chatsPaging.loading}
          onLoadMoreChats={loadMoreChats}
          onAvatarError={(chatId) => {
            setChats((prevChats) => prevChats.map((existingChat) => (
              String(existingChat.id) === String(chatId)
                ? { ...existingChat, avatarUrl: null }
                : existingChat
            )));
          }}
          formatMessageTime={formatChatListTime}
        />
      )}

      {!selectedChat && isGroupCreatorOpen && (
        <GroupCreatorPanel
          isOpen={isGroupCreatorOpen}
          creatingGroup={creatingGroup}
          currentUsername={currentUser?.username}
          onClose={closeGroupCreator}
          onSubmitGroup={handleCreateGroup}
        />
      )}

      {selectedChat && isGroupInfoOpen && (
        <GroupInfoPanel
          chat={selectedChat}
          currentUsername={currentUser?.username}
          onClose={() => setIsGroupInfoOpen(false)}
          onGroupChanged={handleGroupChanged}
          onLeft={handleLeftGroup}
          onOpenProfile={handleOpenParticipantProfile}
          onSendMessage={handleMessageParticipant}
          onOpenOrigin={handleOpenGroupOrigin}
        />
      )}

      {selectedChat && !isGroupInfoOpen && (
        <ChatPane
          selectedChat={selectedChat}
          currentMessages={currentMessages}
          currentUsername={currentUser?.username}
          draftMessage={draftMessage}
          onDraftChange={handleDraftChange}
          sendError={awaitingNotice && [awaitingNotice, AWAITING_SERVER_TEXT].includes(sendError) ? null : sendError}
          requestActions={requestActions}
          awaitingNotice={awaitingNotice}
          hasMoreHistory={Boolean(selectedChat && historyPaging[selectedChat.id]?.hasMore)}
          loadingOlder={Boolean(selectedChat && historyPaging[selectedChat.id]?.loading)}
          olderError={Boolean(selectedChat && historyPaging[selectedChat.id]?.error)}
          onLoadOlder={() => selectedChat?.id && loadOlderMessages(selectedChat.id)}
          historyStatus={historyStatus}
          onRetryHistory={() => selectedChat?.id && loadConversationMessages(selectedChat.id)}
          onSendMessage={handleSendMessage}
          onLeaveChat={handleLeaveChat}
          onOpenUserProfile={handleOpenUserProfile}
          onOpenGroupInfo={() => setIsGroupInfoOpen(true)}
          onOpenAuthorProfile={handleOpenAuthorProfile}
          groupParticipants={groupParticipants}
          groupOrigin={groupOrigin}
          onOpenEvent={handleOpenChatEvent}
          moderationRole={moderationRole}
          onDeleteMessage={setMessageToDelete}
          onReportMessage={handleReportMessage}
          canWrite={writeAccess.canWrite}
          lockedText={writeAccess.lockedText}
          onSelectedAvatarError={() => {
            setSelectedChat((prev) => (prev ? { ...prev, avatarUrl: null } : prev));
          }}
          websocketConnected={websocketConnected}
          websocketStatus={websocketStatus}
        />
      )}

      <ConfirmSheet
        open={Boolean(messageToDelete)}
        title={t("messages.deleteMessageTitle")}
        message={messageToDelete?.senderUsername === currentUser?.username
          ? t("messages.deleteOwnText")
          : t("messages.deleteModeratedText")}
        confirmLabel={t("messages.delete")}
        loading={deletingMessage}
        error={deleteError}
        destructive
        onConfirm={confirmDeleteMessage}
        onCancel={() => { if (!deletingMessage) { setMessageToDelete(null); setDeleteError(""); } }}
      />

      <ConfirmSheet
        open={confirmDeleteRequest}
        title={t("messages.deleteRequestTitle")}
        confirmLabel={t("messages.delete")}
        loading={requestBusy}
        error={deleteRequestError}
        destructive
        onConfirm={confirmRequestDeletion}
        onCancel={() => { if (!requestBusy) { setConfirmDeleteRequest(false); setDeleteRequestError(""); } }}
      />
    </div>
  );
};

export default Messages;