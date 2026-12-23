import "./SettingsMenu.css";
import "./PrivacySettings.css";
import { useEffect, useState } from "react";
import { useTranslation } from "react-i18next";
import { useUserProfile } from "../../features/users/hooks/useUserProfile";
import { getBlockedUsersRequest } from "../../features/users/services/users.service";
import { SettingsGroup, SettingsLink, SettingsToggle } from "../../shared/ui/SettingsRows";
import FormError from "../../shared/forms/FormError";
import { DM_POLICY_OPTIONS } from "./dmPolicyOptions";
import { EVENT_VISIBILITY_OPTIONS } from "./eventVisibilityOptions";

export default function PrivacySettings() {
  const { t } = useTranslation();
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
    if (!updated) setError(t("common.saveChangeError"));
  };

  const policy = DM_POLICY_OPTIONS.find((value) => value === (userProfile?.dmPolicy || "EVERYONE"));
  const eventVisibility = EVENT_VISIBILITY_OPTIONS.find((value) => value === (userProfile?.eventVisibility || "PUBLIC"));

  return (
    <div className="settings-menu">
      <FormError message={error} />
      <SettingsGroup title={t("settings.privacy.profileGroup")}>
        <SettingsToggle
          label={t("settings.privacy.privateProfile")}
          description={t("settings.privacy.privateProfileHint")}
          checked={userProfile ? !userProfile.isPublicProfile : false}
          onChange={handlePrivateChange}
        />
      </SettingsGroup>
      {/* T94 (D-075): who sees her personal events is a setting, not a choice of each event */}
      <SettingsGroup title={t("settings.privacy.eventsGroup")}>
        <SettingsLink
          to="/settings/privacy/events"
          label={t("settings.titles.eventVisibility")}
          detail={eventVisibility && t(`settings.eventVisibility.${eventVisibility}_short`)}
        />
      </SettingsGroup>
      <SettingsGroup title={t("settings.privacy.contactGroup")}>
        <SettingsLink to="/settings/privacy/messages" label={t("settings.titles.dmPolicy")} detail={policy && t(`settings.dmPolicy.${policy}_short`)} />
      </SettingsGroup>
      <SettingsGroup title={t("settings.privacy.blocksGroup")}>
        <SettingsLink to="/settings/privacy/blocked" label={t("settings.titles.blocked")} detail={blockedCount ?? ""} />
      </SettingsGroup>
    </div>
  );
}
