import "./SettingsMenu.css";
import "./PrivacySettings.css";
import { useState } from "react";
import { useNavigate } from "react-router-dom";
import { useUserProfile } from "../../features/users/hooks/useUserProfile";
import { SettingsGroup, SettingsOption } from "../../shared/ui/SettingsRows";
import FormError from "../../shared/forms/FormError";
import { DM_POLICY_OPTIONS } from "./dmPolicyOptions";

/** Ajustes → Privacidad → Quién puede escribirme: choosing saves and goes back to Privacidad with the new value. */
export default function DmPolicySettings() {
  const { userProfile, updateUserProfile } = useUserProfile();
  const navigate = useNavigate();
  const [error, setError] = useState("");
  const [saving, setSaving] = useState(false);
  const current = userProfile?.dmPolicy || "EVERYONE";

  const choose = async (value) => {
    if (value === current) {
      navigate("/settings/privacy");
      return;
    }
    setError("");
    setSaving(true);
    const updated = await updateUserProfile({ dmPolicy: value }).catch(() => null);
    setSaving(false);
    if (updated) navigate("/settings/privacy");
    else setError("No se ha podido guardar la preferencia");
  };

  return (
    <div className="settings-menu">
      <p className="privacy-hint">Solo afecta a los chats nuevos: los que ya tienes siguen funcionando.</p>
      <FormError message={error} />
      <SettingsGroup>
        {DM_POLICY_OPTIONS.map((option) => (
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
