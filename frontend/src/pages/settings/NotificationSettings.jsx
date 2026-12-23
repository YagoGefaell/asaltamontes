import "./NotificationSettings.css";
import { useCallback, useEffect, useState } from "react";
import { useTranslation } from "react-i18next";
import i18n from "../../i18n/index.js";
import {
  getNotificationPreferencesRequest,
  updateNotificationPreferencesRequest,
} from "../../features/notifications/services/notifications.service";
import { NOTIFICATION_TYPE_LABELS } from "../../features/notifications/utils/notificationText";
import { getPushDevicesRequest } from "../../features/push/push.service";
import { usePushPermission } from "../../features/push/usePushPermission";
import { removePushDevice, renewPushDevice, thisPushDeviceId } from "../../features/push/webPush";
import { SettingsAction, SettingsGroup, SettingsItem, SettingsLink, SettingsToggle } from "../../shared/ui/SettingsRows";
import FormError from "../../shared/forms/FormError";
import RowsSkeleton from "../../shared/ui/RowsSkeleton";
import { intlLocale } from "../../i18n/locale.js";

const GROUPS = [
  { key: "people", types: ["NEW_FOLLOWER", "FOLLOW_REQUEST", "FOLLOW_REQUEST_APPROVED"] },
  {
    key: "events",
    types: [
      "COMMUNITY_EVENT_PUBLISHED", "EVENT_JOINED", "EVENT_FIRST_TIMER", "EVENT_HOST_LEFT", "EVENT_UPDATED", "EVENT_CANCELLED",
      "WAITLIST_PROMOTED", "EVENT_REMINDER", "EVENT_DID_YOU_GO",
    ],
  },
  { key: "chats", types: ["ADDED_TO_GROUP"], chat: true },
  { key: "posts", types: ["POST_COMMENT", "POST_LIKED", "COMMENT_LIKED"] },
];

function lastUsed(device) {
  const date = new Date(device.lastUsedAt);
  return Number.isNaN(date.getTime())
    ? ""
    : i18n.t("settings.notifications.lastUsed", { date: date.toLocaleDateString(intlLocale(), { day: "numeric", month: "short", year: "numeric" }) });
}

/** Ajustes → Notificaciones: permiso de este dispositivo, qué notificaciones, vista previa y dispositivos (T18, T42d). */
export default function NotificationSettings() {
  const { t } = useTranslation();
  const [preferences, setPreferences] = useState(null);
  const [devices, setDevices] = useState(null);
  const [removing, setRemoving] = useState(null);
  const [registering, setRegistering] = useState(false);
  // Whether `devices` is what the server has (a failed request leaves the list empty, which says nothing)
  const [devicesKnown, setDevicesKnown] = useState(false);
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
      .then((result) => {
        if (cancelled) return;
        setDevices(result);
        setDevicesKnown(true);
      })
      .catch(() => {
        if (cancelled) return;
        setDevices((current) => current ?? []);
        setDevicesKnown(false);
      });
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
      setError(err.message || i18n.t("common.saveChangeError"));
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
      setError(err.message || t("settings.notifications.removeError"));
    } finally {
      setRemoving(null);
    }
  };

  // T49c2: this browser has a subscription, but the server no longer has the device (it was removed or the push service
  // said it was gone), so no notice reaches it
  const handleRegisterAgain = async () => {
    setRegistering(true);
    setError("");
    try {
      await renewPushDevice();
      setDevices(await getPushDevicesRequest());
    } catch (err) {
      setError(err.message || t("settings.notifications.registerError"));
    } finally {
      setRegistering(false);
    }
  };

  if (!preferences) {
    return error
      ? <FormError message={error} />
      : <RowsSkeleton count={6} avatar={0} lines={1} action="toggle" flush label={t("settings.notifications.loading")} />;
  }

  const thisId = thisPushDeviceId();
  const pushAvailable = pushStatus !== "unsupported";
  const notRegistered = pushStatus === "on" && devicesKnown && !devices.some((d) => d.publicId === thisId);

  return (
    <div className="notification-settings">
      <p className="notification-settings-hint">{t("settings.notifications.intro")}</p>
      <FormError message={error} />

      {pushStatus !== "loading" && (
        <>
          <SettingsGroup title={t("settings.notifications.thisDevice")}>
            <SettingsItem
              label={t("settings.notifications.push")}
              detail={["on", "ask", "denied"].includes(pushStatus) ? t(`settings.notifications.status.${pushStatus}`) : t("settings.notifications.status.unavailable")}
            />
            {pushStatus === "ios-install" && <SettingsLink to="/settings/install" label={t("settings.notifications.howToInstall")} />}
            <SettingsLink to="/settings/notifications/check" label={t("settings.titles.pushCheck")} />
          </SettingsGroup>
          {notRegistered && (
            <SettingsAction
              label={registering ? t("settings.notifications.registering") : t("settings.notifications.registerAgain")}
              description={t("settings.notifications.registerAgainHint")}
              onClick={registering ? undefined : handleRegisterAgain}
            />
          )}
          {pushStatus === "ask" && (
            <SettingsAction
              label={push.busy ? t("settings.notifications.enabling") : t("settings.notifications.enable")}
              description={t("settings.notifications.enableHint")}
              onClick={push.enable}
            />
          )}
          {pushStatus === "on" && (
            <SettingsAction
              label={push.busy ? t("settings.notifications.disabling") : t("settings.notifications.disable")}
              description={t("settings.notifications.disableHint")}
              onClick={push.disable}
            />
          )}
          {pushStatus === "denied" && <p className="notification-settings-note">{t("settings.notifications.blockedHelp")}</p>}
          {pushStatus === "ios-install" && (
            <p className="notification-settings-note">
              {t("settings.notifications.iosInstall")}
            </p>
          )}
          {pushStatus === "unsupported" && <p className="notification-settings-note">{t("settings.notifications.unsupportedHelp")}</p>}
          {push.error && <FormError message={push.error} />}
        </>
      )}

      {GROUPS.map((group) => (
        <SettingsGroup key={group.key} title={t(`settings.notifications.groups.${group.key}`)}>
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
              label={t("settings.notifications.chatMessages")}
              description={t("settings.notifications.chatMessagesHint")}
              checked={preferences.chatMessages}
              onChange={() => handleToggleSwitch("chatMessages")}
            />
          )}
        </SettingsGroup>
      ))}

      <SettingsGroup title={t("settings.notifications.lockScreen")}>
        <SettingsToggle
          label={t("settings.notifications.preview")}
          description={t("settings.notifications.previewHint")}
          checked={preferences.pushPreview}
          onChange={() => handleToggleSwitch("pushPreview")}
        />
      </SettingsGroup>

      {devices && (pushAvailable || devices.length > 0) && (
        <SettingsGroup title={t("settings.notifications.devices")}>
          {devices.length === 0 && <SettingsItem label={t("settings.notifications.noDevices")} />}
          {devices.map((device) => (
            <SettingsItem
              key={device.publicId}
              label={device.label || t("settings.notifications.device")}
              description={[device.publicId === thisId ? t("settings.notifications.thisOne") : "", lastUsed(device)].filter(Boolean).join(" · ")}
              actionLabel={t("settings.notifications.remove")}
              actionLabelFor={device.label || t("settings.notifications.deviceLower")}
              actionDisabled={removing !== null}
              onAction={() => handleRemove(device)}
            />
          ))}
        </SettingsGroup>
      )}
    </div>
  );
}
