import "./SettingsMenu.css";
import { useState } from "react";
import { useNavigate } from "react-router-dom";
import { useTranslation } from "react-i18next";
import { useUserProfile } from "../../features/users/hooks/useUserProfile";
import { SettingsGroup, SettingsOption } from "../../shared/ui/SettingsRows";
import FormError from "../../shared/forms/FormError";
import { LANGUAGES, currentLanguage, setLanguage } from "../../i18n/index.js";

/**
 * Ajustes → Idioma (T131, D-084): each language by its own name. Choosing changes the interface at once, remembers it on
 * this device and saves it in her account (another device and, from T131c, push and emails follow it); then back to Ajustes.
 */
export default function LanguageSettings() {
  const { t } = useTranslation();
  const { updateUserProfile } = useUserProfile();
  const navigate = useNavigate();
  const [error, setError] = useState("");
  const [saving, setSaving] = useState(false);
  const current = currentLanguage();

  const choose = async (code) => {
    if (code === current) {
      navigate("/settings");
      return;
    }
    setError("");
    setLanguage(code);
    setSaving(true);
    const updated = await updateUserProfile({ locale: code }).catch(() => null);
    setSaving(false);
    // On this device it already changed; if the account did not take it, she can try again from here. The key, not the
    // text: this render's `t` is still the one of the previous language
    if (updated) navigate("/settings");
    else setError("settings.language.error");
  };

  return (
    <div className="settings-menu">
      <FormError message={error && t(error)} />
      <SettingsGroup>
        {LANGUAGES.map(({ code, name }) => (
          <SettingsOption
            key={code}
            label={<span lang={code}>{name}</span>}
            selected={code === current}
            disabled={saving}
            onSelect={() => choose(code)}
          />
        ))}
      </SettingsGroup>
    </div>
  );
}
