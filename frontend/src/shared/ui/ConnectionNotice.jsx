import Button from "../forms/Button.jsx";
import EmptyState from "./EmptyState.jsx";

/**
 * T122: something could not be loaded because of the connection (or the server). Says so and offers «Reintentar»,
 * which calls onRetry without reloading the page. Reused by the offline notices (T127).
 */
export default function ConnectionNotice({
  title,
  description = "Revisa tu conexión e inténtalo de nuevo.",
  onRetry,
  className = "",
}) {
  return (
    <EmptyState
      className={className}
      title={title}
      description={description}
      action={<Button variant="outline" onClick={onRetry}>Reintentar</Button>}
    />
  );
}
