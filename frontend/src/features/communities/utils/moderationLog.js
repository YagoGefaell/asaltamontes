import i18n from "../../../i18n/index.js";

// Read when shown, so the log follows the active language (T131)
const t = (key, values) => i18n.t(`moderationLog.${key}`, values);

const user = (username) => (username ? `@${username}` : t("deletedAccount"));

// Sentence of each action: actor + what happened to target (moderationLog.actions.<action>)
const ACTIONS = new Set([
  "PROMOTE", "DEMOTE", "MUTE", "UNMUTE", "BAN", "UNBAN", "TRANSFER_OWNERSHIP", "REQUEST_APPROVED", "REQUEST_REJECTED",
  "MESSAGE_DELETED", "COMMUNITY_UPDATED",
]);

function actionText(action, actor, target, reason) {
  // T37: the reason holds the new mode, so it is part of the sentence and not a «Motivo»
  if (action === "CHAT_WRITE_MODE_CHANGED") return t(reason === "STAFF" ? "chatStaff" : "chatAll", { actor });
  return t(ACTIONS.has(action) ? `actions.${action}` : "unknown", { actor, target });
}

// COMMUNITY_UPDATED stores the changed fields in `reason`; the others a free text from the moderator
const FIELDS = ["name", "description", "city", "province", "visibility", "image"];

// Unknown or retired fields (e.g. chatEnabled) are not shown by their internal name
function describeChanges(reason) {
  const labels = reason.split(",").map((f) => f.trim()).filter((f) => FIELDS.includes(f)).map((f) => t(`fields.${f}`));
  return labels.length ? t("changes", { fields: labels.join(", ") }) : t("changedData");
}

export function describeEntry(entry) {
  const text = actionText(entry.action, user(entry.actorUsername), user(entry.targetUsername), entry.reason);
  let detail = null;
  if (entry.reason && entry.action !== "CHAT_WRITE_MODE_CHANGED") {
    detail = entry.action === "COMMUNITY_UPDATED" ? describeChanges(entry.reason) : t("reason", { reason: entry.reason });
  }
  return { text, detail };
}
