import { Navigate } from "react-router-dom";
import { useIsAdmin } from "../../features/admin/hooks/useIsAdmin.js";

/** `/admin`: an ADMIN starts at «Estado» (T46c); a moderator, who has no such section, at the reports. */
export function AdminHomeRedirect() {
  const access = useIsAdmin();

  if (access === "checking") return null;
  return <Navigate to={access === "admin" ? "/admin/status" : "/admin/reports"} replace />;
}
