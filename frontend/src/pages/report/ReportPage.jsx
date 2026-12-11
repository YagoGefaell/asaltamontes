import { Navigate, useSearchParams } from "react-router-dom";
import PageHeader from "../../shared/ui/PageHeader";
import ReportForm from "../../features/reports/components/ReportForm";
import { REPORT_TARGET_TYPES } from "../../features/reports/utils/reportPath";
import "./ReportPage.css";
import useBack from "../../shared/hooks/useBack";

const TITLES = {
  USER: (target) => `Denunciar a @${target}`,
  MESSAGE: () => "Denunciar mensaje",
  POST: () => "Denunciar publicación",
  COMMENT: () => "Denunciar comentario",
  EVENT: () => "Denunciar quedada",
  COMMUNITY: () => "Denunciar comunidad",
};

/** Report screen (T23b2): `/report?type=…&target=…`. «Volver» and «Cerrar» go back to where it was opened from. */
export default function ReportPage() {
  const goBack = useBack("/home");
  const [params] = useSearchParams();
  const type = params.get("type");
  const target = params.get("target");

  if (!REPORT_TARGET_TYPES.includes(type) || !target) return <Navigate to="/home" replace />;

  return (
    <div className="report-page">
      <PageHeader title={TITLES[type](target)} onBack={goBack} backLabel="Volver" />
      <div className="report-page__body">
        <ReportForm targetType={type} target={target} onDone={goBack} />
      </div>
    </div>
  );
}
