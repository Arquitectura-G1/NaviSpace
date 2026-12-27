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

En una instancia aislada con la migración propuesta en el PR #11 (f4f90b5), el espacio UCE-FICA devolvió 200 sin puntos elegibles y 503 para búsqueda. La vista de puntos existe en esa revisión. Falta acordar con NAVI-11 la proyección de categorías, lugares, servicios y vínculos públicos. La entrada y la puerta del piloto siguen pendientes de validación autorizada. No se concedieron permisos sobre tablas privadas.

El adaptador usa JdbcClient, con un único snapshot por operación. Requiere public_space y dos vistas **propuestas**, pendientes de acuerdo. En su ausencia responde 503. La migración V2 del PR #4 aún no las crea. El rol de ejecución solo debe leer proyecciones autorizadas.

- public_selectable_point debe devolver exclusivamente puntos seleccionables, publicados y disponibles del espacio, con ubicación WGS84. Las referencias a lugar y piso deben ser públicas.
- public_search_item debe devolver únicamente lugares y servicios públicos disponibles, con categoría real y place_id del destino. Debe resolver la vigencia de accesos, pisos, edificios y espacio, y respetar organización y restricciones. Un resultado consultable sin acceso habilitado conserva navigable=false. Desconexión desde un origen particular corresponde a CU02.
- Los nombres de columnas se especifican en JdbcDiscoveryReader. Las vistas sintéticas de prueba no implementan políticas de publicación. No publicar datos del piloto para satisfacer las pruebas.
- El piloto ordena y pagina en Java sobre la proyección del espacio. Para catálogos grandes trasladar ranking y ventana a SQL y contrastar la normalización. Consolidar paginación con el catálogo cuando NAVI-11 llegue a develop. Las promociones quedan separadas y vacías hasta disponer de una fuente autorizada.

## Reproducción

Ejecutar mvnw verify y mvnw dependency:tree en backend con Temurin 25. PublicDiscoveryTest verifica ranking, paginación, filtros y límites. DiscoveryHttpTest usa Spring MVC y lector sintético.

Para DiscoveryPostgresTest inicializar en una instancia desechable con el rol runtime del proyecto una base **nueva y vacía** navispace_discovery_test. Ejecutar con psql -X -v ON_ERROR_STOP=1 el archivo backend/src/test/resources/navi-13-projections.sql exclusivamente allí. Configurar NAVI_DISCOVERY_TEST_URL con la URL JDBC de esa base y NAVI_TEST_DB_PASSWORD desde el archivo local de runtime. Repetir verify. La prueba usa PostgreSQL real con vistas sintéticas, sin tablas privadas. Falta la prueba de autorización con vistas del equipo, datos autorizados y Caddy. No aplicar el fixture como migración.
