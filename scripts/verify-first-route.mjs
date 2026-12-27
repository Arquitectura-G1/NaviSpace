import assert from 'node:assert/strict';
import { readFile } from 'node:fs/promises';
import { pathToFileURL } from 'node:url';

const normalized = (s) => (s ?? '').normalize('NFD').replace(/\p{M}/gu, '').trim().toLowerCase();
const uuid = (id) => typeof id === 'string' && /^[0-9a-f]{8}(?:-[0-9a-f]{4}){3}-[0-9a-f]{12}$/i.test(id);
function one(items, predicate, label) {
  const matches = items.filter(predicate);
  assert.equal(matches.length, 1, `${label}: se esperaba una coincidencia, se encontraron ${matches.length}`);
  return matches[0];
}
function near(a,b) {
  assert(Array.isArray(a) && Array.isArray(b) && a.length === 2 && b.length === 2);
  assert(a.every(Number.isFinite) && b.every(Number.isFinite));
  assert(Math.abs(a[0]-b[0]) <= 1e-6 && Math.abs(a[1]-b[1]) <= 1e-6, 'Coordenadas no coinciden');
}
function marker(route, kind) {
  const f=one(route.geometry.features, f=>f.properties.kind===kind, kind);
  assert.equal(f.type,'Feature');
  assert.equal(f.geometry.type,'Point');
  return f.geometry.coordinates;
}
// This outdoor pilot has no vertical transitions. Match each segment to its
// own line and check every shared endpoint before accepting the final door.
function verifyGeometry(route, start, end) {
  const lines = route.geometry.features.filter(f => f.properties.kind === 'ROUTE_LINE');
  assert.equal(lines.length, route.segments.length, 'Se requiere una línea por tramo del piloto');
  let last = start;
  for (const [i, segment] of route.segments.entries()) {
    const feature = lines[i];
    assert.equal(feature.type, 'Feature');
    if (feature.properties.segmentId !== null) {
      assert.equal(feature.properties.segmentId, segment.segmentId, 'Geometría de otro tramo');
    }
    assert.equal(feature.geometry.type, 'LineString');
    const coords = feature.geometry.coordinates;
    assert(Array.isArray(coords) && coords.length >= 2, 'Línea vacía');
    for (const p of coords) {
      assert(Array.isArray(p) && p.length === 2 && p.every(Number.isFinite)
        && Math.abs(p[0]) <= 180 && Math.abs(p[1]) <= 90, 'Posición WGS84 inválida');
    }
    near(last, coords[0]);
    assert(coords.some(p => p[0] !== last[0] || p[1] !== last[1]), 'Línea degenerada');
    last = coords.at(-1);
  }
  near(last, end);
}

export async function verifyFirstRoute({ baseUrl, pilotPoints, fetchImpl = fetch, noRouteDestination,
  checkInvalidSelection = false, syntheticFixture = false }) {
  const base = new URL(baseUrl);
  assert(['http:', 'https:'].includes(base.protocol) && !base.username && !base.password && !base.search && !base.hash, 'URL base inválida');
  const root = base.href.replace(/\/+$/, '') + '/api/v1/public/spaces';
  async function request(url, method='GET', body, expected = 200) {
    let response;
    try {
      response = await fetchImpl(url, {
        method, redirect:'error', signal: AbortSignal.timeout(10000),
        headers:{Accept:'application/json, application/geo+json, application/problem+json', ...(body?{'Content-Type':'application/json'}:{})},
        ...(body?{body:JSON.stringify(body)}:{})
      });
    } catch (error) {
      throw new Error(`No se pudo consultar ${method} ${new URL(url).pathname}: ${error.message}`);
    }
    assert.equal(response.status,expected,`${method} ${new URL(url).pathname}: HTTP ${response.status}`);
    const media = expected === 422 ? 'application/problem+json'
      : url.endsWith('/map') ? 'application/geo+json' : 'application/json';
    assert.equal(response.headers.get('content-type')?.split(';')[0], media);
    return response.json();
  }
  async function pages(url) {
    const items=[], seen=new Set();
    for (let page=0;page<1000;page++) {
      const location=new URL(url);
      location.searchParams.set('page',String(page));
      location.searchParams.set('size','100');
      const result=await request(location.href);
      assert(Array.isArray(result.items),'items no es una lista');
      assert.equal(result.page.page,page);
      assert.equal(result.page.size,100);
      assert(Number.isSafeInteger(result.page.totalPages)&&result.page.totalPages>=0);
      assert.equal(result.page.totalPages, Math.ceil(result.page.totalElements / 100));
      for(const item of result.items) {
        assert(uuid(item.id),'Identificador inválido');
        assert(!seen.has(item.id),'Identificador repetido entre páginas');
        seen.add(item.id); items.push(item);
      }
      if(page+1>=result.page.totalPages) {
        assert.equal(items.length,result.page.totalElements,'Conteo de páginas inconsistente');
        return items;
      }
    }
    throw new Error('Límite de páginas excedido');
  }
  const spaceCode=syntheticFixture ? 'TEST-17' : 'UCE-FICA';
  const space=one(await pages(root), s=>s.code===spaceCode, 'Espacio '+spaceCode);
  const path=root+'/'+encodeURIComponent(space.id);
  const map=await request(path+'/map');
  assert.equal(map.type,'FeatureCollection');
  assert(map.features.some(f=>f.properties.kind==='BUILDING'),'No existen edificios en el mapa');
  const points=await pages(path+'/navigation-points');
  const origin=one(points,p=>normalized(p.name)==='entrada de la facultad','Entrada de la facultad');
  const query=new URL(path+'/search');
  query.searchParams.set('q',noRouteDestination??'Hidraulica');
  query.searchParams.set('kind','PLACE');
  const place=one(await pages(query.href),p=>p.kind==='PLACE'&&normalized(p.name)===normalized(noRouteDestination??'Laboratorio de Hidráulica'),'Destino');
  assert(uuid(place.placeId),'El resultado no tiene placeId válido');
  assert.equal(place.id,place.placeId,'El identificador de PLACE debe coincidir con placeId');
  assert.equal(place.navigable,true,'El destino no está habilitado para navegación');
  const body = {originPointId: origin.id, destinationPlaceId: place.placeId, mobilityCodes: []};
  if (checkInvalidSelection) {
    // A known point is deliberately used in the wrong role. Never fabricate a destination.
    assert.notEqual(origin.id, place.placeId, 'La prueba requiere un origen distinto del lugar');
    const problem = await request(path+'/routes/calculate', 'POST',
      {...body, destinationPlaceId: origin.id}, 422);
    assert.equal(problem.status, 422);
    for (const key of ['type', 'title', 'code']) assert.equal(typeof problem[key], 'string');
  }
  const route=await request(path+'/routes/calculate','POST',body);
  assert.equal(route.spaceId,space.id);
  assert.equal(route.originPointId,origin.id);
  assert.equal(route.destinationPlaceId,place.placeId);
  assert.equal(route.estimated,true);
  assert(Number.isFinite(Date.parse(route.calculatedAt)), 'Fecha de cálculo inválida');
  assert.equal(typeof route.message, 'string');
  assert.equal(route.geometry.type,'FeatureCollection');
  if(noRouteDestination){
    assert.equal(route.status,'NO_ROUTE');
    assert.equal(route.destinationAccessPointId,null);
    assert.equal(route.distanceMeters,null);
    assert.deepEqual(route.segments,[]);
    assert.deepEqual(route.geometry.features,[]);
    assert.deepEqual(route.instructions,[]);
    return {status:route.status, synthetic:true};
  }
  assert.equal(route.status,'ROUTE_FOUND');
  assert(uuid(route.destinationAccessPointId),'Acceso inválido');
  assert.notEqual(route.destinationAccessPointId,place.placeId);
  assert(Number.isFinite(route.distanceMeters)&&route.distanceMeters>0);
  assert(Array.isArray(route.segments)&&route.segments.length>0);
  assert(route.instructions.length>0);
  let previous=origin.id, sum=0;
  const ids=new Set();
  for(const segment of route.segments){
    assert(uuid(segment.segmentId)&&uuid(segment.fromPointId)&&uuid(segment.toPointId));
    assert(!ids.has(segment.segmentId),'Tramo duplicado');
    ids.add(segment.segmentId);
    assert.equal(segment.fromPointId,previous,'Red discontinua');
    assert(Number.isFinite(segment.distanceMeters)&&segment.distanceMeters>0);
    assert.notEqual(segment.fromPointId, segment.toPointId);
    const mm = Math.round(segment.distanceMeters * 1000);
    assert(mm > 0 && mm <= 999999999999 && mm / 1000 === segment.distanceMeters, 'Precisión de tramo inválida');
    sum+=mm; previous=segment.toPointId;
  }
  assert.equal(previous,route.destinationAccessPointId);
  assert(Math.abs(sum / 1000 - route.distanceMeters) < 1e-6,'La distancia total no coincide con sus segmentos');
  const pOrigin=one(pilotPoints.features,p=>p.properties.key==='entrada-facultad','Punto de origen NAVI-10');
  const pDoor=one(pilotPoints.features,p=>p.properties.key==='acceso-hidraulica','Acceso NAVI-10');
  near(origin.location.coordinates,pOrigin.geometry.coordinates);
  near(marker(route,'ORIGIN'),pOrigin.geometry.coordinates);
  near(marker(route,'DESTINATION'),pDoor.geometry.coordinates);
  verifyGeometry(route, pOrigin.geometry.coordinates, pDoor.geometry.coordinates);
  const access=one(points,p=>p.id===route.destinationAccessPointId,'Acceso público del destino');
  assert.equal(access.placeId,place.placeId,'El acceso corresponde a otro lugar');
  near(access.location.coordinates,pDoor.geometry.coordinates);
  return {status:route.status, distanceMeters:route.distanceMeters, segments:route.segments.length,
    ...(syntheticFixture ? {synthetic:true} : {provisional:true})};
}

if(process.argv[1] && import.meta.url===pathToFileURL(process.argv[1]).href){
  try {
    const baseUrl=process.env.BASE_URL??process.env.NAVI_BASE_URL??'http://127.0.0.1:8080';
    const noRouteDestination=process.env.NAVI_SYNTHETIC_DESTINATION;
    const syntheticFixture=process.env.NAVI_SYNTHETIC_FIXTURE==='1';
    if(noRouteDestination) assert(syntheticFixture,'NO_ROUTE requiere una red aislada preparada');
    const reference=syntheticFixture ? new URL('./fixtures/route-points.geojson',import.meta.url)
      : process.env.NAVI_PILOT_POINTS??'data/pilot/uce-fica/points.geojson';
    const pilotPoints=JSON.parse(await readFile(reference,'utf8'));
    console.log(JSON.stringify(await verifyFirstRoute({baseUrl,pilotPoints,noRouteDestination,
      checkInvalidSelection: true, syntheticFixture})));
  }catch(error){console.error('NAVI-17 FAIL:',error.message);process.exitCode=1;}
}
