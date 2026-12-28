import { describe, expect, it, vi } from 'vitest';
import { findSpaceByCode, PILOT_SPACE_CODE } from './spaceResolution';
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
const dupFica: SpaceSummary = {
  id: '44444444-4444-4444-8444-444444444444',
  name: 'Otra facultad con el mismo código',
  code: 'UCE-FICA',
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

const FOUND = { kind: 'found', space: fica };
const AMBIGUOUS = { kind: 'ambiguous' };
const NOT_FOUND = { kind: 'notFound' };

describe('findSpaceByCode', () => {
  it('finds the only match on a single page', async () => {
    const client = clientWith([page([other, fica], 0, 1)]);

    await expect(findSpaceByCode({ client, code: PILOT_SPACE_CODE })).resolves.toEqual(FOUND);
    expect(client.listSpaces).toHaveBeenCalledTimes(1);
  });

  it('keeps paging to the end to be sure the match is unique', async () => {
    const client = clientWith([page([other], 0, 3), page([noCode, fica], 1, 3), page([other], 2, 3)]);

    await expect(findSpaceByCode({ client, code: PILOT_SPACE_CODE })).resolves.toEqual(FOUND);
    expect(client.listSpaces).toHaveBeenCalledTimes(3);
  });

  it('is ambiguous when two distinct ids share the code on the same page', async () => {
    const client = clientWith([page([fica, other, dupFica], 0, 1)]);

    await expect(findSpaceByCode({ client, code: PILOT_SPACE_CODE })).resolves.toEqual(AMBIGUOUS);
  });

  it('is ambiguous when two distinct ids share the code on different pages', async () => {
    const client = clientWith([page([fica], 0, 2), page([dupFica], 1, 2)]);

    await expect(findSpaceByCode({ client, code: PILOT_SPACE_CODE })).resolves.toEqual(AMBIGUOUS);
  });

  it('stops requesting pages as soon as a second distinct id appears', async () => {
    const client = clientWith([page([fica], 0, 3), page([dupFica], 1, 3)]);

    await expect(findSpaceByCode({ client, code: PILOT_SPACE_CODE })).resolves.toEqual(AMBIGUOUS);
    expect(client.listSpaces).toHaveBeenCalledTimes(2);
    expect(client.listSpaces).not.toHaveBeenCalledWith(expect.objectContaining({ page: 2 }));
  });

  it('does not count the same id repeated on the same page as ambiguity', async () => {
    const client = clientWith([page([fica, { ...fica }], 0, 1)]);

    await expect(findSpaceByCode({ client, code: PILOT_SPACE_CODE })).resolves.toEqual(FOUND);
  });

  it('does not count the same id repeated across pages as ambiguity', async () => {
    const client = clientWith([page([fica], 0, 2), page([{ ...fica }], 1, 2)]);

    await expect(findSpaceByCode({ client, code: PILOT_SPACE_CODE })).resolves.toEqual(FOUND);
  });

  it('returns notFound when the last page does not contain the code', async () => {
    const client = clientWith([page([other], 0, 2), page([noCode], 1, 2)]);

    await expect(findSpaceByCode({ client, code: PILOT_SPACE_CODE })).resolves.toEqual(NOT_FOUND);
  });

  it('returns notFound for an empty list', async () => {
    const client = clientWith([page([], 0, 0)]);

    await expect(findSpaceByCode({ client, code: PILOT_SPACE_CODE })).resolves.toEqual(NOT_FOUND);
  });

  it('matches the code exactly, ignoring case and extra characters', async () => {
    const client = clientWith([
      page([{ ...fica, code: 'uce-fica' }, { ...dupFica, code: 'UCE-FICA-2' }], 0, 1),
    ]);

    await expect(findSpaceByCode({ client, code: PILOT_SPACE_CODE })).resolves.toEqual(NOT_FOUND);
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
});

describe('findSpaceByCode: page bound', () => {
  function endless(first: SpaceSummary | null): SpaceClient & { listSpaces: ReturnType<typeof vi.fn> } {
    return {
      listSpaces: vi.fn(async ({ page: n = 0 }: { page?: number }) =>
        page(n === 0 && first !== null ? [first] : [other], n, 1_000_000),
      ),
    };
  }

  it('keeps notFound when the bound is reached without any match', async () => {
    const client = endless(null);

    await expect(findSpaceByCode({ client, code: PILOT_SPACE_CODE })).resolves.toEqual(NOT_FOUND);
    expect(client.listSpaces).toHaveBeenCalledTimes(50);
  });

  it('fails instead of returning found when the bound is reached with one match', async () => {
    const client = endless(fica);

    await expect(findSpaceByCode({ client, code: PILOT_SPACE_CODE })).rejects.toThrow(/page bound/);
    expect(client.listSpaces).toHaveBeenCalledTimes(50);
  });

  it('still reports ambiguity if two ids are seen before the bound', async () => {
    const client: SpaceClient = {
      listSpaces: vi.fn(async ({ page: n = 0 }: { page?: number }) =>
        page(n === 0 ? [fica] : n === 7 ? [dupFica] : [other], n, 1_000_000),
      ),
    };

    await expect(findSpaceByCode({ client, code: PILOT_SPACE_CODE })).resolves.toEqual(AMBIGUOUS);
  });

  it('accepts a match when the list ends exactly on the last allowed page', async () => {
    const client: SpaceClient = {
      listSpaces: vi.fn(async ({ page: n = 0 }: { page?: number }) =>
        page(n === 10 ? [fica] : [other], n, 50),
      ),
    };

    await expect(findSpaceByCode({ client, code: PILOT_SPACE_CODE })).resolves.toEqual(FOUND);
  });
});
