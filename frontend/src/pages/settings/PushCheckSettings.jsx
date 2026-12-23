import "./NotificationSettings.css";
import { useCallback, useEffect, useState } from "react";
import { useTranslation } from "react-i18next";
import { getPushDevicesRequest, testPushDeviceRequest } from "../../features/push/push.service";
import { diagnosePush, pushProblem } from "../../features/push/pushDiagnosis";
import { usePushPermission } from "../../features/push/usePushPermission";
import { renewPushDevice, thisPushDeviceId } from "../../features/push/webPush";
import { SettingsAction, SettingsGroup, SettingsItem } from "../../shared/ui/SettingsRows";
import FormError from "../../shared/forms/FormError";

// The key of each state under settings.pushCheck (the dash is not text)
const PERMISSION = { granted: "permissionGranted", denied: "permissionDenied", default: "permissionDefault" };
const WORKER = { ok: "workerOk", waiting: "workerOutdated", outdated: "workerOutdated", none: "workerNone" };
const SERVER = { on: "serverOn", off: "serverOff", unknown: "serverUnknown" };

/**
 * T49c2: Ajustes → Notificaciones → «Comprobar los avisos». Shows each link of the chain on this device, says which
 * one breaks it and lets her send a test notice to any of her devices (T49c1 endpoint, with the real outcome).
 */
export default function PushCheckSettings() {
  const { t } = useTranslation();
  const state = (keys, value) => (keys[value] ? t(`settings.pushCheck.${keys[value]}`) : "—");
  const yesNo = (value) => (value ? t("settings.pushCheck.yes") : t("settings.pushCheck.no"));
  const [diagnosis, setDiagnosis] = useState(null);
  const [devices, setDevices] = useState(null);
  const [checks, setChecks] = useState(0);
  const [fixing, setFixing] = useState(false);
  const [fixError, setFixError] = useState("");
  const [testing, setTesting] = useState(null);
  const [results, setResults] = useState({});
  const push = usePushPermission();
  const { status: pushStatus, recheck: recheckPush } = push;

  // Again after turning them on here (the hook's status changes) or after a fix
  useEffect(() => {
    if (pushStatus === "loading") return undefined;
    let cancelled = false;
    Promise.all([diagnosePush(), getPushDevicesRequest().catch(() => null)]).then(([found, list]) => {
      if (cancelled) return;
      setDiagnosis(found);
      setDevices(list);
    });
    return () => {
      cancelled = true;
    };
  }, [pushStatus, checks]);

  const recheck = useCallback(() => {
    setChecks((n) => n + 1);
    recheckPush();
  }, [recheckPush]);

  const handleRegisterAgain = async () => {
    setFixing(true);
    setFixError("");
    try {
      await renewPushDevice();
      recheck();
    } catch (err) {
      setFixError(err.message || t("settings.pushCheck.registerError"));
    } finally {
      setFixing(false);
    }
  };

  const handleTest = async (device) => {
    setTesting(device.publicId);
    setResults((current) => ({ ...current, [device.publicId]: null }));
    try {
      const result = await testPushDeviceRequest(device.publicId);
      setResults((current) => ({ ...current, [device.publicId]: { ok: result?.result === "DELIVERED", text: result?.message } }));
      // The push service said it no longer exists: the server removed it
      if (result?.result === "GONE") recheck();
    } catch (err) {
      setResults((current) => ({
        ...current,
        [device.publicId]: { ok: false, text: err.message || t("settings.pushCheck.testError") },
      }));
    } finally {
      setTesting(null);
    }
  };

  if (!diagnosis) return <p className="notification-settings-hint">{t("settings.pushCheck.checking")}</p>;

  const thisId = thisPushDeviceId();
  const thisDevice = devices?.find((d) => d.publicId === thisId) ?? null;
  const otherDevices = devices?.filter((d) => d.publicId !== thisId) ?? [];
  const registered = diagnosis.subscribed && devices ? Boolean(thisDevice) : null;
  const problem = pushProblem(diagnosis, registered);

  const resultLine = (id) => {
    const result = results[id];
    if (!result?.text) return null;
    return result.ok
      ? <p className="notification-settings-note" role="status">{result.text}</p>
      : <FormError message={result.text} />;
  };

  return (
    <div className="notification-settings">
      <p className="notification-settings-hint" role="status">{problem.text}</p>

      {(problem.code === "off" || problem.code === "worker") && (
        <SettingsAction
          label={push.busy ? t("settings.notifications.enabling") : problem.code === "off" ? t("settings.notifications.enable") : t("settings.pushCheck.enableAgain")}
          description={t("settings.pushCheck.enableHint")}
          onClick={push.enable}
        />
      )}
      {problem.code === "not-registered" && (
        <SettingsAction
          label={fixing ? t("settings.notifications.registering") : t("settings.notifications.registerAgain")}
          description={t("settings.pushCheck.registerHint")}
          onClick={fixing ? undefined : handleRegisterAgain}
        />
      )}
      {push.error && <FormError message={push.error} />}
      {fixError && <FormError message={fixError} />}

      <SettingsGroup title={t("settings.notifications.thisOne")}>
        <SettingsItem label={t("settings.pushCheck.supported")} detail={yesNo(diagnosis.supported)} />
        {diagnosis.ios && <SettingsItem label={t("settings.pushCheck.installed")} detail={yesNo(diagnosis.installed)} />}
        <SettingsItem label={t("settings.pushCheck.permission")} detail={state(PERMISSION, diagnosis.permission)} />
        <SettingsItem label={t("settings.pushCheck.subscribed")} detail={yesNo(diagnosis.subscribed)} />
        <SettingsItem label={t("settings.pushCheck.registered")} detail={registered === null ? "—" : yesNo(registered)} />
        <SettingsItem label={t("settings.pushCheck.worker")} detail={state(WORKER, diagnosis.worker)} />
        <SettingsItem label={t("settings.pushCheck.server")} detail={state(SERVER, diagnosis.server)} />
      </SettingsGroup>

      {thisDevice && (
        <>
          <SettingsAction
            label={testing === thisDevice.publicId ? t("settings.pushCheck.sending") : t("settings.pushCheck.sendTest")}
            description={t("settings.pushCheck.sendTestHint")}
            onClick={testing ? undefined : () => handleTest(thisDevice)}
          />
          {resultLine(thisDevice.publicId)}
        </>
      )}

      {otherDevices.length > 0 && (
        <SettingsGroup title={t("settings.pushCheck.otherDevices")}>
          {otherDevices.map((device) => (
            <SettingsItem
              key={device.publicId}
              label={device.label || t("settings.notifications.device")}
              description={
                results[device.publicId]?.text && (
                  <span className={results[device.publicId].ok ? undefined : "notification-settings-error"}>
                    {results[device.publicId].text}
                  </span>
                )
              }
              actionLabel={testing === device.publicId ? t("settings.pushCheck.sending") : t("settings.pushCheck.test")}
              actionLabelFor={t("settings.pushCheck.testOn", { device: device.label || t("settings.notifications.deviceLower") })}
              actionDisabled={testing !== null}
              actionDanger={false}
              onAction={() => handleTest(device)}
            />
          ))}
        </SettingsGroup>
      )}
    </div>
  );
}
