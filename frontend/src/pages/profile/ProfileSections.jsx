import { createContext, useCallback, useContext, useEffect, useMemo, useState } from "react";
import { useTranslation } from "react-i18next";
import { Link } from "react-router-dom";
import { FiChevronRight } from "react-icons/fi";
import EmptyNote from "../../shared/ui/EmptyNote";
import Skeleton from "../../shared/ui/Skeleton";
import Avatar from "../../shared/ui/Avatar";
import Button from "../../shared/forms/Button";
import LoadMore from "../../shared/ui/LoadMore";
import ConnectionNotice from "../../shared/ui/ConnectionNotice";
import { isConnectionError } from "../../lib/api-client";
import EventCard from "../../features/events/components/EventCard";
import { EVENT_ORIGINS } from "../../features/events/utils/eventOrigins.js";
import { useSearchSection } from "../../features/search/hooks/useSearchSection";
import { getMyDraftsRequest, getUserEventsRequest } from "../../features/events/services/events.service";
import { getMyCommunitiesRequest, getUserCommunitiesRequest } from "../../features/communities/services/communities.service";
import { communityPath } from "../../features/communities/utils/communityPath.js";
import { useCursorList } from "../../features/communities/hooks/useCursorList";
import { getUserPostsRequest } from "../../features/posts/services/posts.service";
import PostCard from "../../features/posts/components/PostCard";
import { useLoadMoreOnView } from "../../shared/hooks/useLoadMoreOnView";

// What she organizes goes in a horizontal row of compact cards (Yago, PR 464); «Ver todas» when more than one
export const PROFILE_EVENTS_PREVIEW = 10;
const EVENTS_ON_SCREEN = 1;
// Communities asked for the horizontal row; «Ver todas» when there are more than fit on a phone
const COMMUNITIES_ROW_SIZE = 10;
const COMMUNITIES_ON_SCREEN = 4;

export function Rows({ count = 2, height, testId = "profile-skeleton" }) {
  return (
    <div className="pf-skeletons" data-testid={testId}>
      {Array.from({ length: count }, (_, i) => (
        <Skeleton key={i} height={height} />
      ))}
    </div>
  );
}

export function ErrorBox({ message, onRetry }) {
  const { t } = useTranslation();
  return (
    <div className="pf-error" role="alert">
      <p>{message}</p>
      <Button variant="outline" size="small" onClick={onRetry}>{t("offline.retry")}</Button>
    </div>
  );
}

const OfflineGroupContext = createContext(null);
const PROFILE_SECTIONS = 3;

/**
 * T127: on her own profile, when every section fails for the connection, a single notice whose «Reintentar» reloads
 * them all (the sections hide meanwhile). If only some fail, each one says so in its own box.
 */
export function ProfileSectionsGroup({ enabled, children }) {
  const { t } = useTranslation();
  const [retries, setRetries] = useState({}); // section -> its retry, only while it failed for the connection
  const report = useCallback((key, retry) => setRetries((prev) => {
    if (prev[key] === retry || (!retry && !(key in prev))) return prev;
    const next = { ...prev };
    if (retry) next[key] = retry;
    else delete next[key];
    return next;
  }), []);
  const allOffline = Boolean(enabled) && Object.keys(retries).length >= PROFILE_SECTIONS;
  const value = useMemo(() => ({ report, allOffline }), [report, allOffline]);
  const retryAll = () => Object.values(retries).forEach((retry) => retry());

  return (
    <OfflineGroupContext.Provider value={value}>
      {allOffline && <ConnectionNotice title={t("offline.profile")} onRetry={retryAll} />}
      {children}
    </OfflineGroupContext.Provider>
  );
}

/** Tells the group whether this section failed for the connection; true when the group shows the single notice. */
function useOfflineGroup(key, offline, retry) {
  const group = useContext(OfflineGroupContext);
  const report = group?.report;
  useEffect(() => {
    if (!report) return undefined;
    report(key, offline ? retry : null);
    return () => report(key, null);
  }, [report, key, offline, retry]);
  return Boolean(group?.allOffline);
}

/**
 * One section of the scrollable profile (D-079): short title and, if there is more, «Ver todas» to its screen.
 * `hideTitle` drops the visible head (the section keeps its accessible name).
 */
function Section({ title, seeAllTo, busy, hideTitle = false, children }) {
  const { t } = useTranslation();
  return (
    <section className="pf-section" aria-label={title} aria-busy={busy || undefined}>
      {!hideTitle && (
        <div className="pf-section__head">
          <h2 className="pf-section__title">{title}</h2>
          {seeAllTo && <Link className="pf-section__more" to={seeAllTo} aria-label={t("profile.seeAllOf", { title })}>{t("eventDetail.seeAll")}</Link>}
        </div>
      )}
      {children}
    </section>
  );
}

/** How many drafts she has (T57c), only on her own profile; they are listed on /me/events. A failure hides the line. */
function useDraftCount(enabled) {
  const [drafts, setDrafts] = useState({ count: 0, more: false });
  useEffect(() => {
    if (!enabled) return undefined;
    let active = true;
    getMyDraftsRequest({ size: 20 })
      .then((result) => active && setDrafts({ count: result.items.length, more: result.hasMore }))
      .catch(() => {});
    return () => {
      active = false;
    };
  }, [enabled]);
  return drafts;
}

/**
 * «Quedadas» (D-079.3): how many she went to (public number, D-072.2), a link to the list only for her and her
 * friends (D-072.3), and the first upcoming events she organizes (D-023). Never which events she goes to.
 */
export function ProfileEventsSection({ username, isOwn, attendedCount = 0, canViewAttended = false }) {
  const { t } = useTranslation();
  const from = useMemo(() => new Date().toISOString(), []);
  const organized = useSearchSection(
    (page) => getUserEventsRequest(username, { page, size: PROFILE_EVENTS_PREVIEW, from }),
    `profile-events:${username}`,
    Boolean(username),
  );
  const drafts = useDraftCount(isOwn);
  const base = isOwn ? "/me" : `/users/${username}`;
  const { items, loading, error, offline, hasMore, retry } = organized;
  const grouped = useOfflineGroup("events", !loading && offline, retry);
  const attended = Number(attendedCount) || 0;
  const hasOrganized = !loading && !error && items.length > 0;

  // An empty section is not shown (D-079); on her own profile neither, unless she has drafts: «Apúntate a una quedada»
  // is already in «Primeros pasos» (Yago, PR 489)
  if (attended === 0 && !loading && !error && items.length === 0 && !(isOwn && drafts.count > 0)) return null;
  if (grouped) return null;

  const attendedText = t(isOwn ? "profile.attendedOwn" : "profile.attended", { count: attended });

  // Her own profile before her first quedada: no «Quedadas» title (Yago, PR 464)
  return (
    <Section title={t("nav.events")} busy={loading} hideTitle={isOwn && attended === 0}>
      {attended > 0 && (canViewAttended || isOwn ? (
        <Link className="pf-count" to={`${base}/attended`}>
          <span className="pf-count__number">{attended}</span>
          <span className="pf-count__label">{attendedText}</span>
          <FiChevronRight aria-hidden="true" />
        </Link>
      ) : (
        <div className="pf-count">
          <span className="pf-count__number">{attended}</span>
          <span className="pf-count__label">{attendedText}</span>
        </div>
      ))}
      {isOwn && drafts.count > 0 && (
        <Link className="pf-drafts-link" to="/me/events">
          <span>{drafts.more ? t("profile.draftsMore", { count: drafts.count }) : t("profile.drafts", { count: drafts.count })}</span>
          <FiChevronRight aria-hidden="true" />
        </Link>
      )}
      {loading && <Rows height="104px" />}
      {!loading && error && <ErrorBox message={offline ? t("offline.description") : error} onRetry={retry} />}
      {hasOrganized && (
        <>
          <div className="pf-subhead">
            <p className="pf-subhead__label">{isOwn ? t("events.card.organizing") : t("profile.organizes")}</p>
            {(hasMore || items.length > EVENTS_ON_SCREEN) && (
              <Link className="pf-section__more" to={`${base}/events`} aria-label={isOwn ? t("profile.seeAllOwn") : t("profile.seeAllOrganized")}>
                {t("eventDetail.seeAll")}
              </Link>
            )}
          </div>
          <ul className="pf-events" aria-label={isOwn ? t("profile.organizedOwn") : t("profile.organized")}>
            {items.map((event) => (
              <li className="pf-events__item" key={event.id}>
                <EventCard event={event} variant="compact" ofOrganizer origin={EVENT_ORIGINS.PROFILE} />
              </li>
            ))}
          </ul>
        </>
      )}
    </Section>
  );
}

/** «Comunidades»: a horizontal row (her own: all of hers; someone else's: the public ones) and «Ver todas». */
export function ProfileCommunitiesSection({ username, isOwn }) {
  const { t } = useTranslation();
  const { items, loading, error, offline, hasMore, retry } = useSearchSection(
    (page) => (isOwn
      ? getMyCommunitiesRequest({ page, size: COMMUNITIES_ROW_SIZE })
      : getUserCommunitiesRequest(username, { page, size: COMMUNITIES_ROW_SIZE })),
    isOwn ? "profile-communities:me" : `profile-communities:${username}`,
    isOwn || Boolean(username),
  );

  const grouped = useOfflineGroup("communities", !loading && offline, retry);

  if (grouped) return null;
  if (!isOwn && !loading && !error && items.length === 0) return null;
  const seeAll = !loading && !error && (hasMore || items.length > COMMUNITIES_ON_SCREEN);

  return (
    <Section title={t("nav.communities")} busy={loading} seeAllTo={seeAll ? (isOwn ? "/me/communities" : `/users/${username}/communities`) : null}>
      {loading && <Rows count={1} height="96px" />}
      {!loading && error && <ErrorBox message={offline ? t("offline.description") : error} onRetry={retry} />}
      {!loading && !error && items.length === 0 && (
        <EmptyNote text={t("communities.none")} actionLabel={t("profile.joinOne")} to="/communities" />
      )}
      {!loading && !error && items.length > 0 && (
        <ul className="pf-communities" aria-label={t("profile.theirCommunities")}>
          {items.map((community) => (
            <li key={community.id}>
              <Link className="pf-community" to={communityPath(community)}>
                <Avatar src={community.imageUrl} name={community.name} size="lg" />
                <span className="pf-community__name">{community.name}</span>
              </Link>
            </li>
          ))}
        </ul>
      )}
    </Section>
  );
}

/**
 * «Publicaciones», last (D-079.5). They are asked for only when the section comes near on the scroll (T97b): most visits
 * never get that far. Without IntersectionObserver, at once.
 */
export function ProfilePostsSection({ username, isOwn }) {
  const { t } = useTranslation();
  const [near, setNear] = useState(() => typeof IntersectionObserver === "undefined");
  const sentinelRef = useLoadMoreOnView(() => setNear(true), !near);

  if (!near) {
    return (
      <div ref={sentinelRef} data-testid="posts-pending">
        <Section title={t("profile.posts")} busy>
          <Rows count={1} height="220px" testId="posts-skeleton" />
        </Section>
      </div>
    );
  }
  return <ProfilePosts username={username} isOwn={isOwn} />;
}

/** Her publications as a list that loads more at the end, as before. */
function ProfilePosts({ username, isOwn }) {
  const fetchPage = useCallback((before) => getUserPostsRequest(username, before), [username]);
  const { items, loading, loadingMore, error, hasMore, loadMore, reload, removeItem } = useCursorList(fetchPage);
  // A failed next page keeps what is loaded, and LoadMore to retry only that page (BUG-219)
  const failed = Boolean(error) && items.length === 0;
  const offline = failed && isConnectionError(error);
  const grouped = useOfflineGroup("posts", !loading && offline, reload);
  const { t } = useTranslation();

  if (grouped) return null;
  if (!isOwn && !loading && !failed && items.length === 0) return null;

  return (
    <Section title={t("profile.posts")} busy={loading}>
      {loading && <Rows height="220px" testId="posts-skeleton" />}
      {!loading && failed && (
        <ErrorBox message={offline ? t("offline.description") : error.message || t("profile.postsError")} onRetry={reload} />
      )}
      {!loading && !failed && items.length === 0 && (
        <EmptyNote text={t("profile.noPosts")} actionLabel={t("profile.postSomething")} to="/posts/new" />
      )}
      {!loading && !failed && items.map((post) => (
        <PostCard key={post.id} post={post} onDeleted={(deleted) => removeItem((item) => item.id === deleted.id)} />
      ))}
      {!loading && !failed && <LoadMore hasMore={hasMore} loading={loadingMore} onLoadMore={loadMore} className="pf-more" />}
    </Section>
  );
}
