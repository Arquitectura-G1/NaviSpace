// fakeBrowser va primero: React necesita encontrar el navegador falso al cargar.
import { FakeMap, FakeNode } from './fakeBrowser';
import { act } from 'react';
import { createRoot, type Root } from 'react-dom/client';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { CampusMap } from '../src/features/map/CampusMap';
import type { MapFeature, RouteFeatureCollection } from '../src/features/map/types';

vi.mock('maplibre-gl', () => ({ Map: FakeMap, NavigationControl: class {}, setWorkerUrl: vi.fn() }));

function building(id: string, heightMeters: number | null, heightVerification: 'VERIFIED' | 'ESTIMATED' | null): MapFeature {
  return {
    type: 'Feature',
    id,
    geometry: { type: 'MultiPolygon', coordinates: [[[[-78.504, -0.199], [-78.503, -0.199], [-78.503, -0.198], [-78.504, -0.199]]]] },
    properties: { kind: 'BUILDING', name: `Edificio ${id}`, floorId: null, buildingId: id, heightMeters, heightVerification, navigable: null },
  };
}

function route(longitude: number): RouteFeatureCollection {
  return {
    type: 'FeatureCollection',
    features: [
      {
        type: 'Feature',
        geometry: { type: 'LineString', coordinates: [[longitude, -0.199], [longitude, -0.198]] },
        properties: { kind: 'ROUTE_LINE', floorId: null, segmentId: null, toFloorId: null },
      },
    ],
  };
}

const BUILDINGS = [building('a', 12, 'VERIFIED'), building('b', 7, 'ESTIMATED'), building('c', null, null)];
const EMPTY = { type: 'FeatureCollection', features: [] };
const respond = (features: MapFeature[]) => async () => Response.json({ type: 'FeatureCollection', features });

let page: FakeNode;
let root: Root;
const currentMap = () => FakeMap.all[FakeMap.all.length - 1]!;

async function show(spaceId: string | null, routeGeometry: RouteFeatureCollection | null = null) {
  await act(async () => root.render(<CampusMap spaceId={spaceId} routeGeometry={routeGeometry} />));
  await act(async () => currentMap().handlers['style.load']!({}));
}

async function clickBuilding(id: string | null) {
  currentMap().selected = id ? [{ id }] : [];
  await act(async () => currentMap().handlers['click']!({ point: [0, 0] }));
}

describe('CampusMap', () => {
  beforeEach(() => {
    FakeMap.all = [];
    vi.stubGlobal('fetch', vi.fn(respond(BUILDINGS)));
    page = new FakeNode('div');
    root = createRoot(page as unknown as HTMLElement);
  });

  afterEach(async () => {
    await act(async () => root.unmount());
    vi.unstubAllGlobals();
  });

  it('pide el mapa del espacio, dibuja los edificios y los encuadra', async () => {
    await show('fica');
    expect(fetch).toHaveBeenCalledWith('/api/v1/public/spaces/fica/map', expect.anything());
    expect(currentMap().data.campus).toEqual({ type: 'FeatureCollection', features: BUILDINGS });
    expect(currentMap().fitBounds).toHaveBeenCalledWith([-78.504, -0.199, -78.503, -0.198], expect.anything());
  });

  it('levanta en 3D solo los edificios con altura y muestra los créditos', async () => {
    await show('fica');
    const { layers, sources } = currentMap().options.style;
    const layer = (id: string) => layers.find((item) => item.id === id);
    expect(layer('buildings-3d').filter).toContainEqual(['!=', ['get', 'heightMeters'], null]);
    expect(layer('buildings-3d').paint['fill-extrusion-height']).toEqual(['get', 'heightMeters']);
    expect(layer('buildings-flat').filter).toContainEqual(['==', ['get', 'heightMeters'], null]);
    expect(sources.campus.attribution).toContain('OpenStreetMap');
  });

  it.each([
    ['a', 'Altura: 12 m (verificada)'],
    ['b', 'Altura: 7 m (estimada)'],
    ['c', 'Altura desconocida'],
  ])('al seleccionar el edificio %s muestra «%s»', async (id, text) => {
    await show('fica');
    await clickBuilding(id);
    expect(page.textContent).toContain(`Edificio ${id}`);
    expect(page.textContent).toContain(text);
    await clickBuilding(null);
    expect(page.textContent).not.toContain(`Edificio ${id}`);
  });

  it('avisa cuando el espacio no tiene edificios', async () => {
    vi.stubGlobal('fetch', vi.fn(respond([])));
    await show('fica');
    expect(page.textContent).toContain('todavía no tiene edificios');
    expect(currentMap().fitBounds).not.toHaveBeenCalled();
  });

  it('avisa si falla la red y permite reintentar', async () => {
    vi.stubGlobal('fetch', vi.fn(respond(BUILDINGS)).mockRejectedValueOnce(new Error('sin red')));
    await show('fica');
    expect(page.textContent).toContain('No se pudo cargar el mapa');
    const target = page.find('button');
    await act(async () => page.clickHandlers.forEach((handler) => handler({ type: 'click', target, button: 0 })));
    expect(page.textContent).not.toContain('No se pudo cargar el mapa');
    expect(currentMap().data.campus).toEqual({ type: 'FeatureCollection', features: BUILDINGS });
  });

  it('dibuja la ruta A, la reemplaza por B y la borra, en el mismo mapa', async () => {
    const [routeA, routeB] = [route(-78.504), route(-78.503)];
    await show('fica', routeA);
    expect(currentMap().data.route).toEqual(routeA);
    await show('fica', routeB);
    expect(currentMap().data.route).toEqual(routeB);
    await show('fica', null);
    expect(currentMap().data.route).toEqual(EMPTY);
    expect(FakeMap.all).toHaveLength(1);
  });

  it('encuadra la ruta completa aunque salga de los edificios', async () => {
    await show('fica', route(-78.502));
    expect(currentMap().fitBounds).toHaveBeenLastCalledWith([-78.504, -0.199, -78.502, -0.198], expect.anything());
  });

  it('borra la ruta al cambiar de espacio', async () => {
    const oldRoute = route(-78.504);
    await show('fica', oldRoute);
    await show('otro', oldRoute);
    expect(currentMap().data.route).toEqual(EMPTY);
  });

  it('elimina el mapa al desmontar', async () => {
    await show('fica');
    await act(async () => root.unmount());
    expect(currentMap().removed).toBe(true);
  });
});
