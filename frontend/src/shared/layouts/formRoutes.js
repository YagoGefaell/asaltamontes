import { matchPath } from "react-router-dom";

// Form screens go without the bottom nav (DESIGN.md §3, T29w): it takes room and gets in the way while typing
const FORM_ROUTES = ["/communities/new", "/posts/new", "/events/new", "/events/:id/edit", "/report"];
// Full-screen viewers without the bottom nav either, like an open chat (T53c)
const FULL_SCREEN_ROUTES = ["/search/explore/:postId"];

export function isFormRoute(pathname) {
  return [...FORM_ROUTES, ...FULL_SCREEN_ROUTES].some((pattern) => matchPath(pattern, pathname));
}
