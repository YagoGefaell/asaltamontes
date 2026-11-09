import { useParams } from "react-router-dom";
import SettingsLayout from "./SettingsLayout.jsx";

function CommunitySettingsPage({ children }) {
  const { slug, section } = useParams();
  const base = `/communities/${encodeURIComponent(slug)}`;
  
  return (
    <SettingsLayout 
      title="Ajustes de la comunidad" 
      backTo={section ? `${base}/settings` : base}
    >
      {children}
    </SettingsLayout>
  );
}

export default CommunitySettingsPage;
