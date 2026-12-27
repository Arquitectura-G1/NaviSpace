# NAVI-26 | Public discovery integration with PR #7

Captured with the unmodified NAVI-13 backend at `826c6476c08926311da028d0c6b4875445ba9c1a` and the runtime role against Flyway V4 on PostgreSQL 18.7 / PostGIS 3.7.0. Selected HTTP headers and complete JSON bodies follow. UCE-FICA is provisional. All other spaces and classifications are isolated test data from `navi-26-synthetic.sql`. No service source or verified pilot classification was available.

## Reproduction

The V3 upgrade used an isolated database seeded by the existing development importer. Ordered snapshots of all 33 rows across organization, physical_space, building, floor, place, navigation_point, navigation_segment and segment_mobility matched byte for byte before and after V4. A second migration reported no pending work. Separate empty databases exercised V1–V4 from scratch.

To reproduce the HTTP checks from the repository root, use the JDK 25 and Compose prerequisites in the [backend instructions](../../backend/README.md). Use a fresh disposable project with unused ports. The following PowerShell commands assume the local secret files created by the project setup. Run the pilot import before adding any synthetic data. Do not run either NAVI-13 substitute view script.

```powershell
$env:NAVI_DEV_DB_PORT = '55436'
$env:NAVI_DB_JDBC_URL = 'jdbc:postgresql://127.0.0.1:55436/navispace'
$env:NAVI_DB_MIGRATOR_PASSWORD_FILE = (Resolve-Path .secrets/db-migrator).Path
$compose = @('-p', "n26-$([guid]::NewGuid().ToString('N'))", '--env-file', '.env',
             '-f', 'deployment/compose.yaml', '-f', 'deployment/compose.dev.yaml')
docker compose @compose up -d --wait db
Push-Location backend
.\mvnw.cmd package
Pop-Location
java '-Dloader.main=ec.navispace.bootstrap.MigrateDatabase' -cp backend/target/navispace.jar org.springframework.boot.loader.launch.PropertiesLauncher
java '-Dloader.main=ec.navispace.bootstrap.LoadPilotCartography' -cp backend/target/navispace.jar org.springframework.boot.loader.launch.PropertiesLauncher --development data/pilot/uce-fica
$OutputEncoding = [System.Text.UTF8Encoding]::new($false)
@('SET LOCAL ROLE navispace_owner;', (Get-Content -Raw -Encoding UTF8 backend/src/test/resources/navi-26-synthetic.sql)) |
  docker compose @compose exec -T db psql -X -v ON_ERROR_STOP=1 -U navispace_admin -d navispace -1 -f -
Remove-Item Env:NAVI_DB_MIGRATOR_PASSWORD_FILE

$temp = New-Item -ItemType Directory (Join-Path $env:TEMP ([guid]::NewGuid().ToString()))
git archive --format=tar --output="$temp/pr.tar" 826c6476c08926311da028d0c6b4875445ba9c1a backend docs/api
tar -xf "$temp/pr.tar" -C "$temp"
Push-Location "$temp/backend"
.\mvnw.cmd package
Pop-Location
$env:NAVI_BACKEND_PORT = '55836'
$env:SPRING_CONFIG_IMPORT = 'configtree:./.secrets/runtime/'
java -jar "$temp/backend/target/navispace.jar"
```

From a second terminal, use the paths below with `curl.exe -i` and the host shown. Resolve the current pilot UUID from `GET /api/v1/public/spaces`. Synthetic IDs are fixed. For the outage check, stop only the disposable database, repeat the search, restart the database and wait for health before retrying. Keep the same Java process running.

**NAVI-13 follow-up.** The controller returned the expected 404 and 503 status codes and kept failures distinct from empty pages. Its problem responses omit the required OpenAPI `type`, use the request path as `instance` instead of an opaque identifier and retain English titles. This capture preserves the actual responses. The controller is outside NAVI-26.

## NAVI-15 destination eligibility regression

Run `./mvnw '-Dtest=RoutingPostgisTest#discoveryAndRoutingRequireAnAccessButKeepJunctionsTraversable' test` from the backend directory with the disposable PostGIS environment described in the backend README. Use a separate database from the manual HTTP fixture. The test uses the production graph reader and compares a runtime search projection query with the running Spring route endpoint.

Before the correction, the enabled destination had a public JUNCTION (B) and an ENTRY (E), with no ACCESS. Search returned `navigable=false`, yet HTTP returned 200 ROUTE_FOUND from A to B at 20 m. Only the roles change across the following cases. The directed edges stay fixed.

| B | E | Search navigable | Routing from A after V4 |
| --- | --- | --- | --- |
| JUNCTION | ENTRY | false | 422 INVALID_ROUTE_SELECTION |
| JUNCTION | ACCESS | true | 200 NO_ROUTE, since E is disconnected |
| ACCESS | ACCESS | true | 200 ROUTE_FOUND to B at 20 m |

With B as a junction, A → B → D still works, and B → D costs 30 m. Starting at B does not count as arrival at its associated place. Starting at E after its promotion to ACCESS returns ALREADY_AT_DESTINATION. A separate rolled-back SQL check confirmed that ENTRY, CONNECTION and JUNCTION retain their public associations and graph nodes while only ACCESS receives a destination link.

## Provisional pilot without an approved category

```http
GET /api/v1/public/spaces/cc06fe7c-390a-4925-8c8b-9ababa22bd0e/search?q=Hidraulica&kind=PLACE HTTP/1.1
Host: 127.0.0.1:55836

HTTP/1.1 200
Content-Type: application/json
Cache-Control: no-store

{"items":[],"page":{"page":0,"size":20,"totalElements":0,"totalPages":0},"promotions":[]}
```

## Visible synthetic space with an uncategorized place

```http
GET /api/v1/public/spaces/26000000-0000-4000-8000-000000000012/search?q=Hidraulica&kind=PLACE HTTP/1.1
Host: 127.0.0.1:55836

HTTP/1.1 200
Content-Type: application/json
Cache-Control: no-store

{"items":[],"page":{"page":0,"size":20,"totalElements":0,"totalPages":0},"promotions":[]}
```

## Synthetic laboratory without an accent in the query

```http
GET /api/v1/public/spaces/26000000-0000-4000-8000-000000000011/search?q=Hidraulica&kind=PLACE HTTP/1.1
Host: 127.0.0.1:55836

HTTP/1.1 200
Content-Type: application/json
Cache-Control: no-store

{"items":[{"kind":"PLACE","id":"26000000-0000-4000-8000-000000000021","name":"Laboratorio de Hidráulica","code":"TEST-H","category":"Laboratorio","placeId":"26000000-0000-4000-8000-000000000021","floorId":null,"navigable":true,"location":{"type":"Point","coordinates":[-78.5,-0.2]}}],"page":{"page":0,"size":20,"totalElements":1,"totalPages":1},"promotions":[]}
```

## Accented query with category filter

```http
GET /api/v1/public/spaces/26000000-0000-4000-8000-000000000011/search?q=Hidr%C3%A1ulica&kind=PLACE&category=laboratorio HTTP/1.1
Host: 127.0.0.1:55836

HTTP/1.1 200
Content-Type: application/json
Cache-Control: no-store

{"items":[{"kind":"PLACE","id":"26000000-0000-4000-8000-000000000021","name":"Laboratorio de Hidráulica","code":"TEST-H","category":"Laboratorio","placeId":"26000000-0000-4000-8000-000000000021","floorId":null,"navigable":true,"location":{"type":"Point","coordinates":[-78.5,-0.2]}}],"page":{"page":0,"size":20,"totalElements":1,"totalPages":1},"promotions":[]}
```

## Selectable access for the laboratory

```http
GET /api/v1/public/spaces/26000000-0000-4000-8000-000000000011/navigation-points/26000000-0000-4000-8000-000000000031 HTTP/1.1
Host: 127.0.0.1:55836

HTTP/1.1 200
Content-Type: application/json
Cache-Control: no-store

{"id":"26000000-0000-4000-8000-000000000031","name":"Puerta de Hidráulica","location":{"type":"Point","coordinates":[-78.5,-0.2]},"floorId":null,"placeId":"26000000-0000-4000-8000-000000000021"}
```

## Equal names ordered by UUID, page 0

```http
GET /api/v1/public/spaces/26000000-0000-4000-8000-000000000011/search?q=Sala&category=practica&size=1&page=0 HTTP/1.1
Host: 127.0.0.1:55836

HTTP/1.1 200
Content-Type: application/json
Cache-Control: no-store

{"items":[{"kind":"PLACE","id":"26000000-0000-4000-8000-000000000022","name":"Sala de prueba","code":null,"category":"Práctica","placeId":"26000000-0000-4000-8000-000000000022","floorId":null,"navigable":false,"location":null}],"page":{"page":0,"size":1,"totalElements":2,"totalPages":2},"promotions":[]}
```

## Equal names ordered by UUID, page 1

```http
GET /api/v1/public/spaces/26000000-0000-4000-8000-000000000011/search?q=Sala&category=practica&size=1&page=1 HTTP/1.1
Host: 127.0.0.1:55836

HTTP/1.1 200
Content-Type: application/json
Cache-Control: no-store

{"items":[{"kind":"PLACE","id":"26000000-0000-4000-8000-000000000023","name":"Sala de prueba","code":null,"category":"Práctica","placeId":"26000000-0000-4000-8000-000000000023","floorId":null,"navigable":false,"location":null}],"page":{"page":1,"size":1,"totalElements":2,"totalPages":2},"promotions":[]}
```

## Equal names ordered by UUID, page 0

```http
GET /api/v1/public/spaces/26000000-0000-4000-8000-000000000011/search?q=Sala&category=practica&size=1&page=0 HTTP/1.1
Host: 127.0.0.1:55836

HTTP/1.1 200
Content-Type: application/json
Cache-Control: no-store

{"items":[{"kind":"PLACE","id":"26000000-0000-4000-8000-000000000022","name":"Sala de prueba","code":null,"category":"Práctica","placeId":"26000000-0000-4000-8000-000000000022","floorId":null,"navigable":false,"location":null}],"page":{"page":0,"size":1,"totalElements":2,"totalPages":2},"promotions":[]}
```

## Nonmatching category

```http
GET /api/v1/public/spaces/26000000-0000-4000-8000-000000000011/search?q=Hidraulica&kind=PLACE&category=otra HTTP/1.1
Host: 127.0.0.1:55836

HTTP/1.1 200
Content-Type: application/json
Cache-Control: no-store

{"items":[],"page":{"page":0,"size":20,"totalElements":0,"totalPages":0},"promotions":[]}
```

## No published service source

```http
GET /api/v1/public/spaces/26000000-0000-4000-8000-000000000011/search?q=Hidraulica&kind=SERVICE HTTP/1.1
Host: 127.0.0.1:55836

HTTP/1.1 200
Content-Type: application/json
Cache-Control: no-store

{"items":[],"page":{"page":0,"size":20,"totalElements":0,"totalPages":0},"promotions":[]}
```

## Separate organization

```http
GET /api/v1/public/spaces/26000000-0000-4000-8000-000000000013/search?q=Hidraulica&kind=PLACE HTTP/1.1
Host: 127.0.0.1:55836

HTTP/1.1 200
Content-Type: application/json
Cache-Control: no-store

{"items":[{"kind":"PLACE","id":"26000000-0000-4000-8000-000000000028","name":"Hidráulica externa","code":null,"category":"Práctica","placeId":"26000000-0000-4000-8000-000000000028","floorId":null,"navigable":false,"location":null}],"page":{"page":0,"size":20,"totalElements":1,"totalPages":1},"promotions":[]}
```

## Hidden space

```http
GET /api/v1/public/spaces/26000000-0000-4000-8000-000000000014/search?q=Hidraulica&kind=PLACE HTTP/1.1
Host: 127.0.0.1:55836

HTTP/1.1 404
Content-Type: application/problem+json
Cache-Control: no-store

{"detail":"Recurso público no disponible.","instance":"/api/v1/public/spaces/26000000-0000-4000-8000-000000000014/search","status":404,"title":"Not Found","code":"NOT_FOUND"}
```

## Unknown space

```http
GET /api/v1/public/spaces/26000000-0000-4000-8000-000000000099/search?q=Hidraulica&kind=PLACE HTTP/1.1
Host: 127.0.0.1:55836

HTTP/1.1 404
Content-Type: application/problem+json
Cache-Control: no-store

{"detail":"Recurso público no disponible.","instance":"/api/v1/public/spaces/26000000-0000-4000-8000-000000000099/search","status":404,"title":"Not Found","code":"NOT_FOUND"}
```

## PostgreSQL stopped

```http
GET /api/v1/public/spaces/26000000-0000-4000-8000-000000000011/search?q=Hidraulica&kind=PLACE HTTP/1.1
Host: 127.0.0.1:55836

HTTP/1.1 503
Content-Type: application/problem+json
Cache-Control: no-store

{"detail":"Catálogo no disponible.","instance":"/api/v1/public/spaces/26000000-0000-4000-8000-000000000011/search","status":503,"title":"Service Unavailable","code":"CATALOG_UNAVAILABLE"}
```

## Database restored in the same application process

```http
GET /api/v1/public/spaces/26000000-0000-4000-8000-000000000011/search?q=Hidraulica&kind=PLACE HTTP/1.1
Host: 127.0.0.1:55836

HTTP/1.1 200
Content-Type: application/json
Cache-Control: no-store

{"items":[{"kind":"PLACE","id":"26000000-0000-4000-8000-000000000021","name":"Laboratorio de Hidráulica","code":"TEST-H","category":"Laboratorio","placeId":"26000000-0000-4000-8000-000000000021","floorId":null,"navigable":true,"location":{"type":"Point","coordinates":[-78.5,-0.2]}}],"page":{"page":0,"size":20,"totalElements":1,"totalPages":1},"promotions":[]}
```
