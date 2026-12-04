import { Navigate, Outlet, useLocation } from "react-router-dom";
import { useAuth } from "../../features/auth/hooks/useAuth.js";

// T60b: after logging in from the public page of an event she goes back to it. Only an event of the app: never a
// free address (no open redirect)
const RETURN_TO = /^\/events\/[0-9a-fA-F-]{36}$/;

function PublicOnlyGuard() {
  const { isAuthenticated, checkingAuth } = useAuth();
  const from = useLocation().state?.from;

  if (checkingAuth) {
    return null;
  }

  return isAuthenticated ? <Navigate to={typeof from === "string" && RETURN_TO.test(from) ? from : "/home"} replace /> : <Outlet />;
}

export default PublicOnlyGuard;
