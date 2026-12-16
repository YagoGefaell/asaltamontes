import "./EditProfile.css";
import { useEffect, useRef, useState, useMemo } from "react";
import { useNavigate, useSearchParams } from "react-router-dom";
import Input from "../../shared/forms/Input.jsx";
import Button from "../../shared/forms/Button.jsx";
import AvatarUploader from "../../shared/ui/AvatarUploader.jsx";
import FormError from "../../shared/forms/FormError.jsx";
import { useUserProfile } from "../../features/users/hooks/useUserProfile";
import { locateCity } from "../../features/events/services/places.service.js";
import { setHomeZoneRequest } from "../../features/users/services/users.service.js";

const BIO_ID = "edit-profile-bio";

/**
 * T101: «Primeros pasos» opens this page on one field (`?campo=foto|bio`). Once the form is there, that field gets the
 * focus and is scrolled into view; the photo picker itself is not opened (iOS needs a tap). Any other value is ignored.
 */
function useFocusedField(ready, avatarRef) {
  const [searchParams] = useSearchParams();
  const field = searchParams.get("campo");
  const done = useRef(false);

  useEffect(() => {
    if (!ready || done.current) return;
    done.current = true;
    let target = null;
    if (field === "bio") target = document.getElementById(BIO_ID);
    else if (field === "foto") target = avatarRef.current?.querySelector("button");
    if (!target) return;
    target.focus();
    target.scrollIntoView?.({ block: "center" });
    if (field === "bio") target.setSelectionRange(target.value.length, target.value.length);
  }, [ready, field, avatarRef]);
}

export default function EditProfile() {
  const { userProfile, loading, updateUserProfile } = useUserProfile();
  const navigate = useNavigate();
  const avatarRef = useRef(null);

  const [form, setForm] = useState(null);

  const [fullNameError, setFullNameError] = useState("");
  const [usernameError, setUsernameError] = useState("");
  const [bioError, setBioError] = useState("");
  const [cityError, setCityError] = useState("");
  const [profilePictureError, setProfilePictureError] = useState("");
  const [uploadingPicture, setUploadingPicture] = useState(false);

  const initialForm = useMemo(() => {
    if (!loading && userProfile) {
      return {
        fullName: userProfile.fullName || "",
        username: userProfile.username || "",
        bio: userProfile.bio || "",
        city: userProfile.city || "",
        profilePictureUrl: userProfile.profilePictureUrl || "",
        avatarMediaId: null,
      };
    }
    return null;
  }, [userProfile, loading]);

  // Sync form state with userProfile only on first load
  useMemo(() => {
    if (initialForm && !form) {
      setForm(initialForm);
    }
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [initialForm]);

  useFocusedField(Boolean(form), avatarRef);

  if (loading || !userProfile || !form) return null;

  // Capitalizar nombre
  const capitalizeWords = (text = "") =>
    text
      .toLowerCase()
      .trim()
      .split(" ")
      .filter(Boolean)
      .map((word) => word[0].toUpperCase() + word.slice(1))
      .join(" ");

  // Actualizar campos
  const handleChange = (field, value) => {
    setForm((prev) => ({ ...prev, [field]: value }));
  };

  // Enviar cambios
  const handleSubmit = async (e) => {
    e.preventDefault();

    const payload = {};

    if (form.fullName !== userProfile.fullName)
      payload.fullName = capitalizeWords(form.fullName);

    if (form.username !== userProfile.username)
      payload.username = form.username.trim();

    if (form.bio !== userProfile.bio) payload.bio = form.bio.trim();

    if (form.city !== userProfile.city) payload.city = form.city.trim();

    // A new picture is sent by the id of the uploaded media; "" removes the current one
    if (form.avatarMediaId) payload.avatarMediaId = form.avatarMediaId;
    else if (!form.profilePictureUrl && userProfile.profilePictureUrl)
      payload.profilePictureUrl = "";

    try {
      await updateUserProfile(payload);
      // T59b: a city typed by hand gets its centre (never her position), so «Próximas cerca de ti» can use it.
      // Without it the zone stays a name until she taps «Usar mi ubicación» in Home
      if (payload.city) {
        try {
          const centre = await locateCity(payload.city);
          if (centre) await setHomeZoneRequest({ city: payload.city, ...centre });
        } catch {
          // Photon or the API failed: the city is saved, the centre can come later
        }
      }
      navigate("/me");
    } catch (err) {
      let parsed = {};

      try {
        parsed = JSON.parse(err.message);
      } catch {
        console.error("Respuesta no JSON:", err.message);
      }

      setFullNameError(parsed.fullName || "");
      setUsernameError(parsed.username || "");
      setBioError(parsed.bio || "");
      setCityError(parsed.city || "");
      setProfilePictureError(parsed.avatarMediaId || parsed.profilePictureUrl || "");
    }

  };

  return (
    <form onSubmit={handleSubmit} className="edit-profile-form">
      <div className="avatar-section" ref={avatarRef}>
        <AvatarUploader
          value={form.profilePictureUrl}
          onChange={(url, mediaId) =>
            setForm((prev) => ({ ...prev, profilePictureUrl: url, avatarMediaId: mediaId || null }))
          }
          onUploadingChange={setUploadingPicture}
          fullName={form.fullName}
          username={form.username}
        />
        <FormError message={profilePictureError} />
      </div>

      <Input
        label="Nombre completo"
        value={form.fullName}
        onChange={(e) => handleChange("fullName", e.target.value)}
        error={fullNameError}
      />

      <Input
        label="Nombre de usuaria"
        value={form.username}
        onChange={(e) => handleChange("username", e.target.value)}
        error={usernameError}
      />

      <Input
        id={BIO_ID}
        label="Biografía"
        placeholder="Corro por el monte los domingos"
        value={form.bio}
        onChange={(e) => handleChange("bio", e.target.value)}
        as="textarea"
        error={bioError}
      />

      <Input
        label="Tu zona"
        value={form.city}
        onChange={(e) => handleChange("city", e.target.value)}
        error={cityError}
        aria-describedby="edit-profile-zone-hint"
      />
      <p id="edit-profile-zone-hint" className="edit-profile__hint">
        Privada: solo la usamos para sugerirte quedadas, personas y comunidades cercanas. Nadie más la ve. Si quieres contar
        de dónde eres, ponlo en tu biografía.
      </p>

      <Button type="submit" disabled={uploadingPicture}>Guardar cambios</Button>
    </form>
  );
}
