// Text of a system message of a group (T12). The server sends a structured payload ({ action, actor, targets, ... })
// and the text is composed here, in her language, so it can say "Tú" / "te" for the current user (D-019: no text in the API).
// `content` is only the fallback for actions this client does not know yet.
import { formatEventDateTime } from "../../events/utils/eventFormat";
import i18n from "../../../i18n/index.js";

const t = (key, values) => i18n.t(`chat.system.${key}`, values);

const name = (username) => `@${username}`;

function names(targets, me) {
  const list = (Array.isArray(targets) ? targets : []).map((target) => (target === me ? t("you") : name(target)));
  if (list.length <= 1) return list[0] ?? "";
  return t("list", { first: list.slice(0, -1).join(", "), last: list[list.length - 1] });
}

export function systemMessageText(message, currentUsername) {
  const payload = message?.systemPayload;
  const fallback = message?.content ?? "";
  if (!payload?.action) return fallback;

  const me = currentUsername;
  const actorIsMe = payload.actor === me;
  const actor = payload.actor ? name(payload.actor) : t("someone");
  const targets = Array.isArray(payload.targets) ? payload.targets : [];
  const onlyMeTargeted = targets.length === 1 && targets[0] === me;
  const who = names(targets, me);
  // «Tú» / «Ana»: the keys ending in Me are what she did herself
  const by = (key, values = {}) => (actorIsMe ? t(`${key}Me`, values) : t(key, { actor, ...values }));

  switch (payload.action) {
    case "MEMBER_ADDED":
      if (actorIsMe) return t("addedMe", { who });
      return onlyMeTargeted ? t("addedYou", { actor }) : t("added", { actor, who });
    case "MEMBER_REMOVED":
      return by("removed", { who });
    case "MEMBER_LEFT":
      return by("left");
    case "ROLE_CHANGED":
      if (payload.role === "ADMIN") {
        if (actorIsMe) return t("madeAdminMe", { who });
        return onlyMeTargeted ? t("madeAdminYou", { actor }) : t("madeAdmin", { actor, who });
      }
      if (actorIsMe) return t("unmadeAdminMe", { who });
      return onlyMeTargeted ? t("unmadeAdminYou", { actor }) : t("unmadeAdmin", { actor, who });
    case "ADMIN_ASSIGNED":
      return onlyMeTargeted ? t("adminAssignedYou") : t("adminAssigned", { who });
    case "GROUP_RENAMED":
      return by("renamed", { name: payload.name ?? "" });
    case "GROUP_IMAGE_CHANGED":
      return by(payload.removed ? "imageRemoved" : "imageChanged");
    case "HISTORY_VISIBILITY_CHANGED":
      return by(payload.visible ? "historyOn" : "historyOff");
    case "WRITE_MODE_CHANGED": {
      // T37: a community chat sends no actor ("la moderación"); a group says which admin, an event its organizer
      const key = payload.writeMode === "STAFF" ? "writeStaff" : "writeAll";
      return !payload.actor ? t(`${key}Moderation`) : by(key);
    }
    case "EVENT_CANCELLED":
      return payload.reason ? t("eventCancelledReason", { reason: payload.reason }) : t("eventCancelled");
    case "EVENT_UPDATED": {
      const changed = Array.isArray(payload.changed) ? payload.changed : [];
      const time = changed.includes("startsAt") || changed.includes("timezone");
      const place = changed.includes("city") || changed.includes("meetingPoint");
      const what = t(time && place ? "eventUpdatedTimePlace" : time ? "eventUpdatedTime" : place ? "eventUpdatedPlace" : "eventUpdated");
      // The time at the place of the event, with its zone when it differs from hers (D-019)
      return payload.startsAt ? t("eventUpdatedAt", { what, at: formatEventDateTime(payload.startsAt, payload.timeZone) }) : what;
    }
    default:
      return fallback;
  }
}
