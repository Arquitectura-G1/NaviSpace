//Tipos tomados de docs/api/openapi.yaml, que manda sobre cualquier ejemplo o mock
export type Uuid=string;

/** [longitud, latitud] **/
export type Position = [longitude: number, latitude: number];

export interface Point{
  type:'Point';
  coordinates: Position;
}

export interface LineString{
  type:'LineString';
  coordinates: Position[];
}

export interface MultiPolygon{
  type:'MultiPolygon';
  coordinates: Position[][][];
}

export type HeightVerification='ESTIMATED' | 'VERIFIED';

export interface MapFeatureProperties{
  kind: 'SPACE_BOUNDARY' | 'BUILDING' | 'FLOOR' | 'PLACE';
  name: string;
  floorId: Uuid | null;
  buildingId: Uuid | null;
  heightMeters: number | null;
  heightVerification: HeightVerification | null;
  navigable: boolean | null;
}

export interface MapFeature{
  type: 'Feature';
  id: Uuid;
  geometry: Point | LineString | MultiPolygon;
  properties: MapFeatureProperties;
}

/** Respuesta de GET /public/spaces/{spaceId}/map. Una lista vacía es válida. */
export interface MapFeatureCollection {
  type: 'FeatureCollection';
  features: MapFeature[];
}

export interface RouteFeatureProperties {
  kind: 'ROUTE_LINE' | 'TRANSITION' | 'ORIGIN' | 'DESTINATION';
  floorId: Uuid | null;
  segmentId: Uuid | null;
  toFloorId: Uuid | null;
}

export interface RouteFeature {
  type: 'Feature';
  geometry: Point | LineString;
  properties: RouteFeatureProperties;
}

/** Ruta calculada por el backend. El mapa solo la dibuja. */
export interface RouteFeatureCollection {
  type: 'FeatureCollection';
  features: RouteFeature[];
}
