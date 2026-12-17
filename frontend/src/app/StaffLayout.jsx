import "./StaffLayout.css";
import { Outlet, useLocation, useNavigate } from "react-router-dom";
import StaffMenu from "../features/admin/components/StaffMenu.jsx";
import PageHeader from "../shared/ui/PageHeader.jsx";
import Tabs from "../shared/ui/Tabs.jsx";

const SECTIONS = [
  { id: "status", label: "Estado" },
  { id: "metrics", label: "Métricas" },
  { id: "users", label: "Usuarias" },
  { id: "reports", label: "Denuncias" },
  { id: "feedback", label: "Feedback" },
  { id: "verifications", label: "Verificaciones" },
  { id: "invites", label: "Invitaciones" },
  { id: "zones", label: "Zonas" },
];

/**
 * Chrome of the administration account (STAFF, T45b): a header with its only menu («Cerrar sesión») and the sections
 * of the panel. No bottom bar and no Settings: that account only has the panel.
 */
export default function StaffLayout() {
  const { pathname } = useLocation();
  const navigate = useNavigate();
  const section = pathname.split("/")[2] ?? "status";

  return (
    <div className="staff-layout">
      <PageHeader title="Administración" actions={<StaffMenu />} />
      <Tabs
        tabs={SECTIONS}
        value={section}
        onChange={(id) => navigate(`/admin/${id}`)}
        label="Secciones de administración"
        idPrefix="staff-tab"
      />
      <Outlet />
    </div>
  );
}
