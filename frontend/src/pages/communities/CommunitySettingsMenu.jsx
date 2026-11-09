import "./CommunitySettingsMenu.css";
import { SettingsAction, SettingsGroup, SettingsLink } from "../../shared/ui/SettingsRows";
import { useParams, useNavigate } from "react-router-dom";
import { useCommunityDetail } from "../../features/communities/hooks/useCommunityDetail";
import { communityPath } from "../../features/communities/utils/communityPath";
import { deleteCommunityRequest } from "../../features/communities/services/communities.service";
import { useEffect, useState } from "react";
import ConfirmSheet from "../../shared/ui/ConfirmSheet";
import FormError from "../../shared/forms/FormError";
import { isStaff } from "../../features/communities/utils/communityErrors";
import Loading from "../../shared/components/Loading";
import { useAuth } from "../../features/auth/hooks/useAuth";
import { useVerificationRequest, verificationState } from "../../features/communities/hooks/useVerificationRequest";

const VERIFICATION_LABEL = { verified: "Verificada", pending: "En revisión", rejected: "Rechazada", none: "Sin solicitar" };

export default function CommunitySettingsMenu() {
  const { slug } = useParams();
  const navigate = useNavigate();
  const { community, loading } = useCommunityDetail(slug);
  const { currentUser } = useAuth();
  const [error, setError] = useState("");
  const [confirmingDelete, setConfirmingDelete] = useState(false);
  const [deleting, setDeleting] = useState(false);
  const isOwner = community?.role === 'OWNER';
  const { request: verification, loading: verificationLoading } = useVerificationRequest(slug, isOwner);
  const verificationDetail = verificationLoading ? "" : VERIFICATION_LABEL[verificationState(community?.verified, verification)];

  // Owner and moderators manage the community (T19b); anyone else goes back to its page
  useEffect(() => {
    if (!loading && community && currentUser && !isStaff(community.role)) {
      navigate(communityPath(community));
    }
  }, [loading, community, currentUser, navigate]);

  const handleDeleteCommunity = async () => {
    setDeleting(true);
    setError("");
    try {
      if (community?.id) {
        await deleteCommunityRequest(community.id);
        navigate("/communities");
      }
    } catch (err) {
      console.error("Error al borrar la comunidad:", err);
      setError("No se ha podido borrar la comunidad: " + err.message);
    } finally {
      setDeleting(false);
    }
  };

  const to = (section) => communityPath(community, `/settings/${section}`);

  if (loading || !community) return <Loading />;

  return (
    <div className="community-settings-menu">
      <SettingsGroup title="Información">
        <SettingsLink label="Editar comunidad" to={to("edit")} />
        {isOwner && <SettingsLink label="Verificación" detail={verificationDetail} to={to("verification")} />}
      </SettingsGroup>
      <SettingsGroup title="Gestión">
        <SettingsLink label="Miembros" to={to("members")} />
        {community.visibility === "PRIVATE" && <SettingsLink label="Solicitudes de unión" to={to("requests")} />}
        <SettingsLink label="Expulsadas" to={to("banned")} />
        <SettingsLink label="Registro de moderación" to={to("log")} />
      </SettingsGroup>
      {isOwner && (
        <SettingsAction
          label="Borrar comunidad"
          description="Se borra para todas sus miembros y no se puede deshacer."
          danger
          onClick={() => setConfirmingDelete(true)}
        />
      )}
      <FormError message={confirmingDelete ? "" : error} />
      <ConfirmSheet
        open={confirmingDelete}
        title="Borrar comunidad"
        message="¿Seguro que quieres borrar la comunidad? No se puede deshacer."
        confirmLabel="Borrar"
        destructive
        loading={deleting}
        error={error}
        onConfirm={handleDeleteCommunity}
        onCancel={() => { if (!deleting) { setConfirmingDelete(false); setError(""); } }}
      />
    </div>
  );
}
