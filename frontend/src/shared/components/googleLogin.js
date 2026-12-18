import { readRuntimeConfig } from '../../config/runtimeConfig.js';

// Without a client id there is no GoogleOAuthProvider (see providers.jsx): the button hides itself (BUG-075),
// and the pages use this to drop the «o» separator that would otherwise lead to nothing (T105)
export const isGoogleLoginEnabled = () => Boolean(readRuntimeConfig().googleClientId);
