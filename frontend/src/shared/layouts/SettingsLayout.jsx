import useBack from "../hooks/useBack";
import PageHeader from "../ui/PageHeader";
import "./SettingsLayout.css";

export default function SettingsLayout({
  title = "Ajustes",
  backTo = "/",
  children,
}) {
  const goBack = useBack(backTo);

  return (
    <div className="settings-container">
      <PageHeader title={title} onBack={goBack} backLabel="Volver" />

      <main className="settings-content">{children}</main>
    </div>
  );
}
