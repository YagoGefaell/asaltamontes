import { useNavigate } from "react-router-dom";
import FeedbackForm from "../../features/feedback/components/FeedbackForm";

/** «Enviar feedback» como pantalla propia (T29z). El origen que se guarda es Ajustes, no esta pantalla. */
export default function FeedbackSettings() {
  const navigate = useNavigate();
  return <FeedbackForm pageUrl="/settings" onDone={() => navigate("/settings")} />;
}
