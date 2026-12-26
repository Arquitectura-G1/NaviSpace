import type {MapFeatureCollection,Uuid} from './types';

const PUBLIC_SPACES='/api/v1/public/spaces';

/** pide a los edificios del exterior. Sin floorId, la Api devuelve solo el exterior */
export async function fetchMap(spaceId: Uuid, signal?: AbortSignal): Promise<MapFeatureCollection>{
  const response= await fetch(`${PUBLIC_SPACES}/${encodeURIComponent(spaceId)}/map`,{
    headers:{Accept: 'application/geo+json, application/problem+json'},
    signal,
  });
  if (!response.ok){
    throw new Error(`La consulta del mapa falló con el estado ${response.status}`);
  }
  return (await response.json()) as MapFeatureCollection;
}
