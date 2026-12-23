import { useCallback, useState } from "react";
import Avatar from "../../../shared/ui/Avatar";
import Button from "../../../shared/forms/Button";
import EmptyState from "../../../shared/ui/EmptyState";
import FormError from "../../../shared/forms/FormError";
import Skeleton from "../../../shared/ui/Skeleton";
import { useCursorList } from "../../../features/communities/hooks/useCursorList";
import {
  getBannedRequest,
  getJoinRequestsRequest,
  unbanMemberRequest,
  approveJoinRequest,
  rejectJoinRequest,
} from "../../../features/communities/services/communities.service";
import { communityErrorMessage } from "../../../features/communities/utils/communityErrors";
import "./CommunityModeration.css";
import LoadMore from "../../../shared/ui/LoadMore";
import { intlLocale } from "../../../i18n/locale.js";
import { useTranslation } from "react-i18next";

const formatDate = (iso) => (iso ? new Date(iso).toLocaleString(intlLocale(), { dateStyle: "medium", timeStyle: "short" }) : "");

function useRowAction(communityId, removeItem) {
  const [busy, setBusy] = useState(null);
  const [error, setError] = useState("");
  const run = async (username, action) => {
    setBusy(username);
    setError("");
    try {
      await action(communityId, username);
      removeItem((item) => item.username === username);
    } catch (err) {
      setError(communityErrorMessage(err));
      // 404 on a request someone else already decided: the row is stale, drop it
      if (err.status === 404) removeItem((item) => item.username === username);
    } finally {
      setBusy(null);
    }
  };
  return { busy, run, error };
}

function ListShell({ list, empty, error, children }) {
  if (list.loading) return <Skeleton width="100%" height="4rem" />;
  // A failed "Cargar más" keeps the rows already loaded: the error goes above the button (BUG-180)
  if (list.error && list.items.length === 0) return <FormError message={communityErrorMessage(list.error)} />;
  if (list.items.length === 0) return <EmptyState title={empty.title} description={empty.description} />;
  return (
    <>
      <FormError message={error} />
      <ul className="moderation-list">{children}</ul>
      <FormError message={list.error ? communityErrorMessage(list.error) : ""} />
      <LoadMore hasMore={list.hasMore} loading={list.loadingMore} onLoadMore={list.loadMore} variant="secondary" />
    </>
  );
}

/** "Expulsadas": who, when, why and who expelled her, with "Readmitir" (staff only). */
export function BannedList({ community }) {
  const { t } = useTranslation();
  const fetchPage = useCallback((before) => getBannedRequest(community.id, before), [community.id]);
  const list = useCursorList(fetchPage);
  const { busy, run, error } = useRowAction(community.id, list.removeItem);

  return (
    <ListShell list={list} error={error} empty={{ title: t("moderation.banned.empty"), description: t("moderation.banned.emptyText") }}>
      {list.items.map((person) => (
        <li key={person.id || person.username} className="moderation-item">
          <Avatar src={person.profilePictureUrl} name={person.fullName || person.username} size="md" />
          <div className="moderation-item__info">
            <strong>{person.fullName || person.username}</strong>
            <span className="moderation-item__meta">@{person.username}</span>
            <span className="moderation-item__meta">
              {person.bannedBy
                ? t("moderation.banned.byOn", { date: formatDate(person.bannedAt), username: person.bannedBy })
                : t("moderation.banned.on", { date: formatDate(person.bannedAt) })}
            </span>
            {person.reason && <span className="moderation-item__reason">Motivo: {person.reason}</span>}
          </div>
          <div className="moderation-item__actions">
            <Button
              variant="outline"
              size="small"
              disabled={busy === person.username}
              onClick={() => run(person.username, unbanMemberRequest)}
            >
              {t("moderation.banned.unban")}
            </Button>
          </div>
        </li>
      ))}
    </ListShell>
  );
}

/** Pending requests to join a private community, with accept / reject. */
export function JoinRequestList({ community }) {
  const { t } = useTranslation();
  const fetchPage = useCallback((before) => getJoinRequestsRequest(community.id, before), [community.id]);
  const list = useCursorList(fetchPage);
  const { busy, run, error } = useRowAction(community.id, list.removeItem);

  return (
    <ListShell list={list} error={error} empty={{ title: t("moderation.requests.empty"), description: t("moderation.requests.emptyText") }}>
      {list.items.map((person) => (
        <li key={person.id || person.username} className="moderation-item">
          <Avatar src={person.profilePictureUrl} name={person.fullName || person.username} size="md" />
          <div className="moderation-item__info">
            <strong>{person.fullName || person.username}</strong>
            <span className="moderation-item__meta">@{person.username}</span>
            <span className="moderation-item__meta">Solicitud del {formatDate(person.requestedAt)}</span>
          </div>
          <div className="moderation-item__actions">
            <Button
              size="small"
              disabled={busy === person.username}
              onClick={() => run(person.username, approveJoinRequest)}
            >
              {t("moderation.requests.accept")}
            </Button>
            <Button
              variant="outline"
              size="small"
              disabled={busy === person.username}
              onClick={() => run(person.username, rejectJoinRequest)}
            >
              {t("moderation.requests.reject")}
            </Button>
          </div>
        </li>
      ))}
    </ListShell>
  );
}
