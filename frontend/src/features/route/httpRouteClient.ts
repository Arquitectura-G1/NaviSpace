import { PUBLIC_SPACES_BASE } from '../search/httpSearchClient';
import type { CalculateRouteParams, ProblemDetails, RouteClient, RouteResult } from './types';

/** The server rejected the selection (HTTP 422). The user can correct it. */
export class RouteRequestRejectedError extends Error {
  readonly problem: ProblemDetails | null;

  constructor(problem: ProblemDetails | null) {
    super('The route selection was rejected by the server');
    this.name = 'RouteRequestRejectedError';
    this.problem = problem;
  }
}

/**
 * The route could not be obtained: connection failure, any non-422 error status or an
 * unreadable/unexpected body. The user can retry. `status` is null when no response arrived.
 */
export class RouteNetworkError extends Error {
  readonly status: number | null;

  constructor(status: number | null, options?: { cause?: unknown }) {
    super(
      status === null
        ? 'The route request could not reach the server'
        : `The route request failed with status ${status}`,
      options,
    );
    this.name = 'RouteNetworkError';
    this.status = status;
  }
}

export interface HttpRouteClientOptions {
  readonly baseUrl?: string;
  readonly fetchImpl?: typeof fetch;
}

const ROUTE_STATUSES: ReadonlySet<string> = new Set([
  'ROUTE_FOUND',
  'ALREADY_AT_DESTINATION',
  'NO_ROUTE',
]);

function isRecord(value: unknown): value is Record<string, unknown> {
  return typeof value === 'object' && value !== null && !Array.isArray(value);
}

/** Narrow check of the fields the screen relies on; anything else is treated as a failure. */
function isRouteResult(value: unknown): value is RouteResult {
  if (!isRecord(value) || typeof value.status !== 'string' || !ROUTE_STATUSES.has(value.status)) {
    return false;
  }
  const geometry = value.geometry;
  if (
    !isRecord(geometry) ||
    geometry.type !== 'FeatureCollection' ||
    !Array.isArray(geometry.features)
  ) {
    return false;
  }
  if (!Array.isArray(value.instructions) || typeof value.message !== 'string') {
    return false;
  }
  if (value.status === 'ROUTE_FOUND') {
    return typeof value.distanceMeters === 'number';
  }
  return true;
}

function toProblem(value: unknown): ProblemDetails | null {
  if (
    isRecord(value) &&
    typeof value.type === 'string' &&
    typeof value.title === 'string' &&
    typeof value.status === 'number' &&
    typeof value.code === 'string'
  ) {
    return value as unknown as ProblemDetails;
  }
  return null;
}

async function readJson(response: Response): Promise<unknown> {
  try {
    return await response.json();
  } catch {
    return null;
  }
}

function isAbort(error: unknown): boolean {
  return error instanceof DOMException && error.name === 'AbortError';
}

export function createHttpRouteClient(options: HttpRouteClientOptions = {}): RouteClient {
  const baseUrl = (options.baseUrl ?? PUBLIC_SPACES_BASE).replace(/\/+$/, '');
  const doFetch = options.fetchImpl ?? ((input, init) => fetch(input, init));

  return {
    async calculateRoute({ spaceId, request, signal }: CalculateRouteParams): Promise<RouteResult> {
      let response: Response;
      try {
        response = await doFetch(`${baseUrl}/${encodeURIComponent(spaceId)}/routes/calculate`, {
          method: 'POST',
          headers: { Accept: 'application/json', 'Content-Type': 'application/json' },
          body: JSON.stringify({
            originPointId: request.originPointId,
            destinationPlaceId: request.destinationPlaceId,
            mobilityCodes: [...request.mobilityCodes],
          }),
          signal,
        });
      } catch (error) {
        // Cancellation is not a failure: let the caller recognise and ignore it.
        if (isAbort(error)) {
          throw error;
        }
        throw new RouteNetworkError(null, { cause: error });
      }

      if (response.status === 422) {
        throw new RouteRequestRejectedError(toProblem(await readJson(response)));
      }
      if (!response.ok) {
        throw new RouteNetworkError(response.status);
      }

      const body = await readJson(response);
      if (!isRouteResult(body)) {
        throw new RouteNetworkError(response.status);
      }
      return body;
    },
  };
}
