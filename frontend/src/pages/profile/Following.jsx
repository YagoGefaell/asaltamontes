import { getFollowingRequest } from "../../features/users/services/users.service";
import FollowListPage from "./FollowListPage";

/** Hers alone (D-072): nobody else sees who follows her or whom she follows. */
function Following() {
  return (
    <FollowListPage
      type="following"
      title="Siguiendo"
      fetchFunction={getFollowingRequest}
      emptyMessage="No sigues a nadie aún"
      searchPlaceholder="Buscar en siguiendo..."
      resultsCountMessage={(count) => `Siguiendo a ${count} usuarias`}
    />
  );
}

export default Following;
