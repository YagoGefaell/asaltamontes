import "./SettingsMenu.css";
import { useState } from "react";
import { useNavigate } from "react-router-dom";
import { useTranslation } from "react-i18next";
import { useAuth } from "../../features/auth/hooks/useAuth";
import FormError from "../../shared/forms/FormError";
import { SettingsAction, SettingsGroup, SettingsLink } from "../../shared/ui/SettingsRows";
import { logoutEverywhereRequest } from "../../features/auth/services/auth.service";

export default function SecuritySettings() {
  const { t } = useTranslation();
  const navigate = useNavigate();
  const { logout, currentUser } = useAuth();
  const [error, setError] = useState("");

  // Reversible (she can log in again), so it runs at once without asking.
  const handleLogoutEverywhere = async () => {
    setError("");
    try {
      await logoutEverywhereRequest();
      await logout();
      navigate("/access");
    } catch (err) {
      console.error("Error al cerrar las sesiones:", err);
      setError(err.message);
    }
  };

  return (
    <div className="settings-menu">
      <SettingsGroup title={t("settings.security.accessGroup")}>
        <SettingsLink to="/settings/email" label={t("settings.titles.changeEmail")} />
        {currentUser?.hasPassword === false ? (
          <SettingsLink to="/settings/password/create" label={t("settings.titles.createPassword")} />
        ) : (
          <SettingsLink to="/settings/password" label={t("settings.titles.changePassword")} />
        )}
      </SettingsGroup>
      <SettingsAction
        label={t("settings.security.logoutEverywhere")}
        description={t("settings.security.logoutEverywhereHint")}
        onClick={handleLogoutEverywhere}
      />
      <FormError message={error} />
      <SettingsGroup title={t("settings.security.dataGroup")}>
        <SettingsLink to="/settings/export" label={t("settings.titles.export")} />
        <SettingsLink to="/settings/delete-account" label={t("settings.titles.deleteAccount")} danger />
      </SettingsGroup>
    </div>
  );
}
