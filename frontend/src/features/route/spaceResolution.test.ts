import { describe, expect, it, vi } from 'vitest';
import { findSpaceByCode, PILOT_SPACE_CODE, pickSpaceByCode } from './spaceResolution';
import type { SpaceClient, SpacePage, SpaceSummary } from './spaceTypes';

// Test data only: UUIDs are arbitrary and differ per space on purpose.
const fica: SpaceSummary = {
  id: '11111111-1111-4111-8111-111111111111',
  name: 'Facultad de Ingeniería',
  code: 'UCE-FICA',
  description: null,
};
const other: SpaceSummary = {
  id: '22222222-2222-4222-8222-222222222222',
  name: 'Otro espacio',
  code: 'UCE-OTRO',
  description: null,
};
const noCode: SpaceSummary = {
  id: '33333333-3333-4333-8333-333333333333',
  name: 'Sin código',
  code: null,
  description: null,
};

function page(items: readonly SpaceSummary[], pageNumber: number, totalPages: number): SpacePage {
  return {
    items,
    page: { page: pageNumber, size: 100, totalElements: items.length, totalPages },
  };
}

function clientWith(pages: readonly SpacePage[]): SpaceClient & { listSpaces: ReturnType<typeof vi.fn> } {
  return {
    listSpaces: vi.fn(async ({ page: n = 0 }: { page?: number }) => {
      const result = pages[n];
      if (result === undefined) {
        throw new Error(`unexpected page ${n}`);
      }
      return result;
    }),
  };
}

describe('pickSpaceByCode', () => {
  it('returns the space with the exact code and keeps its id', () => {
    expect(pickSpaceByCode([other, fica], PILOT_SPACE_CODE)).toBe(fica);
  });

  it('ignores spaces whose code is null', () => {
    expect(pickSpaceByCode([noCode], PILOT_SPACE_CODE)).toBeNull();
  });

  it('never falls back to another space when the code is missing', () => {
    expect(pickSpaceByCode([other, noCode], PILOT_SPACE_CODE)).toBeNull();
    expect(pickSpaceByCode([], PILOT_SPACE_CODE)).toBeNull();
  });

  it('does not match codes that differ in case or have extra characters', () => {
    expect(pickSpaceByCode([{ ...fica, code: 'uce-fica' }], PILOT_SPACE_CODE)).toBeNull();
    expect(pickSpaceByCode([{ ...fica, code: 'UCE-FICA-2' }], PILOT_SPACE_CODE)).toBeNull();
  });
});

describe('findSpaceByCode', () => {
  it('finds the space on the first page and stops there', async () => {
    const client = clientWith([page([other, fica], 0, 3)]);

    await expect(findSpaceByCode({ client, code: PILOT_SPACE_CODE })).resolves.toBe(fica);
    expect(client.listSpaces).toHaveBeenCalledTimes(1);
  });

  it('keeps paging until it finds the code on a later page', async () => {
    const client = clientWith([page([other], 0, 2), page([noCode, fica], 1, 2)]);

    await expect(findSpaceByCode({ client, code: PILOT_SPACE_CODE })).resolves.toBe(fica);
    expect(client.listSpaces).toHaveBeenCalledTimes(2);
  });

  it('returns null when the last page does not contain the code', async () => {
    const client = clientWith([page([other], 0, 2), page([noCode], 1, 2)]);

    await expect(findSpaceByCode({ client, code: PILOT_SPACE_CODE })).resolves.toBeNull();
  });

  it('returns null for an empty list', async () => {
    const client = clientWith([page([], 0, 0)]);

    await expect(findSpaceByCode({ client, code: PILOT_SPACE_CODE })).resolves.toBeNull();
  });

  it('requests pages of the maximum size and forwards the signal', async () => {
    const client = clientWith([page([fica], 0, 1)]);
    const controller = new AbortController();

    await findSpaceByCode({ client, code: PILOT_SPACE_CODE, signal: controller.signal });

    expect(client.listSpaces).toHaveBeenCalledWith({
      page: 0,
      size: 100,
      signal: controller.signal,
    });
  });

  it('propagates client failures so the screen can offer a retry', async () => {
    const client: SpaceClient = { listSpaces: vi.fn().mockRejectedValue(new Error('boom')) };

    await expect(findSpaceByCode({ client, code: PILOT_SPACE_CODE })).rejects.toThrow('boom');
  });

  it('stops paging after a bounded number of pages', async () => {
    const client: SpaceClient & { listSpaces: ReturnType<typeof vi.fn> } = {
      listSpaces: vi.fn(async ({ page: n = 0 }: { page?: number }) => page([other], n, 1_000_000)),
    };

    await expect(findSpaceByCode({ client, code: PILOT_SPACE_CODE })).resolves.toBeNull();
    expect(client.listSpaces.mock.calls.length).toBeLessThanOrEqual(50);
  });
});
