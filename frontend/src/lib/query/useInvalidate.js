import { useCallback, useContext } from "react";
import { QueryClientContext } from "@tanstack/react-query";
import { invalidate } from "./invalidations";

/** `invalidate(action, ...args)` bound to the app's QueryClient; a no-op where there is none (isolated component tests). */
export function useInvalidate() {
  const queryClient = useContext(QueryClientContext);
  return useCallback((action, ...args) => invalidate(queryClient, action, ...args), [queryClient]);
}
