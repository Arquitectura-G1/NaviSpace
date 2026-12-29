import { describe, expect, it } from 'vitest';
import {
  createInitialState,
  nextPageToLoad,
  searchReducer,
  selectRouteSelection,
  type SearchAction,
  type SearchState,
} from './searchState';
import type { PageMeta, PointPage, PointSummary, SearchItem, SearchResultPage } from './types';

// Test data only. Every UUID differs on purpose so id and placeId cannot be mixed up.
const SPACE_A = '11111111-1111-4111-8111-111111111111';
const SPACE_B = '11111111-1111-4111-8111-222222222222';
const POINT_ID = '22222222-2222-4222-8222-222222222222';
const ITEM_ID = '33333333-3333-4333-8333-333333333333';
const PLACE_ID = '44444444-4444-4444-8444-444444444444';

const meta = (page: number, totalPages: number): PageMeta => ({
  page,
  size: 2,
  totalElements: totalPages * 2,
  totalPages,
});

const point = (id = POINT_ID): PointSummary => ({
  id,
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

const pointPage = (items: PointSummary[], page = meta(0, 1)): PointPage => ({ items, page });
const resultPage = (items: SearchItem[], page = meta(0, 1)): SearchResultPage => ({
  items,
  page,
  promotions: [],
});

function run(actions: SearchAction[], from: SearchState = createInitialState(SPACE_A)) {
  return actions.reduce(searchReducer, from);
}

/** Space A with origin loaded and selected, and a search for "hidra" already answered. */
function withSearchResults(items: SearchItem[], page = meta(0, 1)) {
  return run([
    { type: 'originsRequested', requestId: 1 },
    { type: 'originsLoaded', requestId: 1, result: pointPage([point()]) },
    { type: 'originSelected', pointId: POINT_ID },
    { type: 'queryChanged', text: 'hidra', requestId: 2 },
    { type: 'searchRequested', requestId: 3, nextPage: false },
    { type: 'searchLoaded', requestId: 3, result: resultPage(items, page) },
  ]);
}

describe('route selection', () => {
  it('is null/null at the start', () => {
    expect(selectRouteSelection(createInitialState(SPACE_A))).toEqual({
      originPointId: null,
      destinationPlaceId: null,
    });
  });

  it('emits PointSummary.id as origin and SearchItem.placeId as destination', () => {
    const state = run(
      [{ type: 'destinationSelected', item: item() }],
      withSearchResults([item()]),
    );

    const selection = selectRouteSelection(state);
    expect(selection).toEqual({ originPointId: POINT_ID, destinationPlaceId: PLACE_ID });
    expect(selection.destinationPlaceId).not.toBe(ITEM_ID);
  });

  it('ignores an origin that is not in the loaded list', () => {
    const state = run([{ type: 'originSelected', pointId: ITEM_ID }]);
    expect(state.originPointId).toBeNull();
  });
});

describe('invalidating selections', () => {
  it('editing the query clears only the destination and keeps the origin', () => {
    const selected = run(
      [{ type: 'destinationSelected', item: item() }],
      withSearchResults([item()]),
    );

    const edited = searchReducer(selected, { type: 'queryChanged', text: 'hidrau', requestId: 4 });

    expect(selectRouteSelection(edited)).toEqual({
      originPointId: POINT_ID,
      destinationPlaceId: null,
    });
    expect(edited.destination.items).toEqual([]);
  });

  it('changing the space clears both selections', () => {
    const selected = run(
      [{ type: 'destinationSelected', item: item() }],
      withSearchResults([item()]),
    );

    const moved = searchReducer(selected, { type: 'spaceChanged', spaceId: SPACE_B });

    expect(moved.spaceId).toBe(SPACE_B);
    expect(selectRouteSelection(moved)).toEqual({ originPointId: null, destinationPlaceId: null });
    expect(moved.origins.items).toEqual([]);
  });

  it('keeps the state when the same text or space arrives again', () => {
    const state = withSearchResults([item()]);
    expect(searchReducer(state, { type: 'queryChanged', text: 'hidra', requestId: 9 })).toBe(state);
    expect(searchReducer(state, { type: 'spaceChanged', spaceId: SPACE_A })).toBe(state);
  });
});

describe('non-navigable results', () => {
  it('are filtered out when loaded and cannot be selected', () => {
    const blocked = item({ id: ITEM_ID.replace(/3/g, '5'), name: 'Bodega', navigable: false });
    const state = withSearchResults([item(), blocked]);

    expect(state.destination.items).toEqual([item()]);

    const after = searchReducer(state, { type: 'destinationSelected', item: blocked });
    expect(after.destination.selected).toBeNull();
  });

  it('is "empty" only when nothing is listed and no page follows', () => {
    const blocked = item({ navigable: false });

    expect(withSearchResults([blocked], meta(0, 1)).destination.status).toBe('empty');
    expect(withSearchResults([blocked], meta(0, 2)).destination.status).toBe('results');
    expect(withSearchResults([], meta(0, 0)).destination.status).toBe('empty');
  });
});

describe('late responses', () => {
  it('ignores a response whose request was replaced by a newer query', () => {
    const state = run([
      { type: 'queryChanged', text: 'hid', requestId: 1 },
      { type: 'searchRequested', requestId: 2, nextPage: false },
      { type: 'queryChanged', text: 'hidra', requestId: 3 },
      { type: 'searchLoaded', requestId: 2, result: resultPage([item()]) },
    ]);

    expect(state.destination.items).toEqual([]);
    expect(state.destination.query).toBe('hidra');
  });

  it('ignores responses that arrive after the space changed', () => {
    const state = run([
      { type: 'originsRequested', requestId: 1 },
      { type: 'spaceChanged', spaceId: SPACE_B },
      { type: 'originsLoaded', requestId: 1, result: pointPage([point()]) },
    ]);

    expect(state.origins.items).toEqual([]);
  });
});

describe('failures and retry', () => {
  it('a failed first page is retried as the first page', () => {
    const failed = run([
      { type: 'queryChanged', text: 'hidra', requestId: 1 },
      { type: 'searchRequested', requestId: 2, nextPage: false },
      { type: 'searchFailed', requestId: 2 },
    ]);

    expect(failed.destination.status).toBe('error');
    expect(failed.destination.errorOnNextPage).toBe(false);
    expect(nextPageToLoad(failed)).toBeNull();

    const retried = run(
      [
        { type: 'searchRequested', requestId: 3, nextPage: false },
        { type: 'searchLoaded', requestId: 3, result: resultPage([item()]) },
      ],
      failed,
    );
    expect(retried.destination.status).toBe('results');
  });

  it('a failed following page keeps the loaded items and retries only that page', () => {
    const first = item();
    const second = item({ id: ITEM_ID.replace(/3/g, '6'), placeId: PLACE_ID.replace(/4/g, '7') });
    const loaded = withSearchResults([first], meta(0, 2));
    expect(nextPageToLoad(loaded)).toBe(1);

    const failed = run(
      [
        { type: 'searchRequested', requestId: 4, nextPage: true },
        { type: 'searchFailed', requestId: 4 },
      ],
      loaded,
    );
    expect(failed.destination.status).toBe('error');
    expect(failed.destination.errorOnNextPage).toBe(true);
    expect(failed.destination.items).toEqual([first]);
    expect(nextPageToLoad(failed)).toBe(1);

    const retried = run(
      [
        { type: 'searchRequested', requestId: 5, nextPage: true },
        { type: 'searchLoaded', requestId: 5, result: resultPage([second], meta(1, 2)) },
      ],
      failed,
    );
    expect(retried.destination.items).toEqual([first, second]);
    expect(retried.destination.status).toBe('results');
    expect(nextPageToLoad(retried)).toBeNull();
  });

  it('does not duplicate a page delivered twice', () => {
    const second = item({ id: ITEM_ID.replace(/3/g, '6') });
    const loaded = withSearchResults([item()], meta(0, 3));
    const twice = run(
      [
        { type: 'searchRequested', requestId: 4, nextPage: true },
        { type: 'searchLoaded', requestId: 4, result: resultPage([second], meta(1, 3)) },
        { type: 'searchLoaded', requestId: 4, result: resultPage([second], meta(1, 3)) },
      ],
      loaded,
    );

    expect(twice.destination.items).toHaveLength(2);
    expect(twice.destination.page?.page).toBe(1);
  });

  it('does not request a following page while one is loading', () => {
    const loading = run(
      [{ type: 'searchRequested', requestId: 4, nextPage: true }],
      withSearchResults([item()], meta(0, 3)),
    );

    expect(nextPageToLoad(loading)).toBeNull();
    expect(searchReducer(loading, { type: 'searchRequested', requestId: 5, nextPage: true })).toBe(
      loading,
    );
  });
});
