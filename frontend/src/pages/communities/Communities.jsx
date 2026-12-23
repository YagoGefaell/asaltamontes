import "./Communities.css";
import { useCallback, useEffect, useState } from "react";
import { Link } from "react-router-dom";
import { useTranslation } from "react-i18next";
import { FaChevronRight } from "react-icons/fa";
import { FiPlus, FiSearch } from "react-icons/fi";
import { useSearchSection } from "../../features/search/hooks/useSearchSection";
import { useAuth } from "../../features/auth/hooks/useAuth";
import {
  getCommunitiesRequest,
  getMyCommunitiesRequest,
  getPendingCommunitiesRequest,
  getRecommendedCommunitiesRequest,
} from "../../features/communities/services/communities.service.js";
import { communityPath } from "../../features/communities/utils/communityPath.js";
import { zoneCommunity } from "../../features/communities/utils/zoneCommunity.js";
import { useUserProfile } from "../../features/users/hooks/useUserProfile";
import CommunityJoinButton from "../../shared/components/CommunityJoinButton";
import CommunityRequestButton from "../../shared/components/CommunityRequestButton";
import Button from "../../shared/forms/Button";
import PageHeader from "../../shared/ui/PageHeader";
import EmptyNote from "../../shared/ui/EmptyNote";
import Avatar from "../../shared/ui/Avatar";
import CommunityName from "../../shared/ui/VerifiedBadge";
import Skeleton from "../../shared/ui/Skeleton";
import ConnectionNotice from "../../shared/ui/ConnectionNotice";
import LoadMore from "../../shared/ui/LoadMore";
import { intlLocale } from "../../i18n/locale.js";
import i18n from "../../i18n/index.js";

const SKELETON_ROWS = 4;
const SUGGESTIONS = 5;
const RECOMMENDED = 5;

const formatEventDate = (event) =>
  new Intl.DateTimeFormat(intlLocale(), {
    weekday: "short", day: "numeric", month: "short", hour: "2-digit", minute: "2-digit",
    timeZone: event.timezone || undefined,
  }).format(new Date(event.startsAt));

const membersLabel = (count) => i18n.t("communities.members", { count });

function PendingSection({ pending }) {
  const { t } = useTranslation();
  const { toApprove, mine } = pending;
  if (toApprove.length === 0 && mine.length === 0) return null;
  return (
    <section className="communities-section" aria-label={t("communities.pending")}>
      <h2 className="communities-section__title">{t("communities.pending")}</h2>
      <ul className="communities-pending">
        {toApprove.map(({ community, pendingCount }) => (
          <li key={`approve-${community.id}`}>
            <Link to={communityPath(community, "/settings/requests")} className="communities-pending__row">
              <Avatar src={community.imageUrl} name={community.name} size="md" />
              <span className="communities-pending__text">
                <CommunityName name={community.name} verified={community.verified} className="community-row__name" />
                <span className="community-members">
                  {t("communities.toApprove", { count: pendingCount })}
                </span>
              </span>
              <FaChevronRight aria-hidden="true" className="communities-pending__chevron" />
            </Link>
          </li>
        ))}
        {mine.map(({ id, community }) => (
          <li key={`mine-${id}`}>
            <Link to={communityPath(community)} className="communities-pending__row">
              <Avatar src={community.imageUrl} name={community.name} size="md" />
              <span className="communities-pending__text">
                <CommunityName name={community.name} verified={community.verified} className="community-row__name" />
                <span className="community-members">{t("communities.requestWaiting")}</span>
              </span>
              <FaChevronRight aria-hidden="true" className="communities-pending__chevron" />
            </Link>
          </li>
        ))}
      </ul>
    </section>
  );
}

// T65c: the community chats are archived, so the row no longer shows one; it says when they meet next
function MyCommunityRow({ community }) {
  const { t } = useTranslation();
  const { nextEvent } = community;
  return (
    <li className="my-community">
      <Link to={communityPath(community)} className="my-community__link">
        <Avatar src={community.imageUrl} name={community.name} size="lg" />
        <span className="my-community__text">
          <CommunityName name={community.name} verified={community.verified} className="community-row__name" />
          {nextEvent ? (
            <span className="my-community__event">{t("communities.nextEvent")} · {formatEventDate(nextEvent)}</span>
          ) : (
            <span className="my-community__members">{membersLabel(community.memberCount ?? 0)}</span>
          )}
        </span>
      </Link>
    </li>
  );
}

/** T86b: in no community yet, one line that leads to hers (the verified one of her zone, D-069), or to the search. */
function NoCommunities() {
  const { t } = useTranslation();
  const zoneCity = useAuth()?.currentUser?.homeZone?.city;
  // undefined while it asks, so the line does not change its link halfway
  const [community, setCommunity] = useState(undefined);

  useEffect(() => {
    let active = true;
    getRecommendedCommunitiesRequest({ limit: RECOMMENDED })
      .then((page) => active && setCommunity(zoneCommunity(page.items, zoneCity) ?? null))
      .catch(() => active && setCommunity(null));
    return () => {
      active = false;
    };
  }, [zoneCity]);

  const text = t("communities.none");
  if (community === undefined) return <EmptyNote text={text} />;
  return community ? (
    <EmptyNote text={text} actionLabel={t("firstSteps.joinCommunity", { community: community.name })} to={communityPath(community)} />
  ) : (
    <EmptyNote text={text} actionLabel={t("communities.findYours")} to="/search" />
  );
}

function Suggestions({ city }) {
  const { t } = useTranslation();
  const fetchPage = useCallback(async () => {
    const result = await getCommunitiesRequest({ city });
    return { items: result.items.filter((c) => !c.role).slice(0, SUGGESTIONS), hasMore: false };
  }, [city]);
  const { items } = useSearchSection(fetchPage, city, !!city);
  if (items.length === 0) return null;
  return (
    <section className="communities-section" aria-label={t("communities.inCityLabel", { city })}>
      <h2 className="communities-section__title">{t("communities.inCity", { city })}</h2>
      <div className="communities-list">
        {items.map((community) => (
          <div key={community.id} className="community-row">
            <Link to={communityPath(community)} className="community-row__link">
              <Avatar src={community.imageUrl} name={community.name} size="lg" />
              <span className="community-row__text">
                <CommunityName name={community.name} verified={community.verified} className="community-row__name" />
                <span className="community-members">
                  {[community.city, membersLabel(community.memberCount)].filter(Boolean).join(" · ")}
                </span>
              </span>
            </Link>
            <div className="community-row__action">
              {community.visibility === "PRIVATE" ? (
                <CommunityRequestButton communityId={community.id} joinRequested={Boolean(community.joinRequested)} />
              ) : (
                <CommunityJoinButton communityId={community.id} role={community.role} joinLabel={t("home.join")} memberLabel={t("home.member")} />
              )}
            </div>
          </div>
        ))}
      </div>
    </section>
  );
}

const Communities = () => {
  const { t } = useTranslation();
  const { userProfile } = useUserProfile();
  const mine = useSearchSection(useCallback((page) => getMyCommunitiesRequest({ page }), []), "mine");
  const [pending, setPending] = useState({ toApprove: [], mine: [] });

  // Lo pendiente es un extra: si falla, la pantalla sigue mostrando las comunidades
  useEffect(() => {
    let cancelled = false;
    getPendingCommunitiesRequest()
      .then((result) => { if (!cancelled) setPending(result); })
      .catch(() => {});
    return () => { cancelled = true; };
  }, []);

  // A failed next page keeps what is loaded, and LoadMore to retry only that page (BUG-223)
  const mineFailed = Boolean(mine.error) && mine.items.length === 0;
  const empty = !mine.loading && !mineFailed && mine.items.length === 0;

  return (
    <div className="communities-page">
      <PageHeader
        title={t("nav.communities")}
        actions={
          <>
          {/* T63: the search lives in the header; creating a community keeps its own «+» until C-4/C-5 */}
          <Link to="/search" aria-label={t("events.search")} title={t("events.search")}>
            <FiSearch aria-hidden="true" />
          </Link>
          <Link to="/communities/new" aria-label={t("communities.create")} title={t("communities.create")}>
            <FiPlus aria-hidden="true" />
          </Link>
          </>
        }
      />

      <PendingSection pending={pending} />

      <section className="communities-section" aria-label={t("communities.yours")} aria-busy={mine.loading || undefined}>
        {mine.loading && (
          <ul className="my-communities">
            {Array.from({ length: SKELETON_ROWS }, (_, i) => (
              <li key={i} className="my-community" data-testid="community-skeleton">
                <Skeleton width="56px" height="56px" circle />
                <div className="my-community__text">
                  <Skeleton width="55%" height="1rem" />
                  <Skeleton width="80%" height="0.75rem" />
                </div>
              </li>
            ))}
          </ul>
        )}

        {!mine.loading && mineFailed && mine.offline && (
          <ConnectionNotice title={t("offline.communities")} onRetry={mine.retry} />
        )}
        {!mine.loading && mineFailed && !mine.offline && (
          <div className="communities-error" role="alert">
            <p>{mine.error}</p>
            <Button variant="secondary" onClick={mine.retry}>{t("offline.retry")}</Button>
          </div>
        )}

        {!mine.loading && !mineFailed && mine.items.length > 0 && (
          <ul className="my-communities">
            {mine.items.map((community) => (
              <MyCommunityRow key={community.id} community={community} />
            ))}
          </ul>
        )}

        {!mine.loading && !mineFailed && (
          <LoadMore hasMore={mine.hasMore} loading={mine.loadingMore} onLoadMore={mine.loadMore} className="communities-load-more" />
        )}
      </section>

      {empty && <NoCommunities />}
      {empty && <Suggestions city={userProfile?.city?.trim() || ""} />}
    </div>
  );
};

export default Communities;
