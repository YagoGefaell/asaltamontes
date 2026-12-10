import { getFollowersRequest } from "../../features/users/services/users.service";
import FollowListPage from "./FollowListPage";

/** Hers alone (D-072): nobody else sees who follows her or whom she follows. */
function Followers() {
  return (
    <FollowListPage
      type="followers"
      title="Seguidoras"
      fetchFunction={getFollowersRequest}
      emptyMessage="No tienes seguidoras aún"
      searchPlaceholder="Buscar en seguidoras..."
      resultsCountMessage={(count) => `${count} seguidoras`}
    />
  );
}

export default Followers;
