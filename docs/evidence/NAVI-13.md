# NAVI-13 · Consulta pública de destinos

Entrega parcial V1 para revisión con NAVI-11. OpenAPI 0.1.1, CU01/CU02/CU07. Usa la base de develop y el cliente de NAVI-12. Los tres GET requieren un UUID canónico. El detalle devuelve el mismo 404 para punto no elegible y espacio oculto. Un espacio visible sin coincidencias conserva la página vacía con 200. La ausencia de q y category se interpreta como 422 semántico. Validar esta distinción con el equipo.

```powershell
$root = 'http://127.0.0.1:8080/api/v1/public/spaces'
$space = (Invoke-RestMethod $root).items | Where-Object code -eq UCE-FICA
$path = "$root/$($space.id)"
$points = Invoke-RestMethod "$path/navigation-points?page=0&size=20"
if ($points.items.Count) { Invoke-RestMethod "$path/navigation-points/$($points.items[0].id)" }
Invoke-RestMethod "$path/search?q=Hidraulica&kind=PLACE&page=0&size=20"
```

## Dependencia de datos

Contraste del 26/12 con NAVI-13 y NAVI-11, DDD v12 y V1 v17 de Confluence. Los ejemplos HTTP sintéticos de DiscoveryHttpTest comprueban 200 sin coincidencias, 404 de ámbito, 422 sin criterios y 503 ante fallo de lectura. Se compara el placeId de la búsqueda con el del punto sin usar la puerta como destino.

La rama incorpora develop 0f656f9 con #4 y #11. La migración V3 proporciona public_selectable_point. En la base sin modificaciones, UCE-FICA devuelve 200 sin puntos elegibles y 503 en búsqueda por ausencia de public_search_item. No se publicaron los datos provisionales. La paginación usa PageRequest y PublicCatalog.PageMeta del catálogo. El ordenamiento se realiza en memoria dentro del espacio visible.

La [consulta a Darwin en NAVI-11](https://navispace-atlassian-net.atlassian.net/browse/NAVI-11?focusedCommentId=10027) pide acordar una categoría explícita procedente del directorio institucional validado, según R02 del DDD. INDOOR y OUTDOOR describen la ubicación. Faltan la fuente autorizada, la relación y visibilidad de servicios, y una migración acordada. Las columnas esperadas figuran en backend/README.md y JdbcDiscoveryReader. Mantener el acceso de runtime limitado a las proyecciones públicas.

## Evidencia HTTP del laboratorio

Prueba local con Spring Boot en puerto aleatorio y PostgreSQL 18.7/PostGIS 3.7.0. Datos sintéticos en TEST-13, separados de UCE-FICA. La prueba ejecuta los GET con navispace_runtime, comprueba que carece de SELECT en place y navigation_point y resuelve el espacio por código. Se usa la vista de puntos de V3. La vista de búsqueda de este ensayo solo cubre PLACE y obtiene la categoría de una lista explícita de prueba.

La búsqueda y el detalle de la puerta devolvieron el mismo placeId terminado en 021. El id de la puerta termina en 032 y el origen en 031. LAB-OFF siguió visible con navigable=false y su puerta deshabilitada no apareció. Esta evidencia no certifica la ruta de campo.

GET /api/v1/public/spaces → HTTP 200

```json
{
  "items": [
    {
      "id": "13000000-0000-4000-8000-000000000011",
      "name": "NAVI-13 synthetic space",
      "code": "TEST-13",
      "description": null
    }
  ],
  "page": {
    "page": 0,
    "size": 20,
    "totalElements": 1,
    "totalPages": 1
  }
}
```

GET /api/v1/public/spaces/13000000-0000-4000-8000-000000000011/search?q=Hidraulica&kind=PLACE → HTTP 200

```json
{
  "items": [
    {
      "kind": "PLACE",
      "id": "13000000-0000-4000-8000-000000000021",
      "name": "Laboratorio de Hidráulica",
      "code": "LAB-HID",
      "category": "Laboratorio",
      "placeId": "13000000-0000-4000-8000-000000000021",
      "floorId": null,
      "navigable": true,
      "location": null
    }
  ],
  "page": {
    "page": 0,
    "size": 20,
    "totalElements": 1,
    "totalPages": 1
  },
  "promotions": []
}
```

GET /api/v1/public/spaces/13000000-0000-4000-8000-000000000011/navigation-points → HTTP 200

```json
{
  "items": [
    {
      "id": "13000000-0000-4000-8000-000000000031",
      "name": "Entrada de la facultad",
      "location": {
        "type": "Point",
        "coordinates": [
          0,
          0
        ]
      },
      "floorId": null,
      "placeId": null
    },
    {
      "id": "13000000-0000-4000-8000-000000000032",
      "name": "Puerta de Hidráulica",
      "location": {
        "type": "Point",
        "coordinates": [
          0.001,
          0
        ]
      },
      "floorId": null,
      "placeId": "13000000-0000-4000-8000-000000000021"
    }
  ],
  "page": {
    "page": 0,
    "size": 20,
    "totalElements": 2,
    "totalPages": 1
  }
}
```

GET /api/v1/public/spaces/13000000-0000-4000-8000-000000000011/navigation-points/13000000-0000-4000-8000-000000000032 → HTTP 200

```json
{
  "id": "13000000-0000-4000-8000-000000000032",
  "name": "Puerta de Hidráulica",
  "location": {
    "type": "Point",
    "coordinates": [
      0.001,
      0
    ]
  },
  "floorId": null,
  "placeId": "13000000-0000-4000-8000-000000000021"
}
```

GET /api/v1/public/spaces/13000000-0000-4000-8000-000000000011/search?q=LAB-OFF → HTTP 200

```json
{
  "items": [
    {
      "kind": "PLACE",
      "id": "13000000-0000-4000-8000-000000000022",
      "name": "Laboratorio sin acceso disponible",
      "code": "LAB-OFF",
      "category": "Laboratorio",
      "placeId": "13000000-0000-4000-8000-000000000022",
      "floorId": null,
      "navigable": false,
      "location": null
    }
  ],
  "page": {
    "page": 0,
    "size": 20,
    "totalElements": 1,
    "totalPages": 1
  },
  "promotions": []
}
```

## Reproducción del ensayo HTTP

1. En un clúster de desarrollo aislado con los roles del proyecto, crear una base **nueva** navispace_discovery_http_test. Seguir la provisión de deployment/database/provisioning/20-navispace.sh para el esquema navispace de navispace_owner, PostGIS en public, CONNECT para migrador y runtime y USAGE de runtime en navispace. No recrear roles ni modificar otra base.
2. Usar el JAR construido con JDK 25 y fijar NAVI_DB_JDBC_URL exclusivamente a esa base en una terminal de prueba. Usar NAVI_DB_MIGRATOR_PASSWORD_FILE como en backend/README.md. Desde la raíz ejecutar los siguientes comandos con las variables de conexión locales de prueba. El parámetro de psql debe contener únicamente la conexión local, sin credenciales embebidas.

```powershell
java '-Dloader.main=ec.navispace.bootstrap.MigrateDatabase' -cp backend/target/navispace.jar org.springframework.boot.loader.launch.PropertiesLauncher
psql -X -v ON_ERROR_STOP=1 -d navispace_discovery_http_test -U navispace_migrator -f backend/src/test/resources/navi-13-lab.sql
$env:NAVI_DISCOVERY_HTTP_TEST_URL = $env:NAVI_DB_JDBC_URL
Push-Location backend
.\mvnw.cmd "-Dtest=DiscoveryLabHttpTest" test
Pop-Location
```

La prueba requiere NAVI_TEST_DB_PASSWORD para runtime. El archivo SQL se ejecuta una vez con el rol propietario mediante SET LOCAL ROLE. Rechaza otras bases, organizaciones preexistentes y una vista ya definida. No instalarlo como migración compartida. La prueba HTTP es de solo lectura y admite repeticiones. La suite completa usa NAVI_TEST_JDBC_URL y NAVI_TEST_MIGRATOR_PASSWORD_FILE de la instancia desechable de catálogo y rutas, distinta de la base HTTP, con la marca de seguridad de NAVI-15.

## Reproducción

Ejecutar mvnw verify y mvnw dependency:tree en backend con Temurin 25. PublicDiscoveryTest verifica ranking, paginación, filtros y límites. DiscoveryHttpTest usa Spring MVC y lector sintético.

Para DiscoveryPostgresTest inicializar en una instancia desechable con el rol runtime del proyecto una base **nueva y vacía** navispace_discovery_test. Ejecutar con psql -X -v ON_ERROR_STOP=1 el archivo backend/src/test/resources/navi-13-projections.sql exclusivamente allí. Configurar NAVI_DISCOVERY_TEST_URL con la URL JDBC de esa base y NAVI_TEST_DB_PASSWORD desde el archivo local de runtime. Repetir verify. La prueba usa PostgreSQL real con vistas sintéticas, sin tablas privadas. Falta la prueba de autorización con vistas del equipo, datos autorizados y Caddy. No aplicar el fixture como migración.
