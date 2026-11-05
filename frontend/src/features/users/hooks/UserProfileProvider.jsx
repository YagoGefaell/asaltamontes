import { useQuery, useQueryClient } from "@tanstack/react-query";
import { useAuth } from "../../auth/hooks/useAuth.js";
import { getMeRequest, updateUserProfileRequest, getUsersByUsername, getUserByUsername } from "../services/users.service.js";
import { queryKeys } from "../../../lib/query/queryKeys";
import { STALE } from "../../../lib/query/queryClient";
import { UserProfileContext } from "./user.context";

/**
 * Her own profile (T36a): read from the data cache, so coming back to a screen does not ask /api/users/me again for a
 * few minutes; following someone or editing the profile refreshes it (lib/query/invalidations.js).
 */
export function UserProfileProvider({ children }) {
    const { isAuthenticated } = useAuth();
    const queryClient = useQueryClient();
    const { data, isPending } = useQuery({
      queryKey: queryKeys.me(),
      queryFn: getMeRequest,
      enabled: isAuthenticated,
      staleTime: STALE.me,
    });
    const userProfile = isAuthenticated ? data ?? null : null;
    const loading = isAuthenticated && isPending;

    const updateUserProfile = async (profileData) => {
      try {
        const updatedData = await updateUserProfileRequest(profileData);
        // The answer is the profile as it is now: no need to ask for it again
        queryClient.setQueryData(queryKeys.me(), updatedData);
        return updatedData;
      } catch {
        return null;
      }
    };

    const searchUsersByUsername = async (query) => {
      try {
        return await getUsersByUsername(query);
      } catch {
        throw "Error al buscar usuarias";
      }
    };

    const getUserProfile = async (username) => {
      try {
        return await getUserByUsername(username);
      } catch {
        throw "Error al obtener información de la usuaria";
      }
    };

  return (
    <UserProfileContext.Provider value={{ userProfile, loading, updateUserProfile, searchUsersByUsername, getUserProfile }}>
      {children}
    </UserProfileContext.Provider>
  );
}
