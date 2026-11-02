import "./SettingsMenu.css";
import { useState } from "react";
import { exportMyDataRequest } from "../../features/users/services/users.service.js";
import Button from "../../shared/forms/Button";
import FormError from "../../shared/forms/FormError";

function exportError(error) {
  switch (error.status) {
    case 429:
      // The server-wide cap on simultaneous exports asks for about a minute; the daily limit asks for hours.
      return error.retryAfter > 60
        ? "Ya has descargado tus datos el máximo de veces permitido hoy (2 al día). Vuelve a intentarlo mañana."
        : "Hay otras descargas en curso. Vuelve a probar en un minuto.";
    case 401:
    case 403:
      return "Tu sesión ha caducado. Vuelve a iniciar sesión para descargar tus datos.";
    default:
      return "No se han podido descargar tus datos. Inténtalo de nuevo.";
  }
}

function saveBlob(blob, filename) {
  const url = URL.createObjectURL(blob);
  const link = document.createElement("a");
  link.href = url;
  link.download = filename;
  document.body.appendChild(link);
  link.click();
  link.remove();
  URL.revokeObjectURL(url);
}

/** Ajustes → Seguridad → Descargar mis datos (T24d2). Her own data as a JSON file, with the access token. */
export default function ExportData() {
  const [loading, setLoading] = useState(false);
  const [error, setError] = useState("");
  const [done, setDone] = useState(false);

  const handleDownload = async () => {
    setError("");
    setDone(false);
    setLoading(true);
    try {
      const blob = await exportMyDataRequest();
      saveBlob(blob, `asaltamontes-export-${new Date().toISOString().slice(0, 10)}.json`);
      setDone(true);
    } catch (failure) {
      setError(exportError(failure));
    } finally {
      setLoading(false);
    }
  };

  return (
    <div className="settings-menu">
      <p>
        Descarga una copia de tus datos en un archivo JSON: tu cuenta y perfil, tus preferencias de
        notificaciones, tus publicaciones, comentarios y likes, los mensajes que has enviado, las quedadas
        que has organizado y a las que te has apuntado, tus comunidades, a quién sigues y a quién has
        bloqueado, y las denuncias que has presentado. No incluye contenido ni datos de otras personas.
      </p>
      <p>Puedes descargarlos hasta 2 veces al día.</p>
      <FormError message={error} />
      {done && <p role="status">Descarga lista. Revisa tu carpeta de descargas.</p>}
      <Button type="button" onClick={handleDownload} loading={loading}>Descargar mis datos</Button>
    </div>
  );
}
