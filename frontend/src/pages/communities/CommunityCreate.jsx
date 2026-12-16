import "./CommunityCreate.css";
import { useCallback, useEffect, useState } from "react";
import { useNavigate } from "react-router-dom";
import {
  createCommunityRequest,
  getCommunityCreationRuleRequest,
} from "../../features/communities/services/communities.service.js";
import { communityPath } from "../../features/communities/utils/communityPath.js";
import CommunityCreatorPanel from "./components/CommunityCreatorPanel";
import useBack from "../../shared/hooks/useBack";
import PageHeader from "../../shared/ui/PageHeader.jsx";
import EmptyState from "../../shared/ui/EmptyState.jsx";
import Skeleton from "../../shared/ui/Skeleton.jsx";
import Button from "../../shared/forms/Button.jsx";

/** Own screen to create a community (`/communities/new`); on success she lands in the new one. */
export default function CommunityCreate() {
  const navigate = useNavigate();
  const goBack = useBack("/communities");
  const [creating, setCreating] = useState(false);
  // T83a: null while it loads; if it cannot be checked, the form shows and the server has the last word
  const [rule, setRule] = useState(null);

  useEffect(() => {
    let live = true;
    getCommunityCreationRuleRequest()
      .then((r) => live && setRule(r ?? { allowed: true }))
      .catch(() => live && setRule({ allowed: true }));
    return () => {
      live = false;
    };
  }, []);

  const handleSubmit = useCallback(
    async (data) => {
      if (creating) return;
      setCreating(true);
      try {
        const created = await createCommunityRequest(data);
        // Success needs no notice: she lands in the community she just created
        navigate(communityPath(created), { replace: true });
      } finally {
        setCreating(false);
      }
    },
    [creating, navigate],
  );

  if (!rule || !rule.allowed) {
    return (
      <div className="community-creator-page" aria-label="Crear comunidad" aria-busy={!rule}>
        <PageHeader title="Crear comunidad" onBack={goBack} backLabel="Volver" />
        <div className="community-creator-locked">
          {!rule ? (
            <Skeleton height="6rem" />
          ) : (
            // T83a: the requirement is explained, not hidden; going to events is how she gets there
            <EmptyState
              title={rule.reason || "Aún no puedes crear una comunidad"}
              action={
                rule.attendedMissing > 0 ? (
                  <Button variant="outline" onClick={() => navigate("/events")}>Ver quedadas</Button>
                ) : null
              }
            />
          )}
        </div>
      </div>
    );
  }

  return (
    <CommunityCreatorPanel
      creatingCommunity={creating}
      onClose={goBack}
      onSubmitCommunity={handleSubmit}
    />
  );
}
