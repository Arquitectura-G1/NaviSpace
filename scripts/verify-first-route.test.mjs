import test from 'node:test';
import assert from 'node:assert/strict';
import { randomUUID } from 'node:crypto';
import { createServer } from 'node:http';
import { once } from 'node:events';
import { verifyFirstRoute } from './verify-first-route.mjs';

function fixture({missing=false,noRoute=false,invalidDistance=false,offline=false, edit, failure,
  spaceCode='UCE-FICA', omitDoor=false, wrongPlace=false}={}){
  const space=randomUUID(),origin=randomUUID(),place=randomUUID(),door=randomUUID();
  const p1=[-78.5,-0.2],p2=[-78.51,-0.2];
  const point=coordinates=>({type:'Point',coordinates});
  const page=items=>({items,page:{page:0,size:100,totalElements:items.length,totalPages:items.length?1:0}});
  const pilotPoints={type:'FeatureCollection',features:[
    {properties:{key:'entrada-facultad'},geometry:point(p1)},
    {properties:{key:'acceso-hidraulica'},geometry:point(p2)}
  ]};
  const properties=(kind,segmentId=null)=>({kind,segmentId,floorId:null,toFloorId:null});
  const mark=(kind,coords)=>({type:'Feature',properties:properties(kind),geometry:point(coords)});
  const mid=randomUUID(), pivot=[-78.505,-0.2];
  const segment=(fromPointId,toPointId)=>({segmentId:randomUUID(),fromPointId,toPointId,
    distanceMeters:5,fromFloorId:null,toFloorId:null,connectionType:'PATH'});
  const segments=[segment(origin,mid),segment(mid,door)];
  const line=(i,coordinates)=>({type:'Feature',properties:properties('ROUTE_LINE',segments[i].segmentId),
    geometry:{type:'LineString',coordinates}});
  const payload={spaceId:space,originPointId:origin,destinationPlaceId:place,estimated:true,
    status:noRoute?'NO_ROUTE':'ROUTE_FOUND',destinationAccessPointId:noRoute?null:door,
    distanceMeters:noRoute?null:invalidDistance?20:10,
    calculatedAt:new Date().toISOString(),message:'Prueba sintética',
    segments:noRoute?[]:segments,
    geometry:{type:'FeatureCollection',features:noRoute?[]:[mark('ORIGIN',p1),mark('DESTINATION',p2),
      line(0,[p1,pivot]),line(1,[pivot,p2])]},
    instructions:noRoute?[]:[{kind:'ARRIVAL',text:'Llegada',segmentId:null,fromFloorId:null,toFloorId:null}]};
  edit?.(payload);
  const fetchImpl=async(raw,{method,body})=>{
    if(offline)throw new Error('offline');
    const url=new URL(raw);
    const response=(x)=>Response.json(x);
    if(url.pathname.endsWith('/spaces'))return response(page([{id:space,code:spaceCode}]));
    if(url.pathname.endsWith('/map'))return Response.json({type:'FeatureCollection',
      features:[{properties:{kind:'BUILDING'}}]}, {headers:{'Content-Type':'application/geo+json'}});
    if(url.pathname.endsWith('/navigation-points')){
      const points=[{id:origin,name:'Entrada de la facultad',location:point(p1),placeId:null}];
      if(!omitDoor)points.push({id:door,name:'Acceso',location:point(p2),placeId:wrongPlace?randomUUID():place});
      return response(page(points));
    }
    if(url.pathname.endsWith('/search'))return response(page(missing?[]:[{id:place,placeId:place,kind:'PLACE',name:noRoute?'Destino aislado':'Laboratorio de Hidráulica',navigable:true}]));
    if(url.pathname.endsWith('/routes/calculate')){
      assert.equal(method,'POST');
      if(failure) return new Response(null,{status:failure});
      if(JSON.parse(body).destinationPlaceId===origin) return Response.json({
        status:422,type:'about:blank',title:'Invalid selection',code:'INVALID_SELECTION'
      },{status:422,headers:{'Content-Type':'application/problem+json'}});
      assert.deepEqual(JSON.parse(body),{originPointId:origin,destinationPlaceId:place,mobilityCodes:[]});
      return response(payload);
    }
    throw new Error('unexpected URL');
  };
  return {baseUrl:'http://localhost:8080',pilotPoints,fetchImpl,...(noRoute?{noRouteDestination:'Destino aislado'}:{})};
}
test('la red de prueba no puede acreditar un resultado del piloto',async()=>{
  const data=fixture({spaceCode:'TEST-17'});
  await assert.rejects(verifyFirstRoute(data),/Espacio UCE-FICA/);
  await assert.rejects(verifyFirstRoute({...fixture(),syntheticFixture:true}),/Espacio TEST-17/);
  const result=await verifyFirstRoute({...data,syntheticFixture:true});
  assert.equal(result.synthetic,true);
  assert.equal(result.status,'ROUTE_FOUND');
});
test('la puerta calculada debe aparecer entre los puntos públicos',async()=>{
  await assert.rejects(verifyFirstRoute(fixture({omitDoor:true})),/Acceso público del destino/);
});
test('el acceso calculado pertenece al lugar solicitado',async()=>{
  await assert.rejects(verifyFirstRoute(fixture({wrongPlace:true})),/otro lugar/);
});
test('la selección inválida usa el punto conocido y nunca un UUID inventado',async()=>{
  const args=fixture();
  const requests=[];
  await verifyFirstRoute({...args,checkInvalidSelection:true,fetchImpl:async (url,options)=>{
    if(options.method==='POST') requests.push(JSON.parse(options.body));
    return args.fetchImpl(url,options);
  }});
  assert.equal(requests.length,2);
  assert.equal(requests[0].destinationPlaceId,requests[1].originPointId);
  assert.notEqual(requests[0].destinationPlaceId,requests[1].destinationPlaceId);
});

test('ruta positiva con identidades resueltas y distancia coherente (sintético)',async()=>{
  const result=await verifyFirstRoute(fixture());assert.equal(result.status,'ROUTE_FOUND');assert.equal(result.distanceMeters,10);
});
test('NO_ROUTE se distingue de ruta con geometría (sintético)',async()=>{
  assert.deepEqual(await verifyFirstRoute(fixture({noRoute:true})),{status:'NO_ROUTE',synthetic:true});
});
test('servidor inalcanzable produce error',async()=>assert.rejects(verifyFirstRoute(fixture({offline:true})),/No se pudo consultar/));
test('destino faltante produce error',async()=>assert.rejects(verifyFirstRoute(fixture({missing:true})),/Destino/));
test('distancia inconsistente produce error',async()=>assert.rejects(verifyFirstRoute(fixture({invalidDistance:true})),/distancia total/));

test('422 para selección inválida y 200 para un destino desconectado', async () => {
  const args = fixture({noRoute:true});
  const calls = [];
  const result = await verifyFirstRoute({...args, checkInvalidSelection:true, fetchImpl:async (...params) => {
    const response = await args.fetchImpl(...params);
    if (params[1].method === 'POST') calls.push(response.status);
    return response;
  }});
  assert.deepEqual(calls,[422,200]);
  assert.equal(result.status,'NO_ROUTE');
});

test('HTTP local con datos sintéticos, dos páginas y POST reales', async t => {
  const args = fixture();
  const server = createServer(async (req, res) => {
    try {
      const url = new URL(req.url, 'http://localhost');
      let body = '';
      for await (const chunk of req) body += chunk;
      let reply = await args.fetchImpl(url, {method:req.method, body});
      if (url.pathname.endsWith('/spaces')) {
        const page = Number(url.searchParams.get('page'));
        const items = page === 0
          ? Array.from({length:100}, () => ({id:randomUUID(),code:'OTHER'}))
          : (await reply.json()).items;
        reply = Response.json({items,page:{page,size:100,totalPages:2,totalElements:101}});
      }
      res.writeHead(reply.status, Object.fromEntries(reply.headers));
      res.end(await reply.text());
    } catch {
      res.writeHead(500).end();
    }
  });
  server.listen(0,'127.0.0.1');
  await once(server,'listening');
  t.after(() => server.close());
  const result = await verifyFirstRoute({
    baseUrl:'http://127.0.0.1:'+server.address().port, pilotPoints:args.pilotPoints, checkInvalidSelection:true,
  });
  assert.equal(result.status,'ROUTE_FOUND');
});

for (const failure of [400,404,422,429,500,503]) {
  test(`HTTP ${failure} no equivale a NO_ROUTE`, async () => {
    await assert.rejects(verifyFirstRoute(fixture({failure,noRoute:true})),new RegExp('HTTP '+failure));
  });
}

for (const [description, edit, error] of [
  ['red discontinua', r => r.segments[1].fromPointId=randomUUID(), /Red discontinua/],
  ['tramo duplicado', r => r.segments[1].segmentId=r.segments[0].segmentId, /duplicado/],
  ['línea desplazada', r => r.geometry.features[3].geometry.coordinates[0]=[1,1], /Coordenadas/],
  ['latitud inválida', r => r.geometry.features[2].geometry.coordinates.push([0,91]), /WGS84/],
  ['geometría ajena', r => r.geometry.features[2].properties.segmentId=randomUUID(), /otro tramo/],
  ['acceso incorrecto', r => r.destinationAccessPointId=randomUUID(), /strictly equal/],
  ['distancia fuera de precisión', r => r.segments[0].distanceMeters=0.0001, /Precisión/],
]) {
  test(description, async () => assert.rejects(verifyFirstRoute(fixture({edit})), error));
}
