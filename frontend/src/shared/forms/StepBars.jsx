import "./StepBars.css";

/**
 * Guided form progress (T64a, UX-6): one bar per step, lit up to the current one. No names on screen (the screen reader
 * has them, «Paso 1: …»); every bar is a button, and `onSelect(index)` decides where it takes her.
 * Shared by «Crear quedada» and «Crear comunidad» so both forms look and behave the same (Yago, PR 454).
 */
export default function StepBars({ steps, current, onSelect }) {
  return (
    <nav className="step-bars" aria-label="Pasos">
      <ol className="step-bars__list">
        {steps.map((label, index) => (
          <li key={label}>
            <button
              type="button" className={`step-bars__bar${index <= current ? " step-bars__bar--on" : ""}`}
              aria-label={`Paso ${index + 1}: ${label}`} aria-current={index === current ? "step" : undefined}
              onClick={() => onSelect(index)}
            />
          </li>
        ))}
      </ol>
    </nav>
  );
}
