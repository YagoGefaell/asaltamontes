import { useTranslation } from "react-i18next";
import Button from "../forms/Button.jsx";
import EmptyState from "./EmptyState.jsx";

/**
 * T122: something could not be loaded because of the connection (or the server). Says so and offers «Reintentar»,
 * which calls onRetry without reloading the page. Reused by the offline notices (T127).
 */
export default function ConnectionNotice({
  title,
  description,
  onRetry,
  className = "",
}) {
  const { t } = useTranslation();
  return (
    <EmptyState
      className={className}
      title={title}
      description={description ?? t("offline.description")}
      action={<Button variant="outline" onClick={onRetry}>{t("offline.retry")}</Button>}
    />
  );
}
