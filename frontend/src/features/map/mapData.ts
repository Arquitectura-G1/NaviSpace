import type { LineString, MapFeatureProperties, MultiPolygon, Point, Position } from './types';

export type Bounds = [west: number, south: number, east: number, north: number];

function positionsOf(geometry: Point | LineString | MultiPolygon): Position[] {
  switch (geometry.type) {
    case 'Point':
      return [geometry.coordinates];
    case 'LineString':
      return geometry.coordinates;
    case 'MultiPolygon':
      return geometry.coordinates.flat(2);
  }
}

/** rectángulo que encierra todas las geometrías, o null si no hay ninguna. */
export function boundsOf(features: { geometry: Point | LineString | MultiPolygon }[]): Bounds | null {
  const positions = features.flatMap((feature) => positionsOf(feature.geometry));
  if (positions.length === 0) return null;
  const longitudes = positions.map(([longitude]) => longitude);
  const latitudes = positions.map(([, latitude]) => latitude);
  return [Math.min(...longitudes), Math.min(...latitudes), Math.max(...longitudes), Math.max(...latitudes)];
}

/** texto de la altura. */
export function heightText({ heightMeters, heightVerification }: MapFeatureProperties): string {
  if (heightMeters === null) return 'Altura desconocida';
  return `Altura: ${heightMeters} m (${heightVerification === 'VERIFIED' ? 'verificada' : 'estimada'})`;
}
