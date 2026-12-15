import { useCallback, useEffect, useState } from "react";
import { getFollowRequestsRequest } from "../../features/users/services/users.service";
import FollowRequestItem from "../../features/users/components/FollowRequestItem";
import EmptyState from "../../shared/ui/EmptyState";
import PageHeader from "../../shared/ui/PageHeader";
import LoadMore from "../../shared/ui/LoadMore";
import RowsSkeleton from "../../shared/ui/RowsSkeleton";
import "./FollowRequests.css";
import useBack from "../../shared/hooks/useBack";

const PAGE_SIZE = 20;

/**
 * T40b: the people waiting for an answer to follow her private profile, like Seguidoras but to confirm or delete.
 * What she decides stays in the row until she leaves; the list is the real state of the requests, not of notifications.
 */
const FollowRequests = () => {
  const goBack = useBack("/notifications");
  const [items, setItems] = useState([]);
  const [page, setPage] = useState(0);
  const [hasMore, setHasMore] = useState(false);
  const [loading, setLoading] = useState(true);
  const [loadingMore, setLoadingMore] = useState(false);
  const [error, setError] = useState("");

  const load = useCallback(async (next) => {
    next === 0 ? setLoading(true) : setLoadingMore(true);
    setError("");
    try {
      const data = await getFollowRequestsRequest(next, PAGE_SIZE);
      setItems((current) => (next === 0 ? data.content || [] : [...current, ...(data.content || [])]));
      setHasMore(!data.last);
      setPage(next);
    } catch (err) {
      setError(err.message || "No se han podido cargar las solicitudes");
    } finally {
      setLoading(false);
      setLoadingMore(false);
    }
  }, []);

  useEffect(() => { load(0); }, [load]);

  return (
    <div className="follow-requests-page">
      <PageHeader title="Solicitudes de seguimiento" onBack={goBack} />

      {loading && <RowsSkeleton count={3} avatar={32} action="below" label="Cargando solicitudes" />}

      {error && (
        <div className="notif-error" role="alert">
          <p>{error}</p>
          <button type="button" onClick={() => load(0)}>Reintentar</button>
        </div>
      )}

      {!loading && !error && items.length === 0 && (
        <EmptyState title="No tienes solicitudes pendientes" description="Cuando alguien pida seguirte, aparecerá aquí." />
      )}

      {items.length > 0 && (
        <ul className="follow-requests-list">
          {items.map((request) => <FollowRequestItem key={request.username} request={request} />)}
        </ul>
      )}

      <LoadMore hasMore={hasMore} loading={loadingMore} onLoadMore={() => load(page + 1)} />
    </div>
  );
};

export default FollowRequests;
