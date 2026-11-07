import { useCallback } from "react";
import { useLocation, useNavigate } from "react-router-dom";

/**
 * Back arrow (DESIGN.md §3): returns to the screen the user came from (browser history). Only when the app was
 * entered straight on this screen (shared link, reload: React Router gives the first location the key "default")
 * does it go to the logical parent `fallback`, replacing the entry so that the arrow is not a way back in.
 */
export default function useBack(fallback = "/home") {
  const navigate = useNavigate();
  const { key } = useLocation();
  return useCallback(() => {
    if (key !== "default") navigate(-1);
    else navigate(fallback, { replace: true });
  }, [navigate, key, fallback]);
}
