import { PUBLIC_SPACES_BASE } from '../search/httpSearchClient';
import { MAX_PAGE_SIZE } from '../search/types';
import type { ListSpacesParams, SpaceClient, SpacePage } from './spaceTypes';

/** The list of spaces could not be obtained. `status` is null when no response arrived. */
export class SpaceListError extends Error {
  readonly status: number | null;

  constructor(status: number | null, options?: { cause?: unknown }) {
    super(
      status === null
        ? 'The spaces request could not reach the server'
        : `The spaces request failed with status ${status}`,
      options,
    );
    this.name = 'SpaceListError';
    this.status = status;
  }
}

export interface HttpSpaceClientOptions {
  readonly baseUrl?: string;
  readonly fetchImpl?: typeof fetch;
}

function isRecord(value: unknown): value is Record<string, unknown> {
  return typeof value === 'object' && value !== null && !Array.isArray(value);
}

function isSpacePage(value: unknown): value is SpacePage {
  return (
    isRecord(value) &&
    Array.isArray(value.items) &&
    value.items.every(
      (item) => isRecord(item) && typeof item.id === 'string' && typeof item.name === 'string',
    ) &&
    isRecord(value.page) &&
    typeof value.page.page === 'number' &&
    typeof value.page.totalPages === 'number'
  );
}

function isAbort(error: unknown): boolean {
  return error instanceof DOMException && error.name === 'AbortError';
}

export function createHttpSpaceClient(options: HttpSpaceClientOptions = {}): SpaceClient {
  const baseUrl = (options.baseUrl ?? PUBLIC_SPACES_BASE).replace(/\/+$/, '');
  const doFetch = options.fetchImpl ?? ((input, init) => fetch(input, init));

  return {
    async listSpaces({ page, size, signal }: ListSpacesParams): Promise<SpacePage> {
      if (page !== undefined && (!Number.isInteger(page) || page < 0)) {
        throw new RangeError('page must be an integer >= 0');
      }
      if (size !== undefined && (!Number.isInteger(size) || size < 1 || size > MAX_PAGE_SIZE)) {
        throw new RangeError(`size must be an integer between 1 and ${MAX_PAGE_SIZE}`);
      }

      const params = new URLSearchParams();
      if (page !== undefined) {
        params.set('page', String(page));
      }
      if (size !== undefined) {
        params.set('size', String(size));
      }
      const query = params.toString();

      let response: Response;
      try {
        response = await doFetch(`${baseUrl}${query === '' ? '' : `?${query}`}`, {
          method: 'GET',
          headers: { Accept: 'application/json' },
          signal,
        });
      } catch (error) {
        // Cancellation is not a failure: let the caller recognise and ignore it.
        if (isAbort(error)) {
          throw error;
        }
        throw new SpaceListError(null, { cause: error });
      }

      if (!response.ok) {
        throw new SpaceListError(response.status);
      }
      let body: unknown;
      try {
        body = await response.json();
      } catch (error) {
        throw new SpaceListError(response.status, { cause: error });
      }
      if (!isSpacePage(body)) {
        throw new SpaceListError(response.status);
      }
      return body;
    },
  };
}
