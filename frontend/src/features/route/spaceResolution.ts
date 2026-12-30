import { MAX_PAGE_SIZE } from '../search/types';
import type { SpaceClient, SpaceSummary } from './spaceTypes';

/** Code of the pilot space used in development; the id is always resolved from the data. */
export const PILOT_SPACE_CODE = 'UCE-FICA';

/** Safety bound so a misbehaving server cannot keep the loop paging forever. */
const MAX_SPACE_PAGES = 50;

export interface FindSpaceOptions {
  readonly client: SpaceClient;
  readonly code: string;
  readonly signal?: AbortSignal;
}

/** The code is unique only per organization, so several public spaces may share it. */
export type SpaceLookup =
  | { readonly kind: 'found'; readonly space: SpaceSummary }
  | { readonly kind: 'notFound' }
  /** Two or more distinct ids share the code; none is chosen. */
  | { readonly kind: 'ambiguous' };

/**
 * Pages through the published spaces collecting the distinct ids whose `code` matches exactly.
 * It stops as soon as a second distinct id appears. It never picks one of several matches and
 * never falls back to another space. If the page bound is hit before the list ends, a match
 * cannot be trusted (an unseen page could hold a duplicate), so it fails and the caller retries.
 */
export async function findSpaceByCode({
  client,
  code,
  signal,
}: FindSpaceOptions): Promise<SpaceLookup> {
  const matches = new Map<string, SpaceSummary>();
  for (let page = 0; page < MAX_SPACE_PAGES; page += 1) {
    const result = await client.listSpaces({ page, size: MAX_PAGE_SIZE, signal });
    for (const item of result.items) {
      if (item.code === code && !matches.has(item.id)) {
        matches.set(item.id, item);
      }
    }
    if (matches.size >= 2) {
      return { kind: 'ambiguous' };
    }
    if (page + 1 >= result.page.totalPages) {
      return lookupOf(matches);
    }
  }
  if (matches.size === 0) {
    return { kind: 'notFound' };
  }
  throw new Error('Space list exceeded the page bound; a duplicate code cannot be ruled out');
}

function lookupOf(matches: ReadonlyMap<string, SpaceSummary>): SpaceLookup {
  const [first] = matches.values();
  return first === undefined ? { kind: 'notFound' } : { kind: 'found', space: first };
}
