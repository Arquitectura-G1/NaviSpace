// Types derived from docs/api/openapi.yaml (the OpenAPI contract overrides mocks and examples).

export type Uuid = string;

/** GeoJSON position: [longitude, latitude]. */
export type Position = readonly [longitude: number, latitude: number];

export interface GeoPoint {
  readonly type: 'Point';
  readonly coordinates: Position;
}

/** PageMeta: every field is required by the contract. */
export interface PageMeta {
  readonly page: number; // >= 0
  readonly size: number; // 1..100
  readonly totalElements: number; // >= 0
  readonly totalPages: number; // >= 0
}

export interface PointSummary {
  readonly id: Uuid; // becomes originPointId
  readonly name: string | null;
  readonly location: GeoPoint;
  readonly floorId: Uuid | null;
  readonly placeId: Uuid | null;
}

export interface PointPage {
  readonly items: readonly PointSummary[];
  readonly page: PageMeta;
}

export type SearchKind = 'PLACE' | 'SERVICE';

export interface SearchItem {
  readonly kind: SearchKind;
  readonly id: Uuid; // the catalog entry id; never use it as the destination
  readonly name: string;
  readonly code: string | null;
  readonly category: string;
  readonly placeId: Uuid; // becomes destinationPlaceId
  readonly floorId: Uuid | null;
  readonly navigable: boolean;
  readonly location: GeoPoint | null;
}

export interface PromotionPublic {
  readonly id: Uuid;
  readonly title: string;
  readonly description: string | null;
  readonly commercial: true;
}

export interface SearchResultPage {
  readonly items: readonly SearchItem[];
  readonly page: PageMeta;
  readonly promotions: readonly PromotionPublic[];
}

/** Output of the component, consumed by NAVI-16. */
export interface RouteSelection {
  readonly originPointId: Uuid | null; // PointSummary.id
  readonly destinationPlaceId: Uuid | null; // SearchItem.placeId
}

export const SEARCH_QUERY_MIN_LENGTH = 1;
export const SEARCH_QUERY_MAX_LENGTH = 200;
export const MAX_PAGE_SIZE = 100;

export interface PageRequest {
  readonly page?: number;
  readonly size?: number;
  readonly signal?: AbortSignal;
}

export interface ListOriginPointsParams extends PageRequest {
  readonly spaceId: Uuid;
}

export interface SearchPlacesParams extends PageRequest {
  readonly spaceId: Uuid;
  readonly q: string; // already trimmed; 1..200 characters
}

/** Injectable client: the real HTTP implementation comes in step 2, the test double in step 4. */
export interface SearchClient {
  listOriginPoints(params: ListOriginPointsParams): Promise<PointPage>;
  searchPlaces(params: SearchPlacesParams): Promise<SearchResultPage>;
}
