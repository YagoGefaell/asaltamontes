import { useGoogleLogin } from '@react-oauth/google';
import { FcGoogle } from 'react-icons/fc';
import './GoogleLoginButton.css';

/**
 * `onBeforeLogin` (optional) runs before Google opens: return false to stop (Register asks for the
 * invitation code first, because the OAuth code is single use and is spent when the backend reads it).
 * `onError` receives what `onLoginSuccess` throws.
 */
export function GoogleLoginButton(props) {
  // Without a client id there is no GoogleOAuthProvider (see providers.jsx): hide the button (BUG-075)
  if (!import.meta.env.VITE_GOOGLE_CLIENT_ID) {
    if (import.meta.env.DEV) console.warn('VITE_GOOGLE_CLIENT_ID is not set: Google login is hidden');
    return null;
  }
  return <GoogleLoginButtonInner {...props} />;
}

function GoogleLoginButtonInner({ onLoginSuccess, onBeforeLogin, onError }) {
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
    login();
  };

  return (
    <button type="button" className="btn-google-custom" onClick={handleClick}>
      <FcGoogle size={20} />
      <span>Continuar con Google</span>
    </button>
  );
}
