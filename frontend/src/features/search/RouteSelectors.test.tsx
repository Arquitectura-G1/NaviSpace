import { renderToStaticMarkup } from 'react-dom/server';
import { describe, expect, it } from 'vitest';
import { RouteSelectorsView, type RouteSelectorsViewProps } from './RouteSelectors';
import {
  createInitialState,
  nextPageToLoad,
  searchReducer,
  type SearchAction,
  type SearchState,
} from './searchState';
import type { PageMeta, PointSummary, SearchItem } from './types';

// Test data only. Every UUID differs on purpose so id and placeId cannot be mixed up.
const SPACE_ID = '11111111-1111-4111-8111-111111111111';
const POINT_ID = '22222222-2222-4222-8222-222222222222';
const ITEM_ID = '33333333-3333-4333-8333-333333333333';
const PLACE_ID = '44444444-4444-4444-8444-444444444444';

const meta = (page: number, totalPages: number): PageMeta => ({
  page,
  size: 2,
  totalElements: totalPages * 2,
  totalPages,
});

const point = (): PointSummary => ({
  id: POINT_ID,
  name: 'Entrada de la facultad',
  location: { type: 'Point', coordinates: [-78.5, -0.2] },
  floorId: null,
  placeId: null,
});

const item = (overrides: Partial<SearchItem> = {}): SearchItem => ({
  kind: 'PLACE',
  id: ITEM_ID,
  name: 'Laboratorio de Hidráulica',
  code: null,
  category: 'LABORATORIO',
  placeId: PLACE_ID,
  floorId: null,
  navigable: true,
  location: null,
  ...overrides,
});

const run = (actions: SearchAction[], from = createInitialState(SPACE_ID)) =>
  actions.reduce(searchReducer, from);

const withOrigins = () =>
  run([
    { type: 'originsRequested', requestId: 1 },
    { type: 'originsLoaded', requestId: 1, result: { items: [point()], page: meta(0, 1) } },
  ]);

const searched = (items: SearchItem[], page = meta(0, 1)) =>
  run(
    [
      { type: 'queryChanged', text: 'hidra', requestId: 2 },
      { type: 'searchRequested', requestId: 3, nextPage: false },
      { type: 'searchLoaded', requestId: 3, result: { items, page, promotions: [] } },
    ],
    withOrigins(),
  );

const noop = () => {};

function render(state: SearchState, overrides: Partial<RouteSelectorsViewProps> = {}) {
  return renderToStaticMarkup(
    <RouteSelectorsView
      spaceId={state.spaceId}
      state={state}
      canLoadMore={nextPageToLoad(state) !== null}
      onQueryChange={noop}
      onSelectOrigin={noop}
      onSelectDestination={noop}
      onLoadMore={noop}
      onRetry={noop}
      onRetryOrigins={noop}
      {...overrides}
    />,
  );
}

const count = (html: string, text: string) => html.split(text).length - 1;

describe('RouteSelectorsView · structure', () => {
  it('labels both controls and wires them with matching ids', () => {
    const html = render(createInitialState(SPACE_ID));
    const origin = /<label for="([^"]+)">Punto de partida<\/label><select id="([^"]+)"/.exec(html);
    const destination = /<label for="([^"]+)">Destino<\/label><input id="([^"]+)"/.exec(html);

    expect(origin).not.toBeNull();
    expect(origin?.[1]).toBe(origin?.[2]);
    expect(destination).not.toBeNull();
    expect(destination?.[1]).toBe(destination?.[2]);
  });

  it('exposes the destination input as an ARIA combobox for a collapsed list', () => {
    const html = render(searched([item()]));

    expect(html).toContain('role="combobox"');
    expect(html).toContain('aria-expanded="false"');
    expect(html).toContain('role="listbox"');
    const controls = /aria-controls="([^"]+)"/.exec(html)?.[1];
    expect(controls !== undefined && html.includes(`<ul id="${controls}"`)).toBe(true);
  });

  it('disables both controls without a space and asks to choose one', () => {
    const html = render(createInitialState(null));

    expect(html).toMatch(/<select[^>]*disabled/);
    expect(html).toMatch(/<input[^>]*disabled/);
    expect(html).toContain('Elige un espacio para buscar.');
  });
});

describe('RouteSelectorsView · origins', () => {
  it('lists origins with PointSummary.id as the option value', () => {
    const html = render(withOrigins());
    expect(html).toContain(`<option value="${POINT_ID}">Entrada de la facultad</option>`);
  });

  it('marks the selected origin', () => {
    const html = render(run([{ type: 'originSelected', pointId: POINT_ID }], withOrigins()));
    expect(html).toContain(`<option value="${POINT_ID}" selected="">`);
  });

  it('shows an on-screen alert with a retry button when origins fail', () => {
    const failed = run([
      { type: 'originsRequested', requestId: 1 },
      { type: 'originsFailed', requestId: 1 },
    ]);

    const html = render(failed);

    expect(html).toContain('role="alert"');
    expect(html).toContain('No se pudieron cargar los puntos de partida.');
    expect(html).toContain('>Reintentar</button>');
  });
});

describe('RouteSelectorsView · destination states', () => {
  it('shows the initial hint', () => {
    expect(render(withOrigins())).toContain('Escribe el nombre de un lugar, por ejemplo Hidraulica.');
  });

  it('shows loading', () => {
    const state = run(
      [
        { type: 'queryChanged', text: 'hidra', requestId: 2 },
        { type: 'searchRequested', requestId: 3, nextPage: false },
      ],
      withOrigins(),
    );
    expect(render(state)).toContain('Buscando…');
  });

  it('shows the empty state with the trimmed query', () => {
    const state = run(
      [
        { type: 'queryChanged', text: '  zzz ', requestId: 2 },
        { type: 'searchRequested', requestId: 3, nextPage: false },
        { type: 'searchLoaded', requestId: 3, result: { items: [], page: meta(0, 1), promotions: [] } },
      ],
      withOrigins(),
    );
    expect(render(state)).toContain('No hay lugares navegables para «zzz».');
  });

  it('renders only navigable results, never the non-navigable ones', () => {
    const blocked = item({ id: ITEM_ID.replace(/3/g, '5'), name: 'Bodega', navigable: false });

    const html = render(searched([item(), blocked]));

    expect(html).toContain('Laboratorio de Hidráulica');
    expect(html).not.toContain('Bodega');
    expect(count(html, 'role="option"')).toBe(1);
  });

  it('shows the chosen destination name and marks it selected', () => {
    const state = run([{ type: 'destinationSelected', item: item() }], searched([item()]));

    const html = render(state);

    expect(html).toContain('aria-selected="true"');
    expect(html).toContain('Destino elegido: Laboratorio de Hidráulica.');
    expect(html).toContain('value="Laboratorio de Hidráulica"');
  });

  it('offers "Cargar más" only while another page exists', () => {
    expect(render(searched([item()], meta(0, 2)))).toContain('Cargar más resultados');
    expect(render(searched([item()], meta(0, 1)))).not.toContain('Cargar más resultados');
  });

  it('first-page error offers retry and no "Cargar más"', () => {
    const state = run(
      [
        { type: 'queryChanged', text: 'hidra', requestId: 2 },
        { type: 'searchRequested', requestId: 3, nextPage: false },
        { type: 'searchFailed', requestId: 3 },
      ],
      withOrigins(),
    );

    const html = render(state);

    expect(html).toContain('No se pudo completar la búsqueda.');
    expect(html).toContain('>Reintentar</button>');
    expect(html).not.toContain('Cargar más resultados');
  });

  it('following-page error keeps the loaded results visible', () => {
    const state = run(
      [
        { type: 'searchRequested', requestId: 4, nextPage: true },
        { type: 'searchFailed', requestId: 4 },
      ],
      searched([item()], meta(0, 2)),
    );

    const html = render(state);

    expect(html).toContain('No se pudo cargar la página siguiente.');
    expect(html).toContain('Laboratorio de Hidráulica');
    expect(html).toContain('>Reintentar</button>');
  });
});
