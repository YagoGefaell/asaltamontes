import "./SettingsMenu.css";
import { useState } from "react";
import { useTranslation } from "react-i18next";
import { exportMyDataRequest } from "../../features/users/services/users.service.js";
import Button from "../../shared/forms/Button";
import FormError from "../../shared/forms/FormError";
import i18n from "../../i18n/index.js";

function exportError(error) {
  switch (error.status) {
    case 429:
      // The server-wide cap on simultaneous exports asks for about a minute; the daily limit asks for hours.
      return error.retryAfter > 60
        ? i18n.t("settings.export.dailyLimit")
        : i18n.t("settings.export.busy");
    case 401:
    case 403:
      return i18n.t("settings.export.expired");
    default:
      return i18n.t("settings.export.error");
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
  const { t } = useTranslation();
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
      <p>{t("settings.export.intro")}</p>
      <p>{t("settings.export.limit")}</p>
      <FormError message={error} />
      {done && <p role="status">{t("settings.export.done")}</p>}
      <Button type="button" onClick={handleDownload} loading={loading}>{t("settings.titles.export")}</Button>
    </div>
  );
}
