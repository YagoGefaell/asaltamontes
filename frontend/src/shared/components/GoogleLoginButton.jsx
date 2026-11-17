import { useGoogleLogin } from '@react-oauth/google';
import { FcGoogle } from 'react-icons/fc';
import { readRuntimeConfig } from '../../config/runtimeConfig.js';
import './GoogleLoginButton.css';

/**
 * `onError` receives what `onLoginSuccess` throws.
 */
export function GoogleLoginButton(props) {
  // Without a client id there is no GoogleOAuthProvider (see providers.jsx): hide the button (BUG-075)
  if (!readRuntimeConfig().googleClientId) {
    if (import.meta.env.DEV) console.warn('Google client id is not set: Google login is hidden');
    return null;
  }
  return <GoogleLoginButtonInner {...props} />;
}

function GoogleLoginButtonInner({ onLoginSuccess, onError }) {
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
    login();
  };

  return (
    <button type="button" className="btn-google-custom" onClick={handleClick}>
      <FcGoogle size={20} />
      <span>Continuar con Google</span>
    </button>
  );
}
