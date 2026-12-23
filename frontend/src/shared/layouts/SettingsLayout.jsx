import { useTranslation } from "react-i18next";
import useBack from "../hooks/useBack";
import PageHeader from "../ui/PageHeader";
import "./SettingsLayout.css";

export default function SettingsLayout({
  title,
  backTo = "/",
  children,
}) {
  const { t } = useTranslation();
  const goBack = useBack(backTo);

  return (
    <div className="settings-container">
      <PageHeader title={title ?? t("settings.titles.settings")} onBack={goBack} backLabel={t("common.backShort")} />

      <main className="settings-content">{children}</main>
    </div>
  );
}
