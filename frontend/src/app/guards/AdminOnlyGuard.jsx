import { Navigate, Outlet } from "react-router-dom";
import { useIsAdmin } from "../../features/admin/hooks/useIsAdmin.js";

/**
 * Inside AdminGuard: sections only for ADMIN (verifications, invitations). A moderator who types the
 * URL goes back to the reports. Only a convenience: the backend answers 403 anyway.
 */
export function AdminOnlyGuard() {
  const access = useIsAdmin();

  if (access === "checking") return null;
  return access === "admin" ? <Outlet /> : <Navigate to="/admin/reports" replace />;
}
