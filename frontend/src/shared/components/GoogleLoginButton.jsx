import { useState } from 'react';
import { useGoogleLogin } from '@react-oauth/google';
import { FcGoogle } from 'react-icons/fc';
import GoogleTermsSheet from '../../features/legal/GoogleTermsSheet.jsx';
import { TERMS_VERSION } from '../../features/legal/legalDocuments.js';
import { storage } from '../../utils/helpers.js';
import './GoogleLoginButton.css';

const TERMS_KEY = 'asaltamontes.googleTermsAccepted';

/**
 * `onBeforeLogin` (optional) runs before Google opens: return false to stop (Register asks for the
 * invitation code first, because the OAuth code is single use and is spent when the backend reads it).
 * `onError` receives what `onLoginSuccess` throws.
 * `askTerms`: on this device's first use (and when the terms change) a sheet asks to accept them before Google
 * opens; Access/Login use it so accepting the terms never depends on the Register tab (BUG-112).
 */
export function GoogleLoginButton(props) {
  // Without a client id there is no GoogleOAuthProvider (see providers.jsx): hide the button (BUG-075)
  if (!import.meta.env.VITE_GOOGLE_CLIENT_ID) {
    if (import.meta.env.DEV) console.warn('VITE_GOOGLE_CLIENT_ID is not set: Google login is hidden');
    return null;
  }
  return <GoogleLoginButtonInner {...props} />;
}

function GoogleLoginButtonInner({ onLoginSuccess, onBeforeLogin, onError, askTerms = false }) {
  const [sheetOpen, setSheetOpen] = useState(false);
  const login = useGoogleLogin({
    onSuccess: async codeResponse => {
      try {
        await onLoginSuccess(codeResponse.code);
      } catch (error) {
        onError?.(error);
      }
    },
    onError: error => console.log('Login Failed', error),
    flow: 'auth-code',
  });

  const handleClick = () => {
    if (onBeforeLogin && onBeforeLogin() === false) return;
    if (askTerms && storage.get(TERMS_KEY) !== TERMS_VERSION) {
      setSheetOpen(true);
      return;
    }
    login();
  };

  const handleAccept = () => {
    storage.set(TERMS_KEY, TERMS_VERSION);
    setSheetOpen(false);
    login();
  };

  return (
    <>
      <button type="button" className="btn-google-custom" onClick={handleClick}>
        <FcGoogle size={20} />
        <span>Continuar con Google</span>
      </button>
      {askTerms && <GoogleTermsSheet open={sheetOpen} onAccept={handleAccept} onClose={() => setSheetOpen(false)} />}
    </>
  );
}
