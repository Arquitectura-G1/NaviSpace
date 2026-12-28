import type { RouteFeatureCollection } from '../map/types';

// Types taken from docs/api/openapi.yaml, which prevails over any example or mock.
export type Uuid = string;

/** The only mobility code the contract admits today: a verified step-free route. */
export type MobilityCode = 'STEP_FREE';

/** Body of POST /public/spaces/{spaceId}/routes/calculate. All three fields are required. */
export interface RouteRequest {
  readonly originPointId: Uuid;
  readonly destinationPlaceId: Uuid;
  readonly mobilityCodes: readonly MobilityCode[];
}

export type ConnectionType =
  | 'PATH'
  | 'CORRIDOR'
  | 'DOORWAY'
  | 'STAIRS'
  | 'RAMP'
  | 'ELEVATOR'
  | 'OTHER';

export interface RouteSegment {
  readonly segmentId: Uuid;
  readonly fromPointId: Uuid;
  readonly toPointId: Uuid;
  readonly fromFloorId: Uuid | null;
  readonly toFloorId: Uuid | null;
  readonly connectionType: ConnectionType;
  readonly distanceMeters: number;
}

export type InstructionKind = 'CONTINUE' | 'CHANGE_LEVEL' | 'ARRIVAL' | 'ALREADY_AT_DESTINATION';

export interface RouteInstruction {
  readonly kind: InstructionKind;
  readonly text: string;
  readonly segmentId: Uuid | null;
  readonly fromFloorId: Uuid | null;
  readonly toFloorId: Uuid | null;
}

interface RouteResultBase {
  readonly spaceId: Uuid;
  readonly originPointId: Uuid;
  readonly destinationPlaceId: Uuid;
  /** Distances are always an estimate, never a promise of arrival time. */
  readonly estimated: true;
  readonly calculatedAt: string;
  readonly message: string;
  readonly segments: readonly RouteSegment[];
  readonly instructions: readonly RouteInstruction[];
}

export interface RouteFound extends RouteResultBase {
  readonly status: 'ROUTE_FOUND';
  readonly destinationAccessPointId: Uuid;
  readonly distanceMeters: number;
  readonly geometry: RouteFeatureCollection;
}

export interface RouteAlreadyThere extends RouteResultBase {
  readonly status: 'ALREADY_AT_DESTINATION';
  readonly destinationAccessPointId: Uuid;
  readonly distanceMeters: 0;
  readonly geometry: RouteFeatureCollection;
}

export interface RouteUnavailable extends RouteResultBase {
  readonly status: 'NO_ROUTE';
  readonly destinationAccessPointId: null;
  readonly distanceMeters: null;
  readonly geometry: RouteFeatureCollection;
}

/** The three business outcomes of an HTTP 200, discriminated by `status`. */
export type RouteResult = RouteFound | RouteAlreadyThere | RouteUnavailable;

export interface ProblemField {
  readonly field?: string;
  readonly message?: string;
  readonly code?: string;
}

/** application/problem+json body. Only what the screen may need; never shown raw. */
export interface ProblemDetails {
  readonly type: string;
  readonly title: string;
  readonly status: number;
  readonly code: string;
  readonly detail?: string;
  readonly errors?: readonly ProblemField[];
}

export interface CalculateRouteParams {
  readonly spaceId: Uuid;
  readonly request: RouteRequest;
  readonly signal?: AbortSignal;
}

export interface RouteClient {
  calculateRoute(params: CalculateRouteParams): Promise<RouteResult>;
}
