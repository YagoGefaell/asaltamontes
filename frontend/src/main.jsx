// src/main.jsx
import React from 'react';
import ReactDOM from 'react-dom/client';

import App from './app/App';
import { Providers } from './app/providers';
import { initInstallPrompt } from './features/pwa/installPrompt.js';
import { storage } from './utils/helpers.js';
// Interface language (T131): before the first render, so it already comes out in her language
import './i18n/index.js';
import ErrorBoundary from './shared/components/ErrorBoundary.jsx';
import { initErrorReporting } from './lib/sentry/errorReporting.js';

// Inter autoalojada (T26b): no se piden fuentes a Google
import '@fontsource/inter/latin-400.css';
import '@fontsource/inter/latin-500.css';
import '@fontsource/inter/latin-600.css';
import '@fontsource/inter/latin-700.css';
import './styles/global.css';

// Clean any potentially stale localStorage data on app start (the user's own data, like recent searches, stays)
storage.clearAppData({ keepUserData: true });

// Error reporting (T27c): only loads the SDK when the runtime config has a DSN
initErrorReporting();

// Hay que escuchar `beforeinstallprompt` desde el arranque: se dispara una sola vez y antes de abrir Ajustes
initInstallPrompt();

ReactDOM.createRoot(document.getElementById('root')).render(
  <React.StrictMode>
    <ErrorBoundary>
      <Providers>
        <App />
      </Providers>
    </ErrorBoundary>
  </React.StrictMode>
);
