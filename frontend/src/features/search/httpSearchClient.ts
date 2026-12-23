import {
  MAX_PAGE_SIZE,
  SEARCH_QUERY_MAX_LENGTH,
  SEARCH_QUERY_MIN_LENGTH,
  type ListOriginPointsParams,
  type PageRequest,
  type PointPage,
  type SearchClient,
  type SearchPlacesParams,
  type SearchResultPage,
} from './types';

/** Public base path from the OpenAPI contract (servers: /api/v1 + /public/spaces). */
export const PUBLIC_SPACES_BASE = '/api/v1/public/spaces';

/** The server answered with a non-2xx status. */
export class SearchHttpError extends Error {
  readonly status: number;

  constructor(status: number, message?: string) {
    super(message ?? `Search request failed with status ${status}`);
    this.name = 'SearchHttpError';
    this.status = status;
  }
}

/** The caller sent parameters the contract forbids; no request was made. */
export class SearchValidationError extends Error {
  constructor(message: string) {
    super(message);
    this.name = 'SearchValidationError';
  }
}

export interface HttpSearchClientOptions {
  readonly baseUrl?: string;
  readonly fetchImpl?: typeof fetch;
}

function buildQuery(entries: ReadonlyArray<readonly [string, string | number | undefined]>): string {
  const params = new URLSearchParams();
  for (const [key, value] of entries) {
    if (value !== undefined) {
      params.set(key, String(value));
    }
  }
  const text = params.toString();
  return text === '' ? '' : `?${text}`;
}

function checkPage({ page, size }: PageRequest): void {
  if (page !== undefined && (!Number.isInteger(page) || page < 0)) {
    throw new SearchValidationError('page must be an integer >= 0');
  }
  if (size !== undefined && (!Number.isInteger(size) || size < 1 || size > MAX_PAGE_SIZE)) {
    throw new SearchValidationError(`size must be an integer between 1 and ${MAX_PAGE_SIZE}`);
  }
}

export function createHttpSearchClient(options: HttpSearchClientOptions = {}): SearchClient {
  const baseUrl = (options.baseUrl ?? PUBLIC_SPACES_BASE).replace(/\/+$/, '');
  const doFetch = options.fetchImpl ?? ((input, init) => fetch(input, init));

  async function getJson<T>(path: string, signal: AbortSignal | undefined): Promise<T> {
    const response = await doFetch(`${baseUrl}${path}`, {
      method: 'GET',
      headers: { Accept: 'application/json' },
      signal,
    });
    if (!response.ok) {
      throw new SearchHttpError(response.status);
    }
    return (await response.json()) as T;
  }

  return {
    async listOriginPoints(params: ListOriginPointsParams): Promise<PointPage> {
      checkPage(params);
      const query = buildQuery([
        ['page', params.page],
        ['size', params.size],
      ]);
      return getJson<PointPage>(
        `/${encodeURIComponent(params.spaceId)}/navigation-points${query}`,
        params.signal,
      );
    },

    async searchPlaces(params: SearchPlacesParams): Promise<SearchResultPage> {
      checkPage(params);
      const q = params.q.trim();
      if (q.length < SEARCH_QUERY_MIN_LENGTH || q.length > SEARCH_QUERY_MAX_LENGTH) {
        throw new SearchValidationError(
          `q must have between ${SEARCH_QUERY_MIN_LENGTH} and ${SEARCH_QUERY_MAX_LENGTH} characters`,
        );
      }
      const query = buildQuery([
        ['q', q],
        ['kind', 'PLACE'],
        ['page', params.page],
        ['size', params.size],
      ]);
      return getJson<SearchResultPage>(
        `/${encodeURIComponent(params.spaceId)}/search${query}`,
        params.signal,
      );
    },
  };
}
