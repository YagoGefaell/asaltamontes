import "./NotificationSettings.css";
import { useEffect, useState } from "react";
import {
  getNotificationPreferencesRequest,
  updateNotificationPreferencesRequest,
} from "../../features/notifications/services/notifications.service";
import { NOTIFICATION_TYPE_LABELS } from "../../features/notifications/utils/notificationText";
import { SettingsGroup, SettingsToggle } from "../../shared/ui/SettingsRows";
import FormError from "../../shared/forms/FormError";

const GROUPS = [
  { title: "Personas", types: ["NEW_FOLLOWER", "FOLLOW_REQUEST", "FOLLOW_REQUEST_APPROVED"] },
  {
    title: "Quedadas",
    types: ["EVENT_JOINED", "EVENT_UPDATED", "EVENT_CANCELLED", "WAITLIST_PROMOTED", "EVENT_REMINDER"],
  },
  { title: "Chats y grupos", types: ["ADDED_TO_GROUP"] },
  { title: "Publicaciones", types: ["POST_COMMENT"] },
];

export default function NotificationSettings() {
  const [types, setTypes] = useState(null);
  const [error, setError] = useState("");

  useEffect(() => {
    let cancelled = false;
    getNotificationPreferencesRequest()
      .then((result) => !cancelled && setTypes(result))
      .catch((err) => !cancelled && setError(err.message));
    return () => {
      cancelled = true;
    };
  }, []);

  // Optimistic: flips at once and goes back if the server refuses
  const handleToggle = async (type) => {
    const enabled = !types[type];
    setTypes((current) => ({ ...current, [type]: enabled }));
    setError("");
    try {
      await updateNotificationPreferencesRequest({ [type]: enabled });
    } catch (err) {
      setTypes((current) => ({ ...current, [type]: !enabled }));
      setError(err.message || "No se ha podido guardar el cambio");
    }
  };

  if (!types) {
    return error
      ? <FormError message={error} />
      : <p className="notification-settings-hint">Cargando…</p>;
  }

  return (
    <div className="notification-settings">
      <p className="notification-settings-hint">Elige de qué quieres que te avisemos.</p>
      <FormError message={error} />
      {GROUPS.map((group) => (
        <SettingsGroup key={group.title} title={group.title}>
          {group.types.map((type) => (
            <SettingsToggle
              key={type}
              label={NOTIFICATION_TYPE_LABELS[type]}
              checked={types[type] !== false}
              onChange={() => handleToggle(type)}
            />
          ))}
        </SettingsGroup>
      ))}
    </div>
  );
}
