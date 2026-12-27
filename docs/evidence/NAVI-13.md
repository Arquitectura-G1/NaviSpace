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

Darwin [confirmó el acuerdo en NAVI-11](https://navispace-atlassian-net.atlassian.net/browse/NAVI-11?focusedCommentId=10028) y asumió la migración compartida en [NAVI-26](https://navispace-atlassian-net.atlassian.net/browse/NAVI-26). NAVI-13 conserva el lector y los endpoints. Las columnas acordadas figuran en backend/README.md y JdbcDiscoveryReader.

| Relación del DDD | Contrato confirmado | Cobertura del consumidor |
| --- | --- | --- |
| R02 · PLACE | La categoría procede del directorio institucional validado. INDOOR y OUTDOOR describen la ubicación. Para el lugar, id y placeId coinciden. | DiscoveryLabHttpTest compara nombre con y sin tilde, código y categoría. Comprueba la puerta y el lugar sin acceso habilitado. |
| R03 · SERVICE | La ficha publicada aporta la categoría del servicio. Debe estar disponible, sin restricciones y vinculada a un establecimiento y un lugar público de la misma organización y espacio. El id identifica el servicio y placeId identifica el lugar. | DiscoveryHttpTest usa una ficha sintética para comprobar filtros e identificadores. PublicDiscoveryTest conserva ambos resultados al paginar. Sin fichas, DiscoveryLabHttpTest exige una página vacía con HTTP 200. |

La vista de NAVI-26 es responsable de excluir categorías no acreditadas, registros restringidos y vínculos inválidos. La categoría de Hidráulica aún no está acreditada. Ninguna de las pruebas del consumidor certifica la implementación de esos filtros en la futura vista. El lector no consulta tablas privadas. DiscoveryPostgresTest contrasta dos espacios con el mismo nombre de lugar, un espacio público vacío y un identificador inexistente.

### Comprobación pendiente con la migración de NAVI-26

1. En una base desechable con las migraciones oficiales, sin instalar ninguno de los SQL de prueba de NAVI-13, resolver el espacio público por código y ejecutar las solicitudes anteriores con el rol runtime.
2. Exigir 200 para la búsqueda. Sin publicaciones elegibles, verificar items vacío y ambos totales en cero. Una vista ausente o una caída de la base debe producir un error. DiscoveryHttpTest reproduce por separado el estado SQL 42P01 y la indisponibilidad de conexión.
3. Con la muestra autorizada de NAVI-26, comparar los resultados de Hidraulica e HIDRÁULICA y comprobar que el placeId del laboratorio coincida con el de su puerta. Repetir con un lugar sin acceso elegible y verificar navigable=false. Validar también los filtros de SERVICE, el aislamiento y los permisos sobre las tablas privadas. Conservar el SHA de ambas ramas, la versión de Flyway y las respuestas.

## Respuestas de error · 27 de diciembre

DiscoveryProblemHttpTest usa un servidor Spring Boot en puerto aleatorio y un lector de prueba. Repite cada petición y comprueba el estado HTTP, application/problem+json, Cache-Control no-store y los campos type, title, status, detail, instance y code. El formato de type es urn:navispace:problem seguido de dos puntos y el código en minúsculas con guiones. Cada respuesta utiliza un urn:uuid nuevo en instance. Las rutas, búsquedas y excepciones internas no se incluyen en el cuerpo.

| HTTP | Código | Condición |
| --- | --- | --- |
| 400 | INVALID_PARAMETER | Tamaño de página fuera del intervalo permitido |
| 404 | NOT_FOUND | Punto no disponible en el ámbito público |
| 422 | MISSING_CRITERIA | Búsqueda sin término ni categoría |
| 500 | CATALOG_ERROR | Error interno del lector o fallo de integridad |
| 503 | CATALOG_UNAVAILABLE | Vista ausente o conexión no disponible |

Desde backend ejecutar `./mvnw -Dtest=DiscoveryProblemHttpTest test`. Las cinco pruebas fallaron antes de la corrección y pasaron después. Una comprobación HTTP adicional con el piloto en PostGIS V1–V3 devolvió 404 con tipo urn:navispace:problem:not-found y 503 con tipo urn:navispace:problem:catalog-unavailable. Ambos usaron títulos en español e identificadores de incidencia distintos. La segunda respuesta debe volver a comprobarse tras incorporar la vista de NAVI-26.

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
