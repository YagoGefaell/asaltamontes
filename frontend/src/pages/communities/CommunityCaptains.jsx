import { Link } from "react-router-dom";
import Avatar from "../../shared/ui/Avatar";
import { communityPath } from "../../features/communities/utils/communityPath";
import i18n from "../../i18n/index.js";
import { useTranslation } from "react-i18next";

const firstName = (person) => (person.fullName || person.username).trim().split(/\s+/)[0];

/** «Irene», «Irene y Bea», «Irene, Bea y 3 más»: the first two names, then how many more (like a grouped notification). */
function captainsLabel(captains) {
  const [first, second] = captains.map(firstName);
  if (captains.length === 1) return first;
  if (captains.length === 2) return i18n.t("community.captainsTwo", { first, second });
  return i18n.t("community.captainsMore", { first, second, count: captains.length - 2 });
}

/**
 * Who runs the community, in the header above «Unirse/Miembro» (Yago, PR 456): the two first ones overlapped, as in the
 * notifications, and their names. One captain opens her profile; several open the members screen. Nothing without any
 * (a private community hides them from outsiders, BUG-066).
 */
export default function CommunityCaptains({ community }) {
  const { t } = useTranslation();
  const captains = community.captains ?? [];
  if (captains.length === 0) return null;
  const single = captains.length === 1;
  const stack = captains.slice(0, 2);

  return (
    <Link
      to={single ? `/users/${captains[0].username}` : communityPath(community, "/members")}
      className="cp-captains"
    >
      <span className="cp-captains__stack" aria-hidden="true">
        {stack.map((person) => (
          <Avatar key={person.username} src={person.profilePictureUrl} name={person.fullName || person.username} size={28} className="cp-captains__avatar" />
        ))}
      </span>
      <span className="cp-captains__text">
        {t("community.captains", { count: captains.length })}{" "}
        <strong>{captainsLabel(captains)}</strong>
      </span>
    </Link>
  );
}
