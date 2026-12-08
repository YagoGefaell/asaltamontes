import Button from "../../../shared/forms/Button";
import EmptyNote from "../../../shared/ui/EmptyNote";
import Skeleton from "../../../shared/ui/Skeleton";
import { useCursorList } from "../../communities/hooks/useCursorList";
import PostCard from "./PostCard";
import LoadMore from "../../../shared/ui/LoadMore";

/**
 * «Publicaciones» tab of a profile or a community (T22b): the full publications as a list, that loads more by itself at the end (T39).
 * `fetchPage(before)` -> { items, nextBefore } must be stable (useCallback) or the list reloads on every render.
 * Empty, one line (T86b): `emptyText` and, if she can do something about it, a link `emptyActionLabel` to `emptyTo`.
 */
export default function PostsTab({ panelId, tabId, fetchPage, emptyText, emptyActionLabel, emptyTo }) {
  const { items, loading, loadingMore, error, hasMore, loadMore, reload, removeItem } = useCursorList(fetchPage);

  return (
    <div className="pf-panel" role="tabpanel" id={panelId} aria-labelledby={tabId} aria-busy={loading || undefined}>
      {loading && (
        <div className="pf-skeletons" data-testid="posts-skeleton">
          <Skeleton height="220px" />
          <Skeleton height="220px" />
        </div>
      )}
      {!loading && error && (
        <div className="pf-error" role="alert">
          <p>{error.message || "No se han podido cargar las publicaciones"}</p>
          <Button variant="outline" size="small" onClick={reload}>Reintentar</Button>
        </div>
      )}
      {!loading && !error && items.length === 0 && (
        <EmptyNote text={emptyText} actionLabel={emptyActionLabel} to={emptyTo} />
      )}
      {!loading && !error && items.map((post) => (
        <PostCard key={post.id} post={post} onDeleted={(deleted) => removeItem((item) => item.id === deleted.id)} />
      ))}
      {!loading && !error && <LoadMore hasMore={hasMore} loading={loadingMore} onLoadMore={loadMore} className="pf-more" />}
    </div>
  );
}
