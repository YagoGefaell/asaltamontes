import { getFollowersRequest } from "../../features/users/services/users.service";
import FollowListPage from "./FollowListPage";
import { useParams } from "react-router-dom";
import { useTranslation } from "react-i18next";

function Followers() {
  const { t } = useTranslation();
  const { username } = useParams();

  return (
    <FollowListPage
      type="followers"
      title={t("profile.followers")}
      fetchFunction={getFollowersRequest}
      emptyMessage={username ? t("profile.noFollowersOf", { username }) : t("profile.noFollowers")}
      searchPlaceholder={t("profile.searchFollowers")}
      resultsCountMessage={(count) => t("profile.followersCount", { count })}
      username={username}
    />
  );
}

export default Followers;