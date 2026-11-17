import { useState } from "react";
import { BrowserRouter } from "react-router-dom";
import { QueryClientProvider } from "@tanstack/react-query";
import { createQueryClient } from "../lib/query/queryClient";
import QueryCacheReset from "../lib/query/QueryCacheReset.jsx";
import AuthProvider from "../features/auth/hooks/AuthProvider.jsx";
import { GoogleOAuthProvider } from '@react-oauth/google';
import { UserProfileProvider } from "../features/users/hooks/UserProfileProvider.jsx";
import ScrollToTop from "../shared/components/ScrollToTop.jsx";
import { NotificationsProvider } from "../features/notifications/components/notifications.provider.jsx";
import { readRuntimeConfig } from "../config/runtimeConfig.js";
import { ConversationsProvider } from "../features/messages/components/conversations.provider.jsx";

export function Providers({ children }) {
  const { googleClientId } = readRuntimeConfig();
  // One cache per app instance (T36, D-031)
  const [queryClient] = useState(createQueryClient);

  const tree = (
      <BrowserRouter>
        <ScrollToTop />
        <QueryClientProvider client={queryClient}>
        <AuthProvider>
          <QueryCacheReset />
          <UserProfileProvider>
            <ConversationsProvider>
              <NotificationsProvider>
                {children}
              </NotificationsProvider>
            </ConversationsProvider>
          </UserProfileProvider>
        </AuthProvider>
        </QueryClientProvider>
      </BrowserRouter>
  );

  // No client id: skip the provider, GoogleLoginButton hides itself (BUG-075)
  return googleClientId
    ? <GoogleOAuthProvider clientId={googleClientId}>{tree}</GoogleOAuthProvider>
    : tree;
}
