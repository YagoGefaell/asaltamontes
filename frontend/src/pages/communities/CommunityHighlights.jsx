import Button from "../../shared/forms/Button";
import EmptyNote from "../../shared/ui/EmptyNote";
import Skeleton from "../../shared/ui/Skeleton";
import EventCard from "../../features/events/components/EventCard";
import { EVENT_ORIGINS } from "../../features/events/utils/eventOrigins.js";
import CommunityPastEvents from "./CommunityPastEvents";
import { useCommunityPastEvents } from "../../features/communities/hooks/useCommunityPastEvents";
import { useTranslation } from "react-i18next";

/**
 * T65a (C-1, V-4): what the page says at a glance below the header: the next event (with «Voy») and then the last
 * events it held. Without a next event there is no block (Yago, PR 456); with none at all, upcoming or past, one line
 * says so instead of a gap (T114, C-3). The captains, the city and the seal are in the header (CommunityCaptains, CommunityFacts).
 */
export default function CommunityHighlights({ community, eventsSection }) {
  const { t } = useTranslation();
  const { items, loading, error, retry } = eventsSection;
  const next = items[0];
  const past = useCommunityPastEvents(community);
  const noEvents = past.canSee && !loading && !error && !next && !past.loading && !past.error && past.items.length === 0;

  return (
    <>
      {(loading || error || next) && (
        <section className="cp-next" aria-label={t("communities.nextEvent")}>
          <h2 className="cp-heading">{t("communities.nextEvent")}</h2>
          {loading && <Skeleton height="104px" />}
          {!loading && error && (
            <div className="pf-error" role="alert">
              <p>{error}</p>
              <Button variant="outline" size="small" onClick={retry}>{t("offline.retry")}</Button>
            </div>
          )}
          {!loading && !error && <EventCard event={next} origin={EVENT_ORIGINS.COMMUNITY} />}
        </section>
      )}

      {noEvents && <EmptyNote text={t("community.noEvents")} className="cp-none" />}

      <CommunityPastEvents section={past} />
    </>
  );
}
