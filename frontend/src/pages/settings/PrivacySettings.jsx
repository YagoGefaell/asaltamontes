import "./SettingsMenu.css";
import "./PrivacySettings.css";
import { useEffect, useState } from "react";
import { useUserProfile } from "../../features/users/hooks/useUserProfile";
import { getBlockedUsersRequest } from "../../features/users/services/users.service";
import { SettingsGroup, SettingsLink, SettingsToggle } from "../../shared/ui/SettingsRows";
import FormError from "../../shared/forms/FormError";
import { DM_POLICY_OPTIONS } from "./dmPolicyOptions";
import { EVENT_VISIBILITY_OPTIONS } from "./eventVisibilityOptions";

export default function PrivacySettings() {
  const { userProfile, updateUserProfile } = useUserProfile();
  const [error, setError] = useState("");
  const [blockedCount, setBlockedCount] = useState(null);

  useEffect(() => {
    let cancelled = false;
    // One item is enough: the page carries the total
    getBlockedUsersRequest(0, 1)
      .then((result) => !cancelled && setBlockedCount(result.totalElements ?? result.content.length))
      .catch(() => {});
    return () => {
      cancelled = true;
    };
  }, []);

  const handlePrivateChange = async (event) => {
    setError("");
    const updated = await updateUserProfile({ isPublicProfile: !event.target.checked }).catch(() => null);
    if (!updated) setError("No se ha podido guardar el cambio");
  };

  const policy = DM_POLICY_OPTIONS.find((option) => option.value === (userProfile?.dmPolicy || "EVERYONE"));
  const eventVisibility = EVENT_VISIBILITY_OPTIONS.find((option) => option.value === (userProfile?.eventVisibility || "PUBLIC"));

  return (
    <div className="settings-menu">
      <FormError message={error} />
      <SettingsGroup title="Tu perfil">
        <SettingsToggle
          label="Perfil privado"
          description="Quien quiera seguirte necesitará tu aprobación para ver tus publicaciones y quedadas."
          checked={userProfile ? !userProfile.isPublicProfile : false}
          onChange={handlePrivateChange}
        />
      </SettingsGroup>
      {/* T94 (D-075): who sees her personal events is a setting, not a choice of each event */}
      <SettingsGroup title="Quedadas">
        <SettingsLink to="/settings/privacy/events" label="Quién ve mis quedadas" detail={eventVisibility?.short} />
      </SettingsGroup>
      <SettingsGroup title="Contacto">
        <SettingsLink to="/settings/privacy/messages" label="Quién puede escribirme" detail={policy?.short} />
      </SettingsGroup>
      <SettingsGroup title="Bloqueos">
        <SettingsLink to="/settings/privacy/blocked" label="Usuarias bloqueadas" detail={blockedCount ?? ""} />
      </SettingsGroup>
    </div>
  );
}
