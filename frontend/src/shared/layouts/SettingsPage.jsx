import { useTranslation } from "react-i18next";
import SettingsLayout from "./SettingsLayout.jsx";

// `titleKey`: the title from the dictionaries (T131); `title` for a text that is already final
function SettingsPage({ title, titleKey, backTo, children }) {
  const { t } = useTranslation();
  return (
    <SettingsLayout title={titleKey ? t(titleKey) : title} backTo={backTo}>
      {children}
    </SettingsLayout>
  );
}

export default SettingsPage;