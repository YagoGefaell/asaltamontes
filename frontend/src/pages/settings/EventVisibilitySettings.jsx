import "./SettingsMenu.css";
import "./PrivacySettings.css";
import { useState } from "react";
import { useNavigate } from "react-router-dom";
import { useTranslation } from "react-i18next";
import { useUserProfile } from "../../features/users/hooks/useUserProfile";
import { SettingsGroup, SettingsOption } from "../../shared/ui/SettingsRows";
import FormError from "../../shared/forms/FormError";
import { EVENT_VISIBILITY_OPTIONS } from "./eventVisibilityOptions";

/**
 * Ajustes → Privacidad → Quién ve mis quedadas (T94, D-075): her personal events, those outside a community. The events
 * of a community follow the setting of the community. Choosing saves and goes back to Privacidad.
 */
export default function EventVisibilitySettings() {
  const { t } = useTranslation();
  const { userProfile, updateUserProfile } = useUserProfile();
  const navigate = useNavigate();
  const [error, setError] = useState("");
  const [saving, setSaving] = useState(false);
  const current = userProfile?.eventVisibility || "PUBLIC";

  const choose = async (value) => {
    if (value === current) {
      navigate("/settings/privacy");
      return;
    }
    setError("");
    setSaving(true);
    const updated = await updateUserProfile({ eventVisibility: value }).catch(() => null);
    setSaving(false);
    if (updated) navigate("/settings/privacy");
    else setError(t("common.saveError"));
  };

  return (
    <div className="settings-menu">
      <p className="privacy-hint">{t("settings.eventVisibility.hint")}</p>
      <FormError message={error} />
      <SettingsGroup>
        {EVENT_VISIBILITY_OPTIONS.map((value) => (
          <SettingsOption
            key={value}
            label={t(`settings.eventVisibility.${value}`)}
            selected={value === current}
            disabled={saving}
            onSelect={() => choose(value)}
          />
        ))}
      </SettingsGroup>
    </div>
  );
}
