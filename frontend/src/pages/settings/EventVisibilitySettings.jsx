import "./SettingsMenu.css";
import "./PrivacySettings.css";
import { useState } from "react";
import { useNavigate } from "react-router-dom";
import { useUserProfile } from "../../features/users/hooks/useUserProfile";
import { SettingsGroup, SettingsOption } from "../../shared/ui/SettingsRows";
import FormError from "../../shared/forms/FormError";
import { EVENT_VISIBILITY_OPTIONS } from "./eventVisibilityOptions";

/**
 * Ajustes → Privacidad → Quién ve mis quedadas (T94, D-075): her personal events, those outside a community. The events
 * of a community follow the setting of the community. Choosing saves and goes back to Privacidad.
 */
export default function EventVisibilitySettings() {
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
    const updated = await updateUserProfile({ eventVisibility: value });
    setSaving(false);
    if (updated) navigate("/settings/privacy");
    else setError("No se ha podido guardar la preferencia");
  };

  return (
    <div className="settings-menu">
      <p className="privacy-hint">
        Las quedadas que organizas por tu cuenta. También cambia las que ya tienes programadas; quien ya está apuntada las
        sigue viendo. Las de una comunidad las decide la comunidad.
      </p>
      <FormError message={error} />
      <SettingsGroup>
        {EVENT_VISIBILITY_OPTIONS.map((option) => (
          <SettingsOption
            key={option.value}
            label={option.label}
            selected={option.value === current}
            disabled={saving}
            onSelect={() => choose(option.value)}
          />
        ))}
      </SettingsGroup>
    </div>
  );
}
