import { useTranslation } from "react-i18next";
import { Link } from "react-router-dom";
import { useEffect, useMemo } from "react";
import Button from "../../../shared/forms/Button";
import EmptyNote from "../../../shared/ui/EmptyNote";
import Skeleton from "../../../shared/ui/Skeleton";
import { useExplorePosts } from "../hooks/useExplorePosts";
import "./ExploreGrid.css";
import LoadMore from "../../../shared/ui/LoadMore";
import { layoutMosaic } from "../utils/exploreMosaic";

/**
 * Search without text (T22c): photo posts to discover; each tile opens the publication. Since T53b a mosaic where each
 * tile has the shape of its photo (tall, wide or square), placed in order with no holes.
 */
// T53d: where the mosaic was when she opened a post, so «atrás» brings her back to the same place (this tab only)
export const EXPLORE_SCROLL_KEY = "asaltamontes.exploreScroll";

function rememberScroll() {
  try {
    sessionStorage.setItem(EXPLORE_SCROLL_KEY, String(window.scrollY));
  } catch {
    // Without storage she just comes back to the top
  }
}

function takeRememberedScroll() {
  try {
    const value = sessionStorage.getItem(EXPLORE_SCROLL_KEY);
    sessionStorage.removeItem(EXPLORE_SCROLL_KEY);
    const top = Number(value);
    return value !== null && Number.isFinite(top) && top > 0 ? top : null;
  } catch {
    return null;
  }
}

export default function ExploreGrid() {
  const { t } = useTranslation();
  const { items, loading, loadingMore, error, hasMore, loadMore, reload } = useExplorePosts();
  const tiles = useMemo(() => layoutMosaic(items), [items]);
  const hasTiles = tiles.length > 0;

  // Once the tiles are there (from the cache, the rows have their size before any image loads), and after the
  // scroll to the top that every route change does
  useEffect(() => {
    if (!hasTiles) return undefined;
    const top = takeRememberedScroll();
    if (top === null) return undefined;
    const frame = requestAnimationFrame(() => window.scrollTo(0, top));
    return () => cancelAnimationFrame(frame);
  }, [hasTiles]);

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
        <p>{error.message || t("search.exploreError")}</p>
        <Button variant="outline" size="small" onClick={reload}>{t("common.retry")}</Button>
      </div>
    );
  }
  if (items.length === 0) {
    // T115: not a dead end for a new user, one line and a way out (DESIGN §4 Listas)
    return <EmptyNote text={t("search.exploreEmpty")} actionLabel={t("search.exploreEmptyAction")} to="/events" />;
  }

  return (
    <div className="explore-mosaic">
      <ul className="explore-grid explore-grid--mosaic" aria-label={t("search.explore")}>
        {tiles.map(({ post, shape, row, column, rows, columns }) => (
          <li
            key={post.id}
            className={`explore-grid__tile explore-grid__tile--${shape}`}
            style={{ gridRow: `${row + 1} / span ${rows}`, gridColumn: `${column + 1} / span ${columns}` }}
          >
            <Link to={`/search/explore/${post.id}`} onClick={rememberScroll} className="explore-grid__link" aria-label={t("search.postBy", { name: post.community?.name || post.author?.fullName || post.author?.username || "" })}>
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
