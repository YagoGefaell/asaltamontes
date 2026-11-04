import { matchPath } from "react-router-dom";

// Form screens go without the bottom nav (DESIGN.md §3, T29w): it takes room and gets in the way while typing
const FORM_ROUTES = ["/communities/new", "/posts/new", "/events/new", "/events/:id/edit", "/report"];

export function isFormRoute(pathname) {
  return FORM_ROUTES.some((pattern) => matchPath(pattern, pathname));
}
