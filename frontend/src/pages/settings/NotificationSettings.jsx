import "./NotificationSettings.css";
import { useCallback, useEffect, useState } from "react";
import {
  getNotificationPreferencesRequest,
  updateNotificationPreferencesRequest,
} from "../../features/notifications/services/notifications.service";
import { NOTIFICATION_TYPE_LABELS } from "../../features/notifications/utils/notificationText";
import { getPushDevicesRequest } from "../../features/push/push.service";
import { usePushPermission } from "../../features/push/usePushPermission";
import { removePushDevice, thisPushDeviceId } from "../../features/push/webPush";
import { SettingsAction, SettingsGroup, SettingsItem, SettingsLink, SettingsToggle } from "../../shared/ui/SettingsRows";
import FormError from "../../shared/forms/FormError";

const GROUPS = [
  { title: "Personas", types: ["NEW_FOLLOWER", "FOLLOW_REQUEST", "FOLLOW_REQUEST_APPROVED"] },
  {
    title: "Quedadas",
    types: ["EVENT_JOINED", "EVENT_UPDATED", "EVENT_CANCELLED", "WAITLIST_PROMOTED", "EVENT_REMINDER"],
  },
  { title: "Chats y grupos", types: ["ADDED_TO_GROUP"], chat: true },
  { title: "Publicaciones", types: ["POST_COMMENT"] },
];

const BLOCKED_HELP =
  "Las has bloqueado en este navegador. Para recibirlas, permítelas en los ajustes del navegador o del sistema para esta app.";
const UNSUPPORTED_HELP = "Este navegador no puede recibir notificaciones fuera de la app, o aún no están disponibles.";

function lastUsed(device) {
  const date = new Date(device.lastUsedAt);
  return Number.isNaN(date.getTime())
    ? ""
    : `Último uso: ${date.toLocaleDateString("es-ES", { day: "numeric", month: "short", year: "numeric" })}`;
}

/** Ajustes → Notificaciones: permiso de este dispositivo, qué notificaciones, vista previa y dispositivos (T18, T42d). */
export default function NotificationSettings() {
  const [preferences, setPreferences] = useState(null);
  const [devices, setDevices] = useState(null);
  const [removing, setRemoving] = useState(null);
  const [error, setError] = useState("");
  const push = usePushPermission();
  const { status: pushStatus, recheck } = push;

  useEffect(() => {
    let cancelled = false;
    getNotificationPreferencesRequest()
      .then((result) => !cancelled && setPreferences(result))
      .catch((err) => !cancelled && setError(err.message));
    return () => {
      cancelled = true;
    };
  }, []);

  // A failure here is not worth an error: the rest of the page works without the list. It follows the permission
  // state, so turning the notifications on or off in this device updates it.
  useEffect(() => {
    if (pushStatus === "loading") return undefined;
    let cancelled = false;
    getPushDevicesRequest()
      .then((result) => !cancelled && setDevices(result))
      .catch(() => !cancelled && setDevices((current) => current ?? []));
    return () => {
      cancelled = true;
    };
  }, [pushStatus]);

  // Optimistic: flips at once and goes back if the server refuses
  const change = useCallback(async (apply, revert, body) => {
    setPreferences(apply);
    setError("");
    try {
      await updateNotificationPreferencesRequest(body);
    } catch (err) {
      setPreferences(revert);
      setError(err.message || "No se ha podido guardar el cambio");
    }
  }, []);

  const handleToggleType = (type) => {
    const enabled = !preferences.types[type];
    const set = (value) => (current) => ({ ...current, types: { ...current.types, [type]: value } });
    return change(set(enabled), set(!enabled), { types: { [type]: enabled } });
  };

  const handleToggleSwitch = (key) => {
    const enabled = !preferences[key];
    return change((current) => ({ ...current, [key]: enabled }), (current) => ({ ...current, [key]: !enabled }), { [key]: enabled });
  };

  const handleRemove = async (device) => {
    setRemoving(device.publicId);
    setError("");
    try {
      const wasThisOne = device.publicId === thisPushDeviceId();
      await removePushDevice(device.publicId);
      setDevices((current) => current.filter((d) => d.publicId !== device.publicId));
      if (wasThisOne) recheck();
    } catch (err) {
      setError(err.message || "No se ha podido quitar el dispositivo");
    } finally {
      setRemoving(null);
    }
  };

  if (!preferences) {
    return error
      ? <FormError message={error} />
      : <p className="notification-settings-hint">Cargando…</p>;
  }

  const thisId = thisPushDeviceId();
  const pushAvailable = pushStatus !== "unsupported";

  return (
    <div className="notification-settings">
      <p className="notification-settings-hint">Elige qué notificaciones quieres recibir.</p>
      <FormError message={error} />

      {pushStatus !== "loading" && (
        <>
          <SettingsGroup title="En este dispositivo">
            <SettingsItem
              label="Notificaciones fuera de la app"
              detail={{ on: "Activadas", ask: "Desactivadas", denied: "Bloqueadas" }[pushStatus] ?? "No disponibles"}
            />
            {pushStatus === "ios-install" && <SettingsLink to="/settings/install" label="Cómo instalar la app" />}
          </SettingsGroup>
          {pushStatus === "ask" && (
            <SettingsAction
              label={push.busy ? "Activando…" : "Activar notificaciones"}
              description="Te avisaremos de mensajes y actividad aunque tengas la app cerrada."
              onClick={push.enable}
            />
          )}
          {pushStatus === "on" && (
            <SettingsAction
              label={push.busy ? "Desactivando…" : "Desactivar en este dispositivo"}
              description="Dejarás de recibirlas aquí. En tus otros dispositivos siguen como estén."
              onClick={push.disable}
            />
          )}
          {pushStatus === "denied" && <p className="notification-settings-note">{BLOCKED_HELP}</p>}
          {pushStatus === "ios-install" && (
            <p className="notification-settings-note">
              En iPhone, las notificaciones solo llegan si añades la app a la pantalla de inicio desde Safari.
            </p>
          )}
          {pushStatus === "unsupported" && <p className="notification-settings-note">{UNSUPPORTED_HELP}</p>}
          {push.error && <FormError message={push.error} />}
        </>
      )}

      {GROUPS.map((group) => (
        <SettingsGroup key={group.title} title={group.title}>
          {group.types.map((type) => (
            <SettingsToggle
              key={type}
              label={NOTIFICATION_TYPE_LABELS[type]}
              checked={preferences.types[type] !== false}
              onChange={() => handleToggleType(type)}
            />
          ))}
          {group.chat && (
            <SettingsToggle
              label="Alguien me escribe en un chat"
              description="Solo la notificación del móvil: los mensajes te llegan igual dentro de la app."
              checked={preferences.chatMessages}
              onChange={() => handleToggleSwitch("chatMessages")}
            />
          )}
        </SettingsGroup>
      ))}

      <SettingsGroup title="Pantalla de bloqueo">
        <SettingsToggle
          label="Mostrar el principio del mensaje"
          description="Si lo desactivas, solo verás «Mensaje nuevo» y quién lo envía."
          checked={preferences.pushPreview}
          onChange={() => handleToggleSwitch("pushPreview")}
        />
      </SettingsGroup>

      {devices && (pushAvailable || devices.length > 0) && (
        <SettingsGroup title="Dispositivos con notificaciones">
          {devices.length === 0 && <SettingsItem label="Ningún dispositivo" />}
          {devices.map((device) => (
            <SettingsItem
              key={device.publicId}
              label={device.label || "Dispositivo"}
              description={[device.publicId === thisId ? "Este dispositivo" : "", lastUsed(device)].filter(Boolean).join(" · ")}
              actionLabel="Quitar"
              actionLabelFor={device.label || "dispositivo"}
              actionDisabled={removing !== null}
              onAction={() => handleRemove(device)}
            />
          ))}
        </SettingsGroup>
      )}
    </div>
  );
}
