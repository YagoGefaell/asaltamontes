import { useEffect, useRef } from "react";
import { useQueryClient } from "@tanstack/react-query";
import { useAuth } from "../../features/auth/hooks/useAuth";

/** T36: when the session ends (logout, expired), nothing of the previous user stays in the cache. */
export default function QueryCacheReset() {
  const { isAuthenticated } = useAuth();
  const queryClient = useQueryClient();
  const wasAuthenticated = useRef(isAuthenticated);
  useEffect(() => {
    if (wasAuthenticated.current && !isAuthenticated) queryClient.clear();
    wasAuthenticated.current = isAuthenticated;
  }, [isAuthenticated, queryClient]);
  return null;
}
