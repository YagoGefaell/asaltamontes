import { useState } from "react";
import Button from "../../../shared/forms/Button.jsx";
import FormError from "../../../shared/forms/FormError.jsx";
import Input from "../../../shared/forms/Input.jsx";
import { useZones } from "../../../features/communities/hooks/useZones.js";
import { requestZoneRequest } from "../../../features/communities/services/zones.service.js";
import "./ZonePicker.css";

/** «Mi zona no está» (T82): she writes it and it lands in the panel. */
function ZoneRequest({ disabled }) {
  const [open, setOpen] = useState(false);
  const [name, setName] = useState("");
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState("");
  const [sent, setSent] = useState(false);

  if (sent) return <p className="zone-picker__note" role="status">Petición enviada.</p>;
  if (!open) {
    return (
      <button type="button" className="zone-picker__link" disabled={disabled} onClick={() => setOpen(true)}>
        Mi zona no está
      </button>
    );
  }

  const send = async () => {
    if (!name.trim() || busy) return;
    setBusy(true);
    setError("");
    try {
      await requestZoneRequest(name);
      setSent(true);
    } catch (err) {
      setError(err.status === 429 ? "Has pedido demasiadas zonas hoy." : "No se ha podido enviar. Inténtalo de nuevo.");
    } finally {
      setBusy(false);
    }
  };

  return (
    <div className="zone-picker__request">
      <Input id="zone-request-name" label="¿Cuál es tu zona?" value={name} maxLength={80} placeholder="Ej.: Ourense"
        onChange={(event) => setName(event.target.value)} disabled={busy} />
      <FormError message={error} />
      <Button variant="secondary" loading={busy} disabled={!name.trim()} onClick={send}>Pedir zona</Button>
    </div>
  );
}

/**
 * The zone of a community (T82, D-064.2): one of the list the administration keeps. `current` is the zone it already
 * has, kept as an option even if it is no longer offered.
 */
export default function ZonePicker({ id = "community-zone", value, onChange, disabled = false, current = null }) {
  const { zones, loading, error, reload } = useZones();
  const options = current && !zones.some((zone) => zone.slug === current.slug) ? [current, ...zones] : zones;

  return (
    <div className="zone-picker">
      <Input as="select" id={id} label="Zona" value={value} disabled={disabled || loading}
        onChange={(event) => onChange(event.target.value)}>
        <option value="" disabled>{loading ? "Cargando…" : "Elige la zona"}</option>
        {options.map((zone) => <option key={zone.slug} value={zone.slug}>{zone.name}</option>)}
      </Input>
      {error && (
        <div className="zone-picker__error" role="alert">
          <span>{error}</span>
          <Button variant="ghost" size="small" onClick={reload}>Reintentar</Button>
        </div>
      )}
      {!loading && !error && <ZoneRequest disabled={disabled} />}
    </div>
  );
}
