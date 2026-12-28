import { useId, type ReactNode } from 'react';
import { Link } from 'react-router';
import type { RouteOutcome } from './routeState';
import type { SpaceResolutionState } from './spaceResolutionState';

export interface RoutePageViewProps {
  readonly space: SpaceResolutionState;
  readonly onRetrySpace: () => void;
  readonly outcome: RouteOutcome;
  readonly avoidSteps: boolean;
  readonly canCalculate: boolean;
  readonly onAvoidStepsChange: (avoidSteps: boolean) => void;
  readonly onCalculate: () => void;
  /** Slot for the origin/destination selectors (NAVI-12), kept out so the view stays pure. */
  readonly selectors: ReactNode;
  /** Slot for the map (NAVI-14). */
  readonly map: ReactNode;
}

/** Distances are estimates, so they are shown rounded to whole metres. */
export function formatDistance(distanceMeters: number): string {
  return `${Math.max(1, Math.round(distanceMeters))} m`;
}

function SpaceNotice({
  space,
  onRetry,
}: {
  readonly space: SpaceResolutionState;
  readonly onRetry: () => void;
}) {
  switch (space.phase) {
    case 'loading':
      return <p role="status">Cargando el espacio…</p>;
    case 'notFound':
      return (
        <p role="alert">
          No se encontró el espacio de la facultad entre los datos publicados. No se eligió ningún
          otro espacio.
        </p>
      );
    case 'ambiguous':
      return (
        <p role="alert">
          No se pudo identificar la facultad: hay más de un espacio publicado con el mismo código.
          No se cargó ningún mapa.
        </p>
      );
    case 'failed':
      return (
        <div className="route-page__notice">
          <p role="alert">No se pudo cargar el espacio de la facultad.</p>
          <button type="button" className="route-page__button" onClick={onRetry}>
            Reintentar
          </button>
        </div>
      );
    case 'found':
      return null;
  }
}

function OutcomePanel({
  outcome,
  onRetry,
  headingId,
}: {
  readonly outcome: RouteOutcome;
  readonly onRetry: () => void;
  readonly headingId: string;
}) {
  switch (outcome.phase) {
    case 'idle':
      return null;

    case 'loading':
      return <p role="status">Calculando la ruta…</p>;

    case 'found':
      return (
        <section className="route-page__result" role="status" aria-labelledby={headingId}>
          <h2 id={headingId}>Ruta encontrada</h2>
          <p>Distancia estimada: {formatDistance(outcome.result.distanceMeters)}</p>
          <ol className="route-page__steps">
            {outcome.result.instructions.map((instruction, index) => (
              <li key={`${index}-${instruction.kind}`}>{instruction.text}</li>
            ))}
          </ol>
        </section>
      );

    case 'alreadyAtDestination':
      return (
        <section className="route-page__result" role="status" aria-labelledby={headingId}>
          <h2 id={headingId}>Ya estás en el destino</h2>
          <p>No hace falta recorrer ningún tramo. Elige otro destino para calcular una nueva ruta.</p>
        </section>
      );

    case 'noRoute':
      return (
        <section className="route-page__result" role="status" aria-labelledby={headingId}>
          <h2 id={headingId}>No hay un recorrido disponible</h2>
          <p>
            El origen y el destino elegidos no están conectados. Cambia el destino o el punto de
            partida para intentarlo de nuevo.
          </p>
        </section>
      );

    case 'rejected':
      return (
        <p role="alert">
          La selección no es válida. Revisa el origen y el destino, corrígelos y vuelve a calcular.
        </p>
      );

    case 'networkError':
      return (
        <div className="route-page__notice">
          <p role="alert">No pudimos calcular la ruta. Revisa tu conexión e inténtalo de nuevo.</p>
          <button type="button" className="route-page__button" onClick={onRetry}>
            Reintentar
          </button>
        </div>
      );
  }
}

/** Presentational layout of the public route screen. State and wiring live in `RoutePage`. */
export function RoutePageView({
  space,
  onRetrySpace,
  outcome,
  avoidSteps,
  canCalculate,
  onAvoidStepsChange,
  onCalculate,
  selectors,
  map,
}: RoutePageViewProps) {
  const hintId = useId();
  const resultHeadingId = useId();

  return (
    <main className="route-page">
      <header className="route-page__header">
        <h1>Ruta en la facultad</h1>
        <p>Elige dónde estás y a dónde quieres llegar para ver el recorrido a pie.</p>
        <Link to="/">Volver al inicio</Link>
      </header>

      <div className="route-page__layout">
        <div className="route-page__controls">
          <SpaceNotice space={space} onRetry={onRetrySpace} />
          {space.phase === 'ambiguous' ? null : selectors}

          <label className="route-page__option">
            <input
              type="checkbox"
              checked={avoidSteps}
              onChange={(event) => onAvoidStepsChange(event.target.checked)}
            />
            Sin escalones
          </label>

          <button
            type="button"
            className="route-page__button"
            disabled={!canCalculate}
            aria-describedby={canCalculate ? undefined : hintId}
            onClick={onCalculate}
          >
            Calcular ruta
          </button>
          {!canCalculate && outcome.phase !== 'loading' ? (
            <p id={hintId} className="route-page__hint">
              Elige un origen y un destino para calcular la ruta.
            </p>
          ) : null}

          <OutcomePanel outcome={outcome} onRetry={onCalculate} headingId={resultHeadingId} />
        </div>

        {space.phase === 'ambiguous' ? null : <div className="route-page__map">{map}</div>}
      </div>
    </main>
  );
}
