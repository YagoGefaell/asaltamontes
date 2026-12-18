import { Navigate, Outlet, useLocation } from "react-router-dom";
import { useAuth } from "../../features/auth/hooks/useAuth.js";
import Loading from "../../shared/components/Loading.jsx";
import EmptyState from "../../shared/ui/EmptyState.jsx";
import Button from "../../shared/forms/Button.jsx";
import "./AuthGuard.css";

function AuthGuard() {
  const { isAuthenticated, checkingAuth, appDataPaused, accountLoadFailed, retryAccount, logout, signedOut } = useAuth();
  const { pathname, search, hash } = useLocation();

  if (checkingAuth) {
    return <AccountLoading />;
  }

  if (!isAuthenticated) {
    // She comes back here after entering (BUG-140): a push notice or a shared link opened with the session expired.
    // Not after closing the session herself: whoever enters next on this device starts at Home
    const state = signedOut ? undefined : { from: pathname + search + hash };
    return <Navigate to="/access" replace state={state} />;
  }

  // Until we know whether she is the administration account (T45b), no private screen is mounted: it would ask for
  // things the API refuses her. If /me fails she can try again instead of getting a blank screen (BUG-138, BUG-139)
  if (accountLoadFailed) {
    return (
      <div className="auth-guard">
        <EmptyState
          title="No se ha podido cargar tu cuenta"
          description="Revisa tu conexión."
          action={
            <div className="auth-guard__actions">
              <Button onClick={retryAccount}>Reintentar</Button>
              <Button variant="ghost" onClick={() => logout().catch(() => {})}>Cerrar sesión</Button>
            </div>
          }
        />
      </div>
    );
  }

  if (appDataPaused) {
    return <AccountLoading />;
  }

  return <Outlet />;
}

/** Only shown when the wait is noticeable: a quick answer does not flash a spinner (BUG-139). */
function AccountLoading() {
  return (
    <div className="auth-guard auth-guard--loading">
      <Loading />
    </div>
  );
}

export default AuthGuard;
