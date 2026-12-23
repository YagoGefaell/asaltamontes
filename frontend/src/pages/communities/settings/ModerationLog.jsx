import { useCallback } from "react";
import Button from "../../../shared/forms/Button";
import EmptyState from "../../../shared/ui/EmptyState";
import FormError from "../../../shared/forms/FormError";
import Skeleton from "../../../shared/ui/Skeleton";
import { useCursorList } from "../../../features/communities/hooks/useCursorList";
import { getModerationLogRequest } from "../../../features/communities/services/communities.service";
import { describeEntry } from "../../../features/communities/utils/moderationLog";
import { communityErrorMessage } from "../../../features/communities/utils/communityErrors";
import "./CommunityModeration.css";
import LoadMore from "../../../shared/ui/LoadMore";
import { intlLocale } from "../../../i18n/locale.js";
import { useTranslation } from "react-i18next";

export default function ModerationLog({ community }) {
  const { t } = useTranslation();
  const fetchPage = useCallback((before) => getModerationLogRequest(community.id, before), [community.id]);
  const list = useCursorList(fetchPage);

  if (list.loading) return <Skeleton width="100%" height="4rem" />;
  if (list.error && list.items.length === 0) return <FormError message={communityErrorMessage(list.error)} />;
  if (list.items.length === 0) {
    return <EmptyState title={t("moderationLog.empty")} description={t("moderationLog.emptyText")} />;
  }

  return (
    <>
      <ul className="moderation-list">
        {list.items.map((entry) => {
          const { text, detail } = describeEntry(entry);
          return (
            <li key={entry.id} className="moderation-item moderation-item--log">
              <div className="moderation-item__info">
                <span>{text}</span>
                {detail && <span className="moderation-item__reason">{detail}</span>}
                <time className="moderation-item__meta" dateTime={entry.createdAt}>
                  {new Date(entry.createdAt).toLocaleString(intlLocale(), { dateStyle: "medium", timeStyle: "short" })}
                </time>
              </div>
            </li>
          );
        })}
      </ul>
      <FormError message={list.error ? communityErrorMessage(list.error) : ""} />
      <LoadMore hasMore={list.hasMore} loading={list.loadingMore} onLoadMore={list.loadMore} variant="secondary" />
    </>
  );
}
