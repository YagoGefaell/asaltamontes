import { matchPath } from "react-router-dom";

// Form screens go without the bottom nav (DESIGN.md §3, T29w): it takes room and gets in the way while typing
const FORM_ROUTES = ["/communities/new", "/posts/new", "/events/new", "/events/:id/edit", "/report"];
// Full-screen viewers without the bottom nav either, like an open chat (T53c), and the event detail, whose own action bar
// takes the bottom (T62b; Yago in PR 407: with both it looked overloaded)
const FULL_SCREEN_ROUTES = ["/search/explore/:postId", "/events/:id"];

export function isFormRoute(pathname) {
  return [...FORM_ROUTES, ...FULL_SCREEN_ROUTES].some((pattern) => matchPath(pattern, pathname));
}
