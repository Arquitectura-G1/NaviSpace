import { describe, expect, it } from 'vitest';
import {
  createSearchController,
  createSelectionEmitter,
  ORIGINS_PAGE_SIZE,
  RESULTS_PAGE_SIZE,
} from './searchController';
import { createInitialState, searchReducer, selectRouteSelection, type SearchAction } from './searchState';
import type {
  ListOriginPointsParams,
  PageMeta,
  PointPage,
  PointSummary,
  RouteSelection,
  SearchClient,
  SearchItem,
  SearchPlacesParams,
  SearchResultPage,
  Uuid,
} from './types';

// Test data only. Every UUID differs on purpose so id and placeId cannot be mixed up.
const SPACE_A = '11111111-1111-4111-8111-111111111111';
const SPACE_B = '11111111-1111-4111-8111-222222222222';
const POINT_ID = '22222222-2222-4222-8222-222222222222';
const POINT_ID_2 = '22222222-2222-4222-8222-333333333333';
const ITEM_ID = '33333333-3333-4333-8333-333333333333';
const ITEM_ID_2 = '33333333-3333-4333-8333-444444444444';
const PLACE_ID = '44444444-4444-4444-8444-444444444444';

const meta = (page: number, totalPages: number): PageMeta => ({ page, size: 2, totalElements: totalPages * 2, totalPages });
const point = (id: Uuid = POINT_ID): PointSummary => ({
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
const resultPage = (items: SearchItem[], page = meta(0, 1)): SearchResultPage => ({ items, page, promotions: [] });

interface Deferred<T> {
  readonly promise: Promise<T>;
  readonly resolve: (value: T) => void;
  readonly reject: (reason: unknown) => void;
}
function deferred<T>(): Deferred<T> {
  let resolve!: (value: T) => void;
  let reject!: (reason: unknown) => void;
  const promise = new Promise<T>((res, rej) => {
    resolve = res;
    reject = rej;
  });
  return { promise, resolve, reject };
}

const flush = () => new Promise<void>((resolve) => setTimeout(resolve, 0));

/** Real reducer, fake client whose replies the test settles by hand and in any order. */
function setup() {
  const originCalls: ListOriginPointsParams[] = [];
  const originReplies: Deferred<PointPage>[] = [];
  const searchCalls: SearchPlacesParams[] = [];
  const searchReplies: Deferred<SearchResultPage>[] = [];
  const client: SearchClient = {
    listOriginPoints: (params) => {
      originCalls.push(params);
      const reply = deferred<PointPage>();
      originReplies.push(reply);
      return reply.promise;
    },
    searchPlaces: (params) => {
      searchCalls.push(params);
      const reply = deferred<SearchResultPage>();
      searchReplies.push(reply);
      return reply.promise;
    },
  };
  let state = createInitialState(SPACE_A);
  const dispatch = (action: SearchAction) => {
    state = searchReducer(state, action);
  };
  const controller = createSearchController({ getState: () => state, dispatch, getClient: () => client });
  return { controller, dispatch, getState: () => state, originCalls, originReplies, searchCalls, searchReplies };
}

describe('origins', () => {
  it('start loads the first origin page with the maximum page size', async () => {
    const s = setup();
    s.controller.start(SPACE_A);

    expect(s.originCalls).toHaveLength(1);
    expect(s.originCalls[0]).toMatchObject({ spaceId: SPACE_A, page: 0, size: ORIGINS_PAGE_SIZE });

    s.originReplies[0].resolve(pointPage([point()]));
    await flush();

    expect(s.getState().origins.status).toBe('ready');
    expect(s.getState().origins.items).toEqual([point()]);
  });

  it('keeps loading the following pages until the list is complete', async () => {
    const s = setup();
    s.controller.start(SPACE_A);
    s.originReplies[0].resolve(pointPage([point(POINT_ID)], meta(0, 2)));
    await flush();

    s.controller.continueOrigins();
    expect(s.originCalls.map((call) => call.page)).toEqual([0, 1]);

    s.originReplies[1].resolve(pointPage([point(POINT_ID_2)], meta(1, 2)));
    await flush();
    expect(s.getState().origins.items.map((p) => p.id)).toEqual([POINT_ID, POINT_ID_2]);

    s.controller.continueOrigins();
    expect(s.originCalls).toHaveLength(2);
  });

  it('a failed page keeps the loaded origins and the retry asks only for that page', async () => {
    const s = setup();
    s.controller.start(SPACE_A);
    s.originReplies[0].resolve(pointPage([point(POINT_ID)], meta(0, 2)));
    await flush();
    s.controller.continueOrigins();
    s.originReplies[1].reject(new Error('boom'));
    await flush();

    expect(s.getState().origins.status).toBe('error');
    expect(s.getState().origins.items).toHaveLength(1);

    s.controller.retryOrigins();
    expect(s.originCalls.map((call) => call.page)).toEqual([0, 1, 1]);
  });

  it('ignores origins that arrive late from the previous space', async () => {
    const s = setup();
    s.controller.start(SPACE_A);
    s.controller.start(SPACE_B);

    s.originReplies[1].resolve(pointPage([point(POINT_ID_2)]));
    s.originReplies[0].resolve(pointPage([point(POINT_ID)])); // late, from space A
    await flush();

    expect(s.getState().spaceId).toBe(SPACE_B);
    expect(s.getState().origins.items.map((p) => p.id)).toEqual([POINT_ID_2]);
  });
});

describe('search', () => {
  it('does not call the client for a blank query', () => {
    const s = setup();
    s.controller.setQuery('   ');

    expect(s.searchCalls).toHaveLength(0);
    expect(s.getState().destination.status).toBe('idle');
  });

  it('trims the query and requests the first page', () => {
    const s = setup();
    s.controller.setQuery('  hidra ');

    expect(s.searchCalls[0]).toMatchObject({ spaceId: SPACE_A, q: 'hidra', page: 0, size: RESULTS_PAGE_SIZE });
  });

  it('a newer query aborts the previous request and ignores its late response', async () => {
    const s = setup();
    s.controller.setQuery('hid');
    s.controller.setQuery('hidra');

    expect(s.searchCalls[0].signal?.aborted).toBe(true);
    expect(s.searchCalls[1].signal?.aborted).toBe(false);

    s.searchReplies[1].resolve(resultPage([item()]));
    s.searchReplies[0].resolve(resultPage([item({ id: ITEM_ID_2, name: 'Bodega' })])); // late
    await flush();

    expect(s.getState().destination.items.map((i) => i.id)).toEqual([ITEM_ID]);
  });

  it('an aborted request that rejects does not mark an error', async () => {
    const s = setup();
    s.controller.setQuery('hid');
    s.controller.setQuery('hidra');

    s.searchReplies[0].reject(new Error('aborted'));
    await flush();

    expect(s.getState().destination.status).toBe('loading');
  });

  it('a failed first page is retried from page 0', async () => {
    const s = setup();
    s.controller.setQuery('hidra');
    s.searchReplies[0].reject(new Error('boom'));
    await flush();
    expect(s.getState().destination.status).toBe('error');

    s.controller.retry();

    expect(s.searchCalls.map((call) => call.page)).toEqual([0, 0]);
    expect(s.searchCalls[1].q).toBe('hidra');
  });

  it('a failed following page is retried alone, without repeating or restarting', async () => {
    const s = setup();
    s.controller.setQuery('hidra');
    s.searchReplies[0].resolve(resultPage([item()], meta(0, 2)));
    await flush();

    s.controller.loadMore();
    s.searchReplies[1].reject(new Error('boom'));
    await flush();
    expect(s.getState().destination.errorOnNextPage).toBe(true);
    expect(s.getState().destination.items).toHaveLength(1);

    s.controller.retry();
    expect(s.searchCalls.map((call) => call.page)).toEqual([0, 1, 1]);

    s.searchReplies[2].resolve(resultPage([item({ id: ITEM_ID_2, name: 'Bodega' })], meta(1, 2)));
    await flush();
    expect(s.getState().destination.items.map((i) => i.id)).toEqual([ITEM_ID, ITEM_ID_2]);
  });

  it('does not request another page while one is loading', async () => {
    const s = setup();
    s.controller.setQuery('hidra');
    s.searchReplies[0].resolve(resultPage([item()], meta(0, 3)));
    await flush();

    s.controller.loadMore();
    s.controller.loadMore();

    expect(s.searchCalls.map((call) => call.page)).toEqual([0, 1]);
  });
});

describe('lifecycle', () => {
  it('a new space aborts the pending search and reloads origins for that space', () => {
    const s = setup();
    s.controller.setQuery('hidra');

    s.controller.start(SPACE_B);

    expect(s.searchCalls[0].signal?.aborted).toBe(true);
    expect(s.originCalls.at(-1)).toMatchObject({ spaceId: SPACE_B, page: 0 });
    expect(s.getState().spaceId).toBe(SPACE_B);
    expect(s.getState().destination.query).toBe('');
  });

  it('stop aborts everything in flight', () => {
    const s = setup();
    s.controller.start(SPACE_A);
    s.controller.setQuery('hidra');

    s.controller.stop();

    expect(s.originCalls[0].signal?.aborted).toBe(true);
    expect(s.searchCalls[0].signal?.aborted).toBe(true);
  });
});

describe('selection emitter', () => {
  it('emits null on the side that goes missing or invalid, and never repeats a pair', async () => {
    const s = setup();
    const emitted: RouteSelection[] = [];
    const emit = createSelectionEmitter(() => (selection) => emitted.push(selection));
    const sync = () => emit(selectRouteSelection(s.getState()));

    s.controller.start(SPACE_A);
    s.originReplies[0].resolve(pointPage([point()]));
    await flush();
    sync();
    expect(emitted).toEqual([]); // still null/null: nothing to announce

    s.dispatch({ type: 'originSelected', pointId: POINT_ID });
    sync();
    sync(); // same pair again

    s.controller.setQuery('hidra');
    s.searchReplies[0].resolve(resultPage([item()]));
    await flush();
    s.dispatch({ type: 'destinationSelected', item: item() });
    sync();

    s.controller.setQuery('hidr'); // editing invalidates only the destination
    sync();

    s.controller.start(SPACE_B); // a new space invalidates both
    sync();

    expect(emitted).toEqual([
      { originPointId: POINT_ID, destinationPlaceId: null },
      { originPointId: POINT_ID, destinationPlaceId: PLACE_ID },
      { originPointId: POINT_ID, destinationPlaceId: null },
      { originPointId: null, destinationPlaceId: null },
    ]);
  });
});
