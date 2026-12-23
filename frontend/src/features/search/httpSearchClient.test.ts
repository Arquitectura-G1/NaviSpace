import { describe, expect, it, vi } from 'vitest';
import {
  createHttpSearchClient,
  PUBLIC_SPACES_BASE,
  SearchHttpError,
  SearchValidationError,
} from './httpSearchClient';
import type { PointPage, SearchResultPage } from './types';

// Test data only: UUIDs are arbitrary and differ per entity on purpose.
const SPACE_ID = '11111111-1111-4111-8111-111111111111';

const pointPage: PointPage = {
  items: [
    {
      id: '22222222-2222-4222-8222-222222222222',
      name: 'Entrada de la facultad',
      location: { type: 'Point', coordinates: [-78.5, -0.2] },
      floorId: null,
      placeId: null,
    },
  ],
  page: { page: 0, size: 20, totalElements: 1, totalPages: 1 },
};

const searchPage: SearchResultPage = {
  items: [
    {
      kind: 'PLACE',
      id: '33333333-3333-4333-8333-333333333333',
      name: 'Laboratorio de Hidráulica',
      code: null,
      category: 'LABORATORIO',
      placeId: '44444444-4444-4444-8444-444444444444',
      floorId: null,
      navigable: true,
      location: null,
    },
  ],
  page: { page: 0, size: 20, totalElements: 1, totalPages: 1 },
  promotions: [],
};

function jsonResponse(body: unknown, status = 200): Response {
  return new Response(JSON.stringify(body), {
    status,
    headers: { 'Content-Type': 'application/json' },
  });
}

function setup(response: Response = jsonResponse(searchPage)) {
  const fetchImpl = vi.fn<typeof fetch>().mockResolvedValue(response);
  const client = createHttpSearchClient({ fetchImpl });
  return { fetchImpl, client };
}

function calledUrl(fetchImpl: ReturnType<typeof vi.fn>): URL {
  return new URL(String(fetchImpl.mock.calls[0]?.[0]), 'http://localhost');
}

describe('createHttpSearchClient.listOriginPoints', () => {
  it('requests the navigation-points of the space and returns the page', async () => {
    const { fetchImpl, client } = setup(jsonResponse(pointPage));

    const result = await client.listOriginPoints({ spaceId: SPACE_ID, page: 2, size: 50 });

    const url = calledUrl(fetchImpl);
    expect(url.pathname).toBe(`${PUBLIC_SPACES_BASE}/${SPACE_ID}/navigation-points`);
    expect(url.searchParams.get('page')).toBe('2');
    expect(url.searchParams.get('size')).toBe('50');
    expect(result).toEqual(pointPage);
  });

  it('omits page and size when they are not given', async () => {
    const { fetchImpl, client } = setup(jsonResponse(pointPage));

    await client.listOriginPoints({ spaceId: SPACE_ID });

    expect(String(fetchImpl.mock.calls[0]?.[0])).not.toContain('?');
  });

  it('rejects an out-of-range size without calling the network', async () => {
    const { fetchImpl, client } = setup();

    await expect(client.listOriginPoints({ spaceId: SPACE_ID, size: 101 })).rejects.toBeInstanceOf(
      SearchValidationError,
    );
    expect(fetchImpl).not.toHaveBeenCalled();
  });
});

describe('createHttpSearchClient.searchPlaces', () => {
  it('searches kind=PLACE and keeps id and placeId distinct', async () => {
    const { fetchImpl, client } = setup();

    const result = await client.searchPlaces({ spaceId: SPACE_ID, q: 'Hidraulica' });

    const url = calledUrl(fetchImpl);
    expect(url.pathname).toBe(`${PUBLIC_SPACES_BASE}/${SPACE_ID}/search`);
    expect(url.searchParams.get('q')).toBe('Hidraulica');
    expect(url.searchParams.get('kind')).toBe('PLACE');
    expect(result.items[0]?.id).not.toBe(result.items[0]?.placeId);
  });

  it('trims the query and encodes special characters', async () => {
    const { fetchImpl, client } = setup();

    await client.searchPlaces({ spaceId: SPACE_ID, q: '  Hidráulica & lab/1  ' });

    expect(String(fetchImpl.mock.calls[0]?.[0])).toContain('q=Hidr%C3%A1ulica+%26+lab%2F1');
    expect(calledUrl(fetchImpl).searchParams.get('q')).toBe('Hidráulica & lab/1');
  });

  it.each(['', '   ', 'a'.repeat(201)])('does not query for invalid q %j', async (q) => {
    const { fetchImpl, client } = setup();

    await expect(client.searchPlaces({ spaceId: SPACE_ID, q })).rejects.toBeInstanceOf(
      SearchValidationError,
    );
    expect(fetchImpl).not.toHaveBeenCalled();
  });

  it('requests following pages', async () => {
    const { fetchImpl, client } = setup();

    await client.searchPlaces({ spaceId: SPACE_ID, q: 'lab', page: 1, size: 10 });

    const url = calledUrl(fetchImpl);
    expect(url.searchParams.get('page')).toBe('1');
    expect(url.searchParams.get('size')).toBe('10');
  });

  it('forwards the abort signal to fetch', async () => {
    const { fetchImpl, client } = setup();
    const controller = new AbortController();

    await client.searchPlaces({ spaceId: SPACE_ID, q: 'lab', signal: controller.signal });

    expect(fetchImpl.mock.calls[0]?.[1]?.signal).toBe(controller.signal);
  });

  it('throws SearchHttpError with the status on non-2xx responses', async () => {
    const { client } = setup(jsonResponse({ title: 'Unavailable' }, 503));

    await expect(client.searchPlaces({ spaceId: SPACE_ID, q: 'lab' })).rejects.toMatchObject({
      name: 'SearchHttpError',
      status: 503,
    });
    await expect(client.searchPlaces({ spaceId: SPACE_ID, q: 'lab' })).rejects.toBeInstanceOf(
      SearchHttpError,
    );
  });
});
