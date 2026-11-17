import { Navigate, Outlet } from "react-router-dom";
import { useAuth } from "../../features/auth/hooks/useAuth.js";

function AuthGuard() {
  const { isAuthenticated, checkingAuth, appDataPaused } = useAuth();

  // Until we know whether she is the administration account (T45b), no private screen is mounted: it would ask for
  // things the API refuses her
  if (checkingAuth || appDataPaused) {
    return null;
  }

  return isAuthenticated ? <Outlet /> : <Navigate to="/access" replace />;
}

export default AuthGuard;
