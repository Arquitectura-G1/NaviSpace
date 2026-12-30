# NAVI-15 | CU02 HTTP evidence for NAVI-16 and NAVI-17

Captured from the packaged Spring Boot application with the runtime role and PostgreSQL 18.7 / PostGIS 3.7.0 after upgrading V2 to V3. HTTP bodies are complete. Transport framing is decoded. IDs belong to the isolated test database. All examples use the synthetic network except the UCE-FICA request.

## Shortest route

```http
POST /api/v1/public/spaces/15000000-0000-4000-8000-000000000011/routes/calculate HTTP/1.1
Content-Type: application/json
Content-Length: 135
Host: 127.0.0.1:55825
Connection: close

{"originPointId":"15000000-0000-4000-8000-000000000031","destinationPlaceId":"15000000-0000-4000-8000-000000000021","mobilityCodes":[]}
```

```http
HTTP/1.1 200
Cache-Control: no-store
Content-Type: application/json
Transfer-Encoding: chunked
Date: Sun, 27 Dec 2026 02:11:12 GMT
Connection: close

{"status":"ROUTE_FOUND","spaceId":"15000000-0000-4000-8000-000000000011","originPointId":"15000000-0000-4000-8000-000000000031","destinationPlaceId":"15000000-0000-4000-8000-000000000021","destinationAccessPointId":"15000000-0000-4000-8000-000000000034","calculatedAt":"2026-12-27T02:11:12.909848100Z","estimated":true,"distanceMeters":50.000,"segments":[{"segmentId":"15000000-0000-4000-8000-000000000041","fromPointId":"15000000-0000-4000-8000-000000000031","toPointId":"15000000-0000-4000-8000-000000000032","fromFloorId":null,"toFloorId":null,"connectionType":"PATH","distanceMeters":20.000},{"segmentId":"15000000-0000-4000-8000-000000000042","fromPointId":"15000000-0000-4000-8000-000000000032","toPointId":"15000000-0000-4000-8000-000000000034","fromFloorId":null,"toFloorId":null,"connectionType":"STAIRS","distanceMeters":30.000}],"geometry":{"type":"FeatureCollection","features":[{"type":"Feature","geometry":{"type":"Point","coordinates":[0.0,0.0]},"properties":{"kind":"ORIGIN","floorId":null,"segmentId":null,"toFloorId":null}},{"type":"Feature","geometry":{"type":"LineString","coordinates":[[0.0,0.0],[0.001,0.0]]},"properties":{"kind":"ROUTE_LINE","floorId":null,"segmentId":"15000000-0000-4000-8000-000000000041","toFloorId":null}},{"type":"Feature","geometry":{"type":"LineString","coordinates":[[0.001,0.0],[0.001,0.001]]},"properties":{"kind":"ROUTE_LINE","floorId":null,"segmentId":"15000000-0000-4000-8000-000000000042","toFloorId":null}},{"type":"Feature","geometry":{"type":"Point","coordinates":[0.001,0.001]},"properties":{"kind":"DESTINATION","floorId":null,"segmentId":null,"toFloorId":null}}]},"instructions":[{"kind":"CONTINUE","text":"Sigue el camino.","segmentId":"15000000-0000-4000-8000-000000000041","fromFloorId":null,"toFloorId":null},{"kind":"CONTINUE","text":"Utiliza las escaleras.","segmentId":"15000000-0000-4000-8000-000000000042","fromFloorId":null,"toFloorId":null},{"kind":"ARRIVAL","text":"Has llegado al acceso de tu destino.","segmentId":null,"fromFloorId":null,"toFloorId":null}],"message":"Hay una ruta peatonal disponible."}
```

## Verified STEP_FREE alternative

```http
POST /api/v1/public/spaces/15000000-0000-4000-8000-000000000011/routes/calculate HTTP/1.1
Content-Type: application/json
Content-Length: 146
Host: 127.0.0.1:55825
Connection: close

{"originPointId":"15000000-0000-4000-8000-000000000031","destinationPlaceId":"15000000-0000-4000-8000-000000000021","mobilityCodes":["STEP_FREE"]}
```

```http
HTTP/1.1 200
Cache-Control: no-store
Content-Type: application/json
Transfer-Encoding: chunked
Date: Sun, 27 Dec 2026 02:11:12 GMT
Connection: close

{"status":"ROUTE_FOUND","spaceId":"15000000-0000-4000-8000-000000000011","originPointId":"15000000-0000-4000-8000-000000000031","destinationPlaceId":"15000000-0000-4000-8000-000000000021","destinationAccessPointId":"15000000-0000-4000-8000-000000000034","calculatedAt":"2026-12-27T02:11:12.983524800Z","estimated":true,"distanceMeters":60.000,"segments":[{"segmentId":"15000000-0000-4000-8000-000000000043","fromPointId":"15000000-0000-4000-8000-000000000031","toPointId":"15000000-0000-4000-8000-000000000033","fromFloorId":null,"toFloorId":null,"connectionType":"PATH","distanceMeters":35.000},{"segmentId":"15000000-0000-4000-8000-000000000044","fromPointId":"15000000-0000-4000-8000-000000000033","toPointId":"15000000-0000-4000-8000-000000000034","fromFloorId":null,"toFloorId":null,"connectionType":"RAMP","distanceMeters":25.000}],"geometry":{"type":"FeatureCollection","features":[{"type":"Feature","geometry":{"type":"Point","coordinates":[0.0,0.0]},"properties":{"kind":"ORIGIN","floorId":null,"segmentId":null,"toFloorId":null}},{"type":"Feature","geometry":{"type":"LineString","coordinates":[[0.0,0.0],[0.0,0.001]]},"properties":{"kind":"ROUTE_LINE","floorId":null,"segmentId":"15000000-0000-4000-8000-000000000043","toFloorId":null}},{"type":"Feature","geometry":{"type":"LineString","coordinates":[[0.0,0.001],[0.001,0.001]]},"properties":{"kind":"ROUTE_LINE","floorId":null,"segmentId":"15000000-0000-4000-8000-000000000044","toFloorId":null}},{"type":"Feature","geometry":{"type":"Point","coordinates":[0.001,0.001]},"properties":{"kind":"DESTINATION","floorId":null,"segmentId":null,"toFloorId":null}}]},"instructions":[{"kind":"CONTINUE","text":"Sigue el camino.","segmentId":"15000000-0000-4000-8000-000000000043","fromFloorId":null,"toFloorId":null},{"kind":"CONTINUE","text":"Utiliza la rampa.","segmentId":"15000000-0000-4000-8000-000000000044","fromFloorId":null,"toFloorId":null},{"kind":"ARRIVAL","text":"Has llegado al acceso de tu destino.","segmentId":null,"fromFloorId":null,"toFloorId":null}],"message":"Hay una ruta peatonal disponible."}
```

## Already at a destination access

```http
POST /api/v1/public/spaces/15000000-0000-4000-8000-000000000011/routes/calculate HTTP/1.1
Content-Type: application/json
Content-Length: 135
Host: 127.0.0.1:55825
Connection: close

{"originPointId":"15000000-0000-4000-8000-000000000034","destinationPlaceId":"15000000-0000-4000-8000-000000000021","mobilityCodes":[]}
```

```http
HTTP/1.1 200
Cache-Control: no-store
Content-Type: application/json
Transfer-Encoding: chunked
Date: Sun, 27 Dec 2026 02:11:13 GMT
Connection: close

{"status":"ALREADY_AT_DESTINATION","spaceId":"15000000-0000-4000-8000-000000000011","originPointId":"15000000-0000-4000-8000-000000000034","destinationPlaceId":"15000000-0000-4000-8000-000000000021","destinationAccessPointId":"15000000-0000-4000-8000-000000000034","calculatedAt":"2026-12-27T02:11:13.003445700Z","estimated":true,"distanceMeters":0.000,"segments":[],"geometry":{"type":"FeatureCollection","features":[]},"instructions":[{"kind":"ALREADY_AT_DESTINATION","text":"Ya estás en el acceso de tu destino.","segmentId":null,"fromFloorId":null,"toFloorId":null}],"message":"Ya estás en el acceso de tu destino."}
```

## Valid disconnected destination

```http
POST /api/v1/public/spaces/15000000-0000-4000-8000-000000000011/routes/calculate HTTP/1.1
Content-Type: application/json
Content-Length: 135
Host: 127.0.0.1:55825
Connection: close

{"originPointId":"15000000-0000-4000-8000-000000000031","destinationPlaceId":"15000000-0000-4000-8000-000000000023","mobilityCodes":[]}
```

```http
HTTP/1.1 200
Cache-Control: no-store
Content-Type: application/json
Transfer-Encoding: chunked
Date: Sun, 27 Dec 2026 02:11:13 GMT
Connection: close

{"status":"NO_ROUTE","spaceId":"15000000-0000-4000-8000-000000000011","originPointId":"15000000-0000-4000-8000-000000000031","destinationPlaceId":"15000000-0000-4000-8000-000000000023","destinationAccessPointId":null,"calculatedAt":"2026-12-27T02:11:13.022847200Z","estimated":true,"distanceMeters":null,"segments":[],"geometry":{"type":"FeatureCollection","features":[]},"instructions":[],"message":"No hay una ruta peatonal disponible."}
```

## Destination in another organization

```http
POST /api/v1/public/spaces/15000000-0000-4000-8000-000000000011/routes/calculate HTTP/1.1
Content-Type: application/json
Content-Length: 135
Host: 127.0.0.1:55825
Connection: close

{"originPointId":"15000000-0000-4000-8000-000000000031","destinationPlaceId":"15000000-0000-4000-8000-000000000024","mobilityCodes":[]}
```

```http
HTTP/1.1 422
Cache-Control: no-store
Content-Type: application/problem+json
Transfer-Encoding: chunked
Date: Sun, 27 Dec 2026 02:11:13 GMT
Connection: close

{"detail":"Selecciona un origen y un destino válidos para este espacio.","instance":"urn:uuid:23539104-c3f7-4025-afe0-6332a6c714fa","status":422,"title":"Origen o destino no válido","type":"urn:navispace:problem:invalid-route-selection","code":"INVALID_ROUTE_SELECTION"}
```

## Unknown space

```http
POST /api/v1/public/spaces/15000000-0000-4000-8000-000000000099/routes/calculate HTTP/1.1
Content-Type: application/json
Content-Length: 135
Host: 127.0.0.1:55825
Connection: close

{"originPointId":"15000000-0000-4000-8000-000000000031","destinationPlaceId":"15000000-0000-4000-8000-000000000021","mobilityCodes":[]}
```

```http
HTTP/1.1 404
Cache-Control: no-store
Content-Type: application/problem+json
Transfer-Encoding: chunked
Date: Sun, 27 Dec 2026 02:11:13 GMT
Connection: close

{"detail":"No se encontró el espacio solicitado.","instance":"urn:uuid:c4346776-4ae5-402b-9c78-06a367c050af","status":404,"title":"Espacio no encontrado","type":"urn:navispace:problem:space-not-found","code":"SPACE_NOT_FOUND"}
```

## Missing request fields

```http
POST /api/v1/public/spaces/15000000-0000-4000-8000-000000000011/routes/calculate HTTP/1.1
Content-Type: application/json
Content-Length: 2
Host: 127.0.0.1:55825
Connection: close

{}
```

```http
HTTP/1.1 400
Cache-Control: no-store
Content-Type: application/problem+json
Transfer-Encoding: chunked
Date: Sun, 27 Dec 2026 02:11:13 GMT
Connection: close

{"detail":"Revisa los datos de la solicitud de ruta.","instance":"urn:uuid:46f8d00c-650d-44c7-b039-f412d29568e7","status":400,"title":"Solicitud de ruta no válida","type":"urn:navispace:problem:invalid-route-request","code":"INVALID_ROUTE_REQUEST"}
```

## Provisional UCE-FICA entrance to lab-hidraulica

```http
POST /api/v1/public/spaces/22528497-0fa1-4d2b-9b50-c682e56a8c10/routes/calculate HTTP/1.1
Content-Type: application/json
Content-Length: 135
Host: 127.0.0.1:55825
Connection: close

{"originPointId":"72b82774-485d-4bd6-bd69-0112646775fc","destinationPlaceId":"9b218473-06da-4fbb-ba82-9d7242fcfc24","mobilityCodes":[]}
```

```http
HTTP/1.1 422
Cache-Control: no-store
Content-Type: application/problem+json
Transfer-Encoding: chunked
Date: Sun, 27 Dec 2026 02:11:13 GMT
Connection: close

{"detail":"Selecciona un origen y un destino válidos para este espacio.","instance":"urn:uuid:0aee03b4-bfe3-4419-8287-1ade4263759c","status":422,"title":"Origen o destino no válido","type":"urn:navispace:problem:invalid-route-selection","code":"INVALID_ROUTE_SELECTION"}
```

## Database stopped

```http
POST /api/v1/public/spaces/15000000-0000-4000-8000-000000000011/routes/calculate HTTP/1.1
Content-Type: application/json
Content-Length: 135
Host: 127.0.0.1:55825
Connection: close

{"originPointId":"15000000-0000-4000-8000-000000000031","destinationPlaceId":"15000000-0000-4000-8000-000000000021","mobilityCodes":[]}
```

```http
HTTP/1.1 503
Cache-Control: no-store
Content-Type: application/problem+json
Transfer-Encoding: chunked
Date: Sun, 27 Dec 2026 02:11:24 GMT
Connection: close

{"detail":"El cálculo de rutas no está disponible por el momento. Inténtalo más tarde.","instance":"urn:uuid:28c28db3-4694-4579-84db-3a2714893f4d","status":503,"title":"Cálculo de rutas no disponible","type":"urn:navispace:problem:routing-unavailable","code":"ROUTING_UNAVAILABLE"}
```

## Same process after database recovery

```http
POST /api/v1/public/spaces/15000000-0000-4000-8000-000000000011/routes/calculate HTTP/1.1
Content-Type: application/json
Content-Length: 135
Host: 127.0.0.1:55825
Connection: close

{"originPointId":"15000000-0000-4000-8000-000000000031","destinationPlaceId":"15000000-0000-4000-8000-000000000021","mobilityCodes":[]}
```

```http
HTTP/1.1 200
Cache-Control: no-store
Content-Type: application/json
Transfer-Encoding: chunked
Date: Sun, 27 Dec 2026 02:11:30 GMT
Connection: close

{"status":"ROUTE_FOUND","spaceId":"15000000-0000-4000-8000-000000000011","originPointId":"15000000-0000-4000-8000-000000000031","destinationPlaceId":"15000000-0000-4000-8000-000000000021","destinationAccessPointId":"15000000-0000-4000-8000-000000000034","calculatedAt":"2026-12-27T02:11:30.606458900Z","estimated":true,"distanceMeters":50.000,"segments":[{"segmentId":"15000000-0000-4000-8000-000000000041","fromPointId":"15000000-0000-4000-8000-000000000031","toPointId":"15000000-0000-4000-8000-000000000032","fromFloorId":null,"toFloorId":null,"connectionType":"PATH","distanceMeters":20.000},{"segmentId":"15000000-0000-4000-8000-000000000042","fromPointId":"15000000-0000-4000-8000-000000000032","toPointId":"15000000-0000-4000-8000-000000000034","fromFloorId":null,"toFloorId":null,"connectionType":"STAIRS","distanceMeters":30.000}],"geometry":{"type":"FeatureCollection","features":[{"type":"Feature","geometry":{"type":"Point","coordinates":[0.0,0.0]},"properties":{"kind":"ORIGIN","floorId":null,"segmentId":null,"toFloorId":null}},{"type":"Feature","geometry":{"type":"LineString","coordinates":[[0.0,0.0],[0.001,0.0]]},"properties":{"kind":"ROUTE_LINE","floorId":null,"segmentId":"15000000-0000-4000-8000-000000000041","toFloorId":null}},{"type":"Feature","geometry":{"type":"LineString","coordinates":[[0.001,0.0],[0.001,0.001]]},"properties":{"kind":"ROUTE_LINE","floorId":null,"segmentId":"15000000-0000-4000-8000-000000000042","toFloorId":null}},{"type":"Feature","geometry":{"type":"Point","coordinates":[0.001,0.001]},"properties":{"kind":"DESTINATION","floorId":null,"segmentId":null,"toFloorId":null}}]},"instructions":[{"kind":"CONTINUE","text":"Sigue el camino.","segmentId":"15000000-0000-4000-8000-000000000041","fromFloorId":null,"toFloorId":null},{"kind":"CONTINUE","text":"Utiliza las escaleras.","segmentId":"15000000-0000-4000-8000-000000000042","fromFloorId":null,"toFloorId":null},{"kind":"ARRIVAL","text":"Has llegado al acceso de tu destino.","segmentId":null,"fromFloorId":null,"toFloorId":null}],"message":"Hay una ruta peatonal disponible."}
```
