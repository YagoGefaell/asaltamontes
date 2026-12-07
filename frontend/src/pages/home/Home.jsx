import "./Home.css";
import { Fragment, useCallback, useContext, useEffect, useState } from "react";
import { Link } from "react-router-dom";
import { FaPen } from "react-icons/fa";
import { FiBell, FiMessageCircle, FiSearch } from "react-icons/fi";
import PageHeader from "../../shared/ui/PageHeader";
import CountBadge from "../../shared/ui/CountBadge";
import EmptyState from "../../shared/ui/EmptyState";
import Button from "../../shared/forms/Button";
import Skeleton from "../../shared/ui/Skeleton";
import PostCard from "../../features/posts/components/PostCard";
import { getFeedRequest } from "../../features/posts/services/posts.service";
import { useCursorList } from "../../features/communities/hooks/useCursorList";
import Avatar from "../../shared/ui/Avatar";
import CommunityName from "../../shared/ui/VerifiedBadge";
import CommunityJoinButton from "../../shared/components/CommunityJoinButton";
import FollowUserButton from "../../shared/components/FollowUserButton";
import { getRecommendedUsersRequest } from "../../features/users/services/users.service";
import { getRecommendedCommunitiesRequest } from "../../features/communities/services/communities.service";
import { communityPath } from "../../features/communities/utils/communityPath";
import { ConversationsContext } from "../../features/messages/hooks/conversations.context";
import { useNotifications } from "../../features/notifications/hooks/useNotifications";
import LoadMore from "../../shared/ui/LoadMore";
import PushPermissionCard from "../../features/push/PushPermissionCard";
import UpcomingNearStrip from "../../features/events/components/UpcomingNearStrip";
import PendingAttendanceCards from "../../features/events/components/PendingAttendanceCards";
import { useUpcomingNear } from "../../features/events/hooks/useUpcomingNear";
import FirstStepsCard from "../../features/users/components/FirstStepsCard";
import { useFirstSteps } from "../../features/users/hooks/useFirstSteps";
import { useAuth } from "../../features/auth/hooks/useAuth";
import { storage } from "../../utils/helpers.js";
import { suggestionRowAfter } from "./suggestionRows";

const SUGGESTED_COMMUNITIES = 10;
// T59b: the first time she opens Home it asks for nothing; the notifications card waits for the next visit
export const HOME_SEEN_KEY = "asaltamontes.homeSeen";
const SUGGESTED_USERS = 10;

function HeaderLink({ to, label, count, badge, children }) {
  return (
    <Link to={to} className="home-header__link" aria-label={count > 0 ? `${label}, ${count} sin leer` : label}>
      {children}
      <CountBadge count={count} variant={badge} />
    </Link>
  );
}

// Between Avatar's lg (64) and xl (96): the picture leads the card without filling it
const SUGGESTION_AVATAR = 64;

function Section({ title, children }) {
  return (
    <section className="home-section" aria-label={title}>
      <h2 className="home-section__title">{title}</h2>
      {children}
    </section>
  );
}

/** Horizontal row of recommended communities, shown between blocks of content. */
function RecommendedCommunities({ items }) {
  return (
    <Section title="Comunidades recomendadas">
      <ul className="home-rail">
        {items.map((community) => (
          <li key={community.id} className="home-rail__item home-rail__item--community">
            <Link to={communityPath(community)} className="home-rail__link">
              <Avatar src={community.imageUrl} name={community.name} size={SUGGESTION_AVATAR} />
              <CommunityName name={community.name} verified={community.verified} className="home-rail__name" />
              <span className="home-rail__meta">{community.city || `${community.memberCount} miembros`}</span>
            </Link>
            <CommunityJoinButton communityId={community.id} role={community.role} joinLabel="Unirse" memberLabel="Miembro" />
          </li>
        ))}
      </ul>
    </Section>
  );
}

/** Horizontal row of users she may want to follow (followed by her follows, or in her communities). */
function SuggestedUsers({ items }) {
  return (
    <Section title="Usuarias para seguir">
      <ul className="home-rail">
        {items.map((user) => (
          <li key={user.username} className="home-rail__item">
            <Link to={`/users/${user.username}`} className="home-rail__link">
              <Avatar src={user.profilePictureUrl} name={user.fullName || user.username} size={SUGGESTION_AVATAR} />
              <span className="home-rail__name">{user.fullName || user.username}</span>
              <span className="home-rail__meta">@{user.username}</span>
            </Link>
            <FollowUserButton userId={user.username} isPrivate={Boolean(user.isPrivate)} />
          </li>
        ))}
      </ul>
    </Section>
  );
}

// Home is the feed of posts (T22c) with rows interleaved (T29ax, see suggestionRows.js): «Próximas cerca de ti» (T59b),
// users and communities. With an empty feed, the empty state offers the upcoming events and one row to start following.
const Home = () => {
  const { totalUnreadCount } = useContext(ConversationsContext);
  const { unreadCount: unreadNotifications } = useNotifications();
  const [firstVisit] = useState(() => storage.get(HOME_SEEN_KEY, false) !== true);
  useEffect(() => {
    storage.set(HOME_SEEN_KEY, true);
  }, []);

  // Scored by the server (T32b): no one she follows, blocked or inactive, so no client-side filtering either
  const fetchPeople = useCallback((cursor) => getRecommendedUsersRequest({ cursor, limit: SUGGESTED_USERS }), []);
  const people = useCursorList(fetchPeople, (user) => user.username);
  // Scored by the server (T32a): only public communities she is not in, so no client-side filtering
  const fetchRecommended = useCallback((cursor) => getRecommendedCommunitiesRequest({ cursor, limit: SUGGESTED_COMMUNITIES }), []);
  const suggested = useCursorList(fetchRecommended);

  const { items: posts, loading, loadingMore, error, hasMore, loadMore, reload, removeItem } = useCursorList(getFeedRequest);
  const hasPeople = !people.loading && people.items.length > 0;
  const hasCommunities = !suggested.loading && suggested.items.length > 0;
  // T59b: «Próximas cerca de ti» takes its turn among the rows; without events, only the «Usar mi ubicación» line if she has no zone
  const upcoming = useUpcomingNear();
  // T86a: while «Primeros pasos» asks for her zone, the strip does not ask again with its own line
  const firstSteps = useFirstSteps();
  const zoneInFirstSteps = firstSteps.visible && !firstSteps.zone;
  const askZone = !upcoming.hasZone && !zoneInFirstSteps;
  const hasUpcoming = !upcoming.loading && !upcoming.error && (upcoming.events.length > 0 || askZone);
  const zoneCity = useAuth()?.currentUser?.homeZone?.city?.toLowerCase();
  // «Únete a tu comunidad»: the verified one of her zone if it is among the recommended, else the best recommended
  const firstStepsCommunity = suggested.items.find((c) => c.verified && zoneCity && c.city?.toLowerCase() === zoneCity)
    ?? suggested.items[0];

  const available = { events: hasUpcoming, users: hasPeople, communities: hasCommunities };
  const renderRow = (kind) => {
    if (kind === 'events') return <UpcomingNearStrip events={upcoming.events} hasZone={!askZone} reload={upcoming.reload} />;
    if (kind === 'users') return <SuggestedUsers items={people.items} />;
    return kind === 'communities' ? <RecommendedCommunities items={suggested.items} /> : null;
  };
  // Empty feed: the only way for a new user to fill it is to follow someone or join a community
  const emptyFeedRow = hasPeople ? 'users' : hasCommunities ? 'communities' : null;

  return (
    <div className="home-container">
      <PageHeader
        title={<span className="home-header__title">Inicio</span>}
        leadingActions={
          // T63: creating moved to «+» in the bar; the search moved here
          <HeaderLink to="/search" label="Buscar" count={0}>
            <FiSearch aria-hidden="true" />
          </HeaderLink>
        }
        actions={
          <>
            <HeaderLink to="/notifications" label="Notificaciones" count={unreadNotifications} badge="dot">
              <FiBell aria-hidden="true" />
            </HeaderLink>
            <HeaderLink to="/messages" label="Mensajes" count={totalUnreadCount} badge="dot">
              <FiMessageCircle aria-hidden="true" />
            </HeaderLink>
          </>
        }
      />

      {!firstVisit && <PushPermissionCard />}
      {firstSteps.visible && (
        <FirstStepsCard
          steps={firstSteps}
          community={firstStepsCommunity}
          event={upcoming.events[0]}
          onZoneSaved={() => {
            firstSteps.markZone();
            upcoming.reload();
          }}
          onClose={firstSteps.dismiss}
        />
      )}
      {/* T79c: «¿Fuiste?» for the events she was going to and has not answered yet */}
      <PendingAttendanceCards />

      {loading && (
        <div className="home-skeletons" data-testid="home-skeleton">
          <Skeleton height="260px" />
          <Skeleton height="260px" />
        </div>
      )}
      {!loading && error && (
        <div className="home-error" role="alert">
          <p>{error.message || "No se ha podido cargar el inicio"}</p>
          <Button variant="outline" size="small" onClick={reload}>Reintentar</Button>
        </div>
      )}
      {!loading && !error && posts.length === 0 && (
        <EmptyState
          icon={<FaPen />}
          title="Aún no hay publicaciones"
          description="Aquí verás lo que comparten tus comunidades y las corredoras que sigues."
        />
      )}
      {!loading && !error && posts.length === 0 && hasUpcoming && renderRow('events')}
      {!loading && !error && posts.length === 0 && renderRow(emptyFeedRow)}
      {!loading && !error && posts.map((post, index) => (
        <Fragment key={post.id}>
          <PostCard post={post} onDeleted={(deleted) => removeItem((item) => item.id === deleted.id)} />
          {renderRow(suggestionRowAfter(index, posts.length, available))}
        </Fragment>
      ))}
      {!loading && !error && <LoadMore hasMore={hasMore} loading={loadingMore} onLoadMore={loadMore} className="home-more" />}
    </div>
  );
};

export default Home;
