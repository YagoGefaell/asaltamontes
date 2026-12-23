import { useState, useCallback, useEffect, useRef } from "react";
import i18n from "../../../i18n/index.js";
import { useAuth } from "../../auth/hooks/useAuth"; 
import { useGlobalMessageListener } from "../hooks/useGlobalMessageListener";
import { ConversationsContext } from "../hooks/conversations.context";
import {
  getMyConversationsRequest,
  getConversationMessagesRequest,
  getMessagesAfterRequest,
  markConversationReadRequest,
  getPrivateConversationRequest,
  createPrivateConversationRequest,
  createGroupConversationRequest,
  getMessageRequestsRequest,
  getMessageRequestCountRequest,
  acceptMessageRequestRequest,
  deleteMessageRequestRequest,
} from "../services/messages.service.js";
import { mergeMessages } from "../utils/mergeMessages.js";
import { setPresenceChat } from "../utils/presence.js";
import { countUnreadChats, mergeChatPages, unreadChatsElsewhere } from "../utils/mergeChats.js";
import { isMuted } from "../utils/chatMute.js";
import { dismissMessageBanner, showMessageBanner } from "../utils/messageBanner.js";

const INITIAL_CHATS_PAGING = { hasMore: false, nextBefore: null, loading: false, pages: 0 };
const INITIAL_REQUESTS_PAGING = { hasMore: false, nextBefore: null, loading: false };
const NOT_A_REQUEST = { request: false, awaitingAcceptance: false };

export const ConversationsProvider = ({ children }) => {
  const { websocketClient, websocketConnected, isAuthenticated: signedIn, appDataPaused, sendMessage, currentUser } = useAuth();
  // The STAFF account has no chats (and the API would answer 403), T45b
  const isAuthenticated = signedIn && !appDataPaused;

  const [chats, setChats] = useState([]);
  // Last error of a message we sent (from /user/queue/errors); Messages shows it and restores the text
  const [chatError, setChatError] = useState(null);
  // The last chat the user stopped belonging to: { id, reason: "REMOVED" | "LEFT", at } (T12). Messages closes it if open.
  const [removedChat, setRemovedChat] = useState(null);
  const [chatMessages, setChatMessages] = useState({});
  // Per conversation: { hasMore, nextBefore, loading } of the history pagination (T10)
  const [historyPaging, setHistoryPaging] = useState({});
  // Conversations whose first page of history failed to load (BUG-061): { [id]: true }
  const [historyError, setHistoryError] = useState({});
  const [loadingChats, setLoadingChats] = useState(false);
  const [errorChats, setErrorChats] = useState(null);

  const [activeChatId, setActiveChatId] = useState(null);
  // The open chat is told to the server (T49a): with it open and visible, its push is not sent
  useEffect(() => { setPresenceChat(activeChatId); }, [activeChatId]);
  useEffect(() => () => setPresenceChat(null), []);

  // Chat list by pages (T10b): cursor of the next page, and unread chats that are not loaded yet
  const [chatsPaging, setChatsPaging] = useState(INITIAL_CHATS_PAGING);
  const [unreadElsewhere, setUnreadElsewhere] = useState(0);
  const chatsRef = useRef(chats);
  useEffect(() => {
    chatsRef.current = chats;
  }, [chats]);

  // T130 (D-083): message requests to her, apart from the chat list and its counters
  const [requests, setRequests] = useState([]);
  const [requestsPaging, setRequestsPaging] = useState(INITIAL_REQUESTS_PAGING);
  const [requestCount, setRequestCount] = useState(0);
  const requestsRef = useRef(requests);
  useEffect(() => {
    requestsRef.current = requests;
  }, [requests]);
  // Per chat: { request, awaitingAcceptance }. A request to her is read without read receipts; one she sent waits.
  // The ref changes at once, so a chat accepted just now is marked as read in the same tick
  const [requestFlags, setRequestFlags] = useState({});
  const requestFlagsRef = useRef(requestFlags);
  const setChatRequestFlags = useCallback((conversationId, flags) => {
    if (!conversationId) return;
    const next = { request: Boolean(flags?.request), awaitingAcceptance: Boolean(flags?.awaitingAcceptance) };
    const current = requestFlagsRef.current[conversationId];
    if (current && current.request === next.request && current.awaitingAcceptance === next.awaitingAcceptance) return;
    requestFlagsRef.current = { ...requestFlagsRef.current, [conversationId]: next };
    setRequestFlags(requestFlagsRef.current);
  }, []);

  const clearUnreadCount = useCallback((conversationId) => {
    setChats((prevChats) => prevChats.map((chat) => (
      String(chat.id) === String(conversationId)
        ? { ...chat, unreadCount: 0 }
        : chat
    )));
  }, []);

  const getLastMessageId = useCallback((messages) => {
    if (!Array.isArray(messages) || messages.length === 0) return null;

    // Public id (UUID v7) of the message
    return messages[messages.length - 1]?.id ?? null;
  }, []);

  const sendReadReceipt = useCallback((conversationId, lastMessageId = null) => {
    if (!conversationId) return;
    // T130: reading a request tells nothing to whoever sent it
    if (requestFlagsRef.current[conversationId]?.request) return;

    // Reading the history no longer marks the chat as read on the server: without WebSocket, use REST
    if (!websocketConnected) {
      markConversationReadRequest(conversationId);
      return;
    }

    sendMessage("/app/chat.read", {
      conversationId,
      lastMessageId,
    });
  }, [sendMessage, websocketConnected]);

  const markConversationAsRead = useCallback((conversationId, messages = null) => {
    if (!conversationId) return;

    clearUnreadCount(conversationId);
    sendReadReceipt(conversationId, getLastMessageId(messages));
  }, [clearUnreadCount, sendReadReceipt, getLastMessageId]);

  const buildPreviewPrefix = useCallback((chatType, senderName, senderUsername = null) => {
    const senderIsCurrentUser = Boolean(senderUsername) && senderUsername === currentUser?.username;

    if (chatType === "INDIVIDUAL") {
      return senderIsCurrentUser ? i18n.t("messages.you") : null;
    }

    if (senderName && senderName.trim()) {
      return senderName.trim();
    }

    if (senderUsername && senderUsername.trim()) {
      return senderUsername.trim();
    }

    return null;
  }, [currentUser?.username]);

  const buildLastMessagePreview = useCallback((conversation, senderUsername = null, chatTypeOverride = null) => {
    const lastMessageText = (conversation?.lastMessage || conversation?.content || "").trim();
    if (!lastMessageText) return i18n.t("messages.openConversation");

    const chatType = chatTypeOverride || conversation?.type || "INDIVIDUAL";

    const prefix = buildPreviewPrefix(
      chatType,
      conversation?.lastMessageSenderName,
      senderUsername
    );

    return prefix ? `${prefix}: ${lastMessageText}` : lastMessageText;
  }, [buildPreviewPrefix]);

  const mapConversationToChat = useCallback((conversation) => {
    const username = conversation?.displayName || conversation?.username || "usuaria";
    const firstChar = username.trim().charAt(0).toUpperCase();

    return {
      id: conversation?.conversationId || conversation?.id,
      type: conversation?.type || "INDIVIDUAL",
      name: username,
      username: conversation?.username || null,
      avatar: firstChar || "?",
      avatarUrl: conversation?.displayImage || conversation?.avatarUrl || null,
      unreadCount: Number(conversation?.unreadCount || 0),
      lastMsg: buildLastMessagePreview(conversation),
      lastMessageAt: conversation?.lastMessageAt || null,
      // T55c: muted for her (null when the server did not say, e.g. a chat created over the WebSocket)
      mute: conversation?.mute ?? null,
      // T130: her private chat waits until the other one accepts it
      awaitingAcceptance: Boolean(conversation?.awaitingAcceptance),
    };
  }, [buildLastMessagePreview]);

  // T55c: after muting or unmuting, the list (and the counters derived from it) change at once
  const setChatMute = useCallback((chatId, mute) => {
    setChats((prevChats) => prevChats.map((chat) => (String(chat.id) === String(chatId) ? { ...chat, mute } : chat)));
  }, []);

  const upsertConversation = useCallback((conversation) => {
    if (!conversation?.conversationId) return null;

    const mapped = mapConversationToChat(conversation);
    // T65c: an archived chat (a community one) is read from its community, it does not join the chat list
    if (conversation.archived) return mapped;

    setChats((prevChats) => {
      const exists = prevChats.some(
        (chat) => String(chat.id) === String(mapped.id)
      );
      if (exists) return prevChats;
      return [mapped, ...prevChats];
    });

    return mapped;
  }, [mapConversationToChat]);

  const ensurePrivateConversation = useCallback(async (chat) => {
    if (chat?.id) return chat;

    const recipientUsername = chat?.username || chat?.name;
    if (!recipientUsername) {
      throw new Error(i18n.t("messages.invalidUser"));
    }

    // A 404 comes back as null (no conversation yet -> create it); any other failure propagates
    const existingConversation = await getPrivateConversationRequest(recipientUsername);

    if (existingConversation?.conversationId) {
      setChatRequestFlags(existingConversation.conversationId, existingConversation);
      const mappedExistingChat = {
        ...chat,
        id: existingConversation.conversationId,
        type: chat.type || "INDIVIDUAL",
        unreadCount: chat.unreadCount || 0,
        lastMsg: chat.lastMsg || i18n.t("messages.startConversation"),
        lastMessageAt: chat.lastMessageAt || existingConversation.lastMessageAt || null,
      };

      setChats((prevChats) => {
        const exists = prevChats.some(
          (existingChat) => String(existingChat.id) === String(mappedExistingChat.id)
        );

        if (exists) {
          return prevChats.map((existingChat) => (
            String(existingChat.id) === String(mappedExistingChat.id)
              ? { ...existingChat, ...mappedExistingChat }
              : existingChat
          ));
        }

        return [mappedExistingChat, ...prevChats];
      });

      return mappedExistingChat;
    }

    const createdConversation = await createPrivateConversationRequest(recipientUsername);
    const createdConversationId = createdConversation?.conversationId;

    if (!createdConversationId) {
      throw new Error(i18n.t("messages.createError"));
    }
    setChatRequestFlags(createdConversationId, createdConversation);

    const mappedChat = {
      id: createdConversationId,
      type: createdConversation?.type || "INDIVIDUAL",
      name: createdConversation?.displayName || chat?.name || recipientUsername,
      username: recipientUsername,
      avatar: chat?.avatar || recipientUsername.trim().charAt(0).toUpperCase() || "?",
      avatarUrl: createdConversation?.displayImage || chat?.avatarUrl || null,
      unreadCount: 0,
      lastMsg: buildLastMessagePreview(createdConversation, null, "INDIVIDUAL"),
      lastMessageAt: createdConversation?.lastMessageAt || null,
    };

    setChats((prevChats) => {
      const exists = prevChats.some(
        (existingChat) => String(existingChat.id) === String(createdConversationId)
      );

      if (exists) {
        return prevChats.map((existingChat) => (
          String(existingChat.id) === String(createdConversationId)
            ? { ...existingChat, ...mappedChat }
            : existingChat
        ));
      }

      return [mappedChat, ...prevChats];
    });

    return mappedChat;
  }, [buildLastMessagePreview, setChatRequestFlags]);

  /**
   * Puts a page of the chat list in place. mode: "replace" (first load), "fresh" (the first page again, on top
   * of what is loaded) or "older" (the next page). Returns the resulting list (best estimate, for callers).
   */
  const applyChatPage = useCallback((page, mode) => {
    const mapped = page.items.map((conversation) => mapConversationToChat(conversation));
    const merge = (current) => (mode === "replace"
      ? mapped
      : mergeChatPages(current, mapped, { fresh: mode === "fresh" }));

    const estimated = merge(chatsRef.current);
    setChats(merge);
    setUnreadElsewhere(unreadChatsElsewhere(page.unreadChats, estimated));
    setChatsPaging((prev) => {
      // A fresh first page does not move the cursor once older pages are loaded
      if (mode === "fresh" && prev.pages > 1) return { ...prev, loading: false };
      return {
        hasMore: page.hasMore,
        nextBefore: page.nextBefore,
        loading: false,
        pages: mode === "older" ? prev.pages + 1 : 1,
      };
    });
    return estimated;
  }, [mapConversationToChat]);

  const refreshChats = useCallback(async () => {
    const page = await getMyConversationsRequest();
    return applyChatPage(page, "fresh");
  }, [applyChatPage]);

  const loadMoreChats = useCallback(async () => {
    if (!chatsPaging.hasMore || chatsPaging.loading) return;

    setChatsPaging((prev) => ({ ...prev, loading: true }));
    try {
      const page = await getMyConversationsRequest({ before: chatsPaging.nextBefore });
      applyChatPage(page, "older");
    } catch {
      setChatsPaging((prev) => ({ ...prev, loading: false }));
    }
  }, [chatsPaging, applyChatPage]);

  const mapRequest = useCallback((conversation) => ({ ...mapConversationToChat(conversation), request: true }), [mapConversationToChat]);

  const refreshRequestCount = useCallback(() => {
    getMessageRequestCountRequest().then(setRequestCount).catch(() => {});
  }, []);

  // T130: the first page of her requests (on top of what is loaded) and how many there are
  const refreshRequests = useCallback(async () => {
    refreshRequestCount();
    const page = await getMessageRequestsRequest();
    const mapped = page.items.map(mapRequest);
    mapped.forEach((request) => setChatRequestFlags(request.id, { request: true }));
    setRequests((current) => mergeChatPages(current, mapped, { fresh: true }));
    setRequestsPaging((prev) => (prev.nextBefore ? prev : { hasMore: page.hasMore, nextBefore: page.nextBefore, loading: false }));
  }, [refreshRequestCount, mapRequest, setChatRequestFlags]);

  const loadMoreRequests = useCallback(async () => {
    if (!requestsPaging.hasMore || requestsPaging.loading) return;
    setRequestsPaging((prev) => ({ ...prev, loading: true }));
    try {
      const page = await getMessageRequestsRequest({ before: requestsPaging.nextBefore });
      const mapped = page.items.map(mapRequest);
      mapped.forEach((request) => setChatRequestFlags(request.id, { request: true }));
      setRequests((current) => mergeChatPages(current, mapped));
      setRequestsPaging({ hasMore: page.hasMore, nextBefore: page.nextBefore, loading: false });
    } catch {
      setRequestsPaging((prev) => ({ ...prev, loading: false }));
    }
  }, [requestsPaging, mapRequest, setChatRequestFlags]);

  /** The request left her requests (deleted, or she blocked whoever sent it): nothing is said to the other side. */
  const forgetRequest = useCallback((conversationId) => {
    setRequests((current) => current.filter((request) => String(request.id) !== String(conversationId)));
    setChatRequestFlags(conversationId, NOT_A_REQUEST);
    refreshRequestCount();
  }, [setChatRequestFlags, refreshRequestCount]);

  /**
   * A request was accepted (here, in another session, or the other one accepted hers): it is a normal chat for both.
   * Hers goes from her requests to the top of the chat list.
   */
  const applyRequestAccepted = useCallback((conversationId) => {
    if (!conversationId) return;
    const wasRequest = requestFlagsRef.current[conversationId]?.request;
    const request = requestsRef.current.find((item) => String(item.id) === String(conversationId));
    setChatRequestFlags(conversationId, NOT_A_REQUEST);
    setChats((prevChats) => {
      const existing = prevChats.some((chat) => String(chat.id) === String(conversationId));
      if (existing) {
        return prevChats.map((chat) => (String(chat.id) === String(conversationId) ? { ...chat, awaitingAcceptance: false } : chat));
      }
      return request ? [{ ...request, request: false }, ...prevChats] : prevChats;
    });
    if (wasRequest || request) {
      setRequests((current) => current.filter((item) => String(item.id) !== String(conversationId)));
      refreshRequestCount();
      if (!request) refreshChats().catch(() => {});
    }
  }, [setChatRequestFlags, refreshRequestCount, refreshChats]);

  // Accepting it from the open chat: she has read it, as in any chat
  const acceptRequest = useCallback(async (conversationId) => {
    await acceptMessageRequestRequest(conversationId);
    applyRequestAccepted(conversationId);
    markConversationAsRead(conversationId, chatMessages[conversationId]);
  }, [applyRequestAccepted, markConversationAsRead, chatMessages]);

  const deleteRequest = useCallback(async (conversationId) => {
    await deleteMessageRequestRequest(conversationId);
    forgetRequest(conversationId);
  }, [forgetRequest]);

  const createGroupConversation = useCallback(async ({ groupName, groupMediaId = null, users = [] }) => {
    const normalizedUsers = Array.isArray(users)
      ? users.map((username) => String(username || "").trim()).filter(Boolean)
      : [];

    if (normalizedUsers.length === 0) {
      throw new Error(i18n.t("messages.groupNeedsMember"));
    }

    const createdConversation = await createGroupConversationRequest({
      groupName,
      groupMediaId,
      users: normalizedUsers,
    });

    const createdConversationId = createdConversation?.conversationId;
    if (!createdConversationId) {
      throw new Error(i18n.t("messages.groupCreateError"));
    }

    // The new group has no messages yet: it may not be in the first page, so it is looked up there or built below
    // The group already exists server-side: a failed refresh must not make the creation look failed (BUG-056)
    let mappedChats = [];
    try {
      mappedChats = await refreshChats();
    } catch {
      // fall through to the fallback chat built below
    }

    const createdChat = mappedChats.find(
      (chat) => String(chat.id) === String(createdConversationId)
    );

    if (createdChat) {
      return createdChat;
    }

    const safeGroupName = (groupName || "").trim() || i18n.t("messages.newGroup");

    return {
      id: createdConversationId,
      type: "GROUP",
      name: safeGroupName,
      avatar: safeGroupName.charAt(0).toUpperCase() || "?",
      avatarUrl: createdConversation?.groupImage ?? null,
      unreadCount: 0,
      lastMsg: i18n.t("messages.openConversation"),
      lastMessageAt: null,
    };
  }, [refreshChats]);

  const loadConversationMessages = useCallback(async (conversationId) => {
    if (!conversationId) return;

    // A live message can create chatMessages[id] before the history is loaded (BUG-051):
    // "loaded" means the first page arrived, which is what historyPaging records
    const alreadyLoaded = historyPaging[conversationId] ? chatMessages[conversationId] : null;
    if (alreadyLoaded) {
      markConversationAsRead(conversationId, alreadyLoaded);
      return;
    }

    setHistoryError((prev) => (prev[conversationId] ? { ...prev, [conversationId]: false } : prev));
    try {
      const page = await getConversationMessagesRequest(conversationId);
      setChatRequestFlags(conversationId, page);
      const merged = mergeMessages(chatMessages[conversationId], page.items);

      // Messages that arrived by WebSocket while the page was loading are kept (and deduplicated)
      setChatMessages((prev) => ({
        ...prev,
        [conversationId]: mergeMessages(prev[conversationId], page.items),
      }));
      setHistoryPaging((prev) => ({
        ...prev,
        [conversationId]: { hasMore: page.hasMore, nextBefore: page.nextBefore, loading: false },
      }));
      markConversationAsRead(conversationId, merged);
    } catch {
      // The user has not seen any message: do not mark as read, let the chat offer a retry (BUG-061)
      setHistoryError((prev) => ({ ...prev, [conversationId]: true }));
    }
  }, [chatMessages, historyPaging, markConversationAsRead, setChatRequestFlags]);

  const loadOlderMessages = useCallback(async (conversationId) => {
    const paging = historyPaging[conversationId];
    if (!conversationId || !paging?.hasMore || paging.loading) return;

    setHistoryPaging((prev) => ({ ...prev, [conversationId]: { ...paging, loading: true, error: false } }));
    try {
      const page = await getConversationMessagesRequest(conversationId, paging.nextBefore);
      setChatMessages((prev) => ({
        ...prev,
        [conversationId]: mergeMessages(prev[conversationId], page.items),
      }));
      setHistoryPaging((prev) => ({
        ...prev,
        [conversationId]: { hasMore: page.hasMore, nextBefore: page.nextBefore, loading: false },
      }));
    } catch {
      // Flag the failure so the chat stops auto-loading and offers a manual retry (BUG-053)
      setHistoryPaging((prev) => ({ ...prev, [conversationId]: { ...paging, loading: false, error: true } }));
    }
  }, [historyPaging]);

  useEffect(() => {
    if (!isAuthenticated) {
      setChats([]);
      setChatsPaging(INITIAL_CHATS_PAGING);
      setRequests([]);
      setRequestsPaging(INITIAL_REQUESTS_PAGING);
      setRequestCount(0);
      requestFlagsRef.current = {};
      setRequestFlags({});
      setUnreadElsewhere(0);
      setChatMessages({});
      setHistoryPaging({});
      setHistoryError({});
      setActiveChatId(null);
      setLoadingChats(false);
      setErrorChats(null);
      // T55b: a banner of the account that just left must not stay on the login screen
      dismissMessageBanner();
      return;
    }

    let mounted = true;

    const loadConversations = async () => {
      setLoadingChats(true);
      setErrorChats(null);

      try {
        const page = await getMyConversationsRequest();
        if (!mounted) return;
        applyChatPage(page, "replace");
      } catch (error) {
        if (!mounted) return;
        setErrorChats(error.message || i18n.t("messages.loadErrorShort"));
      } finally {
        if (mounted) {
          setLoadingChats(false);
        }
      }
    };

    loadConversations();
    refreshRequests().catch(() => {});

    return () => {
      mounted = false;
    };
  }, [isAuthenticated, applyChatPage, refreshRequests]);

  // Latest values for the reconnection catch-up, which must not restart when they change
  const catchUpStateRef = useRef({});
  useEffect(() => {
    catchUpStateRef.current = { chatMessages, activeChatId, markConversationAsRead, applyChatPage, refreshRequests };
  });
  const wasConnectedRef = useRef(false);

  // T11: after a reconnection, fetch what arrived while the WebSocket was down
  useEffect(() => {
    if (!isAuthenticated) {
      wasConnectedRef.current = false;
      return;
    }
    if (!websocketConnected) return;
    if (!wasConnectedRef.current) {
      // First connection: the normal loads already have everything
      wasConnectedRef.current = true;
      return;
    }

    let cancelled = false;

    const catchUp = async () => {
      const { chatMessages: cached, applyChatPage: applyPage, refreshRequests: refreshPendingRequests } = catchUpStateRef.current;
      refreshPendingRequests().catch(() => {});

      try {
        const page = await getMyConversationsRequest();
        if (cancelled) return;
        applyPage(page, "fresh");
      } catch {
        // The list stays as it was; new messages keep arriving by WebSocket
      }

      // What each chat holds after catching up, to mark the open one as read
      const caughtUp = {};
      for (const [conversationId, messages] of Object.entries(cached)) {
        // The opaque cursor of the last message (T30c), not its id
        const lastCursor = Array.isArray(messages) ? messages[messages.length - 1]?.cursor ?? null : null;
        if (lastCursor == null) continue;

        try {
          const missed = await getMessagesAfterRequest(conversationId, lastCursor);
          if (cancelled) return;

          if (!missed.complete) {
            // Too many to merge: forget this chat so that opening it loads the latest messages again
            const latest = await getConversationMessagesRequest(conversationId);
            if (cancelled) return;
            caughtUp[conversationId] = latest.items;
            setChatMessages((prev) => ({ ...prev, [conversationId]: latest.items }));
            setHistoryPaging((prev) => ({
              ...prev,
              [conversationId]: { hasMore: latest.hasMore, nextBefore: latest.nextBefore, loading: false },
            }));
          } else if (missed.items.length > 0) {
            caughtUp[conversationId] = mergeMessages(messages, missed.items);
            setChatMessages((prev) => ({
              ...prev,
              [conversationId]: mergeMessages(prev[conversationId], missed.items),
            }));
          }
        } catch {
          // This chat stays as it was
        }
      }

      const { activeChatId: openChatId, markConversationAsRead: markAsRead } = catchUpStateRef.current;
      if (openChatId != null) {
        markAsRead(openChatId, caughtUp[String(openChatId)] ?? cached[openChatId]);
      }
    };

    catchUp();

    return () => {
      cancelled = true;
    };
  }, [isAuthenticated, websocketConnected]);

  const handleNewMessage = useCallback((payload) => {
    const conversationId = payload?.conversationId;
    if (!conversationId) return;

    const isCurrentlyReading = String(activeChatId) === String(conversationId);
    if (isCurrentlyReading) {
      const payloadMessageId = payload?.id ?? null;
      sendReadReceipt(conversationId, payloadMessageId);
    }

    setChatMessages((prev) => ({
      ...prev,
      [conversationId]: mergeMessages(prev[conversationId], [{
        id: payload.id,
        content: payload.content,
        senderUsername: payload.senderUsername,
        // Photo and name of the author in group blocks, like the history brings them (BUG-162)
        senderAvatarUrl: payload.senderAvatarUrl,
        senderFullName: payload.senderFullName,
        sentAt: payload.sentAt,
        cursor: payload.cursor,
        // Owner or moderator badge of the author in community chats (T20e)
        authorRole: payload.authorRole,
        // System messages of a group (T12): the text is composed from the payload
        type: payload.type,
        systemPayload: payload.systemPayload,
        // She blocked the author: the chat folds it in a group (BUG-148, D-022.6)
        blockedByMe: payload.blockedByMe,
      }]),
    }));

    const isSystem = payload.type === "SYSTEM";
    // What I did myself does not count as unread (the server does not count it either)
    const isMyOwnAction = isSystem && payload.systemPayload?.actor === currentUser?.username;
    // The server echoes my own messages to all my sessions; they are not unread (BUG-060)
    const isMyOwnMessage = !isSystem && Boolean(payload.senderUsername) && payload.senderUsername === currentUser?.username;
    if (isSystem && payload.systemPayload?.action === "GROUP_IMAGE_CHANGED") {
      refreshChats().catch(() => {});
    }

    // T55b (D-048): with the app visible there is no push; a message of another chat shows as a banner. Not her own,
    // not the chat she is reading, not a muted one (D-049; the server marks it even if the chat is not loaded), not
    // from someone she blocked (BUG-148; the blocked side is not told, BUG-163), not group events
    const knownChat = chatsRef.current.find((chat) => String(chat.id) === String(conversationId));
    if (!isSystem && !isMyOwnMessage && !isCurrentlyReading && !isMuted(knownChat)
        && !payload.mutedForMe && !payload.blockedByMe
        && (typeof document === "undefined" || document.visibilityState !== "hidden")) {
      const sender = payload.senderFullName || payload.senderUsername || "Alguien";
      const isGroup = knownChat?.type === "GROUP";
      showMessageBanner({
        conversationId,
        title: isGroup && knownChat?.name ? `${sender} · ${knownChat.name}` : sender,
        name: sender,
        text: payload.content || "",
        avatarUrl: isGroup ? payload.senderAvatarUrl ?? null : (knownChat?.avatarUrl ?? payload.senderAvatarUrl ?? null),
      });
    }

    // A chat that is not loaded (older page, or new): the first page brings its real name and avatar (T10b)
    if (!knownChat) {
      refreshChats().catch(() => {});
    }

    setChats((prevChats) => {
      const existing = prevChats.find(
        (chat) => String(chat.id) === String(conversationId)
      );

      if (!existing) {
        const fallbackUsername = payload?.senderUsername || payload?.receiverUsername || "usuaria";
        const firstChar = fallbackUsername.trim().charAt(0).toUpperCase();
        const fallbackType = "INDIVIDUAL";
        const messageTimestamp = payload?.sentAt || new Date().toISOString();

        return [
          {
            id: conversationId,
            type: fallbackType,
            name: fallbackUsername,
            username: fallbackUsername,
            avatar: firstChar || "?",
            avatarUrl: null,
            unreadCount: isCurrentlyReading || isMyOwnMessage ? 0 : 1,
            lastMsg: buildLastMessagePreview(payload, payload.senderUsername, fallbackType),
            lastMessageAt: messageTimestamp,
          },
          ...prevChats,
        ];
      }

      const newUnreadCount = isCurrentlyReading || isMyOwnAction
        ? 0
        : isMyOwnMessage ? (existing.unreadCount || 0) : (existing.unreadCount || 0) + 1;
      const renamed = isSystem && payload.systemPayload?.action === "GROUP_RENAMED" && payload.systemPayload?.name;
      const updatedChat = {
        ...existing,
        ...(renamed ? { name: renamed, avatar: renamed.trim().charAt(0).toUpperCase() || existing.avatar } : {}),
        lastMsg: buildLastMessagePreview(payload, payload.senderUsername, existing.type || "INDIVIDUAL"),
        lastMessageAt: payload?.sentAt || existing.lastMessageAt || null,
        unreadCount: newUnreadCount,
      };

      const remainingChats = prevChats.filter(
        (chat) => String(chat.id) !== String(conversationId)
      );

      return [updatedChat, ...remainingChats];
    });
  }, [activeChatId, sendReadReceipt, buildLastMessagePreview, refreshChats, currentUser?.username]);

  // T130: a message of a request to her. Into the chat (no read receipt), and the request moves up; no banner or
  // unread count: the only notice is the notification «X quiere hablarte»
  const handleRequestMessage = useCallback((payload) => {
    const conversationId = payload?.conversationId;
    if (!conversationId) return;
    setChatRequestFlags(conversationId, { request: true });
    setChatMessages((prev) => ({
      ...prev,
      [conversationId]: mergeMessages(prev[conversationId], [{
        id: payload.id,
        content: payload.content,
        senderUsername: payload.senderUsername,
        senderAvatarUrl: payload.senderAvatarUrl,
        senderFullName: payload.senderFullName,
        sentAt: payload.sentAt,
        cursor: payload.cursor,
        type: payload.type,
        systemPayload: payload.systemPayload,
      }]),
    }));
    const known = requestsRef.current.some((request) => String(request.id) === String(conversationId));
    if (!known) {
      refreshRequests().catch(() => {});
      return;
    }
    setRequests((current) => {
      const existing = current.find((request) => String(request.id) === String(conversationId));
      if (!existing) return current;
      const updated = {
        ...existing,
        lastMsg: buildLastMessagePreview(payload, payload.senderUsername, "INDIVIDUAL"),
        lastMessageAt: payload.sentAt || existing.lastMessageAt,
      };
      return [updated, ...current.filter((request) => request !== existing)];
    });
  }, [setChatRequestFlags, refreshRequests, buildLastMessagePreview]);

  const handleRequestAccepted = useCallback((event) => applyRequestAccepted(event?.conversationId), [applyRequestAccepted]);

  const handleChatError = useCallback((error) => {
    setChatError({ detail: error?.detail || i18n.t("messages.sendError"), at: Date.now() });
  }, []);

  const clearChatError = useCallback(() => setChatError(null), []);

  // The user is no longer in a chat (expelled, or she left from another session): it leaves the list (T12)
  const handleConversationRemoved = useCallback((event) => {
    const conversationId = event?.conversationId;
    if (!conversationId) return;

    const forget = (prev) => {
      if (!(conversationId in prev)) return prev;
      const { [conversationId]: _removed, ...rest } = prev;
      return rest;
    };
    setChats((prevChats) => prevChats.filter((chat) => String(chat.id) !== String(conversationId)));
    setChatMessages(forget);
    setHistoryPaging(forget);
    setHistoryError(forget);
    setActiveChatId((current) => (String(current) === String(conversationId) ? null : current));
    setRemovedChat({ id: conversationId, reason: event.reason, at: Date.now() });
  }, []);

  const clearRemovedChat = useCallback(() => setRemovedChat(null), []);

  // A message was deleted by its author or by moderation (T20d, T29ad): it stays in the chat as a notice that tells
  // which, and the list preview is recomputed by the server
  const handleMessageDeleted = useCallback((event) => {
    const { conversationId, messageId, reason } = event ?? {};
    if (!conversationId || !messageId) return;

    setChatMessages((prev) => {
      const messages = prev[conversationId];
      if (!messages?.some((message) => String(message.id) === String(messageId))) return prev;
      return {
        ...prev,
        [conversationId]: messages.map((message) => (
          String(message.id) === String(messageId)
            ? { ...message, deleted: true, deletedReason: reason ?? null, content: "" }
            : message
        )),
      };
    });
    refreshChats().catch(() => {});
  }, [refreshChats]);

  useGlobalMessageListener(
    websocketClient,
    websocketConnected,
    handleNewMessage,
    handleChatError,
    handleConversationRemoved,
    handleMessageDeleted,
    handleRequestMessage,
    handleRequestAccepted
  );

  const totalUnreadCount = countUnreadChats(chats) + unreadElsewhere;

  return (
    <ConversationsContext.Provider 
      value={{ 
        chats, 
        setChats, 
        chatMessages, 
        setChatMessages,
        loadingChats,
        chatsPaging,
        loadMoreChats,
        errorChats,
        upsertConversation,
        ensurePrivateConversation,
        createGroupConversation,
        loadConversationMessages,
        loadOlderMessages,
        historyPaging,
        historyError,
        activeChatId,
        setActiveChatId,
        totalUnreadCount,
        chatError,
        clearChatError,
        removedChat,
        clearRemovedChat,
        markMessageDeleted: handleMessageDeleted,
        setChatMute,
        requests,
        requestsPaging,
        loadMoreRequests,
        requestCount,
        requestFlags,
        acceptRequest,
        deleteRequest,
        forgetRequest
      }}
    >
      {children}
    </ConversationsContext.Provider>
  );
};