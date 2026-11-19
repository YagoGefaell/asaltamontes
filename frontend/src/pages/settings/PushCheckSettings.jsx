import "./NotificationSettings.css";
import { useCallback, useEffect, useState } from "react";
import { getPushDevicesRequest, testPushDeviceRequest } from "../../features/push/push.service";
import { diagnosePush, pushProblem } from "../../features/push/pushDiagnosis";
import { usePushPermission } from "../../features/push/usePushPermission";
import { renewPushDevice, thisPushDeviceId } from "../../features/push/webPush";
import { SettingsAction, SettingsGroup, SettingsItem } from "../../shared/ui/SettingsRows";
import FormError from "../../shared/forms/FormError";

const PERMISSION = { granted: "Concedido", denied: "Bloqueado", default: "Sin pedir", unsupported: "—" };
const WORKER = { ok: "Al día", waiting: "Por actualizar", outdated: "Por actualizar", none: "No instalado" };
const SERVER = { on: "Configurados", off: "Sin configurar", unknown: "Sin respuesta" };

const yesNo = (value) => (value ? "Sí" : "No");

/**
 * T49c2: Ajustes → Notificaciones → «Comprobar los avisos». Shows each link of the chain on this device, says which
 * one breaks it and lets her send a test notice to any of her devices (T49c1 endpoint, with the real outcome).
 */
export default function PushCheckSettings() {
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
      setFixError(err.message || "No hemos podido registrar este dispositivo. Inténtalo de nuevo.");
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
        [device.publicId]: { ok: false, text: err.message || "No se ha podido enviar el aviso de prueba" },
      }));
    } finally {
      setTesting(null);
    }
  };

  if (!diagnosis) return <p className="notification-settings-hint">Comprobando…</p>;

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
          label={push.busy ? "Activando…" : problem.code === "off" ? "Activar notificaciones" : "Activar de nuevo"}
          description="Te pedirá permiso si aún no lo has dado."
          onClick={push.enable}
        />
      )}
      {problem.code === "not-registered" && (
        <SettingsAction
          label={fixing ? "Registrando…" : "Volver a registrar este dispositivo"}
          description="El servidor volverá a enviarle avisos."
          onClick={fixing ? undefined : handleRegisterAgain}
        />
      )}
      {push.error && <FormError message={push.error} />}
      {fixError && <FormError message={fixError} />}

      <SettingsGroup title="Este dispositivo">
        <SettingsItem label="Navegador compatible" detail={yesNo(diagnosis.supported)} />
        {diagnosis.ios && <SettingsItem label="App en la pantalla de inicio" detail={yesNo(diagnosis.installed)} />}
        <SettingsItem label="Permiso" detail={PERMISSION[diagnosis.permission] ?? "—"} />
        <SettingsItem label="Suscripción en este navegador" detail={yesNo(diagnosis.subscribed)} />
        <SettingsItem label="Registrado en el servidor" detail={registered === null ? "—" : yesNo(registered)} />
        <SettingsItem label="Avisos de la app" detail={WORKER[diagnosis.worker]} />
        <SettingsItem label="Avisos en el servidor" detail={SERVER[diagnosis.server]} />
      </SettingsGroup>

      {thisDevice && (
        <>
          <SettingsAction
            label={testing === thisDevice.publicId ? "Enviando…" : "Enviar aviso de prueba"}
            description="Llega a este dispositivo en unos segundos, aunque tengas la app abierta."
            onClick={testing ? undefined : () => handleTest(thisDevice)}
          />
          {resultLine(thisDevice.publicId)}
        </>
      )}

      {otherDevices.length > 0 && (
        <SettingsGroup title="Tus otros dispositivos">
          {otherDevices.map((device) => (
            <SettingsItem
              key={device.publicId}
              label={device.label || "Dispositivo"}
              description={
                results[device.publicId]?.text && (
                  <span className={results[device.publicId].ok ? undefined : "notification-settings-error"}>
                    {results[device.publicId].text}
                  </span>
                )
              }
              actionLabel={testing === device.publicId ? "Enviando…" : "Probar"}
              actionLabelFor={`aviso de prueba en ${device.label || "dispositivo"}`}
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
