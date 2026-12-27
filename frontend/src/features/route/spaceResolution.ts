import { MAX_PAGE_SIZE } from '../search/types';
import type { SpaceClient, SpaceSummary } from './spaceTypes';

/** Code of the pilot space used in development; the id is always resolved from the data. */
export const PILOT_SPACE_CODE = 'UCE-FICA';

/** Safety bound so a misbehaving server cannot keep the loop paging forever. */
const MAX_SPACE_PAGES = 50;

/**
 * Picks the space whose `code` matches exactly. It never falls back to another space:
 * if the code is missing, the caller must tell the user instead of choosing silently.
 */
export function pickSpaceByCode(
  items: readonly SpaceSummary[],
  code: string,
): SpaceSummary | null {
  return items.find((item) => item.code === code) ?? null;
}

export interface FindSpaceOptions {
  readonly client: SpaceClient;
  readonly code: string;
  readonly signal?: AbortSignal;
}

/** Pages through the published spaces until the code is found or the list ends. */
export async function findSpaceByCode({
  client,
  code,
  signal,
}: FindSpaceOptions): Promise<SpaceSummary | null> {
  for (let page = 0; page < MAX_SPACE_PAGES; page += 1) {
    const result = await client.listSpaces({ page, size: MAX_PAGE_SIZE, signal });
    const match = pickSpaceByCode(result.items, code);
    if (match !== null) {
      return match;
    }
    if (page + 1 >= result.page.totalPages) {
      return null;
    }
  }
  return null;
}
