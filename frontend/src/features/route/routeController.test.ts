import { describe, expect, it, vi } from 'vitest';
import type { RouteFeatureCollection } from '../map/types';
import { RouteNetworkError, RouteRequestRejectedError } from './httpRouteClient';
import { createRouteController } from './routeController';
import {
  canCalculate,
  createInitialState,
  routeReducer,
  selectRouteGeometry,
  type RouteAction,
  type RouteState,
} from './routeState';
import type {
  CalculateRouteParams,
  RouteAlreadyThere,
  RouteClient,
  RouteFound,
  RouteResult,
  RouteUnavailable,
} from './types';

// Test data only: UUIDs are arbitrary and differ per entity on purpose.
const SPACE_ID = '11111111-1111-4111-8111-111111111111';
const OTHER_SPACE_ID = '99999999-9999-4999-8999-999999999999';
const ORIGIN_ID = '22222222-2222-4222-8222-222222222222';
const PLACE_ID = '44444444-4444-4444-8444-444444444444';
const OTHER_PLACE_ID = '77777777-7777-4777-8777-777777777777';
const ACCESS_ID = '55555555-5555-4555-8555-555555555555';

const common = {
  spaceId: SPACE_ID,
  originPointId: ORIGIN_ID,
  destinationPlaceId: PLACE_ID,
  estimated: true,
  calculatedAt: '2026-12-26T12:00:00Z',
  segments: [],
  instructions: [],
} as const;

const line: RouteFeatureCollection = {
  type: 'FeatureCollection',
  features: [
    {
      type: 'Feature',
      geometry: {
        type: 'LineString',
        coordinates: [
          [-78.5, -0.2],
          [-78.51, -0.21],
        ],
      },
      properties: { kind: 'ROUTE_LINE', floorId: null, segmentId: null, toFloorId: null },
    },
  ],
};

const found: RouteFound = {
  ...common,
  status: 'ROUTE_FOUND',
  destinationAccessPointId: ACCESS_ID,
  distanceMeters: 42,
  message: 'Ruta encontrada',
  geometry: line,
};
const alreadyThere: RouteAlreadyThere = {
  ...common,
  status: 'ALREADY_AT_DESTINATION',
  destinationAccessPointId: ACCESS_ID,
  distanceMeters: 0,
  message: 'Ya está',
  geometry: { type: 'FeatureCollection', features: [] },
};
const noRoute: RouteUnavailable = {
  ...common,
  status: 'NO_ROUTE',
  destinationAccessPointId: null,
  distanceMeters: null,
  message: 'Sin conexión',
  geometry: { type: 'FeatureCollection', features: [] },
};

interface Pending {
  readonly params: CalculateRouteParams;
  resolve(result: RouteResult): void;
  reject(error: unknown): void;
}

/**
 * Fake client: every call stays pending until the test settles it, in any order.
 * It ignores the abort signal on purpose, so the controller must discard stale answers itself.
 */
function setup() {
  let state: RouteState = createInitialState(SPACE_ID);
  const pending: Pending[] = [];
  const client: RouteClient = {
    calculateRoute: vi.fn((params: CalculateRouteParams) => {
      return new Promise<RouteResult>((resolve, reject) => {
        pending.push({ params, resolve, reject });
      });
    }),
  };
  const controller = createRouteController({
    getState: () => state,
    dispatch: (action: RouteAction) => {
      state = routeReducer(state, action);
    },
    getClient: () => client,
  });
  return {
    controller,
    client,
    pending,
    getState: () => state,
    select(destinationPlaceId: string | null = PLACE_ID, originPointId: string | null = ORIGIN_ID) {
      controller.setSelection({ originPointId, destinationPlaceId });
    },
  };
}

const flush = () => new Promise<void>((resolve) => setTimeout(resolve, 0));

describe('createRouteController.calculate', () => {
  it('does nothing until both selections are valid', () => {
    const { controller, client, select } = setup();

    controller.calculate();
    select(null);
    controller.calculate();

    expect(client.calculateRoute).not.toHaveBeenCalled();
  });

  it('sends the selection with an empty mobilityCodes list', () => {
    const { controller, pending, select } = setup();
    select();

    controller.calculate();

    expect(pending[0]?.params.spaceId).toBe(SPACE_ID);
    expect(pending[0]?.params.request).toEqual({
      originPointId: ORIGIN_ID,
      destinationPlaceId: PLACE_ID,
      mobilityCodes: [],
    });
  });

  it('sends STEP_FREE when the preference is on', () => {
    const { controller, pending, select } = setup();
    select();
    controller.setAvoidSteps(true);

    controller.calculate();

    expect(pending[0]?.params.request.mobilityCodes).toEqual(['STEP_FREE']);
  });

  it('shows the found route and hands its geometry to the map', async () => {
    const { controller, pending, getState, select } = setup();
    select();
    controller.calculate();

    expect(getState().outcome.phase).toBe('loading');
    pending[0]?.resolve(found);
    await flush();

    expect(getState().outcome.phase).toBe('found');
    expect(selectRouteGeometry(getState())).toBe(line);
  });

  it.each([
    ['ALREADY_AT_DESTINATION', alreadyThere, 'alreadyAtDestination'],
    ['NO_ROUTE', noRoute, 'noRoute'],
  ] as const)('%s leaves no line on the map', async (_status, result, phase) => {
    const { controller, pending, getState, select } = setup();
    select();
    controller.calculate();

    pending[0]?.resolve(result);
    await flush();

    expect(getState().outcome.phase).toBe(phase);
    expect(selectRouteGeometry(getState())).toBeNull();
  });

  it('reports a 422 as a rejection the user can correct', async () => {
    const { controller, pending, getState, select } = setup();
    select();
    controller.calculate();

    pending[0]?.reject(new RouteRequestRejectedError(null));
    await flush();

    expect(getState().outcome.phase).toBe('rejected');
    expect(selectRouteGeometry(getState())).toBeNull();
  });

  it('reports a connection failure as a retryable error', async () => {
    const { controller, pending, getState, select } = setup();
    select();
    controller.calculate();

    pending[0]?.reject(new RouteNetworkError(null));
    await flush();

    expect(getState().outcome.phase).toBe('networkError');
    expect(selectRouteGeometry(getState())).toBeNull();
  });

  it('treats an unexpected error as a retryable failure', async () => {
    const { controller, pending, getState, select } = setup();
    select();
    controller.calculate();

    pending[0]?.reject(new Error('boom'));
    await flush();

    expect(getState().outcome.phase).toBe('networkError');
  });

  it('retries after a failure with the same selection and can then succeed', async () => {
    const { controller, client, pending, getState, select } = setup();
    select();
    controller.calculate();
    pending[0]?.reject(new RouteNetworkError(503));
    await flush();

    controller.retry();
    pending[1]?.resolve(found);
    await flush();

    expect(client.calculateRoute).toHaveBeenCalledTimes(2);
    expect(pending[1]?.params.request).toEqual(pending[0]?.params.request);
    expect(getState().outcome.phase).toBe('found');
  });
});

describe('createRouteController: double click', () => {
  it('sends a single request when the button is clicked twice in a row', () => {
    const { controller, client, select } = setup();
    select();

    controller.calculate();
    controller.calculate();

    expect(client.calculateRoute).toHaveBeenCalledTimes(1);
  });

  it('disables the button while the request is in flight and re-enables it afterwards', async () => {
    const { controller, pending, getState, select } = setup();
    select();

    controller.calculate();
    expect(canCalculate(getState())).toBe(false);

    pending[0]?.resolve(found);
    await flush();
    expect(canCalculate(getState())).toBe(true);
  });

  it('allows a new request right after the previous one finished', async () => {
    const { controller, client, pending, select } = setup();
    select();
    controller.calculate();
    pending[0]?.resolve(found);
    await flush();

    controller.calculate();

    expect(client.calculateRoute).toHaveBeenCalledTimes(2);
  });
});

describe('createRouteController: stale results', () => {
  it('aborts the request and drops its answer when the destination changes during the load', async () => {
    const { controller, pending, getState, select } = setup();
    select();
    controller.calculate();

    select(OTHER_PLACE_ID);
    pending[0]?.resolve(found);
    await flush();

    expect(pending[0]?.params.signal?.aborted).toBe(true);
    expect(getState().outcome.phase).toBe('idle');
    expect(selectRouteGeometry(getState())).toBeNull();
  });

  it('keeps only the answer of the new destination when both are pending', async () => {
    const { controller, pending, getState, select } = setup();
    select();
    controller.calculate();
    select(OTHER_PLACE_ID);
    controller.calculate();

    // The old answer arrives last and must not overwrite the new one.
    pending[1]?.resolve(noRoute);
    pending[0]?.resolve(found);
    await flush();

    expect(getState().outcome.phase).toBe('noRoute');
    expect(selectRouteGeometry(getState())).toBeNull();
  });

  it('drops a late failure of an invalidated request', async () => {
    const { controller, pending, getState, select } = setup();
    select();
    controller.calculate();
    select(OTHER_PLACE_ID);

    pending[0]?.reject(new RouteNetworkError(null));
    await flush();

    expect(getState().outcome.phase).toBe('idle');
  });

  it('clears a shown route as soon as the destination changes', async () => {
    const { controller, pending, getState, select } = setup();
    select();
    controller.calculate();
    pending[0]?.resolve(found);
    await flush();

    select(OTHER_PLACE_ID);

    expect(selectRouteGeometry(getState())).toBeNull();
    expect(getState().outcome.phase).toBe('idle');
  });

  it('clears the route and drops the pending answer when the space changes', async () => {
    const { controller, pending, getState, select } = setup();
    select();
    controller.calculate();

    controller.setSpace(OTHER_SPACE_ID);
    pending[0]?.resolve(found);
    await flush();

    expect(getState().spaceId).toBe(OTHER_SPACE_ID);
    expect(getState().selection).toEqual({ originPointId: null, destinationPlaceId: null });
    expect(selectRouteGeometry(getState())).toBeNull();
  });

  it('clears the result when the step-free preference changes', async () => {
    const { controller, pending, getState, select } = setup();
    select();
    controller.calculate();
    pending[0]?.resolve(found);
    await flush();

    controller.setAvoidSteps(true);

    expect(selectRouteGeometry(getState())).toBeNull();
    expect(getState().outcome.phase).toBe('idle');
  });

  it('ignores a repeated identical selection without cancelling the request', () => {
    const { controller, pending, getState, select } = setup();
    select();
    controller.calculate();

    select();

    expect(pending[0]?.params.signal?.aborted).toBe(false);
    expect(getState().outcome.phase).toBe('loading');
  });

  it('aborts the request on stop', () => {
    const { controller, pending, select } = setup();
    select();
    controller.calculate();

    controller.stop();

    expect(pending[0]?.params.signal?.aborted).toBe(true);
  });
});
