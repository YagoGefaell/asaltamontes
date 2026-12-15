import "./PrivacySettings.css";
import { useCallback, useEffect, useState } from "react";
import { getBlockedUsersRequest, unblockUserRequest } from "../../features/users/services/users.service";
import Avatar from "../../shared/ui/Avatar";
import FormError from "../../shared/forms/FormError";
import RowsSkeleton from "../../shared/ui/RowsSkeleton";

/** Ajustes → Privacidad → Usuarias bloqueadas. */
export default function BlockedUsers() {
  const [error, setError] = useState("");
  const [blocked, setBlocked] = useState([]);
  const [hasMore, setHasMore] = useState(false);
  const [page, setPage] = useState(0);
  const [loading, setLoading] = useState(true);

  const load = useCallback(async (pageToLoad) => {
    setLoading(true);
    setError("");
    try {
      const result = await getBlockedUsersRequest(pageToLoad);
      setBlocked((current) => (pageToLoad === 0 ? result.content : [...current, ...result.content]));
      setHasMore(!result.last);
      setPage(pageToLoad);
    } catch (err) {
      setError(err.message);
    } finally {
      setLoading(false);
    }
  }, []);

  useEffect(() => {
    load(0);
  }, [load]);

  const handleUnblock = async (username) => {
    setError("");
    try {
      await unblockUserRequest(username);
      setBlocked((current) => current.filter((user) => user.username !== username));
    } catch (err) {
      setError(err.message);
    }
  };

  return (
    <div className="privacy-settings">
      <FormError message={error} />
      {loading && blocked.length === 0 && (
        <RowsSkeleton count={3} avatar={32} lines={1} action="end" flush label="Cargando usuarias bloqueadas" />
      )}
      {!loading && blocked.length === 0 && <p className="privacy-hint">No has bloqueado a nadie.</p>}
      <ul className="blocked-list">
        {blocked.map((user) => (
          <li key={user.username}>
            <Avatar src={user.profilePictureUrl} name={user.fullName || user.username} size="sm" />
            <span className="blocked-name">@{user.username}</span>
            <button type="button" onClick={() => handleUnblock(user.username)}>Desbloquear</button>
          </li>
        ))}
      </ul>
      {hasMore && (
        <button type="button" disabled={loading} onClick={() => load(page + 1)}>Ver más</button>
      )}
    </div>
  );
}
