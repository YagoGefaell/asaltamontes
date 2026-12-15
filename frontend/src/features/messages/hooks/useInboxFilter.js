import { useCallback, useState } from "react";

export const INBOX_KEY = "asaltamontes.inboxFilter";
const DEFAULT_INBOX = "EVENTS";

// One value per user, like the recent searches (BUG-96): storage.clearAppData keeps it on reload, removes it on logout
export const inboxKey = (username) => `${INBOX_KEY}.${username}`;

// localStorage can throw (private window, blocked site data) or hold garbage: never break the page for it
function read(username) {
  if (!username) return DEFAULT_INBOX;
  try {
    const value = window.localStorage.getItem(inboxKey(username));
    return value === "EVENTS" || value === "PRIVATE" ? value : DEFAULT_INBOX;
  } catch {
    return DEFAULT_INBOX;
  }
}

/** The half of Mensajes she looks at, «Quedadas» or «Privados» (T67): the last one she chose, in this browser. */
export default function useInboxFilter(username) {
  const [state, setState] = useState(() => ({ username, inbox: read(username) }));
  // Another account signed in: her own choice, not the previous one
  const inbox = state.username === username ? state.inbox : read(username);

  const setInbox = useCallback((next) => {
    setState({ username, inbox: next });
    if (!username) return;
    try {
      window.localStorage.setItem(inboxKey(username), next);
    } catch {
      // ignored: remembering the tab is a convenience
    }
  }, [username]);

  return [inbox, setInbox];
}
