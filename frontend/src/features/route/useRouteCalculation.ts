import { useEffect, useReducer, useRef, useState } from 'react';
import { createRouteController } from './routeController';
import {
  canCalculate,
  createInitialState,
  routeReducer,
  selectRouteGeometry,
  type RouteState,
} from './routeState';
import type { RouteClient, Uuid } from './types';

export interface UseRouteCalculationOptions {
  readonly spaceId: Uuid | null;
  readonly client: RouteClient;
}

export function useRouteCalculation({ spaceId, client }: UseRouteCalculationOptions) {
  const [state, dispatch] = useReducer(routeReducer, spaceId, createInitialState);

  // Latest values for the controller, so its handlers stay stable and never read a stale render.
  const stateRef = useRef<RouteState>(state);
  stateRef.current = state;
  const clientRef = useRef(client);
  useEffect(() => {
    clientRef.current = client;
  });

  const [controller] = useState(() =>
    createRouteController({
      getState: () => stateRef.current,
      dispatch,
      getClient: () => clientRef.current,
    }),
  );

  useEffect(() => {
    controller.setSpace(spaceId);
  }, [controller, spaceId]);

  useEffect(() => () => controller.stop(), [controller]);

  return {
    state,
    canCalculate: canCalculate(state),
    /** Geometry for CampusMap: null unless a route was found for the current selection. */
    routeGeometry: selectRouteGeometry(state),
    onSelectionChange: controller.setSelection,
    setAvoidSteps: controller.setAvoidSteps,
    calculate: controller.calculate,
    retry: controller.retry,
  };
}
