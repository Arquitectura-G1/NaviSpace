import type {
  PageMeta,
  PointPage,
  PointSummary,
  PromotionPublic,
  RouteSelection,
  SearchItem,
  SearchResultPage,
  Uuid,
} from './types';

export type OriginsStatus = 'idle' | 'loading' | 'error' | 'ready';
export type DestinationStatus = 'idle' | 'loading' | 'empty' | 'error' | 'results';

export interface OriginsState {
  readonly status: OriginsStatus;
  readonly items: readonly PointSummary[];
  readonly page: PageMeta | null; // last page successfully loaded
  readonly requestId: number;
}

export interface DestinationState {
  readonly query: string; // text as typed (not trimmed)
  readonly status: DestinationStatus;
  readonly items: readonly SearchItem[]; // only navigable results
  readonly page: PageMeta | null; // last page successfully loaded
  readonly promotions: readonly PromotionPublic[];
  readonly loadingMore: boolean;
  /** True when the last failure was a following page; the loaded items stay visible. */
  readonly errorOnNextPage: boolean;
  readonly requestId: number;
  readonly selected: SearchItem | null;
}

export interface SearchState {
  readonly spaceId: Uuid | null;
  readonly origins: OriginsState;
  readonly originPointId: Uuid | null;
  readonly destination: DestinationState;
}

/*
 * requestId comes from a monotonic counter owned by the caller and is never reused,
 * not even across spaces. A response is applied only if its requestId is the latest
 * one stored; any older response is ignored.
 */
export type SearchAction =
  | { type: 'spaceChanged'; spaceId: Uuid | null }
  | { type: 'originsRequested'; requestId: number }
  | { type: 'originsLoaded'; requestId: number; result: PointPage }
  | { type: 'originsFailed'; requestId: number }
  | { type: 'originSelected'; pointId: Uuid | null }
  | { type: 'queryChanged'; text: string; requestId: number }
  | { type: 'searchRequested'; requestId: number; nextPage: boolean }
  | { type: 'searchLoaded'; requestId: number; result: SearchResultPage }
  | { type: 'searchFailed'; requestId: number }
  | { type: 'destinationSelected'; item: SearchItem };

const emptyDestination: DestinationState = {
  query: '',
  status: 'idle',
  items: [],
  page: null,
  promotions: [],
  loadingMore: false,
  errorOnNextPage: false,
  requestId: 0,
  selected: null,
};

const emptyOrigins: OriginsState = { status: 'idle', items: [], page: null, requestId: 0 };

export function createInitialState(spaceId: Uuid | null = null): SearchState {
  return { spaceId, origins: emptyOrigins, originPointId: null, destination: emptyDestination };
}

export function hasNextPage(page: PageMeta | null): boolean {
  return page !== null && page.page + 1 < page.totalPages;
}

/**
 * Index of the following results page to request, or null when there is none or one
 * is already in flight. After a failed following page it returns that same page again,
 * so a retry neither restarts the search nor repeats loaded pages.
 */
export function nextPageToLoad(state: SearchState): number | null {
  const { page, loadingMore } = state.destination;
  if (loadingMore || page === null || !hasNextPage(page)) return null;
  return page.page + 1;
}

/** Output for NAVI-16: PointSummary.id and SearchItem.placeId, null while missing. */
export function selectRouteSelection(state: SearchState): RouteSelection {
  return {
    originPointId: state.originPointId,
    destinationPlaceId: state.destination.selected?.placeId ?? null,
  };
}

function isExpectedPage(loaded: PageMeta, last: PageMeta | null): boolean {
  return loaded.page === 0 || loaded.page === (last?.page ?? -1) + 1;
}

export function searchReducer(state: SearchState, action: SearchAction): SearchState {
  switch (action.type) {
    case 'spaceChanged':
      // Changing the space clears both selections and everything fetched for the old one.
      return action.spaceId === state.spaceId ? state : createInitialState(action.spaceId);

    case 'originsRequested':
      return {
        ...state,
        origins: { ...state.origins, status: 'loading', requestId: action.requestId },
      };

    case 'originsLoaded': {
      if (action.requestId !== state.origins.requestId) return state;
      const { items, page } = action.result;
      if (!isExpectedPage(page, state.origins.page)) return state;
      return {
        ...state,
        origins: {
          ...state.origins,
          status: 'ready',
          items: page.page === 0 ? items : [...state.origins.items, ...items],
          page,
        },
      };
    }

    case 'originsFailed':
      if (action.requestId !== state.origins.requestId) return state;
      return { ...state, origins: { ...state.origins, status: 'error' } };

    case 'originSelected': {
      const known = state.origins.items.some((point) => point.id === action.pointId);
      return { ...state, originPointId: known ? action.pointId : null };
    }

    case 'queryChanged': {
      if (action.text === state.destination.query) return state;
      // Editing the text drops only the destination: results, selection and in-flight
      // requests. originPointId is kept.
      return {
        ...state,
        destination: { ...emptyDestination, query: action.text, requestId: action.requestId },
      };
    }

    case 'searchRequested': {
      const { destination } = state;
      if (!action.nextPage) {
        return {
          ...state,
          destination: {
            ...destination,
            status: 'loading',
            loadingMore: false,
            errorOnNextPage: false,
            requestId: action.requestId,
          },
        };
      }
      // Following page: ignored if there is none or one is already loading.
      if (destination.loadingMore || !hasNextPage(destination.page)) return state;
      return {
        ...state,
        destination: {
          ...destination,
          status: 'results',
          loadingMore: true,
          errorOnNextPage: false,
          requestId: action.requestId,
        },
      };
    }

    case 'searchLoaded': {
      const { destination } = state;
      if (action.requestId !== destination.requestId) return state;
      const { page, promotions } = action.result;
      if (!isExpectedPage(page, destination.page)) return state;
      // Results that are not navigable never reach the list.
      const items = action.result.items.filter((item) => item.navigable);
      const merged = page.page === 0 ? items : [...destination.items, ...items];
      return {
        ...state,
        destination: {
          ...destination,
          // Empty only when nothing is listed and no further page could add something.
          status: merged.length === 0 && !hasNextPage(page) ? 'empty' : 'results',
          items: merged,
          page,
          promotions: page.page === 0 ? promotions : destination.promotions,
          loadingMore: false,
          errorOnNextPage: false,
        },
      };
    }

    case 'searchFailed': {
      const { destination } = state;
      if (action.requestId !== destination.requestId) return state;
      return {
        ...state,
        destination: {
          ...destination,
          status: 'error',
          errorOnNextPage: destination.loadingMore,
          loadingMore: false,
        },
      };
    }

    case 'destinationSelected': {
      const { destination } = state;
      const listed = destination.items.some((item) => item.id === action.item.id);
      if (!listed || !action.item.navigable) return state;
      // The input shows the chosen name; editing it later clears the selection.
      return {
        ...state,
        destination: { ...destination, query: action.item.name, selected: action.item },
      };
    }
  }
}
