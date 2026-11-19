import { Link } from "react-router-dom";
import { FaImages } from "react-icons/fa";
import { useMemo } from "react";
import Button from "../../../shared/forms/Button";
import EmptyState from "../../../shared/ui/EmptyState";
import Skeleton from "../../../shared/ui/Skeleton";
import { useCursorList } from "../../communities/hooks/useCursorList";
import { getExplorePostsRequest } from "../../posts/services/posts.service";
import "./ExploreGrid.css";
import LoadMore from "../../../shared/ui/LoadMore";
import { layoutMosaic } from "../utils/exploreMosaic";

/**
 * Search without text (T22c): photo posts to discover; each tile opens the publication. Since T53b a mosaic where each
 * tile has the shape of its photo (tall, wide or square), placed in order with no holes.
 */
export default function ExploreGrid() {
  const { items, loading, loadingMore, error, hasMore, loadMore, reload } = useCursorList(getExplorePostsRequest);
  const tiles = useMemo(() => layoutMosaic(items), [items]);

  if (loading) {
    return (
      <div className="explore-grid" data-testid="explore-skeleton" aria-busy="true">
        {Array.from({ length: 9 }, (_, i) => (
          <div key={i} className="explore-grid__tile"><Skeleton height="100%" /></div>
        ))}
      </div>
    );
  }
  if (error) {
    return (
      <div className="explore-error" role="alert">
        <p>{error.message || "No se han podido cargar las publicaciones"}</p>
        <Button variant="outline" size="small" onClick={reload}>Reintentar</Button>
      </div>
    );
  }
  if (items.length === 0) {
    return <EmptyState icon={<FaImages />} title="Aún no hay nada que descubrir" description="Cuando haya publicaciones con foto, las verás aquí." />;
  }

  return (
    <div className="explore-mosaic">
      <ul className="explore-grid explore-grid--mosaic" aria-label="Publicaciones para descubrir">
        {tiles.map(({ post, shape, row, column, rows, columns }) => (
          <li
            key={post.id}
            className={`explore-grid__tile explore-grid__tile--${shape}`}
            style={{ gridRow: `${row + 1} / span ${rows}`, gridColumn: `${column + 1} / span ${columns}` }}
          >
            <Link to={`/posts/${post.id}`} className="explore-grid__link" aria-label={`Publicación de ${post.community?.name || post.author?.fullName || post.author?.username || ""}`}>
              {/* A big tile needs more pixels than the 128 px thumbnail */}
              <img src={(shape === "square" ? post.media[0]?.thumb : post.media[0]?.medium) ?? post.media[0]?.thumb} alt="" loading="lazy" />
            </Link>
          </li>
        ))}
      </ul>
      <LoadMore hasMore={hasMore} loading={loadingMore} onLoadMore={loadMore} className="explore-more" />
    </div>
  );
}
