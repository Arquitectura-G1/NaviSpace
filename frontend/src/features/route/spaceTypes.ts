import type { PageMeta } from '../search/types';
import type { Uuid } from './types';

// Types taken from docs/api/openapi.yaml (GET /public/spaces).

/** SpaceSummary: every field is required by the contract; `code` and `description` may be null. */
export interface SpaceSummary {
  readonly id: Uuid;
  readonly name: string;
  readonly code: string | null;
  readonly description: string | null;
}

export interface SpacePage {
  readonly items: readonly SpaceSummary[];
  readonly page: PageMeta;
}

export interface ListSpacesParams {
  readonly page?: number;
  readonly size?: number;
  readonly signal?: AbortSignal;
}

export interface SpaceClient {
  listSpaces(params: ListSpacesParams): Promise<SpacePage>;
}
