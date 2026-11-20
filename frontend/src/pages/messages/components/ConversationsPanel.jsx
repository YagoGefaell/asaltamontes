import { useCallback, useRef, useState } from "react";
import { FiBellOff, FiPlus } from "react-icons/fi";
import PopoverMenu from "../../../shared/ui/PopoverMenu";
import { useLongPress } from "../../../shared/hooks/useLongPress";
import MuteChatMenuItems from "../../../features/messages/components/MuteChatMenuItems";
import { useChatMute } from "../../../features/messages/hooks/useChatMute";
import { isMuted, muteText } from "../../../features/messages/utils/chatMute";
import Skeleton from "../../../shared/ui/Skeleton";
import PageHeader from "../../../shared/ui/PageHeader";
import EmptyState from "../../../shared/ui/EmptyState";
import Button from "../../../shared/forms/Button";
import { formatters } from "../../../utils/helpers";
import LoadMore from "../../../shared/ui/LoadMore";

/**
 * One chat of the list. A tap opens it; a long press, right click or the context-menu key opens its menu, now to mute it
 * (T55c, D-049). A muted chat shows a crossed bell and its unread count in grey.
 */
const ChatRow = ({ chat, avatarUrl, initial, onEnterChat, onAvatarError, formatMessageTime, onOpenMenu }) => {
  // The click that ends a long press must not open the chat as well
  const pressedLong = useRef(false);
  const open = useCallback((point) => {
    pressedLong.current = true;
    onOpenMenu(chat, point);
  }, [chat, onOpenMenu]);
  const pressHandlers = useLongPress(open);
  const muted = isMuted(chat);

  return (
    <button
      type="button"
      className={`contact-item${muted ? " contact-item--muted" : ""}`}
      aria-haspopup="menu"
      {...pressHandlers}
      onPointerDown={(event) => {
        // A new press: whatever the last one was (a right click leaves no click behind), this one starts clean
        pressedLong.current = false;
        pressHandlers.onPointerDown(event);
      }}
      onClick={() => {
        if (pressedLong.current) {
          pressedLong.current = false;
          return;
        }
        onEnterChat(chat);
      }}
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
          {muted && <FiBellOff className="contact-muted-icon" role="img" aria-label={muteText(chat)} />}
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
  const [menu, setMenu] = useState(null); // { chat, point }
  const openMenu = useCallback((chat, point) => setMenu({ chat, point }), []);
  const closeMenu = useCallback(() => setMenu(null), []);
  const { mute, unmute, error: muteError } = useChatMute();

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

      <div className="contacts-list">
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

        {!loadingChats && !errorChats && chats.length === 0 && (
          <EmptyState
            title="Aún no tienes conversaciones."
            description="Escribe a alguien desde su perfil o crea un grupo con el botón +."
          />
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
              onOpenMenu={openMenu}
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

      <PopoverMenu open={Boolean(menu)} onClose={closeMenu} position={menu?.point} label={`Opciones del chat ${menu?.chat.name ?? ""}`}>
        {menu && <MuteChatMenuItems chat={menu.chat} onMute={mute} onUnmute={unmute} />}
      </PopoverMenu>
      {muteError && <p className="contacts-error" role="alert">{muteError}</p>}
    </>
  );
};

export default ConversationsPane;