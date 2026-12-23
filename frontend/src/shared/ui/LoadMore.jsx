import { useTranslation } from "react-i18next";
import Button from "../forms/Button";
import { useLoadMoreOnView } from "../hooks/useLoadMoreOnView";
import "./LoadMore.css";

/**
 * End of a paginated list (T39): asks for the next page by itself when the end comes near (about 400 px before),
 * like the feed. The button stays as the way to do it with the keyboard or a screen reader, and to retry after an
 * error (after a failed page it does not ask again by itself until the end leaves and comes back into view,
 * BUG-206). Nothing when there is no more.
 */
export default function LoadMore({ hasMore, loading = false, onLoadMore, label, variant = "ghost", className = "" }) {
  const { t } = useTranslation();
  const sentinelRef = useLoadMoreOnView(onLoadMore, Boolean(hasMore) && !loading);
  if (!hasMore) return null;
  return (
    <div ref={sentinelRef} className={["load-more", className].filter(Boolean).join(" ")}>
      <Button variant={variant} onClick={onLoadMore} loading={loading}>{label ?? t("common.loadMore")}</Button>
    </div>
  );
}
