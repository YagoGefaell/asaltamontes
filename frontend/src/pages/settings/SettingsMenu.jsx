import "./SettingsMenu.css";
import { useState } from "react";
import { useNavigate } from "react-router-dom";
import { useAuth } from "../../features/auth/hooks/useAuth";
import { useIsAdmin } from "../../features/admin/hooks/useIsAdmin";
import { useIsStaff } from "../../features/admin/hooks/useIsStaff";
import { LEGAL_DOCUMENTS, LEGAL_ORDER } from "../../features/legal/legalDocuments";
import { SettingsAction, SettingsGroup, SettingsLink } from "../../shared/ui/SettingsRows";
import FormError from "../../shared/forms/FormError";
import { useInstallApp } from "../../features/pwa/useInstallApp";
import { usePwaUpdate } from "../../hooks/usePwaUpdate";

export default function SettingsMenu() {
  const navigate = useNavigate();
  const { logout } = useAuth();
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
      setError("No se ha podido cerrar la sesión. Inténtalo de nuevo.");
    }
  };

  const sections = [
    {
      title: "Cuenta",
      items: [
        { label: "Perfil", path: "/settings/profile" },
        { label: "Notificaciones", path: "/settings/notifications" },
        { label: "Privacidad", path: "/settings/privacy" },
        { label: "Seguridad", path: "/settings/security" },
        { label: "Verificar email", path: "/settings/verify-email" },
      ],
    },
    {
      title: "Legal",
      items: LEGAL_ORDER.map((slug) => ({ label: LEGAL_DOCUMENTS[slug].title, path: `/legal/${slug}` })),
    },
    {
      title: "Aplicación",
      items: [
        ...(standalone ? [] : [{ label: "Instalar app", path: "/settings/install" }]),
        { label: "Versión de la app", path: "/settings/version", detail: needRefresh ? "Actualización disponible" : "" },
        { label: "Enviar feedback", path: "/settings/feedback" },
      ],
    },
    ...(isStaff === "staff"
      ? [{ title: "Moderación", items: [
          ...(isAdmin === "admin"
            ? [{ label: "Estado", path: "/admin/status" }, { label: "Métricas", path: "/admin/metrics" },
               { label: "Usuarias", path: "/admin/users" }]
            : []),
          { label: "Denuncias", path: "/admin/reports" },
          { label: "Feedback", path: "/admin/feedback" },
          ...(isAdmin === "admin"
            ? [{ label: "Verificaciones", path: "/admin/verifications" }, { label: "Invitaciones", path: "/admin/invites" },
               { label: "Zonas", path: "/admin/zones" }]
            : []),
        ] }]
      : []),
  ];

  return (
    <div className="settings-menu">
      {sections.map((section) => (
        <SettingsGroup key={section.title} title={section.title}>
          {section.items.map((item) => (
            <SettingsLink key={item.label} to={item.path} label={item.label} detail={item.detail} />
          ))}
        </SettingsGroup>
      ))}
      <SettingsAction label="Cerrar sesión" description="Sales de este dispositivo." danger onClick={handleLogout} />
      <FormError message={error} />
    </div>
  );
}
