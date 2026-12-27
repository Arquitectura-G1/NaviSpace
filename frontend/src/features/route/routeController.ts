import type { RouteSelection } from '../search/types';
import { RouteRequestRejectedError } from './httpRouteClient';
import { buildRouteRequest, canCalculate, type RouteAction, type RouteState } from './routeState';
import type { RouteClient, Uuid } from './types';

export interface RouteControllerDeps {
  readonly getState: () => RouteState;
  readonly dispatch: (action: RouteAction) => void;
  readonly getClient: () => RouteClient;
}

export interface RouteController {
  setSpace(spaceId: Uuid | null): void;
  setSelection(selection: RouteSelection): void;
  setAvoidSteps(avoidSteps: boolean): void;
  calculate(): void;
  /** Same as `calculate`: after a failure the selection is still valid, so it asks again. */
  retry(): void;
  /** Aborts anything in flight; call on unmount. */
  stop(): void;
}

export function createRouteController({
  getState,
  dispatch,
  getClient,
}: RouteControllerDeps): RouteController {
  // Monotonic, never reset: every request and every invalidation gets a new id.
  let requestCounter = 0;
  // Set synchronously so a second click before the next render cannot start a second request.
  let inFlight: AbortController | null = null;

  function invalidate(): number {
    inFlight?.abort();
    inFlight = null;
    requestCounter += 1;
    return requestCounter;
  }

  function calculate(): void {
    const state = getState();
    if (inFlight !== null || !canCalculate(state)) {
      return;
    }
    const request = buildRouteRequest(state);
    if (state.spaceId === null || request === null) {
      return;
    }

    requestCounter += 1;
    const requestId = requestCounter;
    const controller = new AbortController();
    inFlight = controller;
    dispatch({ type: 'calculateStarted', requestId });

    getClient()
      .calculateRoute({ spaceId: state.spaceId, request, signal: controller.signal })
      .then(
        (result) => {
          if (!controller.signal.aborted) {
            dispatch({ type: 'calculateSucceeded', requestId, result });
          }
        },
        (error: unknown) => {
          if (controller.signal.aborted) {
            return;
          }
          dispatch(
            error instanceof RouteRequestRejectedError
              ? { type: 'calculateRejected', requestId }
              : { type: 'calculateFailed', requestId },
          );
        },
      )
      .finally(() => {
        if (inFlight === controller) {
          inFlight = null;
        }
      });
  }

  return {
    setSpace(spaceId) {
      if (spaceId === getState().spaceId) {
        return;
      }
      dispatch({ type: 'spaceChanged', spaceId, requestId: invalidate() });
    },

    setSelection(selection) {
      const current = getState().selection;
      if (
        selection.originPointId === current.originPointId &&
        selection.destinationPlaceId === current.destinationPlaceId
      ) {
        return;
      }
      dispatch({ type: 'selectionChanged', selection, requestId: invalidate() });
    },

    setAvoidSteps(avoidSteps) {
      if (avoidSteps === getState().avoidSteps) {
        return;
      }
      dispatch({ type: 'avoidStepsChanged', avoidSteps, requestId: invalidate() });
    },

    calculate,
    retry: calculate,

    stop() {
      inFlight?.abort();
      inFlight = null;
    },
  };
}
