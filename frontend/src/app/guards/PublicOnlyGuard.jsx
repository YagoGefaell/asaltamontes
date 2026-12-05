import { Navigate, Outlet, useLocation } from "react-router-dom";
import { useAuth } from "../../features/auth/hooks/useAuth.js";
import { returnTo } from "../../features/auth/returnTo.js";

function PublicOnlyGuard() {
  const { isAuthenticated, checkingAuth } = useAuth();
  const state = useLocation().state;

  if (checkingAuth) {
    return null;
  }

  return isAuthenticated ? <Navigate to={returnTo(state)} replace /> : <Outlet />;
}

export default PublicOnlyGuard;
