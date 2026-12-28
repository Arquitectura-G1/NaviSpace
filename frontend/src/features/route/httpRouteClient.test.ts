import { describe, expect, it, vi } from 'vitest';
import { PUBLIC_SPACES_BASE } from '../search/httpSearchClient';
import {
  createHttpRouteClient,
  RouteNetworkError,
  RouteRequestRejectedError,
} from './httpRouteClient';
import type { RouteAlreadyThere, RouteFound, RouteRequest, RouteUnavailable } from './types';

// Test data only: UUIDs are arbitrary and differ per entity on purpose.
const SPACE_ID = '11111111-1111-4111-8111-111111111111';
const ORIGIN_ID = '22222222-2222-4222-8222-222222222222';
const PLACE_ID = '44444444-4444-4444-8444-444444444444';
const ACCESS_ID = '55555555-5555-4555-8555-555555555555';
const SEGMENT_ID = '66666666-6666-4666-8666-666666666666';

const base = {
  spaceId: SPACE_ID,
  originPointId: ORIGIN_ID,
  destinationPlaceId: PLACE_ID,
  estimated: true,
  calculatedAt: '2026-12-26T12:00:00Z',
  segments: [],
} as const;

const found: RouteFound = {
  ...base,
  status: 'ROUTE_FOUND',
  destinationAccessPointId: ACCESS_ID,
  distanceMeters: 123.456,
  message: 'Ruta encontrada',
  segments: [
    {
      segmentId: SEGMENT_ID,
      fromPointId: ORIGIN_ID,
      toPointId: ACCESS_ID,
      fromFloorId: null,
      toFloorId: null,
      connectionType: 'PATH',
      distanceMeters: 123.456,
    },
  ],
  instructions: [
    { kind: 'CONTINUE', text: 'Avance', segmentId: SEGMENT_ID, fromFloorId: null, toFloorId: null },
    { kind: 'ARRIVAL', text: 'Llegó', segmentId: null, fromFloorId: null, toFloorId: null },
  ],
  geometry: {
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
        properties: { kind: 'ROUTE_LINE', floorId: null, segmentId: SEGMENT_ID, toFloorId: null },
      },
    ],
  },
};

const alreadyThere: RouteAlreadyThere = {
  ...base,
  status: 'ALREADY_AT_DESTINATION',
  destinationAccessPointId: ACCESS_ID,
  distanceMeters: 0,
  message: 'Ya está en el destino',
  instructions: [
    {
      kind: 'ALREADY_AT_DESTINATION',
      text: 'Ya está',
      segmentId: null,
      fromFloorId: null,
      toFloorId: null,
    },
  ],
  geometry: { type: 'FeatureCollection', features: [] },
};

const noRoute: RouteUnavailable = {
  ...base,
  status: 'NO_ROUTE',
  destinationAccessPointId: null,
  distanceMeters: null,
  message: 'Sin conexión',
  instructions: [],
  geometry: { type: 'FeatureCollection', features: [] },
};

const request: RouteRequest = {
  originPointId: ORIGIN_ID,
  destinationPlaceId: PLACE_ID,
  mobilityCodes: [],
};

function jsonResponse(body: unknown, status = 200, type = 'application/json'): Response {
  return new Response(JSON.stringify(body), { status, headers: { 'Content-Type': type } });
}

function setup(response: Response = jsonResponse(found)) {
  const fetchImpl = vi.fn<typeof fetch>().mockResolvedValue(response);
  const client = createHttpRouteClient({ fetchImpl });
  return { fetchImpl, client };
}

describe('createHttpRouteClient.calculateRoute', () => {
  it('posts the JSON body to the space routes/calculate endpoint', async () => {
    const { fetchImpl, client } = setup();

    await client.calculateRoute({ spaceId: SPACE_ID, request });

    const [url, init] = fetchImpl.mock.calls[0] ?? [];
    expect(url).toBe(`${PUBLIC_SPACES_BASE}/${SPACE_ID}/routes/calculate`);
    expect(init?.method).toBe('POST');
    expect(new Headers(init?.headers).get('Content-Type')).toBe('application/json');
    expect(JSON.parse(String(init?.body))).toEqual({
      originPointId: ORIGIN_ID,
      destinationPlaceId: PLACE_ID,
      mobilityCodes: [],
    });
  });

  it('sends STEP_FREE when the step-free preference is on', async () => {
    const { fetchImpl, client } = setup();

    await client.calculateRoute({
      spaceId: SPACE_ID,
      request: { ...request, mobilityCodes: ['STEP_FREE'] },
    });

    expect(JSON.parse(String(fetchImpl.mock.calls[0]?.[1]?.body)).mobilityCodes).toEqual([
      'STEP_FREE',
    ]);
  });

  it.each([
    ['ROUTE_FOUND', found],
    ['ALREADY_AT_DESTINATION', alreadyThere],
    ['NO_ROUTE', noRoute],
  ])('returns the %s result unchanged', async (_status, result) => {
    const { client } = setup(jsonResponse(result));

    await expect(client.calculateRoute({ spaceId: SPACE_ID, request })).resolves.toEqual(result);
  });

  it('forwards the abort signal to fetch', async () => {
    const { fetchImpl, client } = setup();
    const controller = new AbortController();

    await client.calculateRoute({ spaceId: SPACE_ID, request, signal: controller.signal });

    expect(fetchImpl.mock.calls[0]?.[1]?.signal).toBe(controller.signal);
  });

  it('maps HTTP 422 to RouteRequestRejectedError carrying the problem', async () => {
    const problem = { type: 'about:blank', title: 'Invalid', status: 422, code: 'INVALID_SELECTION' };
    const { client } = setup(jsonResponse(problem, 422, 'application/problem+json'));

    const error = await client.calculateRoute({ spaceId: SPACE_ID, request }).catch((e) => e);

    expect(error).toBeInstanceOf(RouteRequestRejectedError);
    expect(error.problem).toEqual(problem);
  });

  it('keeps a 422 with an unreadable body as a rejection without problem', async () => {
    const { client } = setup(new Response('not json', { status: 422 }));

    const error = await client.calculateRoute({ spaceId: SPACE_ID, request }).catch((e) => e);

    expect(error).toBeInstanceOf(RouteRequestRejectedError);
    expect(error.problem).toBeNull();
  });

  it.each([400, 404, 429, 500, 503])('maps HTTP %i to RouteNetworkError', async (status) => {
    const { client } = setup(jsonResponse({ title: 'x' }, status, 'application/problem+json'));

    const error = await client.calculateRoute({ spaceId: SPACE_ID, request }).catch((e) => e);

    expect(error).toBeInstanceOf(RouteNetworkError);
    expect(error.status).toBe(status);
  });

  it('maps a rejected fetch to RouteNetworkError without a status', async () => {
    const fetchImpl = vi.fn<typeof fetch>().mockRejectedValue(new TypeError('Failed to fetch'));
    const client = createHttpRouteClient({ fetchImpl });

    const error = await client.calculateRoute({ spaceId: SPACE_ID, request }).catch((e) => e);

    expect(error).toBeInstanceOf(RouteNetworkError);
    expect(error.status).toBeNull();
  });

  it.each([
    ['unknown status', { ...found, status: 'SOMETHING_ELSE' }],
    ['missing geometry', { ...found, geometry: undefined }],
    ['non-numeric distance', { ...found, distanceMeters: 'far' }],
    ['not an object', 'ok'],
  ])('treats a 200 with %s as a failure, not as a route', async (_name, body) => {
    const { client } = setup(jsonResponse(body));

    await expect(client.calculateRoute({ spaceId: SPACE_ID, request })).rejects.toBeInstanceOf(
      RouteNetworkError,
    );
  });

  it('lets an abort through unchanged so callers can ignore it', async () => {
    const abort = new DOMException('Aborted', 'AbortError');
    const fetchImpl = vi.fn<typeof fetch>().mockRejectedValue(abort);
    const client = createHttpRouteClient({ fetchImpl });

    await expect(client.calculateRoute({ spaceId: SPACE_ID, request })).rejects.toBe(abort);
  });
});
