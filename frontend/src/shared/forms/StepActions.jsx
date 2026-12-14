import "./StepActions.css";

/**
 * The bottom of a guided form (T64a): its error, what is missing and «Siguiente» / the submit, fixed at the bottom so
 * they are always at hand, also in a long step. Shared by «Crear quedada» and «Crear comunidad».
 */
export default function StepActions({ children }) {
  return <div className="step-actions">{children}</div>;
}
