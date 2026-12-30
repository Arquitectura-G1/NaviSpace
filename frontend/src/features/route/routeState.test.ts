import { describe, expect, it } from 'vitest';
import type { RouteFeatureCollection } from '../map/types';
import {
  buildRouteRequest,
  canCalculate,
  createInitialState,
  routeReducer,
  selectRouteGeometry,
  type RouteAction,
  type RouteState,
} from './routeState';
import type { RouteAlreadyThere, RouteFound, RouteUnavailable } from './types';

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

/** Applies actions in order, the way the real reducer would receive them. */
function run(initial: RouteState, ...actions: RouteAction[]): RouteState {
  return actions.reduce(routeReducer, initial);
}

const selected = run(createInitialState(SPACE_ID), {
  type: 'selectionChanged',
  selection: { originPointId: ORIGIN_ID, destinationPlaceId: PLACE_ID },
  requestId: 1,
});
const loading = run(selected, { type: 'calculateStarted', requestId: 2 });

describe('canCalculate', () => {
  it('is false without a space or without both selections', () => {
    expect(canCalculate(createInitialState(SPACE_ID))).toBe(false);
    expect(canCalculate(createInitialState(null))).toBe(false);
    expect(
      canCalculate(
        run(createInitialState(SPACE_ID), {
          type: 'selectionChanged',
          selection: { originPointId: ORIGIN_ID, destinationPlaceId: null },
          requestId: 1,
        }),
      ),
    ).toBe(false);
  });

  it('is true with a space and both selections, and false while loading', () => {
    expect(canCalculate(selected)).toBe(true);
    expect(canCalculate(loading)).toBe(false);
  });
});

describe('buildRouteRequest', () => {
  it('sends an empty mobilityCodes list by default', () => {
    expect(buildRouteRequest(selected)).toEqual({
      originPointId: ORIGIN_ID,
      destinationPlaceId: PLACE_ID,
      mobilityCodes: [],
    });
  });

  it('sends STEP_FREE when the step-free preference is on', () => {
    const stepFree = run(selected, { type: 'avoidStepsChanged', avoidSteps: true, requestId: 3 });

    expect(buildRouteRequest(stepFree)?.mobilityCodes).toEqual(['STEP_FREE']);
  });

  it('returns null while the selection is incomplete', () => {
    expect(buildRouteRequest(createInitialState(SPACE_ID))).toBeNull();
  });
});

describe('routeReducer: results', () => {
  it('keeps the geometry only for ROUTE_FOUND', () => {
    const done = run(loading, { type: 'calculateSucceeded', requestId: 2, result: found });

    expect(done.outcome.phase).toBe('found');
    expect(selectRouteGeometry(done)).toBe(found.geometry);
  });

  it.each([
    ['ALREADY_AT_DESTINATION', alreadyThere, 'alreadyAtDestination'],
    ['NO_ROUTE', noRoute, 'noRoute'],
  ] as const)('maps %s without a line on the map', (_status, result, phase) => {
    const done = run(loading, { type: 'calculateSucceeded', requestId: 2, result });

    expect(done.outcome.phase).toBe(phase);
    expect(selectRouteGeometry(done)).toBeNull();
  });

  it('separates a 422 rejection from a network failure', () => {
    expect(run(loading, { type: 'calculateRejected', requestId: 2 }).outcome.phase).toBe('rejected');
    expect(run(loading, { type: 'calculateFailed', requestId: 2 }).outcome.phase).toBe(
      'networkError',
    );
  });

  it('allows trying again after a rejection or a failure', () => {
    expect(canCalculate(run(loading, { type: 'calculateRejected', requestId: 2 }))).toBe(true);
    expect(canCalculate(run(loading, { type: 'calculateFailed', requestId: 2 }))).toBe(true);
  });

  it('does not start a second request while one is loading', () => {
    expect(routeReducer(loading, { type: 'calculateStarted', requestId: 3 })).toBe(loading);
  });
});

describe('routeReducer: invalidation', () => {
  const withRoute = run(loading, { type: 'calculateSucceeded', requestId: 2, result: found });

  it('clears the result when the destination changes', () => {
    const next = run(withRoute, {
      type: 'selectionChanged',
      selection: { originPointId: ORIGIN_ID, destinationPlaceId: OTHER_PLACE_ID },
      requestId: 3,
    });

    expect(next.outcome.phase).toBe('idle');
    expect(selectRouteGeometry(next)).toBeNull();
  });

  it('clears the result when the origin is cleared', () => {
    const next = run(withRoute, {
      type: 'selectionChanged',
      selection: { originPointId: null, destinationPlaceId: PLACE_ID },
      requestId: 3,
    });

    expect(next.outcome.phase).toBe('idle');
    expect(canCalculate(next)).toBe(false);
  });

  it('clears the result when the step-free preference changes', () => {
    const next = run(withRoute, { type: 'avoidStepsChanged', avoidSteps: true, requestId: 3 });

    expect(next.outcome.phase).toBe('idle');
  });

  it('clears selection and result when the space changes', () => {
    const next = run(withRoute, { type: 'spaceChanged', spaceId: OTHER_SPACE_ID, requestId: 3 });

    expect(next.spaceId).toBe(OTHER_SPACE_ID);
    expect(next.selection).toEqual({ originPointId: null, destinationPlaceId: null });
    expect(next.outcome.phase).toBe('idle');
  });

  it('leaves the state untouched when nothing really changed', () => {
    expect(
      routeReducer(withRoute, {
        type: 'selectionChanged',
        selection: { originPointId: ORIGIN_ID, destinationPlaceId: PLACE_ID },
        requestId: 3,
      }),
    ).toBe(withRoute);
    expect(
      routeReducer(withRoute, { type: 'avoidStepsChanged', avoidSteps: false, requestId: 3 }),
    ).toBe(withRoute);
    expect(
      routeReducer(withRoute, { type: 'spaceChanged', spaceId: SPACE_ID, requestId: 3 }),
    ).toBe(withRoute);
  });

  it('drops a late answer after the destination changed during the load', () => {
    const changed = run(loading, {
      type: 'selectionChanged',
      selection: { originPointId: ORIGIN_ID, destinationPlaceId: OTHER_PLACE_ID },
      requestId: 3,
    });

    const late = run(changed, { type: 'calculateSucceeded', requestId: 2, result: found });

    expect(late).toBe(changed);
    expect(late.outcome.phase).toBe('idle');
    expect(selectRouteGeometry(late)).toBeNull();
  });

  it('drops a late failure of an older request', () => {
    const changed = run(loading, { type: 'avoidStepsChanged', avoidSteps: true, requestId: 3 });

    expect(run(changed, { type: 'calculateFailed', requestId: 2 })).toBe(changed);
    expect(run(changed, { type: 'calculateRejected', requestId: 2 })).toBe(changed);
  });
});
