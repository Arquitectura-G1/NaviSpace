import { describe, expect, it, vi } from 'vitest';
import { PUBLIC_SPACES_BASE } from '../search/httpSearchClient';
import { createHttpSpaceClient, SpaceListError } from './httpSpaceClient';
import type { SpacePage } from './spaceTypes';

// Test data only: UUIDs are arbitrary.
const page: SpacePage = {
  items: [
    {
      id: '11111111-1111-4111-8111-111111111111',
      name: 'Facultad de Ingeniería',
      code: 'UCE-FICA',
      description: null,
    },
  ],
  page: { page: 0, size: 100, totalElements: 1, totalPages: 1 },
};

function jsonResponse(body: unknown, status = 200): Response {
  return new Response(JSON.stringify(body), {
    status,
    headers: { 'Content-Type': 'application/json' },
  });
}

function setup(response: Response = jsonResponse(page)) {
  const fetchImpl = vi.fn<typeof fetch>().mockResolvedValue(response);
  return { fetchImpl, client: createHttpSpaceClient({ fetchImpl }) };
}

describe('createHttpSpaceClient.listSpaces', () => {
  it('requests the public spaces list with page and size', async () => {
    const { fetchImpl, client } = setup();

    const result = await client.listSpaces({ page: 1, size: 100 });

    const url = new URL(String(fetchImpl.mock.calls[0]?.[0]), 'http://localhost');
    expect(url.pathname).toBe(PUBLIC_SPACES_BASE);
    expect(url.searchParams.get('page')).toBe('1');
    expect(url.searchParams.get('size')).toBe('100');
    expect(fetchImpl.mock.calls[0]?.[1]?.method).toBe('GET');
    expect(result).toEqual(page);
  });

  it('omits the query string when no paging is given', async () => {
    const { fetchImpl, client } = setup();

    await client.listSpaces({});

    expect(String(fetchImpl.mock.calls[0]?.[0])).toBe(PUBLIC_SPACES_BASE);
  });

  it('rejects an out-of-range size without calling the network', async () => {
    const { fetchImpl, client } = setup();

    await expect(client.listSpaces({ size: 101 })).rejects.toBeInstanceOf(RangeError);
    expect(fetchImpl).not.toHaveBeenCalled();
  });

  it('forwards the abort signal to fetch', async () => {
    const { fetchImpl, client } = setup();
    const controller = new AbortController();

    await client.listSpaces({ signal: controller.signal });

    expect(fetchImpl.mock.calls[0]?.[1]?.signal).toBe(controller.signal);
  });

  it.each([429, 500, 503])('maps HTTP %i to SpaceListError with the status', async (status) => {
    const { client } = setup(jsonResponse({ title: 'x' }, status));

    const error = await client.listSpaces({}).catch((e) => e);

    expect(error).toBeInstanceOf(SpaceListError);
    expect(error.status).toBe(status);
  });

  it('maps a rejected fetch to SpaceListError without a status', async () => {
    const fetchImpl = vi.fn<typeof fetch>().mockRejectedValue(new TypeError('Failed to fetch'));
    const client = createHttpSpaceClient({ fetchImpl });

    const error = await client.listSpaces({}).catch((e) => e);

    expect(error).toBeInstanceOf(SpaceListError);
    expect(error.status).toBeNull();
  });

  it.each([
    ['not an object', 'ok'],
    ['no items', { page: page.page }],
    ['no page metadata', { items: page.items }],
    ['an item without id', { ...page, items: [{ name: 'x', code: null, description: null }] }],
  ])('treats a 200 with %s as a failure', async (_name, body) => {
    const { client } = setup(jsonResponse(body));

    await expect(client.listSpaces({})).rejects.toBeInstanceOf(SpaceListError);
  });

  it('treats an unreadable 200 body as a failure', async () => {
    const { client } = setup(new Response('not json', { status: 200 }));

    await expect(client.listSpaces({})).rejects.toBeInstanceOf(SpaceListError);
  });

  it('lets an abort through unchanged so callers can ignore it', async () => {
    const abort = new DOMException('Aborted', 'AbortError');
    const fetchImpl = vi.fn<typeof fetch>().mockRejectedValue(abort);
    const client = createHttpSpaceClient({ fetchImpl });

    await expect(client.listSpaces({})).rejects.toBe(abort);
  });
});
