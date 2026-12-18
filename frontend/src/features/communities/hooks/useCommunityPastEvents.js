import { getCommunityPastEventsRequest } from "../../events/services/events.service";
import { useSearchSection } from "../../search/hooks/useSearchSection";

/**
 * The events the community already held, the most recent first. Someone outside a private community does not get them,
 * as with the wall (`canSee`). CommunityHighlights calls it, as it also needs it to tell a community with no events (T114).
 */
export function useCommunityPastEvents(community) {
  const slug = community.slug || community.name;
  const canSee = community.visibility !== "PRIVATE" || Boolean(community.role);
  const section = useSearchSection(
    (page) => getCommunityPastEventsRequest(slug, { page }),
    `community-past-events:${community.id}`,
    canSee,
  );
  return { ...section, canSee };
}
