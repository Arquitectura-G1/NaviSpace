import type { RouteFeatureCollection } from '../map/types';
import type { RouteSelection } from '../search/types';
import type {
  MobilityCode,
  RouteAlreadyThere,
  RouteFound,
  RouteRequest,
  RouteResult,
  RouteUnavailable,
  Uuid,
} from './types';

/** What the screen shows about the calculation. One result at a time, never a stale one. */
export type RouteOutcome =
  | { readonly phase: 'idle' }
  | { readonly phase: 'loading' }
  | { readonly phase: 'found'; readonly result: RouteFound }
  | { readonly phase: 'alreadyAtDestination'; readonly result: RouteAlreadyThere }
  | { readonly phase: 'noRoute'; readonly result: RouteUnavailable }
  /** HTTP 422: the selection is not valid, the user can correct it. */
  | { readonly phase: 'rejected' }
  /** Connection or server problem: the user can retry. */
  | { readonly phase: 'networkError' };

export interface RouteState {
  readonly spaceId: Uuid | null;
  readonly selection: RouteSelection;
  /** "Sin escalones" preference: sends ["STEP_FREE"]. */
  readonly avoidSteps: boolean;
  /** Id of the latest request or invalidation; answers from any other id are dropped. */
  readonly requestId: number;
  readonly outcome: RouteOutcome;
}

export type RouteAction =
  | { readonly type: 'spaceChanged'; readonly spaceId: Uuid | null; readonly requestId: number }
  | { readonly type: 'selectionChanged'; readonly selection: RouteSelection; readonly requestId: number }
  | { readonly type: 'avoidStepsChanged'; readonly avoidSteps: boolean; readonly requestId: number }
  | { readonly type: 'calculateStarted'; readonly requestId: number }
  | { readonly type: 'calculateSucceeded'; readonly requestId: number; readonly result: RouteResult }
  | { readonly type: 'calculateRejected'; readonly requestId: number }
  | { readonly type: 'calculateFailed'; readonly requestId: number };

const EMPTY_SELECTION: RouteSelection = { originPointId: null, destinationPlaceId: null };

export function createInitialState(spaceId: Uuid | null): RouteState {
  return {
    spaceId,
    selection: EMPTY_SELECTION,
    avoidSteps: false,
    requestId: 0,
    outcome: { phase: 'idle' },
  };
}

/** The button is active only with both selections, a space and no request in flight. */
export function canCalculate(state: RouteState): boolean {
  return (
    state.spaceId !== null &&
    state.selection.originPointId !== null &&
    state.selection.destinationPlaceId !== null &&
    state.outcome.phase !== 'loading'
  );
}

/** Builds the request body for the current selection, or null while it is incomplete. */
export function buildRouteRequest(state: RouteState): RouteRequest | null {
  const { originPointId, destinationPlaceId } = state.selection;
  if (originPointId === null || destinationPlaceId === null) {
    return null;
  }
  const mobilityCodes: readonly MobilityCode[] = state.avoidSteps ? ['STEP_FREE'] : [];
  return { originPointId, destinationPlaceId, mobilityCodes };
}

/** Only a found route is drawn; every other outcome clears the line. */
export function selectRouteGeometry(state: RouteState): RouteFeatureCollection | null {
  return state.outcome.phase === 'found' ? state.outcome.result.geometry : null;
}

function outcomeFor(result: RouteResult): RouteOutcome {
  switch (result.status) {
    case 'ROUTE_FOUND':
      return { phase: 'found', result };
    case 'ALREADY_AT_DESTINATION':
      return { phase: 'alreadyAtDestination', result };
    case 'NO_ROUTE':
      return { phase: 'noRoute', result };
  }
}

export function routeReducer(state: RouteState, action: RouteAction): RouteState {
  switch (action.type) {
    case 'spaceChanged':
      if (action.spaceId === state.spaceId) {
        return state;
      }
      // A new space invalidates the selection and any result or request of the old one.
      return {
        ...createInitialState(action.spaceId),
        avoidSteps: state.avoidSteps,
        requestId: action.requestId,
      };

    case 'selectionChanged':
      if (
        action.selection.originPointId === state.selection.originPointId &&
        action.selection.destinationPlaceId === state.selection.destinationPlaceId
      ) {
        return state;
      }
      return {
        ...state,
        selection: action.selection,
        requestId: action.requestId,
        outcome: { phase: 'idle' },
      };

    case 'avoidStepsChanged':
      if (action.avoidSteps === state.avoidSteps) {
        return state;
      }
      return {
        ...state,
        avoidSteps: action.avoidSteps,
        requestId: action.requestId,
        outcome: { phase: 'idle' },
      };

    case 'calculateStarted':
      if (!canCalculate(state)) {
        return state;
      }
      return { ...state, requestId: action.requestId, outcome: { phase: 'loading' } };

    case 'calculateSucceeded':
    case 'calculateRejected':
    case 'calculateFailed': {
      // Late answers (older request, or the selection changed meanwhile) are dropped.
      if (action.requestId !== state.requestId || state.outcome.phase !== 'loading') {
        return state;
      }
      if (action.type === 'calculateSucceeded') {
        return { ...state, outcome: outcomeFor(action.result) };
      }
      return {
        ...state,
        outcome: { phase: action.type === 'calculateRejected' ? 'rejected' : 'networkError' },
      };
    }
  }
}
