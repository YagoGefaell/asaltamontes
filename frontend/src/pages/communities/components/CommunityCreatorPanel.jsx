import { useEffect, useRef, useState } from "react";
import { FaMountain } from "react-icons/fa";
import Button from "../../../shared/forms/Button.jsx";
import FormError from "../../../shared/forms/FormError.jsx";
import Input from "../../../shared/forms/Input.jsx";
import StepActions from "../../../shared/forms/StepActions.jsx";
import StepBars from "../../../shared/forms/StepBars.jsx";
import SectionCard from "../../../shared/ui/SectionCard.jsx";
import ImageUploader from "../../../shared/ui/ImageUploader.jsx";
import PageHeader from "../../../shared/ui/PageHeader.jsx";
import Skeleton from "../../../shared/ui/Skeleton.jsx";
import { MEDIA_PURPOSE } from "../../../features/media/services/media.service.js";
import { getNearbyCommunitiesRequest, toPlaceBody } from "../../../features/communities/services/places.service.js";
import CommunityPlacePicker from "./CommunityPlacePicker.jsx";
import NearbyCommunities from "./NearbyCommunities.jsx";

/**
 * D-064.3, D-081: the communities near the place she picked. `null` while they load; a failure counts as none, so it
 * never stands in the way of creating one.
 */
function useNearbyCommunities(place) {
  const key = place ? `${place.latitude},${place.longitude}` : "";
  const [state, setState] = useState({ key: "", items: [] });
  useEffect(() => {
    if (!place) return undefined;
    let active = true;
    getNearbyCommunitiesRequest(place)
      .then((items) => active && setState({ key, items }))
      .catch(() => active && setState({ key, items: [] }));
    return () => {
      active = false;
    };
    // The key says when the place is another one
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [key]);
  return !place ? [] : state.key === key ? state.items : null;
}

// Names of the steps, only for the screen reader: the bars show none (as in «Crear quedada»)
const STEPS = ["Cómo es", "Dónde"];

/**
 * Create a community in two steps (D-081), with the same guided form as «Crear quedada» (T64a, Yago PR 454): the bars
 * on top, «Siguiente» fixed at the bottom and each step validated before moving on. First its face (photo, name,
 * description), then its place with the communities already near it. Going back (bars or header) keeps what she wrote.
 */
const CommunityCreatorPanel = ({
  creatingCommunity,
  onClose,
  onSubmitCommunity,
}) => {
  const formRef = useRef(null);
  const nameRef = useRef(null);
  const [step, setStep] = useState(0);
  const [communityName, setCommunityName] = useState("");
  const [communityDescription, setCommunityDescription] = useState("");
  const [communityImageUrl, setCommunityImageUrl] = useState("");
  const [coverMediaId, setCoverMediaId] = useState(null);
  const [place, setPlace] = useState(null);
  const [nameError, setNameError] = useState(null);
  const [error, setError] = useState(null);
  const [uploadingImage, setUploadingImage] = useState(false);
  const nearby = useNearbyCommunities(place);

  const goTo = (index) => {
    setError(null);
    setStep(index);
    formRef.current?.scrollIntoView?.({ block: "start" });
  };

  // «Siguiente» (and the second bar) only with a name: she is taken back to it instead
  const next = () => {
    if (uploadingImage) return;
    if (!communityName.trim()) {
      setNameError("El nombre de la comunidad es requerido.");
      nameRef.current?.focus();
      return;
    }
    setNameError(null);
    goTo(1);
  };

  const selectStep = (index) => {
    if (creatingCommunity || index === step) return;
    if (index < step) goTo(index);
    else next();
  };

  const handleBack = () => {
    if (creatingCommunity) return;
    if (step > 0) {
      goTo(step - 1);
      return;
    }
    onClose();
  };

  const handleSubmit = async (event) => {
    event.preventDefault();
    // Enter in the first step moves on, as «Siguiente» does
    if (step === 0) {
      next();
      return;
    }
    if (creatingCommunity) return;
    if (!place) {
      setError("Elige el lugar de la comunidad.");
      return;
    }
    setError(null);
    try {
      await onSubmitCommunity({
        name: communityName.trim(),
        description: communityDescription.trim() || null,
        coverMediaId,
        place: toPlaceBody(place),
      });
    } catch (err) {
      setError(err?.message || "No se pudo crear la comunidad");
    }
  };

  return (
    <div className="community-creator-page" aria-label="Crear comunidad">
      <PageHeader title="Crear comunidad" onBack={handleBack} backDisabled={creatingCommunity} backLabel="Volver" />

      <form className="community-creator-form" onSubmit={handleSubmit} noValidate ref={formRef}>
        <StepBars steps={STEPS} current={step} onSelect={selectStep} />

        {step === 0 ? (
          <>
            <ImageUploader
              value={communityImageUrl}
              onChange={(url, mediaId) => {
                setCommunityImageUrl(url);
                setCoverMediaId(mediaId || null);
              }}
              onUploadingChange={setUploadingImage}
              purpose={MEDIA_PURPOSE.COMMUNITY_COVER}
              label="Imagen de la comunidad"
              chooseLabel="Elegir imagen"
              changeLabel="Cambiar imagen"
              tapToChoose
              emptyIcon={<FaMountain />}
            />

            <SectionCard>
              <Input
                ref={nameRef}
                id="community-name-input"
                label="Nombre de la comunidad"
                value={communityName}
                onChange={(event) => {
                  setCommunityName(event.target.value);
                  if (nameError && event.target.value.trim()) setNameError(null);
                }}
                error={nameError}
                maxLength={80}
                placeholder="Ej.: Trail Girls Madrid"
                autoFocus
              />
              <Input
                as="textarea"
                id="community-description-input"
                label="Descripción (opcional)"
                value={communityDescription}
                onChange={(event) => setCommunityDescription(event.target.value)}
                maxLength={500}
                placeholder="Cuéntanos de qué va la comunidad…"
                rows="4"
              />
            </SectionCard>
          </>
        ) : (
          <>
            <SectionCard>
              <CommunityPlacePicker value={place} onChange={setPlace} disabled={creatingCommunity} />
            </SectionCard>

            {place && nearby === null && (
              <div aria-label="Buscando comunidades cerca">
                <Skeleton width="60%" height="1rem" />
              </div>
            )}
            {nearby?.length > 0 && <NearbyCommunities communities={nearby} />}
          </>
        )}

        <StepActions>
          <FormError message={error} />
          {/* Different keys: if React reused «Siguiente» as the submit button, the same tap would also create it */}
          {step === 0 ? (
            <Button key="next" type="button" onClick={next} disabled={uploadingImage}>Siguiente</Button>
          ) : (
            <Button key="submit" type="submit" loading={creatingCommunity}>Crear comunidad</Button>
          )}
        </StepActions>
      </form>
    </div>
  );
};

export default CommunityCreatorPanel;
