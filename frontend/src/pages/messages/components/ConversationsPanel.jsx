import { FiBellOff, FiInbox, FiPlus } from "react-icons/fi";
import { useTranslation } from "react-i18next";
import { isMuted } from "../../../features/messages/utils/chatMute";
import Skeleton from "../../../shared/ui/Skeleton";
import PageHeader from "../../../shared/ui/PageHeader";
import EmptyState from "../../../shared/ui/EmptyState";
import EmptyNote from "../../../shared/ui/EmptyNote";
import Button from "../../../shared/forms/Button";
import { formatters } from "../../../utils/helpers";
import LoadMore from "../../../shared/ui/LoadMore";

/**
 * One chat of the list. A muted chat (T55c, D-049; muted from the group info or the profile) shows a crossed bell and
 * its unread count in grey.
 */
export const ChatRow = ({ chat, avatarUrl, initial, onEnterChat, onAvatarError, formatMessageTime }) => {
  const { t } = useTranslation();
  const muted = isMuted(chat);

  return (
    <button
      type="button"
      className={`contact-item${muted ? " contact-item--muted" : ""}`}
      onClick={() => onEnterChat(chat)}
    >
      <div className="avatar-wrapper">
        <div className="contact-avatar" aria-hidden="true">
          {chat.avatarUrl ? (
            <img
              src={avatarUrl}
              alt={chat.name}
              className="contact-avatar-image"
              onError={() => onAvatarError(chat.id)}
            />
          ) : (
            initial
          )}
        </div>
      </div>

      <div className="contact-info">
        <span className="contact-name">
          {chat.name}
          {chat.type === "INDIVIDUAL" && chat.username && chat.username !== chat.name && (
            <span className="contact-username"> @{chat.username}</span>
          )}
          {muted && <FiBellOff className="contact-muted-icon" role="img" aria-label={t("messages.muted")} />}
        </span>
        <span className="contact-preview">{chat.lastMsg}</span>
      </div>

      {chat.lastMessageAt && (
        <span className="contact-time">{formatMessageTime(chat.lastMessageAt)}</span>
      )}

      {chat.unreadCount > 0 && (
        <span
          className={`unread-count${muted ? " unread-count--muted" : ""}`}
          role="img"
          aria-label={t("messages.unread", { count: chat.unreadCount })}
        >
          {chat.unreadCount > 99 ? "99+" : chat.unreadCount}
        </span>
      )}
    </button>
  );
};

/** T130 (D-083): the row that opens her message requests, like a chat; its count is grey, it is not unread. */
const RequestsRow = ({ count, onOpen }) => {
  const { t } = useTranslation();
  return (
  <button type="button" className="contact-item" onClick={onOpen}>
    <div className="avatar-wrapper">
      <div className="contact-avatar contact-avatar--icon" aria-hidden="true">
        <FiInbox />
      </div>
    </div>
    <div className="contact-info">
      <span className="contact-name">{t("messages.requests")}</span>
    </div>
    <span className="unread-count unread-count--muted" role="img" aria-label={t("messages.requestCount", { count })}>
      {count > 99 ? "99+" : count}
    </span>
  </button>
  );
};

const ConversationsPane = ({
  loadingChats,
  errorChats,
  chats,
  onEnterChat,
  onAvatarError,
  formatMessageTime,
  onCreateGroup,
  creatingGroup,
  onBack,
  hasMoreChats = false,
  loadingMoreChats = false,
  onLoadMoreChats,
  requestCount = 0,
  onOpenRequests,
}) => {
  const { t } = useTranslation();
  return (
    <>
      <PageHeader
        title={t("messages.title")}
        onBack={onBack}
        actions={
          <button type="button" onClick={onCreateGroup} disabled={creatingGroup} aria-label={t("messages.createGroup")} title={t("messages.createGroup")}>
            <FiPlus aria-hidden="true" />
          </button>
        }
      />

      <div className="contacts-list">
        {loadingChats && (
          <div role="status" aria-label={t("messages.loading")} className="contacts-skeleton">
            {[0, 1, 2, 3].map((i) => (
              <div key={i} className="contacts-skeleton__row">
                <Skeleton circle width="44px" height="44px" />
                <Skeleton width="60%" height="1rem" />
              </div>
            ))}
          </div>
        )}

        {!loadingChats && errorChats && (
          <EmptyState title={t("messages.loadError")} description={errorChats} />
        )}

        {!loadingChats && requestCount > 0 && <RequestsRow count={requestCount} onOpen={onOpenRequests} />}

        {!loadingChats && !errorChats && chats.length === 0 && (
          <EmptyNote text={t("messages.empty")} actionLabel={t("messages.createGroupAction")} onAction={onCreateGroup} />
        )}

        {!loadingChats && !errorChats && chats.map((chat) => {
          const avatarUrl = formatters.avatar(chat.avatarUrl, chat.name, chat.name);
          const initial = formatters.getInitial(chat.name, chat.name);
          
          return (
            <ChatRow
              key={chat.id}
              chat={chat}
              avatarUrl={avatarUrl}
              initial={initial}
              onEnterChat={onEnterChat}
              onAvatarError={onAvatarError}
              formatMessageTime={formatMessageTime}
            />
          );
        })}

        {!loadingChats && !errorChats && (
          <LoadMore
            hasMore={hasMoreChats}
            loading={loadingMoreChats}
            onLoadMore={onLoadMoreChats}
            label={t("messages.loadMore")}
            className="contacts-load-more"
          />
        )}
      </div>
    </>
  );
};

export default ConversationsPane;