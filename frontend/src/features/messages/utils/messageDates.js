import { intlLocale } from '../../../i18n/locale.js'
import i18n from '../../../i18n/index.js'
// Date helpers for the chat. They use the interface language (T131) and the viewer's own time zone (D-019).

/** The backend sends LocalDateTime-like strings in UTC: add "Z" when there is no offset. */
export function parseMessageDate(dateLike) {
  if (!dateLike) return null;

  const rawValue = String(dateLike).trim();
  const hasTimezone = /[zZ]|[+-]\d{2}:?\d{2}$/.test(rawValue);
  const date = new Date(hasTimezone ? rawValue : `${rawValue}Z`);

  return Number.isNaN(date.getTime()) ? null : date;
}

export function formatMessageTime(dateLike) {
  const date = parseMessageDate(dateLike);
  if (!date) return "";
  return new Intl.DateTimeFormat(intlLocale(), { hour: "2-digit", minute: "2-digit" }).format(date);
}

function startOfDay(date) {
  return new Date(date.getFullYear(), date.getMonth(), date.getDate());
}

export function isSameDay(a, b) {
  return startOfDay(a).getTime() === startOfDay(b).getTime();
}

/** "Hoy", "Ayer" or a long date in the viewer's locale (without year when it is the current one). */
export function formatDayLabel(dateLike, now = new Date()) {
  const date = parseMessageDate(dateLike);
  if (!date) return "";

  const dayDiff = Math.round((startOfDay(now).getTime() - startOfDay(date).getTime()) / 86400000);
  if (dayDiff === 0) return i18n.t("chat.today");
  if (dayDiff === 1) return i18n.t("chat.yesterday");

  const options = { weekday: "long", day: "numeric", month: "long" };
  if (date.getFullYear() !== now.getFullYear()) options.year = "numeric";
  return new Intl.DateTimeFormat(intlLocale(), options).format(date);
}

/** Time for today's messages, "Ayer", the weekday within the last week, a short date otherwise (chat list). */
export function formatChatListTime(dateLike, now = new Date()) {
  const date = parseMessageDate(dateLike);
  if (!date) return "";

  const dayDiff = Math.round((startOfDay(now).getTime() - startOfDay(date).getTime()) / 86400000);
  if (dayDiff <= 0) return formatMessageTime(dateLike);
  if (dayDiff === 1) return i18n.t("chat.yesterday");
  if (dayDiff < 7) return new Intl.DateTimeFormat(intlLocale(), { weekday: "short" }).format(date);

  const options = { day: "numeric", month: "short" };
  if (date.getFullYear() !== now.getFullYear()) options.year = "2-digit";
  return new Intl.DateTimeFormat(intlLocale(), options).format(date);
}
