import { useNavigate } from "react-router-dom";
import InstallApp from "../../features/pwa/InstallApp";

/** «Instalar app» como pantalla propia (T29z). Si ya está instalada, la ruta directa solo lo dice. */
export default function InstallSettings() {
  const navigate = useNavigate();
  return <InstallApp onDone={() => navigate("/settings")} />;
}
