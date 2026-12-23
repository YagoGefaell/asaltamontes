import "./SettingsMenu.css";
import { useState } from "react";
import { Link, useNavigate } from "react-router-dom";
import { useTranslation } from "react-i18next";
import { useAuth } from "../../features/auth/hooks/useAuth";
import { useIsAdmin } from "../../features/admin/hooks/useIsAdmin";
import { useIsStaff } from "../../features/admin/hooks/useIsStaff";
import { SettingsAction, SettingsGroup, SettingsLink } from "../../shared/ui/SettingsRows";
import FormError from "../../shared/forms/FormError";
import { useInstallApp } from "../../features/pwa/useInstallApp";
import { usePwaUpdate } from "../../hooks/usePwaUpdate";
import { LANGUAGES, currentLanguage } from "../../i18n/index.js";

export default function SettingsMenu() {
  const { t } = useTranslation();
  const navigate = useNavigate();
  const { currentUser, logout } = useAuth();
  const [error, setError] = useState("");
  const isStaff = useIsStaff();
  const { standalone } = useInstallApp();
  const { needRefresh } = usePwaUpdate();
  const isAdmin = useIsAdmin(isStaff === "staff");

  const handleLogout = async () => {
    setError("");
    try {
      await logout();
      navigate("/access");
    } catch (err) {
      console.error("Error al cerrar sesión:", err);
      setError(t("settings.menu.logoutError"));
    }
  };

  const sections = [
    {
      title: t("settings.menu.account"),
      items: [
        { label: t("settings.menu.profile"), path: "/settings/profile" },
        { label: t("settings.menu.notifications"), path: "/settings/notifications" },
        { label: t("settings.menu.privacy"), path: "/settings/privacy" },
        { label: t("settings.menu.security"), path: "/settings/security" },
      ],
    },
    {
      title: t("settings.menu.app"),
      items: [
        // T131: the name of her language in that language («Idioma · Español», «Language · English»)
        { label: t("settings.menu.language"), path: "/settings/language", detail: LANGUAGES.find((l) => l.code === currentLanguage())?.name },
        ...(standalone ? [] : [{ label: t("settings.menu.install"), path: "/settings/install" }]),
        { label: t("settings.menu.version"), path: "/settings/version", detail: needRefresh ? t("settings.menu.updateAvailable") : "" },
        { label: t("settings.menu.feedback"), path: "/settings/feedback" },
        { label: t("settings.menu.legal"), path: "/settings/legal" },
      ],
    },
    ...(isStaff === "staff"
      ? [{ title: t("settings.menu.moderation"), items: [
          ...(isAdmin === "admin"
            ? [{ label: t("settings.menu.status"), path: "/admin/status" }, { label: t("settings.menu.metrics"), path: "/admin/metrics" },
               { label: t("settings.menu.users"), path: "/admin/users" }]
            : []),
          { label: t("settings.menu.reports"), path: "/admin/reports" },
          { label: t("settings.menu.adminFeedback"), path: "/admin/feedback" },
          ...(isAdmin === "admin"
            ? [{ label: t("settings.menu.verifications"), path: "/admin/verifications" }, { label: t("settings.menu.invites"), path: "/admin/invites" },
               { label: t("settings.menu.zones"), path: "/admin/zones" }]
            : []),
        ] }]
      : []),
  ];

  return (
    <div className="settings-menu">
      {currentUser?.isVerified === false && (
        <Link to="/settings/verify-email" className="settings-menu__notice">
          <span className="settings-menu__notice-text">
            <strong>{t("settings.menu.verifyEmail")}</strong>
            <span>{t("settings.menu.verifyEmailSent", { email: currentUser.email })}</span>
          </span>
          <span className="settings-menu__notice-chevron" aria-hidden="true">›</span>
        </Link>
      )}
      {sections.map((section) => (
        <SettingsGroup key={section.title} title={section.title}>
          {section.items.map((item) => (
            <SettingsLink key={item.label} to={item.path} label={item.label} detail={item.detail} />
          ))}
        </SettingsGroup>
      ))}
      <SettingsAction label={t("settings.menu.logout")} description={t("settings.menu.logoutHint")} danger onClick={handleLogout} />
      <FormError message={error} />
    </div>
  );
}
