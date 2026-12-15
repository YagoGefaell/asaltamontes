import { FiBellOff, FiPlus } from "react-icons/fi";
import { isMuted } from "../../../features/messages/utils/chatMute";
import Skeleton from "../../../shared/ui/Skeleton";
import PageHeader from "../../../shared/ui/PageHeader";
import EmptyState from "../../../shared/ui/EmptyState";
import EmptyNote from "../../../shared/ui/EmptyNote";
import Button from "../../../shared/forms/Button";
import { formatters } from "../../../utils/helpers";
import LoadMore from "../../../shared/ui/LoadMore";
import Tabs from "../../../shared/ui/Tabs";

const INBOX_LABELS = { EVENTS: "Quedadas", PRIVATE: "Privados" };

// T67: each tab says how many of its chats have something unread
const inboxTab = (id, unread) => ({
  id,
  label: unread > 0 ? (
    <>
      {INBOX_LABELS[id]}
      <span className="inbox-tab-count" aria-hidden="true">{unread > 99 ? "99+" : unread}</span>
    </>
  ) : INBOX_LABELS[id],
  ariaLabel: unread > 0 ? `${INBOX_LABELS[id]}, ${unread} sin leer` : undefined,
});

/**
 * One chat of the list. A muted chat (T55c, D-049; muted from the group info or the profile) shows a crossed bell and
 * its unread count in grey.
 */
const ChatRow = ({ chat, avatarUrl, initial, onEnterChat, onAvatarError, formatMessageTime }) => {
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
          {muted && <FiBellOff className="contact-muted-icon" role="img" aria-label="Silenciado" />}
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
          aria-label={`${chat.unreadCount} mensajes sin leer`}
        >
          {chat.unreadCount > 99 ? "99+" : chat.unreadCount}
        </span>
      )}
    </button>
  );
};

const ConversationsPane = ({
  loadingChats,
  errorChats,
  chats,
  inbox = "EVENTS",
  onInboxChange,
  unreadByInbox = { EVENTS: 0, PRIVATE: 0 },
  onEnterChat,
  onAvatarError,
  formatMessageTime,
  onCreateGroup,
  creatingGroup,
  onBack,
  hasMoreChats = false,
  loadingMoreChats = false,
  onLoadMoreChats,
}) => {
  return (
    <>
      <PageHeader
        title="Mensajes"
        onBack={onBack}
        actions={
          <button type="button" onClick={onCreateGroup} disabled={creatingGroup} aria-label="Crear grupo" title="Crear grupo">
            <FiPlus aria-hidden="true" />
          </button>
        }
      />

      <Tabs
        tabs={[inboxTab("EVENTS", unreadByInbox.EVENTS), inboxTab("PRIVATE", unreadByInbox.PRIVATE)]}
        value={inbox}
        onChange={onInboxChange}
        label="Tipo de conversación"
        idPrefix="inbox-tab"
      />

      <div
        className="contacts-list"
        role="tabpanel"
        id={`inbox-tab-panel-${inbox}`}
        aria-labelledby={`inbox-tab-${inbox}`}
      >
        {loadingChats && (
          <div role="status" aria-label="Cargando conversaciones" className="contacts-skeleton">
            {[0, 1, 2, 3].map((i) => (
              <div key={i} className="contacts-skeleton__row">
                <Skeleton circle width="44px" height="44px" />
                <Skeleton width="60%" height="1rem" />
              </div>
            ))}
          </div>
        )}

        {!loadingChats && errorChats && (
          <EmptyState title="No se pudieron cargar las conversaciones." description={errorChats} />
        )}

        {!loadingChats && !errorChats && chats.length === 0 && (inbox === "EVENTS"
          ? <EmptyNote text="No tienes chats de quedadas activas." actionLabel="Busca una quedada" to="/events" />
          : <EmptyNote text="Aún no tienes conversaciones." actionLabel="Crea un grupo" onAction={onCreateGroup} />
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
            label="Cargar más conversaciones"
            className="contacts-load-more"
          />
        )}
      </div>
    </>
  );
};

export default ConversationsPane;