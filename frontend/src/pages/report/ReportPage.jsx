import { Navigate, useNavigate, useSearchParams } from "react-router-dom";
import PageHeader from "../../shared/ui/PageHeader";
import ReportForm from "../../features/reports/components/ReportForm";
import { REPORT_TARGET_TYPES } from "../../features/reports/utils/reportPath";
import "./ReportPage.css";

const TITLES = {
  USER: (target) => `Denunciar a @${target}`,
  POST: () => "Denunciar publicación",
  COMMENT: () => "Denunciar comentario",
  EVENT: () => "Denunciar quedada",
  COMMUNITY: () => "Denunciar comunidad",
};

/** Report screen (T23b2): `/report?type=…&target=…`. «Volver» and «Cerrar» go back to where it was opened from. */
export default function ReportPage() {
  const navigate = useNavigate();
  const [params] = useSearchParams();
  const type = params.get("type");
  const target = params.get("target");

  if (!REPORT_TARGET_TYPES.includes(type) || !target) return <Navigate to="/home" replace />;

  return (
    <div className="report-page">
      <PageHeader title={TITLES[type](target)} onBack={() => navigate(-1)} backLabel="Volver" />
      <div className="report-page__body">
        <ReportForm targetType={type} target={target} onDone={() => navigate(-1)} />
      </div>
    </div>
  );
}
