/// <reference types="geojson" />
import { useEffect, useRef, useState } from 'react';
import {
  Map as MapLibreMap,
  NavigationControl,
  setWorkerUrl,
  type GeoJSONSource,
  type StyleSpecification,
} from 'maplibre-gl';
import workerUrl from 'maplibre-gl/dist/maplibre-gl-worker.mjs?worker&url';
import 'maplibre-gl/dist/maplibre-gl.css';
import './CampusMap.css';
import { fetchMap } from './mapClient';
import { boundsOf, heightText } from './mapData';
import type { MapFeature, MapFeatureCollection, RouteFeatureCollection, Uuid } from './types';

// MapLibre processes the buildings in a separate file (worker). Vite needs to know where it is
setWorkerUrl(workerUrl);

const EMPTY: MapFeatureCollection = { type: 'FeatureCollection', features: [] };
const COLORS = { verified: '#2563EB', estimated: '#93C5FD', unknown: '#CBD5E1', selected: '#43A047', route: '#15803D' };

const STYLE: StyleSpecification = {
  version: 8,
  sources: {
    campus: { type: 'geojson', data: EMPTY, promoteId: 'buildingId', attribution: '© OpenStreetMap contributors' },
    route: { type: 'geojson', data: EMPTY },
  },
  layers: [
    { id: 'background', type: 'background', paint: { 'background-color': '#F1F5F9' } },
    {
    // Unknown height: flat footprint
      id: 'buildings-flat',
      type: 'fill',
      source: 'campus',
      filter: ['all', ['==', ['get', 'kind'], 'BUILDING'], ['==', ['get', 'heightMeters'], null]],
      paint: {
        'fill-color': ['case', ['boolean', ['feature-state', 'selected'], false], COLORS.selected, COLORS.unknown],
        'fill-outline-color': '#475569',
      },
    },
    {
      id: 'route-line',
      type: 'line',
      source: 'route',
      filter: ['==', ['get', 'kind'], 'ROUTE_LINE'],
      layout: { 'line-cap': 'round', 'line-join': 'round' },
      paint: { 'line-color': COLORS.route, 'line-width': 6 },
    },
    {
      // Start and end points of the route
      id: 'route-ends',
      type: 'circle',
      source: 'route',
      filter: ['in', ['get', 'kind'], ['literal', ['ORIGIN', 'DESTINATION']]],
      paint: {
        'circle-radius': 7,
        'circle-color': ['match', ['get', 'kind'], 'ORIGIN', '#2563EB', '#DC2626'],
        'circle-stroke-color': '#FFFFFF',
        'circle-stroke-width': 2,
      },
    },
    {
      // Known height: 3D building
      id: 'buildings-3d',
      type: 'fill-extrusion',
      source: 'campus',
      filter: ['all', ['==', ['get', 'kind'], 'BUILDING'], ['!=', ['get', 'heightMeters'], null]],
      paint: {
        'fill-extrusion-height': ['get', 'heightMeters'],
        'fill-extrusion-color': [
          'case',
          ['boolean', ['feature-state', 'selected'], false],
          COLORS.selected,
          ['==', ['get', 'heightVerification'], 'VERIFIED'],
          COLORS.verified,
          COLORS.estimated,
        ],
        'fill-extrusion-opacity': 0.9,
      },
    },
  ],
};

export interface CampusMapProps {
  spaceId: Uuid | null;
  /** Route calculated by the backend, or null to clear it. */
  routeGeometry: RouteFeatureCollection | null;
}

export function CampusMap({ spaceId, routeGeometry }: CampusMapProps) {
  const container = useRef<HTMLDivElement>(null);
  const [map, setMap] = useState<MapLibreMap | null>(null);
  const [features, setFeatures] = useState<MapFeature[]>([]);
  const [status, setStatus] = useState<'loading' | 'ready' | 'empty' | 'error'>('loading');
  const [attempt, setAttempt] = useState(0);
  const [selectedId, setSelectedId] = useState<Uuid | null>(null);

  // 1. Single map instance: created on mount and removed on unmount
  useEffect(() => {
    if (!container.current) return;
    const instance = new MapLibreMap({ container: container.current, style: STYLE, pitch: 50, maxPitch: 60 });
    instance.addControl(new NavigationControl(), 'bottom-right');
    instance.on('style.load', () => setMap(instance));
    instance.on('click', (event) => {
      const [building] = instance.queryRenderedFeatures(event.point, { layers: ['buildings-3d', 'buildings-flat'] });
      setSelectedId(building ? String(building.id) : null);
    });
    return () => {
      setMap(null);
      instance.remove();
    };
  }, []);

  // 2. When the space changes, clear everything from the previous one, including the route
  useEffect(() => {
    if (!map) return;
    setSelectedId(null);
    setFeatures([]);
    map.getSource<GeoJSONSource>('route')?.setData(EMPTY);
  }, [map, spaceId]);

  // 3. Request the buildings. If the space changes, the previous request is cancelled
  useEffect(() => {
    if (!map || spaceId === null) return;
    const request = new AbortController();
    setStatus('loading');
    fetchMap(spaceId, request.signal)
      .then((data) => {
        if (request.signal.aborted) return;
        setFeatures(data.features);
        setStatus(data.features.length === 0 ? 'empty' : 'ready');
      })
      .catch(() => {
        if (!request.signal.aborted) setStatus('error');
      });
    return () => request.abort();
  }, [map, spaceId, attempt]);

  // 4. Draw the buildings
  useEffect(() => {
    map?.getSource<GeoJSONSource>('campus')?.setData({ type: 'FeatureCollection', features });
  }, [map, features]);

  // 5. Draw, replace or clear the route in its own source
  useEffect(() => {
    map?.getSource<GeoJSONSource>('route')?.setData(routeGeometry ?? EMPTY);
  }, [map, routeGeometry]);

  // 6. Fit the view to the buildings and the full route
  useEffect(() => {
    const bounds = boundsOf([...features, ...(routeGeometry?.features ?? [])]);
    if (bounds) map?.fitBounds(bounds, { padding: 40, duration: 0 });
  }, [map, features, routeGeometry]);

  // 7. Highlight the selected building
  useEffect(() => {
    if (!map || selectedId === null) return;
    const target = { source: 'campus', id: selectedId };
    map.setFeatureState(target, { selected: true });
    return () => {
      if (map.getSource('campus')) map.setFeatureState(target, { selected: false });
    };
  }, [map, selectedId]);

  const selected = features.find((feature) => feature.id === selectedId);

  return (
    <section className="campus-map" aria-label="Mapa del campus">
      <div ref={container} className="campus-map__canvas" />
      <div className="campus-map__info" role="status">
        {spaceId === null && <p>Elige un espacio para ver el mapa.</p>}
        {spaceId !== null && status === 'loading' && <p>Cargando el mapa…</p>}
        {spaceId !== null && status === 'empty' && <p>Este espacio todavía no tiene edificios publicados.</p>}
        {spaceId !== null && status === 'error' && <p>No se pudo cargar el mapa.</p>}
        {spaceId !== null && (status === 'empty' || status === 'error') && (
          <button type="button" onClick={() => setAttempt((value) => value + 1)}>
            Reintentar
          </button>
        )}
        {selected && (
          <>
            <strong>{selected.properties.name}</strong>
            <p>{heightText(selected.properties)}</p>
          </>
        )}
        <small>Fecha no disponible</small>
      </div>
    </section>
  );
}
