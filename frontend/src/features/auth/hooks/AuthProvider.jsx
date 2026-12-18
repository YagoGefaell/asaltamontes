import { useState, useEffect } from "react";
import { AuthContext } from "./auth.context";
import { apiClient } from "../../../lib/api-client.js";
import { useWebSocket } from "../../messages/hooks/useWebSocket.js";
import { dropLocalSubscription, unregisterThisDevice } from "../../push/webPush.js";
import { getMeRequest } from "../../users/services/users.service.js";
import {
  registerRequest,
  loginRequest,
  logoutRequest,
  verifySessionRequest,
  refreshTokenRequest,
  loginWithGoogleRequest,
  completeGoogleSignupRequest
} from "../services/auth.service.js";

function AuthProvider({ children }) {
  const [isAuthenticated, setIsAuthenticated] = useState(false);
  const [checkingAuth, setCheckingAuth] = useState(true);
  const [currentUser, setCurrentUser] = useState(null);
  // Whether the first /api/users/me of this session has ended (T45b): until then we do not know the account type
  const [accountResolved, setAccountResolved] = useState(false);
  // That /me failed (network, 5xx, the client's timeout): the private screens wait on «Reintentar» (BUG-138, BUG-139)
  const [accountLoadFailed, setAccountLoadFailed] = useState(false);
  const [accountAttempt, setAccountAttempt] = useState(0);
  // She closed the session herself: the access page does not keep the address she was on (BUG-140)
  const [signedOut, setSignedOut] = useState(false);

  // The hidden administration account (STAFF, D-041) only works with the panel: the API answers 403 to anything else
  // and the STOMP CONNECT is rejected. So, until we know who she is, nothing else than /me is asked or connected.
  const isStaffAccount = isAuthenticated && currentUser?.accountType === "STAFF";
  const appDataPaused = isAuthenticated && (!accountResolved || isStaffAccount);

  const { sendMessage, websocketClient, websocketConnected, websocketStatus } = useWebSocket(isAuthenticated && !appDataPaused);

  useEffect(() => {
    let mounted = true;

    const loadCurrentUser = async () => {
      if (!isAuthenticated) {
        setAccountResolved(false);
        setAccountLoadFailed(false);
        return;
      }
      if (currentUser) {
        setAccountResolved(true);
        setAccountLoadFailed(false);
        return;
      }

      setAccountLoadFailed(false);
      try {
        const me = await getMeRequest();
        if (!mounted) return;
        if (me) setCurrentUser(me);
        else setAccountLoadFailed(true);
      } catch {
        // Not marked as resolved: without knowing the account type a STAFF account would get the app of a person and
        // its data requests (BUG-138). She waits on «Reintentar» instead
        if (mounted) setAccountLoadFailed(true);
      }
    };

    loadCurrentUser();

    return () => {
      mounted = false;
    };
  }, [isAuthenticated, currentUser, accountAttempt]);

  const retryAccount = () => setAccountAttempt((attempt) => attempt + 1);

  // ---------------- Verificar sesión al cargar ----------------
  useEffect(() => {
    let mounted = true;

    apiClient.setLogoutCallback(() => {
      if (mounted) {
        setIsAuthenticated(false)
        setCurrentUser(null)
      }
      // The session is gone, so the server cannot be told: leave the browser without a subscription instead (T42c)
      dropLocalSubscription().catch(() => {})
    })

    const verifySession = async () => {
      try {
        const isValid = await verifySessionRequest();
        if (mounted) setIsAuthenticated(isValid);
      } catch {
        if (mounted) setIsAuthenticated(false);
      } finally {
        if (mounted) setCheckingAuth(false);
      }
    };

    verifySession();

    return () => {
      mounted = false;
    };
  }, []);

  // ---------------- LOGIN ----------------
  const login = async (username, password) => {
    setSignedOut(false);
    try {
      await loginRequest({ username, password });
      setIsAuthenticated(true);
    } catch (err) {
      setIsAuthenticated(false);
      throw err; // Para que el componente que llama pueda mostrar mensaje de error
    }
  };

  // ---------------- GOOGLE LOGIN ----------------
  // Resolves with `null` when an existing account got in, or with the pending sign-up of a new email (BUG-112):
  // she is not authenticated until she completes it in the registration form.
  const loginWithGoogle = async (code) => {
    setSignedOut(false);
    try {
      const pending = await loginWithGoogleRequest(code);
      setIsAuthenticated(!pending);
      return pending;
    } catch (err) {
      setIsAuthenticated(false);
      throw err;
    }
  };

  const completeGoogleSignup = async (data) => {
    setSignedOut(false);
    try {
      await completeGoogleSignupRequest(data);
      setIsAuthenticated(true);
    } catch (err) {
      setIsAuthenticated(false);
      throw err;
    }
  };

  // ---------------- REGISTER ----------------
  const register = async (fullName, username, email, password, confirmPassword, inviteCode, acceptedTermsVersion) => {
    setSignedOut(false);
    try {
      await registerRequest({ fullName, username, email, password, confirmPassword, inviteCode, acceptedTermsVersion });
      setIsAuthenticated(true);
    } catch (err) {
      setIsAuthenticated(false);
      throw err;
    }
  };

  // ---------------- LOGOUT ----------------
  const logout = async () => {
    try {
      // First: removing the device needs the session that logging out ends (T42c)
      await unregisterThisDevice();
      await logoutRequest();
    } finally {
      setSignedOut(true);
      setIsAuthenticated(false);
      setCurrentUser(null);
    }
  };

  // ---------------- REFRESH TOKEN ----------------
  const refreshToken = async () => {
    try {
      await refreshTokenRequest();
      setIsAuthenticated(true);
      return true;
    } catch {
      setIsAuthenticated(false);
      setCurrentUser(null);
      return false;
    }
  };

  // ---------------- UPDATE FOLLOW COUNTS ----------------
  const incrementFollowing = () => {
    setCurrentUser(prev => prev ? {
      ...prev,
      followingCount: (prev.followingCount || 0) + 1
    } : null);
  };

  const decrementFollowing = () => {
    setCurrentUser(prev => prev ? {
      ...prev,
      followingCount: Math.max(0, (prev.followingCount || 0) - 1)
    } : null);
  };

  const incrementFollowers = () => {
    setCurrentUser(prev => prev ? {
      ...prev,
      followersCount: (prev.followersCount || 0) + 1
    } : null);
  };

  const decrementFollowers = () => {
    setCurrentUser(prev => prev ? {
      ...prev,
      followersCount: Math.max(0, (prev.followersCount || 0) - 1)
    } : null);
  };

  // ---------------- CONTEXT PROVIDER ----------------
  return (
    <AuthContext.Provider
      value={{
        isAuthenticated,
        checkingAuth,
        currentUser,
        isStaffAccount,
        accountResolved,
        appDataPaused,
        accountLoadFailed,
        retryAccount,
        signedOut,
        login,
        loginWithGoogle,
        completeGoogleSignup,
        logout,
        register,
        refreshToken,
        setCurrentUser,
        incrementFollowing,
        decrementFollowing,
        incrementFollowers,
        decrementFollowers,
        sendMessage,
        websocketClient,
        websocketConnected,
        websocketStatus,
      }}
    >
      {children}
    </AuthContext.Provider>
  );
}

export default AuthProvider;
