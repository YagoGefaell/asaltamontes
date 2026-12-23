import "./SettingsMenu.css";
import "./PrivacySettings.css";
import { useState } from "react";
import { useNavigate } from "react-router-dom";
import { useTranslation } from "react-i18next";
import { useUserProfile } from "../../features/users/hooks/useUserProfile";
import { SettingsGroup, SettingsOption } from "../../shared/ui/SettingsRows";
import FormError from "../../shared/forms/FormError";
import { DM_POLICY_OPTIONS } from "./dmPolicyOptions";

/** Ajustes → Privacidad → Quién puede escribirme: choosing saves and goes back to Privacidad with the new value. */
export default function DmPolicySettings() {
  const { t } = useTranslation();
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
    else setError(t("common.saveError"));
  };

  return (
    <div className="settings-menu">
      <p className="privacy-hint">{t("settings.dmPolicy.hint")}</p>
      <FormError message={error} />
      <SettingsGroup>
        {DM_POLICY_OPTIONS.map((value) => (
          <SettingsOption
            key={value}
            label={t(`settings.dmPolicy.${value}`)}
            selected={value === current}
            disabled={saving}
            onSelect={() => choose(value)}
          />
        ))}
      </SettingsGroup>
    </div>
  );
}
