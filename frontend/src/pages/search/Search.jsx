import { useEffect, useRef, useState } from "react";
import { useSearchParams } from "react-router-dom";
import { useTranslation } from "react-i18next";
import { FaTimes, FaHistory } from "react-icons/fa";
import "./Search.css";
import { getAllUsersRequest } from "../../features/users/services/users.service";
import { getCommunitiesRequest } from "../../features/communities/services/communities.service";
import { getEventsRequest } from "../../features/events/services/events.service";
import { useAuth } from "../../features/auth/hooks/useAuth";
import { useRecentSearches } from "../../features/search/hooks/useRecentSearches";
import { useSearchSection } from "../../features/search/hooks/useSearchSection";
import ExploreGrid from "../../features/search/components/ExploreGrid";
import CommunityRow from "../../features/search/components/CommunityRow";
import EventCard from "../../features/events/components/EventCard";
import { EVENT_ORIGINS } from "../../features/events/utils/eventOrigins.js";
import UserCard from "../../shared/ui/UserCard";
import Tabs from "../../shared/ui/Tabs";
import SearchField from "../../shared/ui/SearchField";
import EmptyState from "../../shared/ui/EmptyState";
import Skeleton from "../../shared/ui/Skeleton";
import Button from "../../shared/forms/Button";
import LoadMore from "../../shared/ui/LoadMore";

const DEBOUNCE_MS = 300;
const ALL_PREVIEW = 3;
// The events search accepts 2 to 80 characters (EventService Q_MIN/Q_MAX): shorter, it is not asked for (BUG-228)
const EVENTS_Q_MIN = 2;
const QUERY_MAX = 80;

// The label of each one is search.tabs.<id>
const TAB_IDS = ["all", "users", "communities", "events"];

function UserRowSkeleton() {
  return (
    <div className="search-skeleton-row" data-testid="search-skeleton">
      <Skeleton width="48px" height="48px" circle />
      <div className="search-skeleton-row__lines">
        <Skeleton width="55%" height="1rem" />
        <Skeleton width="35%" height="0.75rem" />
      </div>
    </div>
  );
}

function EventSkeleton() {
  return (
    <div className="search-skeleton-event" data-testid="search-skeleton">
      <Skeleton height="104px" />
    </div>
  );
}

/**
 * A block of results: title, rows (skeleton / error / items) and "Ver todas", or more loading by itself at the end (T39).
 * The visible title only shows in "Todo": inside a tab it would repeat the tab's name.
 */
function ResultSection({ title, showTitle, section, render, skeleton, preview, onSeeAll, hideWhenEmpty }) {
  const { t } = useTranslation();
  const { items, loading, loadingMore, hasMore, error, loadMore, retry } = section;
  // A failed next page keeps what is loaded, and LoadMore to retry only that page (BUG-223)
  const failed = Boolean(error) && items.length === 0;
  if (hideWhenEmpty && !loading && !failed && items.length === 0) return null;
  const shown = preview ? items.slice(0, preview) : items;

  return (
    <section className="search-section" aria-label={title} aria-busy={loading || undefined}>
      {showTitle && <h2 className="search-section__title">{title}</h2>}
      {loading && [0, 1, 2].slice(0, preview || 3).map((i) => <div key={i}>{skeleton}</div>)}
      {!loading && failed && (
        <div className="search-error" role="alert">
          <p>{error}</p>
          <Button variant="outline" size="small" onClick={retry}>{t("common.retry")}</Button>
        </div>
      )}
      {!loading && !failed && shown.map(render)}
      {!loading && !failed && preview && (items.length > preview || hasMore) && (
        <Button variant="ghost" className="search-section__more" onClick={onSeeAll}>{t("search.seeAll")}</Button>
      )}
      {!loading && !failed && !preview && (
        <LoadMore hasMore={hasMore} loading={loadingMore} onLoadMore={loadMore} className="search-section__more" />
      )}
    </section>
  );
}

const Search = () => {
  const { t } = useTranslation();
  const { currentUser } = useAuth();
  const [params, setParams] = useSearchParams();
  const tabParam = params.get("tab");
  const tab = TAB_IDS.includes(tabParam) ? tabParam : "all";
  const qParam = params.get("q") ?? "";

  const [text, setText] = useState(qParam);
  const [query, setQuery] = useState(qParam.trim());
  // Search mode, as in Instagram: focusing the field shows her recents until she cancels
  const [active, setActive] = useState(false);
  const inputRef = useRef(null);
  const { recents, add: addRecent, remove: removeRecent, clear: clearRecents } = useRecentSearches(currentUser?.username);

  // Search when she stops typing; the term lives in the URL so a reload or a shared link keeps it
  useEffect(() => {
    const id = setTimeout(() => {
      const clean = text.trim();
      setQuery(clean);
      setParams(
        (prev) => {
          const next = new URLSearchParams(prev);
          if (clean) next.set("q", clean);
          else next.delete("q");
          return next;
        },
        { replace: true },
      );
    }, DEBOUNCE_MS);
    return () => clearTimeout(id);
  }, [text, setParams]);

  const setTab = (id) =>
    setParams(
      (prev) => {
        const next = new URLSearchParams(prev);
        if (id === "all") next.delete("tab");
        else next.set("tab", id);
        return next;
      },
      { replace: true },
    );

  const searching = query.length > 0;
  const eventsSearchable = query.length >= EVENTS_Q_MIN;
  // A longer ?q= in the URL is cut, so it does not reach the backend over its limit
  const eventsQuery = query.slice(0, QUERY_MAX).trim();
  const wantsUsers = tab === "all" || tab === "users";
  const wantsCommunities = tab === "all" || tab === "communities";
  const wantsEvents = tab === "all" || tab === "events";

  const users = useSearchSection(
    async (page) => {
      const result = await getAllUsersRequest(page, 20, query);
      return { items: result?.content ?? [], hasMore: result?.last === false };
    },
    query,
    searching && wantsUsers,
  );
  const communities = useSearchSection(
    (page) => getCommunitiesRequest({ page, query }),
    query,
    searching && wantsCommunities,
  );
  const events = useSearchSection(
    (page) => getEventsRequest({ page, q: eventsQuery, from: new Date().toISOString(), size: 20 }),
    eventsQuery,
    eventsSearchable && wantsEvents,
  );

  const myUsername = currentUser?.username;

  const renderUser = (user) => (
    <UserCard
      key={user.username}
      fullName={user.fullName}
      username={user.username}
      profilePictureUrl={user.profilePictureUrl}
      showFollowButton={myUsername !== user.username}
      isFollowing={Boolean(user.isFollowing)}
      isFollowRequested={Boolean(user.isFollowRequested)}
      isPrivate={Boolean(user.isPrivate)}
      verified={Boolean(user.verified)}
    />
  );
  const renderCommunity = (community) => <CommunityRow key={community.id} community={community} />;
  const renderEvent = (event) => (
    <div className="search-event" key={event.id}>
      <EventCard event={event} origin={EVENT_ORIGINS.SEARCH} />
    </div>
  );

  const onSubmit = () => {
    setQuery(text.trim());
    addRecent(text);
  };

  const pickRecent = (term) => {
    setText(term);
    setQuery(term);
  };

  const clearText = () => {
    setText("");
    inputRef.current?.focus();
  };

  const cancel = () => {
    setText("");
    setQuery("");
    setActive(false);
    inputRef.current?.blur();
  };

  const showRecents = active && !text.trim();

  // Opening a result keeps the term in her recents; "Reintentar", "Ver todas" or "Borrar búsqueda" do not (BUG-230)
  const rememberOnResultClick = (e) => {
    if (e.target.closest("a")) addRecent(query);
  };

  const settledEmpty = (s) => !s.loading && !s.error && s.items.length === 0;
  const nothingFound =
    searching && (tab !== "events" || eventsSearchable) && (tab === "all" ? [users, communities, events].every(settledEmpty) : settledEmpty({ users, communities, events }[tab]));

  const sectionProps = (preview) => ({ preview, showTitle: tab === "all", hideWhenEmpty: tab === "all" });

  return (
    <div className="search-page">
      <div className="search-top">
        <div className="search-bar">
          <SearchField
            ref={inputRef}
            value={text}
            onChange={setText}
            onClear={clearText}
            onSubmit={onSubmit}
            onFocus={() => setActive(true)}
            onKeyDown={(e) => e.key === "Escape" && cancel()}
            maxLength={QUERY_MAX}
          />
          {(active || text) && (
            <Button variant="ghost" className="search-bar__cancel" onClick={cancel}>{t("common.cancel")}</Button>
          )}
        </div>
        {/* Blank until she taps the field; from then on, so she can pick what to look for before typing */}
        {(active || text.trim()) && (
          <Tabs tabs={TAB_IDS.map((id) => ({ id, label: t(`search.tabs.${id}`) }))} value={tab} onChange={setTab} label={t("search.resultType")} idPrefix="search-tab" />
        )}
      </div>

      {showRecents && (
        <div className="search-results">
          <section className="search-section" aria-label={t("search.recentSearches")}>
            <div className="search-section__head">
              <h2 className="search-section__title">{t("search.recents")}</h2>
              {recents.length > 0 && (
                <Button variant="ghost" size="small" onClick={clearRecents}>{t("search.clearAll")}</Button>
              )}
            </div>
            {recents.length === 0 && <p className="search-hint">{t("search.noRecents")}</p>}
            <ul className="search-recents">
              {recents.map((term) => (
                <li key={term} className="search-recents__item">
                  <button type="button" className="search-recents__term" onClick={() => pickRecent(term)}>
                    <FaHistory aria-hidden="true" />
                    <span>{term}</span>
                  </button>
                  <button
                    type="button"
                    className="search-recents__remove"
                    aria-label={t("search.removeRecent", { term })}
                    onClick={() => removeRecent(term)}
                  >
                    <FaTimes aria-hidden="true" />
                  </button>
                </li>
              ))}
            </ul>
          </section>
        </div>
      )}

      {!showRecents && (
        <div className="search-results" id={`search-tab-panel-${tab}`} role="tabpanel" aria-labelledby={`search-tab-${tab}`}
          onClick={searching ? rememberOnResultClick : undefined}>
          {/* Without text: the grid of posts to discover (Explore) */}
          {!searching && <ExploreGrid />}
          {searching && (
            <>
              {wantsUsers && (
                <ResultSection
                  title={t("search.tabs.users")}
                  section={users}
                  render={renderUser}
                  skeleton={<UserRowSkeleton />}
                  onSeeAll={() => setTab("users")}
                  {...sectionProps(tab === "all" ? ALL_PREVIEW : undefined)}
                />
              )}
              {wantsCommunities && (
                <ResultSection
                  title={t("search.tabs.communities")}
                  section={communities}
                  render={renderCommunity}
                  skeleton={<UserRowSkeleton />}
                  onSeeAll={() => setTab("communities")}
                  {...sectionProps(tab === "all" ? ALL_PREVIEW : undefined)}
                />
              )}
              {tab === "events" && !eventsSearchable && <p className="search-hint">{t("search.minLetters", { count: EVENTS_Q_MIN })}</p>}
              {wantsEvents && eventsSearchable && (
                <ResultSection
                  title={t("search.tabs.events")}
                  section={events}
                  render={renderEvent}
                  skeleton={<EventSkeleton />}
                  onSeeAll={() => setTab("events")}
                  {...sectionProps(tab === "all" ? ALL_PREVIEW : undefined)}
                />
              )}
              {nothingFound && (
                <EmptyState
                  title={t("search.noResults", { query })}
                  description={tab === "events" ? t("search.noResultsEvents") : t("search.noResultsName")}
                  action={<Button variant="outline" onClick={() => setText("")}>{t("search.clear")}</Button>}
                />
              )}
            </>
          )}
        </div>
      )}
    </div>
  );
};

export default Search;
