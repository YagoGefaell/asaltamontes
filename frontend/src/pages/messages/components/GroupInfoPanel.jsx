import { useTranslation } from "react-i18next";
import { useCallback, useContext, useEffect, useRef, useState } from "react";
import { FaCheck, FaChevronRight, FaPen, FaPlus, FaTimes, FaUsers } from "react-icons/fa";
import Button from "../../../shared/forms/Button.jsx";
import Avatar from "../../../shared/ui/Avatar.jsx";
import PopoverMenu, { PopoverMenuItem } from "../../../shared/ui/PopoverMenu.jsx";
import ConfirmSheet from "../../../shared/ui/ConfirmSheet.jsx";
import ImageUploader from "../../../shared/ui/ImageUploader.jsx";
import PageHeader from "../../../shared/ui/PageHeader.jsx";
import SearchField from "../../../shared/ui/SearchField.jsx";
import Skeleton from "../../../shared/ui/Skeleton.jsx";
import ToggleSwitch from "../../../shared/ui/ToggleSwitch.jsx";
import { MEDIA_PURPOSE } from "../../../features/media/services/media.service.js";
import { getUsersByUsername } from "../../../features/users/services/users.service.js";
import {
  addParticipantsRequest,
  changeParticipantRoleRequest,
  getGroupDetailsRequest,
  leaveGroupRequest,
  removeParticipantRequest,
  setWriteModeRequest,
  updateGroupRequest,
} from "../../../features/messages/services/messages.service.js";
import "./GroupInfoPanel.css";
import LoadMore from "../../../shared/ui/LoadMore";
import { ConversationsContext } from "../../../features/messages/hooks/conversations.context";
import { useChatMute } from "../../../features/messages/hooks/useChatMute";
import { isMuted } from "../../../features/messages/utils/chatMute";

const PAGE_SIZE = 20;

// groups.origin.<type>: «Chat de la comunidad» / «Chat de la quedada»
const ORIGIN_TYPES = ["COMMUNITY", "EVENT"];

// T37: who still writes with the mode on, named after the kind of chat (groups.writeMode.<type>)
const WRITE_MODE_TYPES = ["COMMUNITY", "EVENT"];

/**
 * "Info del grupo" (T12, T29r): foto y nombre arriba (editables en el sitio por las administradoras), ajustes,
 * participantes (las acciones salen en una hoja inferior al tocar la fila) y salir. Ocultar controles es solo
 * cortesía: el servidor decide quién puede hacer qué.
 */
const GroupInfoPanel = ({ chat, currentUsername, onClose, onGroupChanged, onLeft, onOpenProfile, onSendMessage, onOpenOrigin }) => {
  const { t } = useTranslation();
  const conversationId = chat.id;
  const [details, setDetails] = useState(null);
  const [participants, setParticipants] = useState([]);
  const [page, setPage] = useState(0);
  const [status, setStatus] = useState("loading");
  const [loadingMore, setLoadingMore] = useState(false);
  const [busy, setBusy] = useState(false);
  const [actionError, setActionError] = useState(null);
  const [editingName, setEditingName] = useState(false);
  const [name, setName] = useState(chat.name || "");
  const [adding, setAdding] = useState(false);
  const [query, setQuery] = useState("");
  const [results, setResults] = useState([]);
  const [searching, setSearching] = useState(false);
  const [selected, setSelected] = useState(null);
  const [selectedRect, setSelectedRect] = useState(null);
  const [toExpel, setToExpel] = useState(null);
  const [confirmLeave, setConfirmLeave] = useState(false);
  const nameInputRef = useRef(null);
  // T55c: mute this chat; the list holds the current state, the prop may be older
  const { chats: listedChats = [] } = useContext(ConversationsContext) ?? {};
  const liveChat = listedChats.find((c) => String(c.id) === String(conversationId)) ?? chat;
  const muted = isMuted(liveChat);
  const [muteBusy, setMuteBusy] = useState(false);
  const { mute, unmute, error: muteError } = useChatMute();
  const toggleMute = async () => {
    if (muteBusy) return;
    setMuteBusy(true);
    await (muted ? unmute(conversationId) : mute(conversationId));
    setMuteBusy(false);
  };

  const isAdmin = details?.myRole === "ADMIN";
  const managed = Boolean(details?.managed);
  const origin = details?.origin;
  const total = details?.participants?.totalElements ?? participants.length;
  const hasMore = participants.length < total;
  const sheetOpen = Boolean(selected) || Boolean(toExpel) || confirmLeave;

  const applyDetails = useCallback((next) => {
    setDetails(next);
    setParticipants(next.participants?.content ?? []);
    setPage(0);
    setName(next.name || "");
    onGroupChanged?.(next);
  }, [onGroupChanged]);

  const load = useCallback(async () => {
    setStatus("loading");
    try {
      applyDetails(await getGroupDetailsRequest(conversationId, { page: 0, size: PAGE_SIZE }));
      setStatus("loaded");
    } catch {
      setStatus("error");
    }
  }, [conversationId, applyDetails]);

  useEffect(() => {
    load();
  }, [load]);

  useEffect(() => {
    if (editingName) nameInputRef.current?.focus();
  }, [editingName]);

  const loadMore = async () => {
    if (loadingMore || !hasMore) return;
    setLoadingMore(true);
    try {
      const next = await getGroupDetailsRequest(conversationId, { page: page + 1, size: PAGE_SIZE });
      setParticipants((prev) => {
        const known = new Set(prev.map((participant) => participant.username));
        return [...prev, ...(next.participants?.content ?? []).filter((participant) => !known.has(participant.username))];
      });
      setPage(page + 1);
    } catch (error) {
      setActionError(error.message);
    } finally {
      setLoadingMore(false);
    }
  };

  // Runs a change and shows the server's reason if it is refused; resolves to whether it worked
  const run = async (action) => {
    if (busy) return false;
    setBusy(true);
    setActionError(null);
    try {
      await action();
      return true;
    } catch (error) {
      setActionError(error.message || t("common.actionErrorDot"));
      return false;
    } finally {
      setBusy(false);
    }
  };

  // Reloads the group without going back to the skeleton
  const refresh = async () => applyDetails(await getGroupDetailsRequest(conversationId, { page: 0, size: PAGE_SIZE }));

  useEffect(() => {
    const text = query.trim();
    if (!adding || text.length < 2) {
      setResults([]);
      return undefined;
    }
    let cancelled = false;
    setSearching(true);
    const timeoutId = setTimeout(async () => {
      try {
        const users = await getUsersByUsername(text);
        if (cancelled) return;
        const inGroup = new Set(participants.map((participant) => participant.username.toLowerCase()));
        setResults((Array.isArray(users) ? users : []).filter((user) => {
          const username = String(user?.username || "").toLowerCase();
          return username && username !== String(currentUsername || "").toLowerCase() && !inGroup.has(username);
        }));
      } catch {
        if (!cancelled) setResults([]);
      } finally {
        if (!cancelled) setSearching(false);
      }
    }, 300);
    return () => {
      cancelled = true;
      clearTimeout(timeoutId);
    };
  }, [query, adding, participants, currentUsername]);

  const closeAdding = () => {
    setAdding(false);
    setQuery("");
    setResults([]);
    setActionError(null);
  };

  const addMember = (user) => run(async () => {
    applyDetails(await addParticipantsRequest(conversationId, [user.username]));
    setQuery("");
    setResults([]);
  });

  const expel = async () => {
    const participant = toExpel;
    if (!participant) return;
    const done = await run(async () => {
      await removeParticipantRequest(conversationId, participant.username);
      await refresh();
    });
    if (done) {
      setToExpel(null);
      setSelected(null);
    }
  };

  const toggleRole = async (participant) => {
    const done = await run(async () => {
      await changeParticipantRoleRequest(conversationId, participant.username, participant.role === "ADMIN" ? "MEMBER" : "ADMIN");
      await refresh();
    });
    if (done) setSelected(null);
  };

  const startEditingName = () => {
    setActionError(null);
    setName(details.name || "");
    setEditingName(true);
  };

  const cancelEditingName = () => {
    setName(details.name || "");
    setEditingName(false);
  };

  const saveName = async (event) => {
    event.preventDefault();
    const trimmed = name.trim();
    if (!trimmed || trimmed === details.name) {
      cancelEditingName();
      return;
    }
    const done = await run(async () => applyDetails(await updateGroupRequest(conversationId, { groupName: trimmed })));
    if (done) setEditingName(false);
  };

  const changeImage = (_url, mediaId) => run(async () => {
    // A media id sets the image; null (the uploader's "remove") clears it (D-020)
    applyDetails(await updateGroupRequest(conversationId, { groupMediaId: mediaId || null }));
  });

  const changeWriteMode = (event) => run(async () => {
    applyDetails(await setWriteModeRequest(conversationId, event.target.checked ? "STAFF" : "ALL"));
  });

  const changeHistory = (event) => run(async () => {
    applyDetails(await updateGroupRequest(conversationId, { historyVisibleToNew: event.target.checked }));
  });

  const leave = async () => {
    const done = await run(async () => {
      await leaveGroupRequest(conversationId);
    });
    if (done) {
      setConfirmLeave(false);
      onLeft?.();
    }
  };

  const openActions = (participant, row) => {
    setActionError(null);
    setSelectedRect(row.getBoundingClientRect());
    setSelected(participant);
  };

  const closeActions = () => {
    if (busy) return;
    setSelected(null);
    setActionError(null);
  };

  const pick = (callback) => {
    const user = selected;
    setSelected(null);
    callback?.(user);
  };

  if (adding) {
    return (
      <div className="group-creator-page group-info" aria-label={t("groups.addParticipants")}>
        <PageHeader title={t("groups.addParticipants")} onBack={closeAdding} backLabel={t("groups.backToInfo")} />
        <div className="group-info__body">
          <SearchField label={t("groups.searchUsers")} value={query} onChange={setQuery} onClear={() => setQuery("")} />
          {searching && <p className="group-info__hint" role="status">{t("groups.searching")}</p>}
          {actionError && <p className="group-info__error" role="alert">{actionError}</p>}
          <ul className="group-info__list">
            {results.map((user) => (
              <li key={user.username}>
                <button type="button" className="group-info__row" onClick={() => addMember(user)} disabled={busy}>
                  <Avatar src={user.profilePictureUrl} name={user.fullName || user.username} size="md" />
                  <span className="group-info__text">
                    <span className="group-info__name">{user.fullName || user.username}</span>
                    <span className="group-info__username">@{user.username}</span>
                  </span>
                </button>
              </li>
            ))}
          </ul>
        </div>
      </div>
    );
  }

  return (
    <div className="group-creator-page group-info" aria-label={t("groups.info")}>
      <PageHeader title={t("groups.info")} onBack={onClose} backLabel={t("groups.backToChat")} />

      {status === "loading" && (
        <div className="group-info__body group-info__body--loading" role="status" aria-label={t("groups.loading")}>
          <Skeleton width="112px" height="112px" circle />
          <Skeleton width="60%" height="1.5rem" />
          <Skeleton width="100%" height="3rem" />
          <Skeleton width="100%" height="3rem" />
        </div>
      )}

      {status === "error" && (
        <div className="group-info__body">
          <p className="group-info__error" role="alert">{t("groups.loadError")}</p>
          <Button variant="secondary" size="small" onClick={load}>{t("common.retry")}</Button>
        </div>
      )}

      {status === "loaded" && details && (
        <div className="group-info__body">
          <section className="group-info__hero">
            {isAdmin ? (
              <ImageUploader
                value={details.imageUrl || ""}
                onChange={changeImage}
                purpose={MEDIA_PURPOSE.GROUP_IMAGE}
                label={t("groups.image")}
                chooseLabel={t("groups.chooseImage")}
                changeLabel={t("groups.changeImage")}
                disabled={busy}
                tapToChoose
                emptyIcon={<FaUsers />}
              />
            ) : (
              <Avatar src={details.imageUrl} name={details.name} size={112} />
            )}

            {editingName ? (
              <form className="group-info__rename" onSubmit={saveName}>
                <input
                  ref={nameInputRef}
                  type="text"
                  className="group-info__rename-input"
                  aria-label={t("groups.name")}
                  value={name}
                  onChange={(event) => setName(event.target.value)}
                  onKeyDown={(event) => event.key === "Escape" && cancelEditingName()}
                  maxLength={80}
                  disabled={busy}
                />
                <button type="submit" className="group-info__icon-button" aria-label={t("groups.saveName")} disabled={busy || !name.trim()}>
                  <FaCheck aria-hidden="true" />
                </button>
                <button type="button" className="group-info__icon-button" aria-label={t("groups.cancel")} onClick={cancelEditingName} disabled={busy}>
                  <FaTimes aria-hidden="true" />
                </button>
              </form>
            ) : (
              <div className="group-info__title">
                <h2 className="group-info__group-name">{details.name}</h2>
                {isAdmin && (
                  <button type="button" className="group-info__icon-button" aria-label={t("groups.editName")} onClick={startEditingName}>
                    <FaPen aria-hidden="true" />
                  </button>
                )}
              </div>
            )}
            <p className="group-info__hint">
              {t("groups.summary", { count: details.participantCount })}
            </p>
          </section>

          {actionError && !sheetOpen && <p className="group-info__error" role="alert">{actionError}</p>}

          {managed && origin && (
            <button type="button" className="group-info__row group-info__row--card" onClick={() => onOpenOrigin?.(origin)}>
              <span className="group-info__text">
                <span className="group-info__name">{t(`groups.origin.${ORIGIN_TYPES.includes(origin.type) ? origin.type : "OTHER"}`)} {origin.name}</span>
              </span>
              <FaChevronRight className="group-info__chevron" aria-hidden="true" />
            </button>
          )}

          {/* T55c (D-049): on or off; muted, no push or banner and out of the counters */}
          <div className="group-info__setting">
            <ToggleSwitch checked={muted} onChange={toggleMute} label={t("groups.mute")} />
          </div>
          {muteError && <p className="group-info__error" role="alert">{muteError}</p>}

          {details.canChangeWriteMode && (
            <div className="group-info__setting">
              <ToggleSwitch
                checked={details.writeMode === "STAFF"}
                onChange={changeWriteMode}
                label={t(`groups.writeMode.${WRITE_MODE_TYPES.includes(origin?.type) ? origin.type : "GROUP"}`)}
              />
            </div>
          )}

          {isAdmin && !managed && (
            <div className="group-info__setting">
              <ToggleSwitch
                checked={Boolean(details.historyVisibleToNew)}
                onChange={changeHistory}
                label={t("groups.history")}
              />
            </div>
          )}

          <h3 className="group-info__section">{t("groups.participants")}</h3>
          <ul className="group-info__list">
            {isAdmin && !managed && (
              <li>
                <button type="button" className="group-info__row" onClick={() => setAdding(true)} disabled={busy}>
                  <span className="group-info__add-icon" aria-hidden="true"><FaPlus /></span>
                  <span className="group-info__name">{t("groups.addParticipants")}</span>
                </button>
              </li>
            )}
            {participants.map((participant) => {
              const isMe = participant.username === currentUsername;
              const content = (
                <>
                  <Avatar src={participant.profilePictureUrl} name={participant.fullName || participant.username} size="md" />
                  <span className="group-info__text">
                    <span className="group-info__name">{participant.fullName || participant.username}</span>
                    <span className="group-info__username">@{participant.username}{isMe ? ` ${t("groups.me")}` : ""}</span>
                  </span>
                  {participant.role === "ADMIN" && <span className="group-info__badge">{t("groups.admin")}</span>}
                </>
              );
              return (
                <li key={participant.username}>
                  {isMe ? (
                    <div className="group-info__row group-info__row--static">{content}</div>
                  ) : (
                    <button
                      type="button"
                      className="group-info__row"
                      onClick={(event) => openActions(participant, event.currentTarget)}
                      aria-label={t("groups.optionsOf", { name: participant.fullName || participant.username })}
                    >
                      {content}
                    </button>
                  )}
                </li>
              );
            })}
          </ul>
          <LoadMore hasMore={hasMore} loading={loadingMore} onLoadMore={loadMore} />

          {!managed && (
            <button type="button" className="group-info__leave" onClick={() => setConfirmLeave(true)} disabled={busy}>
              {t("groups.leave")}
            </button>
          )}
        </div>
      )}

      <PopoverMenu
        open={Boolean(selected) && !toExpel}
        label={selected?.fullName || selected?.username || t("groups.participant")}
        anchorRect={selectedRect}
        onClose={closeActions}
        closeOnSelect={false}
      >
        {selected && (
          <>
            <PopoverMenuItem onClick={() => pick((user) => onOpenProfile?.(user.username))}>{t("chat.viewProfile")}</PopoverMenuItem>
            <PopoverMenuItem onClick={() => pick(onSendMessage)}>{t("groups.sendMessage")}</PopoverMenuItem>
            {isAdmin && !managed && (
              <>
                <PopoverMenuItem onClick={() => toggleRole(selected)} disabled={busy}>
                  {selected.role === "ADMIN" ? t("groups.removeAdmin") : t("groups.makeAdmin")}
                </PopoverMenuItem>
                <PopoverMenuItem danger onClick={() => { setActionError(null); setToExpel(selected); }} disabled={busy}>
                  {t("groups.expel")}
                </PopoverMenuItem>
              </>
            )}
            {actionError && <p className="popover-menu__error" role="alert">{actionError}</p>}
          </>
        )}
      </PopoverMenu>

      <ConfirmSheet
        open={Boolean(toExpel)}
        title={t("groups.expelTitle", { name: toExpel?.fullName || toExpel?.username || "" })}
        message={t("groups.expelText")}
        confirmLabel={t("groups.expel")}
        destructive
        loading={busy}
        error={toExpel ? actionError || "" : ""}
        onConfirm={expel}
        onCancel={() => {
          if (busy) return;
          setToExpel(null);
          setSelected(null);
          setActionError(null);
        }}
      />

      <ConfirmSheet
        open={confirmLeave}
        title={t("groups.leaveTitle")}
        message={t("groups.leaveText")}
        confirmLabel={t("groups.leaveConfirm")}
        destructive
        loading={busy}
        error={confirmLeave ? actionError || "" : ""}
        onConfirm={leave}
        onCancel={() => !busy && setConfirmLeave(false)}
      />
    </div>
  );
};

export default GroupInfoPanel;
