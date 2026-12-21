import { useCallback, useEffect, useState } from "react";
import Avatar from "../../../shared/ui/Avatar";
import BottomSheet from "../../../shared/ui/BottomSheet";
import { FiMoreHorizontal } from "react-icons/fi";
import EmptyState from "../../../shared/ui/EmptyState";
import Input from "../../../shared/forms/Input";
import ConfirmSheet from "../../../shared/ui/ConfirmSheet";
import Skeleton from "../../../shared/ui/Skeleton";
import FormError from "../../../shared/forms/FormError";
import {
  COMMUNITIES_PAGE_SIZE,
  getCommunityMembersPageRequest,
  setMemberRoleRequest,
  muteMemberRequest,
  unmuteMemberRequest,
  banMemberRequest,
  transferOwnershipRequest,
} from "../../../features/communities/services/communities.service";
import { communityErrorMessage } from "../../../features/communities/utils/communityErrors";
import "./CommunityModeration.css";
import LoadMore from "../../../shared/ui/LoadMore";

const ROLE_LABEL = { OWNER: "Propietaria", MODERATOR: "Moderadora" };
const REASON_MAX = 300;

/**
 * Members management (T19b). Owner: roles, transfer, mute, expel. Moderator: mute and expel plain members only
 * (the backend enforces it too; here the buttons just are not offered).
 */
export default function MemberAdminList({ community, onOwnershipTransferred }) {
  const isOwner = community.role === "OWNER";
  const [members, setMembers] = useState([]);
  const [page, setPage] = useState(0);
  // Expelled since the last page: they leave the backend list and shift the next ones back (BUG-214)
  const [removed, setRemoved] = useState(0);
  const [hasMore, setHasMore] = useState(false);
  const [loading, setLoading] = useState(true);
  const [loadingMore, setLoadingMore] = useState(false);
  const [error, setError] = useState(null);
  const [busy, setBusy] = useState(null);
  const [selected, setSelected] = useState(null);
  const [banTarget, setBanTarget] = useState(null);
  const [reason, setReason] = useState("");
  const [transferTarget, setTransferTarget] = useState(null);
  const [dialogError, setDialogError] = useState(null);
  const [actionError, setActionError] = useState("");

  useEffect(() => {
    let cancelled = false;
    getCommunityMembersPageRequest(community.id, 0)
      .then((result) => {
        if (cancelled) return;
        setMembers(result.items);
        setHasMore(result.hasMore);
        setPage(0);
        setRemoved(0);
      })
      .catch((err) => { if (!cancelled) setError(communityErrorMessage(err)); })
      .finally(() => { if (!cancelled) setLoading(false); });
    return () => { cancelled = true; };
  }, [community.id]);

  const loadMore = async () => {
    setLoadingMore(true);
    // Re-asks for the pages the expulsions shifted; the repeated ones are filtered out below
    const next = page + 1 - Math.ceil(removed / COMMUNITIES_PAGE_SIZE);
    try {
      const result = await getCommunityMembersPageRequest(community.id, next);
      setMembers((prev) => {
        const seen = new Set(prev.map((m) => m.username));
        return [...prev, ...result.items.filter((m) => !seen.has(m.username))];
      });
      setHasMore(result.hasMore);
      setPage(next);
      setRemoved(0);
    } catch (err) {
      setActionError(communityErrorMessage(err));
    } finally {
      setLoadingMore(false);
    }
  };

  const patch = useCallback((username, changes) => {
    setMembers((prev) => prev.map((m) => (m.username === username ? { ...m, ...changes } : m)));
  }, []);

  const run = async (username, action, onDone) => {
    setBusy(username);
    setActionError("");
    try {
      await action();
      onDone();
    } catch (err) {
      setActionError(communityErrorMessage(err));
    } finally {
      setBusy(null);
    }
  };

  const toggleModerator = (member) => {
    const next = member.role === "MODERATOR" ? "MEMBER" : "MODERATOR";
    run(member.username, () => setMemberRoleRequest(community.id, member.username, next), () => {
      patch(member.username, { role: next });
    });
  };

  const toggleMute = (member) => {
    const muted = member.status === "MUTED";
    run(
      member.username,
      () => (muted ? unmuteMemberRequest(community.id, member.username) : muteMemberRequest(community.id, member.username)),
      () => {
        patch(member.username, { status: muted ? "ACTIVE" : "MUTED" });
      },
    );
  };

  // Closes the actions sheet and hands the member to the chosen action
  const pick = (action) => {
    const member = selected;
    setSelected(null);
    action(member);
  };

  const closeBan = () => {
    if (busy) return;
    setBanTarget(null);
    setReason("");
    setDialogError(null);
  };

  const confirmBan = async () => {
    const target = banTarget;
    setBusy(target.username);
    setDialogError(null);
    try {
      await banMemberRequest(community.id, target.username, reason);
      setMembers((prev) => prev.filter((m) => m.username !== target.username));
      setRemoved((n) => n + 1);
      setBanTarget(null);
      setReason("");
    } catch (err) {
      setDialogError(communityErrorMessage(err));
    } finally {
      setBusy(null);
    }
  };

  const confirmTransfer = async () => {
    const target = transferTarget;
    setBusy(target.username);
    setDialogError(null);
    try {
      await transferOwnershipRequest(community.id, target.username);
      setTransferTarget(null);
      onOwnershipTransferred?.();
    } catch (err) {
      setDialogError(communityErrorMessage(err));
    } finally {
      setBusy(null);
    }
  };

  if (loading) {
    return <Skeleton width="100%" height="4rem" />;
  }
  if (error) {
    return <FormError message={error} />;
  }
  if (members.length === 0) {
    return <EmptyState title="Todavía no hay más miembros" description="Cuando alguien se una, aparecerá aquí." />;
  }

  return (
    <>
      <FormError message={actionError} />
      <ul className="moderation-list">
        {members.map((member) => {
          const isModerator = member.role === "MODERATOR";
          const canModerate = member.role !== "OWNER" && (isOwner || !isModerator);
          const muted = member.status === "MUTED";
          const name = member.fullName || member.username;
          const content = (
            <>
              <Avatar src={member.profilePictureUrl} name={name} size="md" />
              <div className="moderation-item__info">
                <strong>{name}</strong>
                <span className="moderation-item__meta">@{member.username}</span>
                <span className="moderation-item__badges">
                  {ROLE_LABEL[member.role] && <span className="moderation-badge">{ROLE_LABEL[member.role]}</span>}
                  {muted && <span className="moderation-badge moderation-badge--warning">Silenciada</span>}
                </span>
              </div>
            </>
          );
          return (
            <li key={member.username}>
              {canModerate ? (
                <button
                  type="button"
                  className="moderation-item moderation-item--button"
                  onClick={() => { setActionError(""); setSelected(member); }}
                  aria-label={`Opciones de ${name}`}
                >
                  {content}
                  <FiMoreHorizontal className="moderation-item__more" aria-hidden="true" />
                </button>
              ) : (
                <div className="moderation-item">{content}</div>
              )}
            </li>
          );
        })}
      </ul>
      <LoadMore hasMore={hasMore} loading={loadingMore} onLoadMore={loadMore} variant="secondary" />

      <BottomSheet
        open={!!selected}
        title={selected ? `@${selected.username}` : ""}
        onClose={() => setSelected(null)}
      >
        {selected && (
          <div className="moderation-actions">
            {isOwner && (
              <button type="button" className="moderation-actions__item" disabled={!!busy} onClick={() => pick(toggleModerator)}>
                {selected.role === "MODERATOR" ? "Quitar moderación" : "Hacer moderadora"}
              </button>
            )}
            <button type="button" className="moderation-actions__item" disabled={!!busy} onClick={() => pick(toggleMute)}>
              {selected.status === "MUTED" ? "Quitar silencio" : "Silenciar"}
            </button>
            {isOwner && (
              <button type="button" className="moderation-actions__item" disabled={!!busy} onClick={() => pick(setTransferTarget)}>
                Transferir propiedad
              </button>
            )}
            <button type="button" className="moderation-actions__item moderation-actions__item--danger" disabled={!!busy} onClick={() => pick(setBanTarget)}>
              Expulsar
            </button>
          </div>
        )}
      </BottomSheet>

      <ConfirmSheet
        open={!!banTarget}
        title={banTarget ? `Expulsar a @${banTarget.username}` : ""}
        message="Dejará de ver la comunidad como miembro y no podrá volver a unirse hasta que la readmitas."
        confirmLabel="Expulsar"
        destructive
        loading={!!busy}
        error={dialogError || ""}
        onConfirm={confirmBan}
        onCancel={closeBan}
      >
        <Input
          as="textarea"
          id="ban-reason"
          label="Motivo (opcional)"
          rows="3"
          maxLength={REASON_MAX}
          value={reason}
          onChange={(e) => setReason(e.target.value)}
          placeholder="Queda en el registro de moderación"
        />
      </ConfirmSheet>

      <ConfirmSheet
        open={!!transferTarget}
        title="Transferir la propiedad"
        message={`@${transferTarget?.username} pasará a ser la propietaria de la comunidad y tú serás moderadora. Solo ella podrá devolvértela.${community.verified ? " La comunidad dejará de estar verificada." : ""}`}
        confirmLabel="Transferir"
        destructive
        loading={!!busy}
        error={dialogError || ""}
        onConfirm={confirmTransfer}
        onCancel={() => { if (!busy) { setTransferTarget(null); setDialogError(null); } }}
      />
    </>
  );
}
