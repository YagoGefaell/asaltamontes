// "Ana, Lucía, Marta y 4 más" / "7 participantes" under the group name
import i18n from "../../../i18n/index.js";

export function groupSubtitle(participantNames, participantCount) {
  const names = (participantNames || []).filter(Boolean);
  if (!participantCount) return "";
  if (names.length === 0) return i18n.t("chat.participants", { count: participantCount });
  const shown = names.slice(0, 3);
  const rest = participantCount - shown.length;
  if (rest <= 0) {
    return shown.length === 1 ? shown[0] : i18n.t("chat.system.list", { first: shown.slice(0, -1).join(", "), last: shown[shown.length - 1] });
  }
  return i18n.t("chat.namesMore", { names: shown.join(", "), count: rest });
}
