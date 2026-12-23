import { useEffect } from "react";
import { useQuery, useQueryClient } from "@tanstack/react-query";
import { useAuth } from "../../auth/hooks/useAuth.js";
import { getMeRequest, updateUserProfileRequest, clearHomeZoneRequest, getUsersByUsername, getUserByUsername } from "../services/users.service.js";
import { queryKeys } from "../../../lib/query/queryKeys";
import { STALE } from "../../../lib/query/queryClient";
import { UserProfileContext } from "./user.context";
import { setLanguage } from "../../../i18n/index.js";
import i18n from "../../../i18n/index.js";

/**
 * Her own profile (T36a): read from the data cache, so coming back to a screen does not ask /api/users/me again for a
 * few minutes; following someone or editing the profile refreshes it (lib/query/invalidations.js).
 */
export function UserProfileProvider({ children }) {
    const { isAuthenticated, setCurrentUser } = useAuth();
    const queryClient = useQueryClient();
    const { data, isPending } = useQuery({
      queryKey: queryKeys.me(),
      queryFn: getMeRequest,
      enabled: isAuthenticated,
      staleTime: STALE.me,
    });
    const userProfile = isAuthenticated ? data ?? null : null;
    const loading = isAuthenticated && isPending;
    const accountLanguage = userProfile?.locale;

    // T131: the language she chose in Ajustes (on any device) wins over this browser's. Null while she has not chosen one
    useEffect(() => {
      if (accountLanguage) setLanguage(accountLanguage);
    }, [accountLanguage]);

    /**
     * Saves her profile and returns it as it is now. Throws when the server refuses it (BUG-197): the error keeps
     * `status` and `errors` (by field).
     */
    const updateUserProfile = async (profileData) => {
      const updatedData = await updateUserProfileRequest(profileData);
      // The answer is the profile as it is now: no need to ask for it again
      queryClient.setQueryData(queryKeys.me(), updatedData);
      // BUG-198: the session keeps its own copy (username, name, photo...) that the rest of the app compares with
      setCurrentUser((prev) => (prev && updatedData ? { ...prev, ...updatedData } : prev));
      return updatedData;
    };

    /** Forgets her zone, city included (T59a): the profile is asked again so «Tu zona» shows it empty. */
    const clearHomeZone = async () => {
      await clearHomeZoneRequest();
      await queryClient.invalidateQueries({ queryKey: queryKeys.me() });
    };

    const searchUsersByUsername = async (query) => {
      try {
        return await getUsersByUsername(query);
      } catch {
        throw i18n.t("serviceErrors.users.searchProvider");
      }
    };

    const getUserProfile = async (username) => {
      try {
        return await getUserByUsername(username);
      } catch {
        throw i18n.t("serviceErrors.users.getProvider");
      }
    };

  return (
    <UserProfileContext.Provider value={{ userProfile, loading, updateUserProfile, clearHomeZone, searchUsersByUsername, getUserProfile }}>
      {children}
    </UserProfileContext.Provider>
  );
}
