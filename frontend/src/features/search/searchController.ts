import { hasNextPage, nextPageToLoad, type SearchAction, type SearchState } from './searchState';
import { MAX_PAGE_SIZE, type RouteSelection, type SearchClient, type Uuid } from './types';

export const ORIGINS_PAGE_SIZE = MAX_PAGE_SIZE;
export const RESULTS_PAGE_SIZE = 20;

export interface SearchControllerDeps {
  readonly getState: () => SearchState;
  readonly dispatch: (action: SearchAction) => void;
  readonly getClient: () => SearchClient;
}

export interface SearchController {
  /** New space: reset, cancel pending searches and load its first origin page. */
  start(spaceId: Uuid | null): void;
  /** Cancel everything in flight. */
  stop(): void;
  /** Load the next origin page while the list is incomplete. */
  continueOrigins(): void;
  setQuery(text: string): void;
  loadMore(): void;
  retry(): void;
  retryOrigins(): void;
}

export function createSearchController({ getState, dispatch, getClient }: SearchControllerDeps): SearchController {
  // Monotonic and never reset, not even across spaces (see SearchAction in searchState.ts).
  let requestCounter = 0;
  let originsAbort: AbortController | null = null;
  let searchAbort: AbortController | null = null;

  function loadOrigins(spaceId: Uuid, page: number): void {
    originsAbort?.abort();
    const controller = new AbortController();
    originsAbort = controller;
    const requestId = ++requestCounter;
    dispatch({ type: 'originsRequested', requestId });
    getClient()
      .listOriginPoints({ spaceId, page, size: ORIGINS_PAGE_SIZE, signal: controller.signal })
      .then((result) => dispatch({ type: 'originsLoaded', requestId, result }))
      .catch(() => {
        if (!controller.signal.aborted) dispatch({ type: 'originsFailed', requestId });
      });
  }

  function fetchResults(query: string, page: number, nextPage: boolean): void {
    const { spaceId } = getState();
    const q = query.trim();
    if (spaceId === null || q === '') return; // never query with an empty q
    searchAbort?.abort();
    const controller = new AbortController();
    searchAbort = controller;
    const requestId = ++requestCounter;
    dispatch({ type: 'searchRequested', requestId, nextPage });
    getClient()
      .searchPlaces({ spaceId, q, page, size: RESULTS_PAGE_SIZE, signal: controller.signal })
      .then((result) => dispatch({ type: 'searchLoaded', requestId, result }))
      .catch(() => {
        if (!controller.signal.aborted) dispatch({ type: 'searchFailed', requestId });
      });
  }

  function loadMore(): void {
    const page = nextPageToLoad(getState());
    if (page !== null) fetchResults(getState().destination.query, page, true);
  }

  return {
    start(spaceId) {
      dispatch({ type: 'spaceChanged', spaceId });
      searchAbort?.abort();
      if (spaceId !== null) loadOrigins(spaceId, 0);
    },
    stop() {
      originsAbort?.abort();
      searchAbort?.abort();
    },
    continueOrigins() {
      const { spaceId, origins } = getState();
      if (spaceId !== null && origins.status === 'ready' && origins.page !== null && hasNextPage(origins.page)) {
        loadOrigins(spaceId, origins.page.page + 1);
      }
    },
    setQuery(text) {
      if (text === getState().destination.query) return;
      searchAbort?.abort();
      dispatch({ type: 'queryChanged', text, requestId: ++requestCounter });
      fetchResults(text, 0, false);
    },
    loadMore,
    // Failed following page: ask for that page only. Failed first page: start over.
    retry() {
      const { destination } = getState();
      if (destination.status !== 'error') return;
      if (destination.errorOnNextPage) loadMore();
      else fetchResults(destination.query, 0, false);
    },
    retryOrigins() {
      const { spaceId, origins } = getState();
      if (spaceId !== null && origins.status === 'error') {
        loadOrigins(spaceId, origins.page === null ? 0 : origins.page.page + 1);
      }
    },
  };
}

/** Calls the callback only when the pair changes; the starting pair null/null is not emitted. */
export function createSelectionEmitter(
  getCallback: () => ((selection: RouteSelection) => void) | undefined,
): (selection: RouteSelection) => void {
  let last: RouteSelection = { originPointId: null, destinationPlaceId: null };
  return (selection) => {
    if (last.originPointId === selection.originPointId && last.destinationPlaceId === selection.destinationPlaceId) {
      return;
    }
    last = selection;
    getCallback()?.(selection);
  };
}
