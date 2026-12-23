import { getFollowingRequest } from "../../features/users/services/users.service";
import FollowListPage from "./FollowListPage";
import { useParams } from "react-router-dom";
import { useTranslation } from "react-i18next";

function Following() {
  const { t } = useTranslation();
  const { username } = useParams();

  return (
    <FollowListPage
      type="following"
      title={t("profile.following")}
      fetchFunction={getFollowingRequest}
      username={username}
      emptyMessage={username ? t("profile.noFollowingOf", { username }) : t("profile.noFollowing")}
      searchPlaceholder={t("profile.searchFollowing")}
      resultsCountMessage={(count) => t("profile.followingCount", { count })}
    />
  );
}

export default Following;