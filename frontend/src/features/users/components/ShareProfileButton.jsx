import { useEffect, useRef, useState } from "react";
import Button from "../../../shared/forms/Button";
import { useTranslation } from "react-i18next";

/**
 * «Compartir perfil» beside «Editar perfil» (T116, Yago in PR 532). The Web Share API where it exists; elsewhere the link
 * is copied and the label says so in place, like ShareEventButton. A shared link asks for login and comes back (returnTo).
 */
export default function ShareProfileButton({ username, onError }) {
  const { t } = useTranslation();
  const [copied, setCopied] = useState(false);
  const timer = useRef(null);

  useEffect(() => () => clearTimeout(timer.current), []);

  const handleShare = async () => {
    onError?.("");
    const url = `${window.location.origin}/users/${encodeURIComponent(username)}`;
    try {
      if (navigator.share) {
        await navigator.share({ title: `@${username}`, url });
        return;
      }
      await navigator.clipboard.writeText(url);
      setCopied(true);
      clearTimeout(timer.current);
      timer.current = setTimeout(() => setCopied(false), 2500);
    } catch (err) {
      // She closed the share sheet: not an error
      if (err?.name !== "AbortError") onError?.(t("events.share.error"));
    }
  };

  return (
    <Button variant="secondary" onClick={handleShare}>
      <span aria-live="polite">{copied ? t("events.share.copied") : t("profile.share")}</span>
    </Button>
  );
}
