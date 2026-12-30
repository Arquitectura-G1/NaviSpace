import { renderToStaticMarkup } from 'react-dom/server';
import { MemoryRouter } from 'react-router';
import { describe, expect, it } from 'vitest';
import { formatDistance, RoutePageView, type RoutePageViewProps } from './RoutePageView';
import type { RouteOutcome } from './routeState';
import type { SpaceResolutionState } from './spaceResolutionState';
import type { RouteAlreadyThere, RouteFound, RouteUnavailable } from './types';

// Test data only: UUIDs are arbitrary and differ per entity on purpose.
const SPACE_ID = '11111111-1111-4111-8111-111111111111';
const ORIGIN_ID = '22222222-2222-4222-8222-222222222222';
const PLACE_ID = '44444444-4444-4444-8444-444444444444';
const ACCESS_ID = '55555555-5555-4555-8555-555555555555';

const common = {
  spaceId: SPACE_ID,
  originPointId: ORIGIN_ID,
  destinationPlaceId: PLACE_ID,
  estimated: true,
  calculatedAt: '2026-12-26T12:00:00Z',
  segments: [],
} as const;

const found: RouteFound = {
  ...common,
  status: 'ROUTE_FOUND',
  destinationAccessPointId: ACCESS_ID,
  distanceMeters: 123.456,
  message: 'Ruta encontrada',
  instructions: [
    { kind: 'CONTINUE', text: 'Avance por el pasillo', segmentId: null, fromFloorId: null, toFloorId: null },
    { kind: 'ARRIVAL', text: 'Ha llegado al laboratorio', segmentId: null, fromFloorId: null, toFloorId: null },
  ],
  geometry: { type: 'FeatureCollection', features: [] },
};
const alreadyThere: RouteAlreadyThere = {
  ...common,
  status: 'ALREADY_AT_DESTINATION',
  destinationAccessPointId: ACCESS_ID,
  distanceMeters: 0,
  message: 'Ya está',
  instructions: [],
  geometry: { type: 'FeatureCollection', features: [] },
};
const noRoute: RouteUnavailable = {
  ...common,
  status: 'NO_ROUTE',
  destinationAccessPointId: null,
  distanceMeters: null,
  message: 'Sin conexión',
  instructions: [],
  geometry: { type: 'FeatureCollection', features: [] },
};

const foundSpace: SpaceResolutionState = {
  phase: 'found',
  requestId: 1,
  space: { id: SPACE_ID, name: 'Facultad', code: 'UCE-FICA', description: null },
};

function render(overrides: Partial<RoutePageViewProps> = {}): string {
  const props: RoutePageViewProps = {
    space: foundSpace,
    onRetrySpace: () => undefined,
    outcome: { phase: 'idle' },
    avoidSteps: false,
    canCalculate: true,
    onAvoidStepsChange: () => undefined,
    onCalculate: () => undefined,
    selectors: <div data-testid="selectors">SELECTORES</div>,
    map: <div data-testid="map">MAPA</div>,
    ...overrides,
  };
  return renderToStaticMarkup(
    <MemoryRouter>
      <RoutePageView {...props} />
    </MemoryRouter>,
  );
}

function withOutcome(outcome: RouteOutcome, overrides: Partial<RoutePageViewProps> = {}): string {
  return render({ outcome, ...overrides });
}

describe('RoutePageView: layout', () => {
  it('composes the selectors and the map it is given', () => {
    const html = render();

    expect(html).toContain('SELECTORES');
    expect(html).toContain('MAPA');
    expect(html).toContain('<h1>Ruta en la facultad</h1>');
    expect(html).toContain('href="/"');
  });
});

describe('RoutePageView: space resolution', () => {
  it('shows no notice once the space is found', () => {
    const html = render();

    expect(html).not.toContain('Cargando el espacio');
    expect(html).not.toContain('No se encontró el espacio');
  });

  it('announces that the space is loading', () => {
    expect(render({ space: { phase: 'loading', requestId: 1 } })).toContain('Cargando el espacio…');
  });

  it('warns when the space is missing and says no other space was chosen', () => {
    const html = render({ space: { phase: 'notFound', requestId: 1 }, canCalculate: false });

    expect(html).toContain('role="alert"');
    expect(html).toContain('No se encontró el espacio de la facultad');
    expect(html).toContain('No se eligió ningún otro espacio');
  });

  it('warns when several spaces share the code, and loads neither selectors nor map', () => {
    const html = render({ space: { phase: 'ambiguous', requestId: 1 }, canCalculate: false });

    expect(html).toContain('role="alert"');
    expect(html).toContain(
      'No se pudo identificar la facultad: hay más de un espacio publicado con el mismo código. No se cargó ningún mapa.',
    );
    expect(html).not.toContain('SELECTORES');
    expect(html).not.toContain('MAPA');
    expect(html).not.toContain('Cargando el espacio');
  });

  it('offers a retry when the space could not be loaded, without technical details', () => {
    const html = render({ space: { phase: 'failed', requestId: 1 }, canCalculate: false });

    expect(html).toContain('No se pudo cargar el espacio de la facultad.');
    expect(html).toContain('Reintentar');
    expect(html).not.toMatch(/status \d{3}|Error:|undefined/);
  });
});

describe('RoutePageView: Calcular ruta button', () => {
  it('is enabled when the selection is valid', () => {
    const html = render({ canCalculate: true });

    expect(html).toMatch(/<button type="button" class="route-page__button"( aria-describedby="[^"]*")?>Calcular ruta/);
    expect(html).not.toContain('disabled');
    expect(html).not.toContain('Elige un origen y un destino');
  });

  it('is disabled and explains why when the selection is incomplete', () => {
    const html = render({ canCalculate: false });

    expect(html).toMatch(/<button[^>]*disabled=""[^>]*>Calcular ruta/);
    expect(html).toMatch(/aria-describedby="([^"]+)"/);
    expect(html).toContain('Elige un origen y un destino para calcular la ruta.');
  });

  it('points aria-describedby at the hint', () => {
    const html = render({ canCalculate: false });
    const describedBy = /aria-describedby="([^"]+)"/.exec(html)?.[1];

    expect(describedBy).toBeDefined();
    expect(html).toContain(`id="${describedBy}"`);
  });

  it('is disabled while the request is in flight', () => {
    const html = withOutcome({ phase: 'loading' }, { canCalculate: false });

    expect(html).toMatch(/<button[^>]*disabled=""[^>]*>Calcular ruta/);
    expect(html).toContain('Calculando la ruta…');
  });

  it('uses native controls so the keyboard reaches everything', () => {
    const html = render();

    expect(html).toContain('type="button"');
    expect(html).toContain('type="checkbox"');
    expect(html).not.toContain('tabindex="-1"');
  });
});

describe('RoutePageView: step-free preference', () => {
  it('shows the checkbox unchecked by default', () => {
    const html = render({ avoidSteps: false });

    expect(html).toContain('Sin escalones');
    expect(html).not.toContain('checked=""');
  });

  it('shows the checkbox checked when the preference is on', () => {
    expect(render({ avoidSteps: true })).toContain('checked=""');
  });
});

describe('RoutePageView: outcomes', () => {
  it('shows nothing about a route while idle', () => {
    const html = render();

    expect(html).not.toContain('Ruta encontrada');
    expect(html).not.toContain('Distancia estimada');
  });

  it('shows the estimated distance and the instructions for ROUTE_FOUND', () => {
    const html = withOutcome({ phase: 'found', result: found });

    expect(html).toContain('Ruta encontrada');
    expect(html).toContain('Distancia estimada: 123 m');
    expect(html).toContain('<ol');
    expect(html).toContain('<li>Avance por el pasillo</li>');
    expect(html).toContain('<li>Ha llegado al laboratorio</li>');
  });

  it('announces the arrival for ALREADY_AT_DESTINATION and shows no distance or steps', () => {
    const html = withOutcome({ phase: 'alreadyAtDestination', result: alreadyThere });

    expect(html).toContain('Ya estás en el destino');
    expect(html).not.toContain('Distancia estimada');
    expect(html).not.toContain('<ol');
  });

  it('shows the backend message for NO_ROUTE, with and without STEP_FREE, and tracks changes', () => {
    const standard = 'No existe un recorrido entre esos puntos.';
    const stepFree = 'No hay un recorrido sin escalones; existe una ruta estándar.';

    for (const [avoidSteps, message] of [
      [false, standard],
      [true, stepFree],
    ] as const) {
      const html = withOutcome(
        { phase: 'noRoute', result: { ...noRoute, message } },
        { avoidSteps },
      );

      expect(html).toContain('No hay un recorrido disponible');
      expect(html).toContain(`<p>${message}</p>`);
      expect(html).not.toContain('no están conectados');
      expect(html).not.toContain('Distancia estimada');
    }

    const changed = withOutcome({
      phase: 'noRoute',
      result: { ...noRoute, message: 'Otro mensaje del servidor' },
    });
    expect(changed).toContain('Otro mensaje del servidor');
    expect(changed).not.toContain(standard);
  });

  it('asks to correct the selection on a 422, without a retry button', () => {
    const html = withOutcome({ phase: 'rejected' });

    expect(html).toContain('role="alert"');
    expect(html).toContain('La selección no es válida');
    expect(html).not.toContain('Reintentar');
  });

  it('offers a retry on a connection failure, without technical details', () => {
    const html = withOutcome({ phase: 'networkError' });

    expect(html).toContain('role="alert"');
    expect(html).toContain('No pudimos calcular la ruta');
    expect(html).toContain('Reintentar');
    expect(html).not.toMatch(/status \d{3}|Error:|undefined|RouteNetworkError/);
  });

  it('keeps the previous route out of the page after an invalidating change', () => {
    // The state resets the outcome to idle on any change; the view must then show no route.
    const html = withOutcome({ phase: 'idle' });

    expect(html).not.toContain('Avance por el pasillo');
  });
});

describe('formatDistance', () => {
  it.each([
    [123.456, '123 m'],
    [0.4, '1 m'],
    [1999.6, '2000 m'],
  ])('rounds %f to %s', (meters, text) => {
    expect(formatDistance(meters)).toBe(text);
  });
});
