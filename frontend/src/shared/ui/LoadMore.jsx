import Button from "../forms/Button";
import { useLoadMoreOnView } from "../hooks/useLoadMoreOnView";
import "./LoadMore.css";

/**
 * End of a paginated list (T39): asks for the next page by itself when the end comes near (about 400 px before),
 * like the feed. The button stays as the way to do it with the keyboard or a screen reader, and to retry after an
 * error (the observer only fires again when the end leaves and comes back into view). Nothing when there is no more.
 */
export default function LoadMore({ hasMore, loading = false, onLoadMore, label = "Cargar más", variant = "ghost", className = "" }) {
  const sentinelRef = useLoadMoreOnView(onLoadMore, Boolean(hasMore) && !loading);
  if (!hasMore) return null;
  return (
    <div ref={sentinelRef} className={["load-more", className].filter(Boolean).join(" ")}>
      <Button variant={variant} onClick={onLoadMore} loading={loading}>{label}</Button>
    </div>
  );
}
