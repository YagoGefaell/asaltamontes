import { useCallback } from "react";
import { useLocation, useNavigate } from "react-router-dom";
import { goBackInApp } from "./canGoBackInApp.js";

/**
 * Back arrow (DESIGN.md §3, T71): returns to the screen the user came from inside the app. With nothing before it in
 * the app (opened from a notification, a shared link, a reload) it goes to the logical parent `fallback`, replacing the
 * entry so that the arrow is not a way back in.
 */
export default function useBack(fallback = "/home") {
  const navigate = useNavigate();
  const location = useLocation();
  return useCallback(() => goBackInApp(navigate, location, fallback), [navigate, location, fallback]);
}
