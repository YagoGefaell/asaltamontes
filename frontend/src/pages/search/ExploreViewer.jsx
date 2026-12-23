import { useTranslation } from "react-i18next";
import { useEffect } from "react";
import { Navigate, useParams } from "react-router-dom";
import PostCard from "../../features/posts/components/PostCard";
import { useExplorePosts } from "../../features/search/hooks/useExplorePosts";
import Button from "../../shared/forms/Button";
import useBack from "../../shared/hooks/useBack";
import LoadMore from "../../shared/ui/LoadMore";
import PageHeader from "../../shared/ui/PageHeader";
import Skeleton from "../../shared/ui/Skeleton";
import "./ExploreViewer.css";

/**
 * T53c: the posts of Explore one under another, starting at the one she tapped in the mosaic, like the Home feed. The
 * same cache as the mosaic (nothing loaded is asked for again) and more pages at the end. Only a discreet back arrow,
 * no bottom nav. The ones before the tapped post are not shown: she goes back to the mosaic for those.
 */
export default function ExploreViewer() {
  const { t } = useTranslation();
  const { postId } = useParams();
  const goBack = useBack("/search");
  const { items, loading, loadingMore, error, hasMore, loadMore, reload, updatePost } = useExplorePosts();
  const start = items.findIndex((post) => post.id === postId);

  // Always at the top of the tapped post when it opens, not where the mosaic was
  useEffect(() => {
    window.scrollTo(0, 0);
  }, [postId]);

  if (!loading && !error && start < 0) {
    // Not (or no longer) in Explore, e.g. an old link: the post on its own
    return <Navigate to={`/posts/${postId}`} replace />;
  }

  return (
    <div className="explore-viewer">
      <PageHeader title="" onBack={goBack} className="explore-viewer__header" />
      {loading && (
        <div className="explore-viewer__loading" aria-busy="true">
          <Skeleton height="2.5rem" />
          <Skeleton height="20rem" />
        </div>
      )}
      {error && (
        <div className="explore-viewer__error" role="alert">
          <p>{error.message || t("search.exploreError")}</p>
          <Button variant="outline" size="small" onClick={reload}>{t("common.retry")}</Button>
        </div>
      )}
      {start >= 0 && (
        <>
          <ul className="explore-viewer__list" aria-label={t("search.explore")}>
            {items.slice(start).map((post) => (
              <li key={post.id}><PostCard post={post} onDeleted={reload} onChange={(update) => updatePost(post.id, update)} /></li>
            ))}
          </ul>
          <LoadMore hasMore={hasMore} loading={loadingMore} onLoadMore={loadMore} className="explore-more" />
        </>
      )}
    </div>
  );
}
