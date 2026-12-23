import { useCallback, useEffect, useLayoutEffect, useRef, useState } from "react";
import { useTranslation } from "react-i18next";
import i18n from "../../../i18n/index.js";
import { CHAT } from "../../../config/constants";
import { FaPaperPlane } from "react-icons/fa";
import Avatar from "../../../shared/ui/Avatar";
import Button from "../../../shared/forms/Button";
import PageHeader from "../../../shared/ui/PageHeader";
import EmptyState from "../../../shared/ui/EmptyState";
import Skeleton from "../../../shared/ui/Skeleton";
import { systemMessageText } from "../../../features/messages/utils/systemMessage";
import { formatDayLabel, formatMessageTime, isSameDay, parseMessageDate } from "../../../features/messages/utils/messageDates";
import { groupSubtitle } from "../../../features/messages/utils/groupSubtitle";
import { formatDateBadge } from "../../../features/events/utils/eventFormat";
import { canDeleteMessage, deletedMessageText } from "../../../features/messages/utils/messageModeration";
import PopoverMenu, { OverflowMenu, PopoverMenuItem } from "../../../shared/ui/PopoverMenu";
import { useLongPress } from "../../../shared/hooks/useLongPress";

// Show the counter only when it matters
const COUNTER_THRESHOLD = CHAT.MAX_MESSAGE_LENGTH - 200;

// Consecutive messages of the same author closer than this form one block (T29q)
const BLOCK_GAP_MS = 5 * 60 * 1000;
// Distance from the end under which she counts as reading the latest messages
const NEAR_BOTTOM_PX = 80;
const MAX_INPUT_HEIGHT_PX = 120; // ~5 lines

// Shown above the input while the WebSocket is not connected (T11): chat.connection.<status>
const CONNECTION_NOTICES = ["connecting", "reconnecting", "offline"];

// T108: «Quedada · 22 dic» under the name of a quedada chat (with the year when it is not this one)
function eventSubtitle(origin) {
  if (origin?.type !== "EVENT" || !origin.id || !origin.startsAt) return "";
  const { day, month, year } = formatDateBadge(origin.startsAt, origin.timezone);
  return i18n.t("chat.eventSubtitle", { date: [day, month, year].filter(Boolean).join(" ") });
}

// One message bubble: long press, right click or Enter opens its menu (T29ac)
const MessageBubble = ({ message, isSent, active, onOpenMenu, time }) => {
  const open = useCallback((point) => onOpenMenu(message, point), [message, onOpenMenu]);
  const pressHandlers = useLongPress(open);

  const onKeyDown = (event) => {
    if (event.key !== "Enter" && event.key !== " ") return;
    event.preventDefault();
    const rect = event.currentTarget.getBoundingClientRect();
    open({ x: rect.left, y: rect.bottom });
  };

  return (
    <div
      className={`message message--pressable ${isSent ? "sent" : "received"}${active ? " message--active" : ""}`}
      role="button"
      tabIndex={0}
      aria-haspopup="menu"
      onKeyDown={onKeyDown}
      {...pressHandlers}
    >
      <span className="message-text">{message.content}</span>
      {time && (
        // T54 (D-047): the last bubble of a run carries its time, small, at the bottom right
        <time className="message-time" dateTime={message.sentAt}>{time}</time>
      )}
    </div>
  );
};

const ChatPane = ({
  selectedChat,
  currentMessages,
  currentUsername,
  draftMessage,
  onDraftChange,
  onSendMessage,
  sendError,
  hasMoreHistory = false,
  loadingOlder = false,
  olderError = false,
  onLoadOlder,
  historyStatus = "loaded",
  onRetryHistory,
  onLeaveChat,
  onOpenUserProfile,
  onOpenGroupInfo,
  onOpenAuthorProfile,
  groupParticipants = null,
  groupOrigin = null,
  onOpenEvent,
  moderationRole = null,
  onDeleteMessage,
  onReportMessage,
  canWrite = true,
  lockedText,
  // T130 (D-083): a request to her: { onAccept, onDelete, onBlock, onReport, busy } in place of the composer
  requestActions = null,
  // T130: her request waits for the other one; she already sent her one message
  awaitingNotice = "",
  onSelectedAvatarError,
  websocketConnected,
  websocketStatus = "connected",
}) => {
  const { t } = useTranslation();
  const isGroup = selectedChat.type === "GROUP";
  // BUG-204: only a private chat has someone to address; a quedada or group chat has a name, not a handle
  const handle = `@${selectedChat.username || selectedChat.name}`;
  // T108: her @username under her full name; nothing when she has no name and the title already is her username
  const showHandle = Boolean(selectedChat.username)
    && selectedChat.username.toLowerCase() !== String(selectedChat.name || "").toLowerCase();
  const originSubtitle = isGroup ? eventSubtitle(groupOrigin) : "";
  const emptyTitle = !canWrite ? t("chat.emptyReadOnly") : isGroup ? t("chat.emptyGroup") : t("chat.emptyWith", { handle });
  const containerRef = useRef(null);
  const topSentinelRef = useRef(null);
  // Scroll height before an older page is added, to keep the same messages on screen afterwards
  const heightBeforeLoadRef = useRef(null);
  const inputRef = useRef(null);
  const oldestMessageId = currentMessages.length > 0 ? currentMessages[0].id : null;
  const newestMessage = currentMessages.length > 0 ? currentMessages[currentMessages.length - 1] : null;
  const newestMessageId = newestMessage?.id ?? null;
  const newestIsMine = Boolean(newestMessage?.senderUsername) && newestMessage.senderUsername === currentUsername;
  // BUG-059: she only follows new messages while she is reading the end of the chat
  const nearBottomRef = useRef(true);
  const lastSeenRef = useRef({ chat: undefined, newest: null });
  // Newest message she has not seen: the indicator shows while it is still the newest one
  const [unseenBelow, setUnseenBelow] = useState(null);
  const hasNewBelow = unseenBelow !== null && unseenBelow === newestMessageId;
  const chatKey = selectedChat.id ?? `new:${selectedChat.name}`;
  // Menu of the long-pressed message: { message, point } (T29ac)
  const [messageMenu, setMessageMenu] = useState(null);
  const [copyNotice, setCopyNotice] = useState("");
  const copyTimerRef = useRef(null);
  const openMessageMenu = useCallback((message, point) => setMessageMenu({ message, point }), []);
  const closeMessageMenu = useCallback(() => setMessageMenu(null), []);
  // BUG-148 (D-022.6): in a group, a message of someone she blocked stays folded until she taps «Ver»
  const [shownBlocked, setShownBlocked] = useState(() => new Set());
  const isFolded = (message) => isGroup && message.blockedByMe === true && message.type !== "SYSTEM" && !message.deleted
    && message.senderUsername !== currentUsername && !shownBlocked.has(message.id);
  const showBlocked = (id) => setShownBlocked((prev) => new Set(prev).add(id));

  useEffect(() => () => clearTimeout(copyTimerRef.current), []);

  const copyMessage = async (message) => {
    let notice = t("chat.copied");
    try {
      await navigator.clipboard.writeText(message.content);
    } catch {
      notice = t("chat.copyError");
    }
    setCopyNotice(notice);
    clearTimeout(copyTimerRef.current);
    copyTimerRef.current = setTimeout(() => setCopyNotice(""), 2500);
  };

  // The menu follows the live message: if it gets deleted meanwhile (by her in another session or by moderation), it closes
  const menuMessage = messageMenu
    ? currentMessages.find((message) => message.id === messageMenu.message.id && !message.deleted) ?? null
    : null;
  const menuIsMine = Boolean(menuMessage?.senderUsername) && menuMessage.senderUsername === currentUsername;
  const menuCanDelete = Boolean(menuMessage && onDeleteMessage && canDeleteMessage(menuMessage, { moderationRole, currentUsername }));
  // Someone else's message (not a system one) can be reported (T68, brief S-1)
  const menuCanReport = Boolean(menuMessage && onReportMessage && menuMessage.type !== "SYSTEM" && menuMessage.senderUsername && !menuIsMine);
  // In a private chat the header already opens her profile (DESIGN §4 Chat)
  const menuCanOpenProfile = Boolean(isGroup && menuMessage?.senderUsername && !menuIsMine && onOpenAuthorProfile);

  // Keep the latest callback in a ref so the observer is not recreated on every render
  const onLoadOlderRef = useRef(onLoadOlder);
  useEffect(() => {
    onLoadOlderRef.current = onLoadOlder;
  });
  const canLoadOlder = Boolean(onLoadOlder);

  // Load older messages when the top of the list becomes visible (infinite scroll upwards)
  useEffect(() => {
    const sentinel = topSentinelRef.current;
    if (!sentinel || !hasMoreHistory || !canLoadOlder || olderError || typeof IntersectionObserver === "undefined") return;

    const observer = new IntersectionObserver((entries) => {
      if (entries.some((entry) => entry.isIntersecting) && !loadingOlder) {
        heightBeforeLoadRef.current = containerRef.current?.scrollHeight ?? null;
        onLoadOlderRef.current?.();
      }
    }, { root: containerRef.current, rootMargin: "200px 0px 0px 0px" });

    observer.observe(sentinel);
    return () => observer.disconnect();
  }, [hasMoreHistory, loadingOlder, canLoadOlder, olderError, oldestMessageId]);

  const scrollToBottom = useCallback(() => {
    const container = containerRef.current;
    if (container) container.scrollTop = container.scrollHeight;
    nearBottomRef.current = true;
  }, []);

  // BUG-147: the keyboard shrinks the list from below (the page follows the visual viewport, T29ae) but its scrollTop
  // stays, so the newest messages end up under the keyboard. If she was at the end, she stays at the end.
  useEffect(() => {
    const container = containerRef.current;
    if (!container || typeof ResizeObserver === "undefined") return undefined;
    let lastHeight = container.clientHeight;
    const observer = new ResizeObserver(() => {
      const height = container.clientHeight;
      if (height !== lastHeight && nearBottomRef.current) container.scrollTop = container.scrollHeight;
      lastHeight = height;
    });
    observer.observe(container);
    return () => observer.disconnect();
  }, []);

  const jumpToBottom = () => {
    scrollToBottom();
    setUnseenBelow(null);
  };

  const handleScroll = (event) => {
    const { scrollHeight, scrollTop, clientHeight } = event.currentTarget;
    nearBottomRef.current = scrollHeight - scrollTop - clientHeight < NEAR_BOTTOM_PX;
    if (nearBottomRef.current) setUnseenBelow(null);
  };

  // Open chat, send, receive: go to the end only when she opens the chat, wrote the message or was already at the end.
  // Loading older pages changes the oldest message, not the newest, so it never gets here.
  useLayoutEffect(() => {
    const last = lastSeenRef.current;
    const changedChat = last.chat !== chatKey;
    const changedNewest = last.newest !== newestMessageId;
    lastSeenRef.current = { chat: chatKey, newest: newestMessageId };
    if (!changedChat && !changedNewest) return;

    if (changedChat) nearBottomRef.current = true;
    if (changedChat || last.newest === null || newestIsMine || nearBottomRef.current) {
      scrollToBottom();
    } else if (newestMessageId !== null) {
      // Needs the scroll position read from the DOM before this message was painted, so it cannot be derived in render
      // eslint-disable-next-line react-hooks/set-state-in-effect
      setUnseenBelow(newestMessageId);
    }
  }, [chatKey, newestMessageId, newestIsMine, scrollToBottom]);

  // After prepending a page, shift the scroll by the added height so nothing jumps
  useLayoutEffect(() => {
    const container = containerRef.current;
    if (!container || heightBeforeLoadRef.current == null) return;
    container.scrollTop += container.scrollHeight - heightBeforeLoadRef.current;
    heightBeforeLoadRef.current = null;
  }, [oldestMessageId]);

  // The textarea grows with the text up to ~5 lines
  useLayoutEffect(() => {
    const input = inputRef.current;
    if (!input) return;
    input.style.height = "auto";
    input.style.height = `${Math.min(input.scrollHeight, MAX_INPUT_HEIGHT_PX)}px`;
  }, [draftMessage]);

  const handleInputKeyDown = (event) => {
    if (event.key !== "Enter" || event.shiftKey || event.nativeEvent?.isComposing) return;
    // Enter sends only with a mouse and keyboard; on touch screens it adds a new line
    const isDesktop = typeof window.matchMedia === "function"
      ? window.matchMedia("(hover: hover) and (pointer: fine)").matches
      : true;
    if (!isDesktop) return;
    event.preventDefault();
    onSendMessage();
  };

  // First message of a block: another author, a gap of 5 minutes or more, a new day or a system/deleted message before
  const startsBlock = (messages, index) => {
    if (index === 0) return true;
    const message = messages[index];
    const previous = messages[index - 1];
    if (previous.type === "SYSTEM" || previous.deleted || isFolded(previous) || isFolded(message)) return true;
    if (previous.senderUsername !== message.senderUsername) return true;
    if (dayLabelFor(messages, index)) return true;
    const current = parseMessageDate(message.sentAt);
    const before = parseMessageDate(previous.sentAt);
    if (!current || !before) return true;
    return current.getTime() - before.getTime() >= BLOCK_GAP_MS;
  };

  // T54: last message of a run (same author, under 5 minutes apart, same day): the next one starts a new block
  const endsRun = (messages, index) => index === messages.length - 1 || startsBlock(messages, index + 1);

  // A new calendar day starts here (also the very first message)
  const dayLabelFor = (messages, index) => {
    const currentDate = parseMessageDate(messages[index]?.sentAt);
    if (!currentDate) return "";
    const previousDate = index > 0 ? parseMessageDate(messages[index - 1]?.sentAt) : null;
    if (previousDate && isSameDay(currentDate, previousDate)) return "";
    return formatDayLabel(messages[index].sentAt);
  };

  const titleAvatar = (
    <span className="chat-avatar" aria-hidden="true">
      {selectedChat.avatarUrl ? (
        <img
          src={selectedChat.avatarUrl}
          alt={selectedChat.name}
          className="chat-avatar-image"
          onError={onSelectedAvatarError}
        />
      ) : (
        selectedChat.avatar
      )}
    </span>
  );

  return (
    <>
      <PageHeader
        onBack={onLeaveChat}
        backLabel={t("common.backShort")}
      >
        {originSubtitle ? (
          // T108: a quedada chat says which quedada it is, and that line opens it. A link cannot live inside the
          // button, so the button covers the whole title underneath and the link sits on top of it
          <div className="chat-title chat-title--linked">
            <button type="button" className="chat-title__hit" aria-label={selectedChat.name} onClick={() => onOpenGroupInfo?.()} />
            {titleAvatar}
            <span className="chat-title-text">
              <span className="chat-name" aria-hidden="true">{selectedChat.name}</span>
              <a
                className="chat-status chat-status--link"
                href={`/events/${encodeURIComponent(groupOrigin.id)}`}
                onClick={(event) => {
                  event.preventDefault();
                  onOpenEvent?.(groupOrigin);
                }}
              >
                {originSubtitle}
              </a>
            </span>
          </div>
        ) : (
          // BUG-171: a real button, so the profile or the group info is reachable by keyboard and screen reader
          <button
            type="button"
            className="chat-title"
            onClick={(event) => (isGroup && onOpenGroupInfo ? onOpenGroupInfo() : onOpenUserProfile(selectedChat, event))}
          >
            {titleAvatar}
            <span className="chat-title-text">
              <span className="chat-name">{selectedChat.name}</span>
              {(isGroup || showHandle) && (
                <span className="chat-status">
                  {isGroup ? groupSubtitle(groupParticipants?.names, groupParticipants?.count) : handle}
                </span>
              )}
            </span>
          </button>
        )}
      </PageHeader>

      <div
        className={`messages${menuMessage ? " messages--menu-open" : ""}`}
        ref={containerRef}
        onScroll={handleScroll}
        role="log"
        aria-live="polite"
        aria-relevant="additions"
        aria-label={t("chat.messagesWith", { name: selectedChat.name })}
      >
        {hasMoreHistory && (
          <div ref={topSentinelRef} className="messages-load-older" aria-live="polite">
            {loadingOlder ? t("chat.loadingOlder") : ""}
            {olderError && !loadingOlder && (
              <>
                <span role="alert">{t("chat.olderError")}</span>{" "}
                <Button variant="secondary" size="small" onClick={() => onLoadOlder?.()}>{t("common.retry")}</Button>
              </>
            )}
          </div>
        )}
        {historyStatus === "error" && currentMessages.length === 0 && (
          <EmptyState
            title={t("chat.loadError")}
            action={<Button variant="secondary" size="small" onClick={onRetryHistory}>{t("common.retry")}</Button>}
          />
        )}
        {historyStatus === "loading" && currentMessages.length === 0 && (
          <div role="status" aria-label={t("chat.loading")} className="messages-skeleton">
            <Skeleton width="55%" height="2.25rem" />
            <Skeleton width="40%" height="2.25rem" className="messages-skeleton__sent" />
            <Skeleton width="65%" height="2.25rem" />
          </div>
        )}
        {historyStatus === "loaded" && currentMessages.length === 0 && (
          <EmptyState
            title={emptyTitle}
            description={canWrite ? t("chat.emptyHint") : undefined}
          />
        )}

        {currentMessages.map((message, index) => {
          const isSystem = message.type === "SYSTEM";
          const isSent = message.senderUsername === currentUsername;
          const folded = isFolded(message);
          const runTime = !isSystem && !message.deleted && !folded && endsRun(currentMessages, index) ? formatMessageTime(message.sentAt) : "";
          const dayLabel = dayLabelFor(currentMessages, index);

          const showAuthor = isGroup && !isSent && !isSystem && !message.deleted && !folded && Boolean(message.senderUsername);
          const blockStart = showAuthor && startsBlock(currentMessages, index);
          const authorName = message.senderFullName || message.senderUsername;

          return (
            <div key={`${message.id}-${index}`} className="message-row">
              {dayLabel && (
                <div className="message-day-separator" role="separator" aria-label={dayLabel}>
                  <span>{dayLabel}</span>
                </div>
              )}

              {isSystem ? (
                // Group events (T12): centered, no sender, text composed from the payload
                <div className="message-system">{systemMessageText(message, currentUsername)}</div>
              ) : message.deleted ? (
                // Deleted by its author or by moderation (T20d, T29ad): it stays as a notice while the chat is open
                <div className="message-system message-deleted">{deletedMessageText(message)}</div>
              ) : folded ? (
                <div className="message-system message-folded">
                  {t("chat.blockedMessage")} ·{" "}
                  <button type="button" className="message-folded__show" onClick={() => showBlocked(message.id)}>{t("chat.show")}</button>
                </div>
              ) : (
                <div
                  className={`message-line ${isSent ? "sent" : "received"}${showAuthor ? " message-line--grouped" : ""}`}
                  {...(blockStart && showAuthor ? { role: "group", "aria-label": authorName } : {})}
                >
                  {showAuthor && (
                    blockStart ? (
                      <button
                        type="button"
                        className="message-avatar"
                        aria-label={t("chat.viewProfileOf", { name: authorName })}
                        onClick={() => onOpenAuthorProfile?.(message.senderUsername)}
                      >
                        <Avatar src={message.senderAvatarUrl} name={authorName} size={28} />
                      </button>
                    ) : (
                      <span className="message-avatar message-avatar--spacer" aria-hidden="true" />
                    )
                  )}
                  <div className="message-body">
                    {blockStart && (
                      // Who wrote the block, once above its first bubble (Yago, 2026-11-13)
                      <span className="message-author">{message.senderUsername}</span>
                    )}
                    <MessageBubble message={message} isSent={isSent} active={menuMessage?.id === message.id} onOpenMenu={openMessageMenu} time={runTime} />
                  </div>
                </div>
              )}
            </div>
          );
        })}
        {hasNewBelow && (
          <button type="button" className="messages-new-below" onClick={jumpToBottom}>
            {t("chat.newMessages")}
          </button>
        )}
      </div>

      <PopoverMenu
        open={Boolean(menuMessage)}
        onClose={closeMessageMenu}
        position={messageMenu?.point}
        label={t("chat.messageOptions")}
      >
        {menuMessage?.content && (
          <PopoverMenuItem onClick={() => copyMessage(menuMessage)}>{t("chat.copy")}</PopoverMenuItem>
        )}
        {menuCanOpenProfile && (
          <PopoverMenuItem onClick={() => onOpenAuthorProfile(menuMessage.senderUsername)}>{t("chat.viewProfile")}</PopoverMenuItem>
        )}
        {menuCanReport && (
          <PopoverMenuItem onClick={() => onReportMessage(menuMessage)}>{t("chat.report")}</PopoverMenuItem>
        )}
        {menuCanDelete && (
          <PopoverMenuItem danger onClick={() => onDeleteMessage(menuMessage)}>{t("messages.delete")}</PopoverMenuItem>
        )}
      </PopoverMenu>
      {copyNotice && <p className="message-copy-notice" role="status">{copyNotice}</p>}

      {!websocketConnected && CONNECTION_NOTICES.includes(websocketStatus) && (
        <p className="message-connection-status" role="status">{t(`chat.connection.${websocketStatus}`)}</p>
      )}
      {sendError && (
        <p className="message-send-error" role="alert">{sendError}</p>
      )}
      {requestActions ? (
        <div className="message-input message-request-bar" role="group" aria-label={t("chat.request")}>
          <Button variant="outline" disabled={requestActions.busy} onClick={requestActions.onDelete}>{t("messages.delete")}</Button>
          <Button variant="primary" disabled={requestActions.busy} onClick={requestActions.onAccept}>{t("followRequests.accept")}</Button>
          <OverflowMenu label={t("chat.requestOptions")} buttonClassName="message-request-more">
            <PopoverMenuItem onClick={requestActions.onReport}>{t("chat.report")}</PopoverMenuItem>
            <PopoverMenuItem danger onClick={requestActions.onBlock}>{t("chat.block")}</PopoverMenuItem>
          </OverflowMenu>
        </div>
      ) : !canWrite ? (
        // T37: "Solo la moderación puede escribir": she reads, and the composer gives way to the reason
        <p className="message-input message-input--locked" role="status">{lockedText ?? t("messages.lockedCommunity")}</p>
      ) : (
        <div className="message-input">
          <textarea
            ref={inputRef}
            rows={1}
            placeholder={t("chat.placeholder")}
            maxLength={CHAT.MAX_MESSAGE_LENGTH}
            aria-label={t("chat.message")}
            value={draftMessage}
            onChange={(e) => onDraftChange(e.target.value)}
            onKeyDown={handleInputKeyDown}
          />
          {draftMessage.length >= COUNTER_THRESHOLD && (
            <span className="message-counter" aria-live="polite">
              {draftMessage.length}/{CHAT.MAX_MESSAGE_LENGTH}
            </span>
          )}
          <button
            type="button"
            className="message-send-btn"
            // BUG-147: tapping send must not take the focus from the field, or the keyboard closes after each message
            onPointerDown={(event) => event.preventDefault()}
            onMouseDown={(event) => event.preventDefault()}
            onClick={onSendMessage}
            disabled={!draftMessage.trim() || !websocketConnected || Boolean(awaitingNotice)}
            aria-label={t("chat.send")}
          >
            <FaPaperPlane aria-hidden="true" />
          </button>
          {awaitingNotice && <p className="message-awaiting-notice" role="status">{awaitingNotice}</p>}
        </div>
      )}
    </>
  );
};

export default ChatPane;
