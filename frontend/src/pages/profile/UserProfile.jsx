import { useEffect } from "react";
import { useParams, useNavigate } from "react-router-dom";
import { useQuery } from "@tanstack/react-query";
import { getUserByUsername } from "../../features/users/services/users.service";
import { useAuth } from "../../features/auth/hooks/useAuth";
import { queryKeys } from "../../lib/query/queryKeys";
import { STALE } from "../../lib/query/queryClient";
import Profile from "./Profile";
import useBack from "../../shared/hooks/useBack";
import { useTranslation } from "react-i18next";

/**
 * Somebody else's profile (T36a): from the data cache, so going back to it shows it at once and refreshes it if it is
 * older than half a minute; following her refreshes it (lib/query/invalidations.js).
 */
function UserProfile() {
  const { t } = useTranslation();
  const { username } = useParams();
  const { currentUser } = useAuth();
  const navigate = useNavigate();
  // T71: Buscar is no longer in the bar (T63); without a screen before, Home
  const goBack = useBack("/home");
  const isMe = Boolean(currentUser && username && currentUser.username === username);

  useEffect(() => {
    if (!username) navigate("/search");
    else if (isMe) navigate("/me");
  }, [username, isMe, navigate]);

  const { data, isPending, error } = useQuery({
    queryKey: queryKeys.user(username),
    queryFn: () => getUserByUsername(username),
    enabled: Boolean(username) && !isMe,
    staleTime: STALE.profile,
  });

  return (
    <Profile
      userData={data ?? null}
      isOwnProfile={false}
      loading={isPending && !error}
      error={error ? error.message || t("profile.loadError") : null}
      onBack={goBack}
    />
  );
}

export default UserProfile;
